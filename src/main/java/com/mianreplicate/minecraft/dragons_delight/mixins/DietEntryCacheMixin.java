package com.mianreplicate.minecraft.dragons_delight.mixins;

import by.dragonsurvivalteam.dragonsurvival.common.codecs.DragonFood;
import by.dragonsurvivalteam.dragonsurvival.registry.data_maps.DietEntryCache;
import by.dragonsurvivalteam.dragonsurvival.registry.dragon.DragonSpecies;
import com.mianreplicate.minecraft.dragons_delight.DragonsDelight;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.Item;
import net.neoforged.neoforge.server.ServerLifecycleHooks;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.*;

@Mixin(DietEntryCache.class)
public class DietEntryCacheMixin {

    @Shadow @Final private static Map<ResourceKey<DragonSpecies>, Map<Item, DragonFood>> CACHE;

    // when checking for an item, we just see if it can be part of the diet based on our methods
    @Inject(method = "getDiet", at = @At("HEAD"))
    private static void getDiet(Holder<DragonSpecies> species, Item item, CallbackInfoReturnable<FoodProperties> cir){
        Map<Item, DragonFood> map = CACHE.get(species.getKey());
        if(!map.containsKey(item) && item.components().has(DataComponents.FOOD) && item.components().has(DataComponents.CONSUMABLE)){
            DragonsDelight.makeFoodEntryBasedOnDiet(
                    ServerLifecycleHooks.getCurrentServer(),
                    map.keySet().stream().toList(),
                    item).ifPresent(entry -> {
                        DragonsDelight.LOGGER.debug("{} is added to {}", item, species.getKey().identifier().getPath());
                        map.put(item, entry);
                    });
        }
    }

}
