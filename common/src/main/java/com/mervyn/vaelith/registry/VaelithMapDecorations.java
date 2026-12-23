package com.mervyn.vaelith.registry;

import com.mervyn.vaelith.Constants;
import com.mervyn.vaelith.platform.Services;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.saveddata.maps.MapDecorationType;

import java.util.function.Supplier;

public class VaelithMapDecorations {

    public static final Supplier<MapDecorationType> PALE_KINGDOM = Services.REGISTRY.registerMapDecoration("pale_kingdom",
            () -> new MapDecorationType(ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "pale_kingdom"), true, 0x76A8C4, true, false));
    public static final Supplier<MapDecorationType> DEEP_KINGDOM = Services.REGISTRY.registerMapDecoration("deep_kingdom",
            () -> new MapDecorationType(ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "deep_kingdom"), true, 0xA28054, true, false));

    public static void init() {
    }
}
