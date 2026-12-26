package com.mervyn.vaelith.worldgen.kingdom;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.world.level.block.LightBlock;

import java.util.Optional;

public record GlowSet(Optional<UpperWalls> upperWalls, Optional<LampPools> lampPools) {

    public record UpperWalls(int height, int out, int apart) {
        public static final Codec<UpperWalls> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.intRange(1, LightBlock.MAX_LEVEL).fieldOf("height").forGetter(UpperWalls::height),
                Codec.intRange(1, 8).fieldOf("out").forGetter(UpperWalls::out),
                Codec.intRange(1, 32).fieldOf("apart").forGetter(UpperWalls::apart)
        ).apply(i, UpperWalls::new));
    }

    public record LampPools(int dead, int revived, int rebuilt) {
        public static final Codec<LampPools> CODEC = RecordCodecBuilder.create(i -> i.group(
                Glow.LEVEL.optionalFieldOf("dead", 0).forGetter(LampPools::dead),
                Glow.LEVEL.optionalFieldOf("revived", 0).forGetter(LampPools::revived),
                Glow.LEVEL.optionalFieldOf("rebuilt", 0).forGetter(LampPools::rebuilt)
        ).apply(i, LampPools::new));
    }

    public static final GlowSet NONE = new GlowSet(Optional.empty(), Optional.empty());
    public static final Codec<GlowSet> CODEC = RecordCodecBuilder.create(i -> i.group(
            UpperWalls.CODEC.optionalFieldOf("upper_walls").forGetter(GlowSet::upperWalls),
            LampPools.CODEC.optionalFieldOf("lamp_pools").forGetter(GlowSet::lampPools)
    ).apply(i, GlowSet::new));
}
