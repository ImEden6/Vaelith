package com.mervyn.vaelith.worldgen.kingdom;

import com.mervyn.vaelith.StrictCodecs;
import com.google.common.collect.Iterables;
import com.google.common.collect.Lists;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.ExtraCodecs;

import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

public record RoadSet(Avenue avenue, Plaza plaza, List<Slab> street, List<Slab> court, ResourceLocation stair, ResourceLocation parapet, ResourceLocation beam,
                      Optional<ResourceLocation> railing, Optional<ResourceLocation> nicheLight, Optional<Growth> growth, Optional<Quay> quay, List<List<Stone>> headstones,
                      Optional<Worn> worn, Optional<GardenWall> gardenWall) {

    private static final int WIDEST = 15;
    public record Avenue(List<ResourceLocation> profile) {
        public static final Codec<Avenue> CODEC = RecordCodecBuilder.create(i -> i.group(
                ExtraCodecs.validate(ResourceLocation.CODEC.listOf(), Avenue::check).fieldOf("profile").forGetter(Avenue::profile)
        ).apply(i, Avenue::new));

        private static DataResult<List<ResourceLocation>> check(List<ResourceLocation> profile) {
            if (profile.size() % 2 == 0 || profile.size() < 3 || profile.size() > WIDEST) {
                return DataResult.error(() -> "avenue profile needs an odd length from 3 to " + WIDEST + ", got " + profile.size());
            }
            return profile.equals(Lists.reverse(profile))
                    ? DataResult.success(profile)
                    : DataResult.error(() -> "avenue profile has to read the same from both ends: " + profile);
        }

        public ResourceLocation block(int across, int width) {
            int fromEdge = Math.min(across, width - 1 - across);
            int middle = profile.size() / 2;
            return profile.get(fromEdge == width / 2 ? middle : Math.min(fromEdge, middle - 1));
        }
    }

    public record Plaza(ResourceLocation floor, ResourceLocation line) {
        public static final Codec<Plaza> CODEC = RecordCodecBuilder.create(i -> i.group(
                ResourceLocation.CODEC.fieldOf("floor").forGetter(Plaza::floor),
                ResourceLocation.CODEC.fieldOf("line").forGetter(Plaza::line)
        ).apply(i, Plaza::new));
    }

    public record Slab(ResourceLocation block, int weight) {
        public static final Codec<Slab> CODEC = RecordCodecBuilder.create(i -> i.group(
                ResourceLocation.CODEC.fieldOf("block").forGetter(Slab::block),
                StrictCodecs.optional(Codec.intRange(1, 1000), "weight", 1).forGetter(Slab::weight)
        ).apply(i, Slab::new));
        static final Codec<List<Slab>> MIX = ExtraCodecs.nonEmptyList(CODEC.listOf());
    }

    public record Growth(ResourceLocation block, int fromLight, int apart, int size) {
        public static final Codec<Growth> CODEC = RecordCodecBuilder.create(i -> i.group(
                ResourceLocation.CODEC.fieldOf("block").forGetter(Growth::block),
                Codec.intRange(1, 32).fieldOf("from_light").forGetter(Growth::fromLight),
                Codec.intRange(2, 32).fieldOf("apart").forGetter(Growth::apart),
                Codec.intRange(1, 5).fieldOf("size").forGetter(Growth::size)
        ).apply(i, Growth::new));
    }

    public record Quay(ResourceLocation kerb, ResourceLocation post, CompoundTag light) {
        public static final Codec<Quay> CODEC = RecordCodecBuilder.create(i -> i.group(
                ResourceLocation.CODEC.fieldOf("kerb").forGetter(Quay::kerb),
                ResourceLocation.CODEC.fieldOf("post").forGetter(Quay::post),
                CompoundTag.CODEC.fieldOf("light").forGetter(Quay::light)
        ).apply(i, Quay::new));
    }

    public record Stone(BlockPos pos, CompoundTag block) {
        public static final Codec<Stone> CODEC = RecordCodecBuilder.create(i -> i.group(
                BlockPos.CODEC.fieldOf("pos").forGetter(Stone::pos),
                CompoundTag.CODEC.fieldOf("block").forGetter(Stone::block)
        ).apply(i, Stone::new));
    }

    public record Worn(ResourceLocation from, ResourceLocation to, List<Double> shares) {
        public static final Codec<Worn> CODEC = RecordCodecBuilder.create(i -> i.group(
                ResourceLocation.CODEC.fieldOf("from").forGetter(Worn::from),
                ResourceLocation.CODEC.fieldOf("to").forGetter(Worn::to),
                StrictCodecs.sized(Codec.doubleRange(0, 1), 1, KingdomGroundPiece.MARGIN).fieldOf("shares").forGetter(Worn::shares)
        ).apply(i, Worn::new));
    }

    public record Hedge(CompoundTag block, double share) {
        public static final Codec<Hedge> CODEC = RecordCodecBuilder.create(i -> i.group(
                CompoundTag.CODEC.fieldOf("block").forGetter(Hedge::block),
                Codec.doubleRange(0, 1).fieldOf("share").forGetter(Hedge::share)
        ).apply(i, Hedge::new));
    }

    public record GardenWall(ResourceLocation rail, ResourceLocation post, int every, double broken, Optional<Hedge> hedge) {
        public static final Codec<GardenWall> CODEC = RecordCodecBuilder.create(i -> i.group(
                ResourceLocation.CODEC.fieldOf("rail").forGetter(GardenWall::rail),
                ResourceLocation.CODEC.fieldOf("post").forGetter(GardenWall::post),
                Codec.intRange(1, 32).fieldOf("every").forGetter(GardenWall::every),
                StrictCodecs.optional(Codec.doubleRange(0, 1), "broken", 0.0).forGetter(GardenWall::broken),
                StrictCodecs.optional(Hedge.CODEC, "hedge").forGetter(GardenWall::hedge)
        ).apply(i, GardenWall::new));
    }

    public static final Codec<RoadSet> CODEC = RecordCodecBuilder.create(i -> i.group(
            Avenue.CODEC.fieldOf("avenue").forGetter(RoadSet::avenue),
            Plaza.CODEC.fieldOf("plaza").forGetter(RoadSet::plaza),
            Slab.MIX.fieldOf("street").forGetter(RoadSet::street),
            Slab.MIX.fieldOf("court").forGetter(RoadSet::court),
            ResourceLocation.CODEC.fieldOf("stair").forGetter(RoadSet::stair),
            ResourceLocation.CODEC.fieldOf("parapet").forGetter(RoadSet::parapet),
            ResourceLocation.CODEC.fieldOf("beam").forGetter(RoadSet::beam),
            StrictCodecs.optional(ResourceLocation.CODEC, "railing").forGetter(RoadSet::railing),
            StrictCodecs.optional(ResourceLocation.CODEC, "niche_light").forGetter(RoadSet::nicheLight),
            StrictCodecs.optional(Growth.CODEC, "growth").forGetter(RoadSet::growth),
            StrictCodecs.optional(Quay.CODEC, "quay").forGetter(RoadSet::quay),
            StrictCodecs.optional(Stone.CODEC.listOf().listOf(), "headstones", List.of()).forGetter(RoadSet::headstones),
            StrictCodecs.optional(Worn.CODEC, "worn").forGetter(RoadSet::worn),
            StrictCodecs.optional(GardenWall.CODEC, "garden_wall").forGetter(RoadSet::gardenWall)
    ).apply(i, RoadSet::new));

    public static ResourceLocation pick(List<Slab> mix, double roll) {
        double left = roll * mix.stream().mapToInt(Slab::weight).sum();
        for (Slab slab : mix) {
            left -= slab.weight;
            if (left < 0) {
                return slab.block;
            }
        }
        return Iterables.getLast(mix).block;
    }

    private static ResourceLocation named(CompoundTag block) {
        return new ResourceLocation(block.getString("Name"));
    }

    public Stream<ResourceLocation> blocks() {
        return Stream.of(avenue.profile.stream(), street.stream().map(Slab::block), court.stream().map(Slab::block), Stream.of(plaza.floor, plaza.line, stair, parapet, beam),
                        railing.stream(), nicheLight.stream(), growth.stream().map(Growth::block), quay.stream().flatMap(edge -> Stream.of(edge.kerb, edge.post, named(edge.light))),
                        headstones.stream().flatMap(List::stream).map(stone -> named(stone.block)),
                        worn.stream().flatMap(paving -> Stream.of(paving.from, paving.to)),
                        gardenWall.stream().flatMap(wall -> Stream.concat(Stream.of(wall.rail, wall.post), wall.hedge.stream().map(hedge -> named(hedge.block)))))
                .flatMap(ids -> ids);
    }
}
