package com.mervyn.vaelith.worldgen.kingdom;

import com.mojang.serialization.Codec;
import net.minecraft.resources.ResourceLocation;

import java.util.List;
import java.util.stream.Stream;

public sealed interface LayoutConfig permits BastionConfig, TerracesConfig {

    Codec<LayoutConfig> CODEC = LayoutType.CODEC.dispatch(LayoutConfig::type, LayoutType::codec);

    LayoutType type();

    int lowestStreet();

    List<List<String>> orders();

    List<ResourceLocation> bed();

    Stream<ResourceLocation> templates();
}
