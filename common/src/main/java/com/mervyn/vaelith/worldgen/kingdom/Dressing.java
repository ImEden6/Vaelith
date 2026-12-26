package com.mervyn.vaelith.worldgen.kingdom;

import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Lot;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Point;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Side;
import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.ExtraCodecs;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.IntStream;
import java.util.stream.Stream;

public sealed interface Dressing permits Dressing.ByRank, WoundSet {

    Dressing NONE = new ByRank(Map.of());
    Codec<Dressing> CODEC = Codec.either(WoundSet.CODEC, ByRank.CODEC).xmap(Either::unwrap, dressing -> switch (dressing) {
        case WoundSet shares -> Either.left(shares);
        case ByRank ranks -> Either.right(ranks);
    });

    record Rubble(Point at, int prop) {
        public static final Codec<Rubble> CODEC = RecordCodecBuilder.create(i -> i.group(
                Point.CODEC.fieldOf("at").forGetter(Rubble::at),
                Codec.intRange(0, 255).fieldOf("prop").forGetter(Rubble::prop)
        ).apply(i, Rubble::new));
    }

    record Look(List<ResourceLocation> apply, List<Rubble> rubble) {
        static final Look PLAIN = new Look(List.of(), List.of());
    }

    record Option(List<ResourceLocation> apply, Optional<Side> open, List<Rubble> rubble) {
        public static final Codec<Option> CODEC = RecordCodecBuilder.create(i -> i.group(
                ResourceLocation.CODEC.listOf().fieldOf("apply").forGetter(Option::apply),
                Side.CODEC.optionalFieldOf("open").forGetter(Option::open),
                Rubble.CODEC.listOf().optionalFieldOf("rubble", List.of()).forGetter(Option::rubble)
        ).apply(i, Option::new));

        private boolean fits(Set<Side> flanks) {
            return open.isEmpty() || flanks.contains(open.get());
        }
    }

    record Layer(List<List<Option>> options, List<Option> first) {
        private static final Codec<List<Option>> CHOICE = Codec.withAlternative(Option.CODEC.listOf(), Option.CODEC, List::of);

        public static final Codec<Layer> CODEC = RecordCodecBuilder.create(i -> i.group(
                ExtraCodecs.nonEmptyList(CHOICE.listOf()).fieldOf("options").forGetter(Layer::options),
                CHOICE.optionalFieldOf("first", List.of()).forGetter(Layer::first)
        ).apply(i, Layer::new));

        private Stream<Option> all() {
            return Stream.concat(first.stream(), options.stream().flatMap(List::stream));
        }

        private Stream<Option> pick(int rank, boolean isFirst, Set<Side> flanks) {
            return Stream.concat(isFirst ? first.stream() : Stream.empty(), IntStream.range(0, options.size()).mapToObj(next -> options.get((rank + next) % options.size())).flatMap(List::stream)).filter(option -> option.fits(flanks)).limit(1);
        }
    }

    record ByRank(Map<ResourceLocation, List<Layer>> templates) implements Dressing {
        public static final Codec<ByRank> CODEC = Codec.unboundedMap(ResourceLocation.CODEC, Layer.CODEC.listOf()).xmap(ByRank::new, ByRank::templates);

        @Override
        public Map<Lot, Look> choose(KingdomLayout layout) {
            Map<Integer, Integer> ranks = new HashMap<>();
            Map<Integer, Set<ResourceLocation>> seen = new HashMap<>();
            Map<Lot, Look> looks = new HashMap<>();
            Stream.concat(Stream.of(layout.landmark()), layout.lots().stream()).forEach(lot -> {
                int rank = ranks.merge(lot.district(), 1, Integer::sum) - 1;
                boolean first = seen.computeIfAbsent(lot.district(), district -> new HashSet<>()).add(lot.template());
                List<Option> picked = templates.getOrDefault(lot.template(), List.of()).stream().flatMap(layer -> layer.pick(rank, first, lot.flanks())).toList();
                if (!picked.isEmpty()) {
                    looks.put(lot, new Look(picked.stream().flatMap(option -> option.apply.stream()).toList(), picked.stream().flatMap(option -> option.rubble.stream()).toList()));
                }
            });
            return looks;
        }

        @Override
        public Map<ResourceLocation, List<Look>> looks() {
            Map<ResourceLocation, List<Look>> looks = new HashMap<>();
            templates.forEach((template, layers) -> looks.put(template, layers.stream().flatMap(Layer::all).map(option -> new Look(option.apply, option.rubble)).toList()));
            return looks;
        }
    }

    Map<Lot, Look> choose(KingdomLayout layout);

    Map<ResourceLocation, List<Look>> looks();
}
