package com.mianreplicate.minecraft.dragons_delight;

import net.neoforged.neoforge.common.ModConfigSpec;
import org.apache.commons.lang3.tuple.Pair;

public class DragonsDelightConfig {
    public static final DragonsDelightConfig CONFIG;
    public static final ModConfigSpec CONFIG_SPEC;

    public final ModConfigSpec.ConfigValue<Integer> baseNutrition;

    public final ModConfigSpec.ConfigValue<Float> baseSaturation;

    private DragonsDelightConfig(ModConfigSpec.Builder builder) {

        baseNutrition = builder
                .comment("The base nutrition to set for dynamically generated entries.")
                .translation("config.dragonsdelight.baseNutrition")
                .define("base_nutrition", 0);

        baseSaturation = builder
                .comment("The base saturation to set for dynamically generated entries.")
                .translation("config.dragonsdelight.baseSaturation")
                .define("baseSaturation", 0.0F);

        builder.build();
    }

    static {
        Pair<DragonsDelightConfig, ModConfigSpec> pair =
                new ModConfigSpec.Builder().configure(DragonsDelightConfig::new);

        //Store the resulting values
        CONFIG = pair.getLeft();
        CONFIG_SPEC = pair.getRight();
    }
}
