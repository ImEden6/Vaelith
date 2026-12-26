package com.mervyn.vaelith.worldgen.kingdom;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.world.level.block.LightBlock;

import java.util.List;
import java.util.Optional;

public record GlowSet(List<UpperWalls> upperWalls, List<Yard> yards, Optional<StreetFill> streetFill, Optional<LampPools> lampPools) {

    private static final Codec<Integer> HEIGHT = Codec.intRange(1, LightBlock.MAX_LEVEL);
    private static final Codec<Integer> APART = Codec.intRange(1, 32);

    public record UpperWalls(int height, int out, int apart) {
        public static final Codec<UpperWalls> CODEC = RecordCodecBuilder.create(i -> i.group(
                HEIGHT.fieldOf("height").forGetter(UpperWalls::height),
                Codec.intRange(1, 8).fieldOf("out").forGetter(UpperWalls::out),
                APART.fieldOf("apart").forGetter(UpperWalls::apart)
        ).apply(i, UpperWalls::new));
    }

    public record Yard(int height, int apart) {
        public static final Codec<Yard> CODEC = RecordCodecBuilder.create(i -> i.group(
                HEIGHT.fieldOf("height").forGetter(Yard::height),
                APART.fieldOf("apart").forGetter(Yard::apart)
        ).apply(i, Yard::new));
    }

    public record StreetFill(int steps, int level, int height, int apart) {
        public static final Codec<StreetFill> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.intRange(1, 32).fieldOf("steps").forGetter(StreetFill::steps),
                HEIGHT.fieldOf("level").forGetter(StreetFill::level),
                HEIGHT.fieldOf("height").forGetter(StreetFill::height),
                APART.fieldOf("apart").forGetter(StreetFill::apart)
        ).apply(i, StreetFill::new));
    }

    public record LampPools(int dead, int revived, int rebuilt) {
        public static final Codec<LampPools> CODEC = RecordCodecBuilder.create(i -> i.group(
                Glow.LEVEL.optionalFieldOf("dead", 0).forGetter(LampPools::dead),
                Glow.LEVEL.optionalFieldOf("revived", 0).forGetter(LampPools::revived),
                Glow.LEVEL.optionalFieldOf("rebuilt", 0).forGetter(LampPools::rebuilt)
        ).apply(i, LampPools::new));
    }

    public static final GlowSet NONE = new GlowSet(List.of(), List.of(), Optional.empty(), Optional.empty());
    public static final Codec<GlowSet> CODEC = RecordCodecBuilder.create(i -> i.group(
            UpperWalls.CODEC.listOf().optionalFieldOf("upper_walls", List.of()).forGetter(GlowSet::upperWalls),
            Yard.CODEC.listOf().optionalFieldOf("yards", List.of()).forGetter(GlowSet::yards),
            StreetFill.CODEC.optionalFieldOf("street_fill").forGetter(GlowSet::streetFill),
            LampPools.CODEC.optionalFieldOf("lamp_pools").forGetter(GlowSet::lampPools)
    ).apply(i, GlowSet::new));
}
