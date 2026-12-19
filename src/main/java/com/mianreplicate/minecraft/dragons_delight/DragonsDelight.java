package com.mianreplicate.minecraft.dragons_delight;

import by.dragonsurvivalteam.dragonsurvival.common.codecs.DietEntry;
import by.dragonsurvivalteam.dragonsurvival.common.codecs.DragonFood;
import by.dragonsurvivalteam.dragonsurvival.registry.DSConditions;
import by.dragonsurvivalteam.dragonsurvival.registry.DSDataMaps;
import by.dragonsurvivalteam.dragonsurvival.registry.dragon.BuiltInDragonSpecies;
import by.dragonsurvivalteam.dragonsurvival.registry.dragon.DragonSpecies;
import com.mojang.logging.LogUtils;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.PackOutput;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.Consumable;
import net.minecraft.world.item.consume_effects.ApplyStatusEffectsConsumeEffect;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.display.SlotDisplay;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.common.data.DataMapProvider;
import net.neoforged.neoforge.common.data.LanguageProvider;
import net.neoforged.neoforge.data.event.GatherDataEvent;
import org.jetbrains.annotations.NotNull;
import org.slf4j.Logger;

import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.stream.DoubleStream;
import java.util.stream.IntStream;
import java.util.stream.Stream;

@Mod(DragonsDelight.MODID)
@EventBusSubscriber
public class DragonsDelight {
    public static final String MODID = "dragons_delight";
    public static final Logger LOGGER = LogUtils.getLogger();

    public DragonsDelight(IEventBus modEventBus, ModContainer modContainer) {
        LOGGER.info("Time to delight your dragon with feasts upon feats!");
    }

    public static List<RecipeHolder<?>> getRecipesFor(MinecraftServer server, Item item){
        return server.getRecipeManager().getRecipes()
                .stream().filter(recipe -> {
                    SlotDisplay.ItemStackSlotDisplay resultDisplay = recipe.value().display().stream()
                            .filter(display -> display.result() instanceof SlotDisplay.ItemStackSlotDisplay)
                            .map(display -> (SlotDisplay.ItemStackSlotDisplay) display.result()).findFirst().orElse(null);

                    return resultDisplay != null && resultDisplay.stack().item().is(BuiltInRegistries.ITEM.getKey(item));
                }).toList();
    }

    public static boolean isValidDietItem(List<Item> diet, Item item){
        return diet.contains(item) && item.components().has(DataComponents.FOOD);
    }

    public static Stream<Holder<Item>> getIngredientItems(Ingredient ingredient){
        return ingredient.isCustom() ? ingredient.getCustomIngredient().items() : ingredient.getValues().stream();
    }

    public static DietEntry createEntryForFood(Item item){
        DataComponentMap components = item.components();
        return new DietEntry(item.toString(),
                Optional.ofNullable(components.get(DataComponents.FOOD)),
                Optional.ofNullable(components.get(DataComponents.CONSUMABLE)),
                Optional.ofNullable(components.has(DataComponents.USE_REMAINDER) ? components.get(DataComponents.USE_REMAINDER).convertInto() : null),
                Optional.empty());
    }

    public static Stream<DietEntry> createEntriesForTag(HolderLookup.Provider provider, TagKey<Item> itemTagKey){
        return provider.lookupOrThrow(Registries.ITEM).getOrThrow(itemTagKey).contents().stream().map(item -> createEntryForFood(item.value()));
    }

    public static Optional<DragonFood> makeFoodEntryBasedOnDiet(MinecraftServer server, List<Item> diet, Item foodItem){
        if(foodItem.components().has(DataComponents.FOOD) && foodItem.components().has(DataComponents.CONSUMABLE)){
            FoodProperties foodProperties = foodItem.components().get(DataComponents.FOOD);
            Consumable consumable = foodItem.components().get(DataComponents.CONSUMABLE);
            assert foodProperties != null && consumable != null; // this will always be true

            List<RecipeHolder<?>> recipes = getRecipesFor(server, foodItem);

            long ingredientsEatable = 0;
            RecipeHolder<?> recipeToUse = null;
            for(RecipeHolder<?> recipe: recipes){
                // finds the recipe with the most amount of eatable ingredients for accuracy
                long amountEatable = recipe.value()
                        .placementInfo()
                        .ingredients()
                        .stream()
                        .filter(ingredient -> getIngredientItems(ingredient)
                                .map(Holder::value)
                                .anyMatch(diet::contains))
                        .count();
                if(ingredientsEatable < amountEatable){
                    ingredientsEatable = amountEatable;
                    recipeToUse = recipe;
                }
            }

            if(recipeToUse == null){
                return Optional.empty();
            }

            // im ngl the below code is the worst code ive ever written lmfao
            // in summary, the code retrieves all ingredients in the recipe, and takes recipe items with the most nutrition & saturation, and sums those up for the food item's nutrition & saturation
            int nutrition = recipeToUse.value().placementInfo().ingredients().stream().filter(ingredient -> getIngredientItems(ingredient).map(Holder::value)
                    .anyMatch(item -> isValidDietItem(diet, item)))
                    .flatMapToInt(ingredient ->
                    IntStream.of(getIngredientItems(ingredient).map(Holder::value).filter(item -> isValidDietItem(diet, item))
                            .max(Comparator.comparingInt(item ->
                                    item.components().get(DataComponents.FOOD).nutrition())).get().components().get(DataComponents.FOOD).nutrition())).sum();
            float saturation = (float) recipeToUse.value().placementInfo().ingredients().stream().filter(ingredient -> getIngredientItems(ingredient).map(Holder::value)
                    .anyMatch(item -> isValidDietItem(diet, item))).flatMapToDouble(ingredient ->
                    DoubleStream.of(getIngredientItems(ingredient).map(Holder::value).filter(item -> isValidDietItem(diet, item))
                            .max(Comparator.comparingDouble(item ->
                                    item.components().get(DataComponents.FOOD).saturation())).get().components().get(DataComponents.FOOD).saturation())).sum();

            return Optional.of(new DragonFood(
                    foodItem,
                    Optional.of(new FoodProperties(nutrition + DragonsDelightConfig.CONFIG.baseNutrition.get(), saturation + DragonsDelightConfig.CONFIG.baseSaturation.get(), foodProperties.canAlwaysEat())),
                    Optional.ofNullable(foodItem.components().get(DataComponents.CONSUMABLE)),
                            Optional.ofNullable(foodItem.components().get(DataComponents.USE_REMAINDER)),
                    Optional.empty()
                            ));
        }
        return Optional.empty();
    }

    @SubscribeEvent
    public static void registerDatapacks(GatherDataEvent.Client event){
        event.addProvider(new DietEntries(event.getGenerator().getPackOutput(), event.getLookupProvider()));
        event.addProvider(new LangProvider(event.getGenerator().getPackOutput(), MODID));
    }

    public static class LangProvider extends LanguageProvider {
        public LangProvider(PackOutput output, String modid) {
            super(output, modid, "en_us");
        }

        public void addConfig(String key, String value){
            add("config.dragonsdelight." + key, value);
        }

        @Override
        protected void addTranslations() {
            addConfig("baseNutrition", "Base Nutrition");
            addConfig("baseSaturation", "Base Saturation");
        }
    }

    public static class DietEntries extends DataMapProvider {
        public static final List<TagKey<Item>> COOKED_STUFF = List.of(
                Tags.Items.FOODS_COOKED_MEAT,
                Tags.Items.FOODS_COOKED_FISH
        );

        protected DietEntries(PackOutput packOutput, CompletableFuture<HolderLookup.Provider> lookupProvider) {
            super(packOutput, lookupProvider);
        }

        @Override
        protected void gather(HolderLookup.@NotNull Provider provider) {
            Builder<List<DietEntry>, DragonSpecies> builder = builder(DSDataMaps.DIET_ENTRIES);

            builder.add(
                    BuiltInDragonSpecies.CAVE_DRAGON,
                    COOKED_STUFF.stream().flatMap(tag -> createEntriesForTag(provider, tag)).toList(),
                    false,
                    DSConditions.CAVE_DRAGON_LOADED
            ).build();

            builder.add(
                    BuiltInDragonSpecies.FOREST_DRAGON,
                    COOKED_STUFF.stream().flatMap(tag -> createEntriesForTag(provider, tag)).toList(),
                    false,
                    DSConditions.FOREST_DRAGON_LOADED
            ).build();

            builder.add(
                    BuiltInDragonSpecies.SEA_DRAGON,
                    COOKED_STUFF.stream().flatMap(tag -> createEntriesForTag(provider, tag)).toList(),
                    false,
                    DSConditions.SEA_DRAGON_LOADED
            ).build();
        }

        @Override
        public @NotNull String getName() {
            return "Dragon's Delight Diet Entries";
        }
    }
}
