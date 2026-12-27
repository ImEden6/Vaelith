package com.mervyn.vaelith.worldgen.kingdom;

import com.mervyn.vaelith.StrictCodecs;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.BoatSpot;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Point;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.util.InclusiveRange;

import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

public record WaterSet(Optional<Stars> stars, Optional<LakeGlow> glow, Optional<Landings> landings) {

    private static final Codec<Integer> APART = Codec.intRange(1, 64);
    private static final Codec<Integer> STEPS = Codec.intRange(0, 64);
    private static final Codec<Integer> GROUPS = Codec.intRange(0, 255);
    private static final Codec<List<List<Point>>> SHAPES = ExtraCodecs.nonEmptyList(ExtraCodecs.nonEmptyList(Point.CODEC.listOf()).listOf());

    public record Stars(ResourceLocation block, int bright, int darkens, List<List<Point>> shapes, int apart, int dead, int rebuilt, InclusiveRange<Integer> fromShore, List<List<Point>> pools) {
        public static final Codec<Stars> CODEC = RecordCodecBuilder.create(i -> i.group(
                ResourceLocation.CODEC.fieldOf("block").forGetter(Stars::block),
                Glow.LEVEL.fieldOf("bright").forGetter(Stars::bright),
                StrictCodecs.optional(Codec.intRange(0, 8), "darkens", 0).forGetter(Stars::darkens),
                SHAPES.fieldOf("shapes").forGetter(Stars::shapes),
                APART.fieldOf("apart").forGetter(Stars::apart),
                GROUPS.fieldOf("dead").forGetter(Stars::dead),
                GROUPS.fieldOf("rebuilt").forGetter(Stars::rebuilt),
                InclusiveRange.INT.fieldOf("from_shore").forGetter(Stars::fromShore),
                StrictCodecs.optional(SHAPES, "pools", List.of()).forGetter(Stars::pools)
        ).apply(i, Stars::new));
    }

    public record LakeGlow(int apart, int sway, int fromShore, int dead, int rebuilt) {
        public static final Codec<LakeGlow> CODEC = RecordCodecBuilder.create(i -> i.group(
                APART.fieldOf("apart").forGetter(LakeGlow::apart),
                StrictCodecs.optional(STEPS, "sway", 0).forGetter(LakeGlow::sway),
                STEPS.fieldOf("from_shore").forGetter(LakeGlow::fromShore),
                StrictCodecs.optional(Glow.LEVEL, "dead", 0).forGetter(LakeGlow::dead),
                StrictCodecs.optional(Glow.LEVEL, "rebuilt", 0).forGetter(LakeGlow::rebuilt)
        ).apply(i, LakeGlow::new));
    }

    public record Landings(ResourceLocation template, Optional<ResourceLocation> dead, int most, int apart, int fromDoor, Optional<BoatSpot> boat) {
        public static final Codec<Landings> CODEC = RecordCodecBuilder.create(i -> i.group(
                ResourceLocation.CODEC.fieldOf("template").forGetter(Landings::template),
                StrictCodecs.optional(ResourceLocation.CODEC, "dead").forGetter(Landings::dead),
                Codec.intRange(1, 16).fieldOf("most").forGetter(Landings::most),
                APART.fieldOf("apart").forGetter(Landings::apart),
                APART.fieldOf("from_door").forGetter(Landings::fromDoor),
                StrictCodecs.optional(BoatSpot.CODEC, "boat").forGetter(Landings::boat)
        ).apply(i, Landings::new));
    }

    public static final Codec<WaterSet> CODEC = RecordCodecBuilder.create(i -> i.group(
            StrictCodecs.optional(Stars.CODEC, "stars").forGetter(WaterSet::stars),
            StrictCodecs.optional(LakeGlow.CODEC, "glow").forGetter(WaterSet::glow),
            StrictCodecs.optional(Landings.CODEC, "landings").forGetter(WaterSet::landings)
    ).apply(i, WaterSet::new));

    public Stream<ResourceLocation> templates() {
        return landings.stream().flatMap(set -> Stream.concat(Stream.of(set.template), set.dead.stream()));
    }

    public Stream<ResourceLocation> blocks() {
        return stars.stream().map(Stars::block);
    }
}
