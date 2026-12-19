package com.mianreplicate.minecraft.dragons_delight;

import by.dragonsurvivalteam.dragonsurvival.common.codecs.DietEntry;
import com.mojang.datafixers.util.Pair;
import com.mojang.logging.LogUtils;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import org.slf4j.Logger;

import java.util.*;
import java.util.stream.DoubleStream;
import java.util.stream.IntStream;

@Mod(DragonsDelight.MODID)
public class DragonsDelight {
    public static final String MODID = "dragons_delight";
    public static final Logger LOGGER = LogUtils.getLogger();

    public DragonsDelight(IEventBus modEventBus, ModContainer modContainer) {
        LOGGER.info("Time to delight your dragon with feasts upon feats!");
    }

    public static List<RecipeHolder<?>> getRecipesFor(MinecraftServer server, Item item){
        return server.getRecipeManager().getRecipes()
                .stream().filter(recipe ->
                        recipe.value().getResultItem(server.registryAccess()).is(item)).toList();
    }

    public static boolean isValidDietItem(List<Item> diet, Item item){
        return diet.contains(item) && item.components().has(DataComponents.FOOD);
    }

    public static Optional<DietEntry> makeFoodEntryBasedOnDiet(MinecraftServer server, List<Item> diet, Item foodItem){
        if(foodItem.components().has(DataComponents.FOOD)){
            FoodProperties foodProperties = foodItem.components().get(DataComponents.FOOD);
            assert foodProperties != null; // this will always be true

            List<RecipeHolder<?>> recipes = getRecipesFor(server, foodItem);

            long ingredientsEatable = 0;
            RecipeHolder<?> recipeToUse = null;
            for(RecipeHolder<?> recipe: recipes){
                // finds the recipe with the most amount of eatable ingredients for accuracy
                long amountEatable = recipe.value()
                        .getIngredients()
                        .stream()
                        .filter(ingredient -> Arrays.stream(ingredient.getItems())
                                .map(ItemStack::getItem)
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
            int nutrition = recipeToUse.value().getIngredients().stream().filter(ingredient -> Arrays.stream(ingredient.getItems()).map(ItemStack::getItem)
                    .anyMatch(item -> isValidDietItem(diet, item)))
                    .flatMapToInt(ingredient ->
                    IntStream.of(Arrays.stream(ingredient.getItems()).map(ItemStack::getItem).filter(item -> isValidDietItem(diet, item))
                            .max(Comparator.comparingInt(item ->
                                    item.components().get(DataComponents.FOOD).nutrition())).get().components().get(DataComponents.FOOD).nutrition())).sum();
            float saturation = (float) recipeToUse.value().getIngredients().stream().filter(ingredient -> Arrays.stream(ingredient.getItems()).map(ItemStack::getItem)
                    .anyMatch(item -> isValidDietItem(diet, item))).flatMapToDouble(ingredient ->
                    DoubleStream.of(Arrays.stream(ingredient.getItems()).map(ItemStack::getItem).filter(item -> isValidDietItem(diet, item))
                            .max(Comparator.comparingDouble(item ->
                                    item.components().get(DataComponents.FOOD).saturation())).get().components().get(DataComponents.FOOD).saturation())).sum();

            DietEntry.Builder entryBuilder = DietEntry.create(foodItem)
                    .nutrition(nutrition)
                    .saturation(saturation)
                    .seconds(foodProperties.eatSeconds());

            if(foodProperties.canAlwaysEat()){
                entryBuilder.canAlwaysEat();
            }

            if(foodProperties.usingConvertsTo().isPresent()){
                entryBuilder.convertsTo(foodProperties.usingConvertsTo().get().getItem());
            }

            foodProperties.effects().forEach(effect -> entryBuilder.effect(effect.effectSupplier(), effect.probability()));

            return Optional.of(entryBuilder.build());
        }
        return Optional.empty();
    }
}
