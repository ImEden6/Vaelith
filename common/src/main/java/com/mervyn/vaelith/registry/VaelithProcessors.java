package com.mervyn.vaelith.registry;

import com.mervyn.vaelith.platform.Services;
import com.mervyn.vaelith.worldgen.LightsOutProcessor;
import com.mervyn.vaelith.worldgen.OutfitProcessor;
import com.mervyn.vaelith.worldgen.PaletteSwapProcessor;
import com.mervyn.vaelith.worldgen.TwinProcessor;
import com.mervyn.vaelith.worldgen.WoundProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorType;

import java.util.function.Supplier;

public class VaelithProcessors {

    public static final Supplier<StructureProcessorType<PaletteSwapProcessor>> PALETTE_SWAP =
            Services.REGISTRY.registerStructureProcessor(
                    "palette_swap",
                    () -> () -> PaletteSwapProcessor.CODEC
            );
    public static final Supplier<StructureProcessorType<TwinProcessor>> TWINS =
            Services.REGISTRY.registerStructureProcessor(
                    "twins",
                    () -> () -> TwinProcessor.CODEC
            );
    public static final Supplier<StructureProcessorType<LightsOutProcessor>> LIGHTS_OUT =
            Services.REGISTRY.registerStructureProcessor(
                    "lights_out",
                    () -> () -> LightsOutProcessor.CODEC
            );
    public static final Supplier<StructureProcessorType<WoundProcessor>> WOUND =
            Services.REGISTRY.registerStructureProcessor(
                    "wound",
                    () -> () -> WoundProcessor.CODEC
            );
    public static final Supplier<StructureProcessorType<OutfitProcessor>> OUTFIT =
            Services.REGISTRY.registerStructureProcessor(
                    "outfit",
                    () -> () -> OutfitProcessor.CODEC
            );

    public static void init() {
    }
}
