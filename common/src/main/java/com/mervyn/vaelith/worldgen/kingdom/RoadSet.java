package com.mervyn.vaelith.worldgen.kingdom;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.ExtraCodecs;

import java.util.List;
import java.util.stream.Stream;

public record RoadSet(Avenue avenue, Plaza plaza, List<Slab> street, List<Slab> court, ResourceLocation stair, ResourceLocation parapet, ResourceLocation beam) {

    private static final int WIDEST = 15;

    public record Avenue(List<ResourceLocation> profile) {
        public static final Codec<Avenue> CODEC = RecordCodecBuilder.create(i -> i.group(
                ResourceLocation.CODEC.listOf().validate(Avenue::check).fieldOf("profile").forGetter(Avenue::profile)
        ).apply(i, Avenue::new));

        private static DataResult<List<ResourceLocation>> check(List<ResourceLocation> profile) {
            if (profile.size() % 2 == 0 || profile.size() < 3 || profile.size() > WIDEST) {
                return DataResult.error(() -> "avenue profile needs an odd length from 3 to " + WIDEST + ", got " + profile.size());
            }
            return profile.equals(profile.reversed())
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
                Codec.intRange(1, 1000).optionalFieldOf("weight", 1).forGetter(Slab::weight)
        ).apply(i, Slab::new));
        static final Codec<List<Slab>> MIX = ExtraCodecs.nonEmptyList(CODEC.listOf());
    }

    public static final Codec<RoadSet> CODEC = RecordCodecBuilder.create(i -> i.group(
            Avenue.CODEC.fieldOf("avenue").forGetter(RoadSet::avenue),
            Plaza.CODEC.fieldOf("plaza").forGetter(RoadSet::plaza),
            Slab.MIX.fieldOf("street").forGetter(RoadSet::street),
            Slab.MIX.fieldOf("court").forGetter(RoadSet::court),
            ResourceLocation.CODEC.fieldOf("stair").forGetter(RoadSet::stair),
            ResourceLocation.CODEC.fieldOf("parapet").forGetter(RoadSet::parapet),
            ResourceLocation.CODEC.fieldOf("beam").forGetter(RoadSet::beam)
    ).apply(i, RoadSet::new));

    public static ResourceLocation pick(List<Slab> mix, double roll) {
        double left = roll * mix.stream().mapToInt(Slab::weight).sum();
        for (Slab slab : mix) {
            left -= slab.weight;
            if (left < 0) {
                return slab.block;
            }
        }
        return mix.getLast().block;
    }

    public Stream<ResourceLocation> blocks() {
        return Stream.of(avenue.profile.stream(), street.stream().map(Slab::block), court.stream().map(Slab::block), Stream.of(plaza.floor, plaza.line, stair, parapet, beam))
                .flatMap(ids -> ids);
    }
}
