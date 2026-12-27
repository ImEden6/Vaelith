package com.mervyn.vaelith;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.biome.Biome;
import net.minecraftforge.common.world.BiomeModifier;
import net.minecraftforge.common.world.ModifiableBiomeInfo;

public record ClearSpawns(HolderSet<Biome> biomes, MobCategory category) implements BiomeModifier {

    public static final Codec<ClearSpawns> CODEC = RecordCodecBuilder.create(i -> i.group(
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
    public Codec<ClearSpawns> codec() {
        return CODEC;
    }
}
