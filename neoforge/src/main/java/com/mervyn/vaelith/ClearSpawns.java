package com.mervyn.vaelith;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.biome.Biome;
import net.neoforged.neoforge.common.world.BiomeModifier;
import net.neoforged.neoforge.common.world.ModifiableBiomeInfo;

public record ClearSpawns(HolderSet<Biome> biomes, MobCategory category) implements BiomeModifier {

    public static final MapCodec<ClearSpawns> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            Biome.LIST_CODEC.fieldOf("biomes").forGetter(ClearSpawns::biomes),
            MobCategory.CODEC.fieldOf("category").forGetter(ClearSpawns::category)
    ).apply(i, ClearSpawns::new));

    @Override
    public void modify(Holder<Biome> biome, Phase phase, ModifiableBiomeInfo.BiomeInfo.Builder builder) {
        if (phase == Phase.REMOVE && biomes.contains(biome)) {
            builder.getMobSpawnSettings().getSpawner(category).clear();
        }
    }

    @Override
    public MapCodec<ClearSpawns> codec() {
        return CODEC;
    }
}
