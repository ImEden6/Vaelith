package com.mervyn.vaelith.worldgen.kingdom;

import com.mervyn.vaelith.StrictCodecs;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.LightBlock;

import java.util.List;
import java.util.Optional;

public record GlowSet(List<UpperWalls> upperWalls, List<Yard> yards, Optional<StreetFill> streetFill, Optional<LampPools> lampPools, Optional<Fade> fade) {

    private static final Codec<Integer> HEIGHT = Codec.intRange(1, LightBlock.MAX_LEVEL);
    private static final Codec<Integer> WALL_HEIGHT = Codec.intRange(1, 48);
    private static final Codec<Integer> APART = Codec.intRange(1, 32);

    public record UpperWalls(int height, Optional<Integer> level, int out, int apart) {
        public static final Codec<UpperWalls> CODEC = RecordCodecBuilder.create(i -> i.group(
                WALL_HEIGHT.fieldOf("height").forGetter(UpperWalls::height),
                StrictCodecs.optional(HEIGHT, "level").forGetter(UpperWalls::level),
                Codec.intRange(1, 8).fieldOf("out").forGetter(UpperWalls::out),
                APART.fieldOf("apart").forGetter(UpperWalls::apart)
        ).apply(i, UpperWalls::new));
    }

    public record Fade(int near, int per, int most) {
        public static final Codec<Fade> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.intRange(0, 64).fieldOf("near").forGetter(Fade::near),
                Codec.intRange(1, 64).fieldOf("per").forGetter(Fade::per),
                Glow.LEVEL.fieldOf("most").forGetter(Fade::most)
        ).apply(i, Fade::new));

        int at(int far) {
            return Mth.clamp((far - near) / per, 0, most);
        }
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

    public record LampPools(int dead, int revived, int rebuilt, int sides, int deadSides) {
        private static final Codec<Integer> SIDES = Codec.intRange(1, 4);

        public static final Codec<LampPools> CODEC = RecordCodecBuilder.create(i -> i.group(
                StrictCodecs.optional(Glow.LEVEL, "dead", 0).forGetter(LampPools::dead),
                StrictCodecs.optional(Glow.LEVEL, "revived", 0).forGetter(LampPools::revived),
                StrictCodecs.optional(Glow.LEVEL, "rebuilt", 0).forGetter(LampPools::rebuilt),
                StrictCodecs.optional(SIDES, "sides", 1).forGetter(LampPools::sides),
                StrictCodecs.optional(SIDES, "dead_sides", 1).forGetter(LampPools::deadSides)
        ).apply(i, LampPools::new));
    }

    public static final GlowSet NONE = new GlowSet(List.of(), List.of(), Optional.empty(), Optional.empty(), Optional.empty());
    public static final Codec<GlowSet> CODEC = RecordCodecBuilder.create(i -> i.group(
            StrictCodecs.optional(UpperWalls.CODEC.listOf(), "upper_walls", List.of()).forGetter(GlowSet::upperWalls),
            StrictCodecs.optional(Yard.CODEC.listOf(), "yards", List.of()).forGetter(GlowSet::yards),
            StrictCodecs.optional(StreetFill.CODEC, "street_fill").forGetter(GlowSet::streetFill),
            StrictCodecs.optional(LampPools.CODEC, "lamp_pools").forGetter(GlowSet::lampPools),
            StrictCodecs.optional(Fade.CODEC, "fade").forGetter(GlowSet::fade)
    ).apply(i, GlowSet::new));
}
