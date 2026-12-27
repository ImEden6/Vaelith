package com.mervyn.vaelith.worldgen.kingdom;

import com.mervyn.vaelith.StrictCodecs;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.util.InclusiveRange;
import net.minecraft.util.StringRepresentable;

import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;
import java.util.stream.Stream;

public record CavernSet(
        InclusiveRange<Integer> radius,
        InclusiveRange<Double> squash,
        double corners,
        int dome,
        InclusiveRange<Integer> rimHeight,
        Vault vault,
        Rim rim,
        Optional<Relief> relief,
        Ground ground,
        Glow glow,
        Optional<Stars> stars,
        Optional<Crowns> crowns
) {

    public static final int MIN_RADIUS = 80;
    public static final int MAX_RADIUS = 112;
    private static final int LOWEST = -64;
    private static final int HIGHEST = 96;
    private static final Codec<Double> SHARE = Codec.doubleRange(0, 1);
    private static final InclusiveRange<Integer> RIM_HEIGHT = new InclusiveRange<>(8, 11);

    public record Layer(int from, ResourceLocation block) {
        public static final Codec<Layer> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.intRange(LOWEST, HIGHEST).fieldOf("from").forGetter(Layer::from),
                ResourceLocation.CODEC.fieldOf("block").forGetter(Layer::block)
        ).apply(i, Layer::new));
    }

    public record Vault(List<Layer> layers, int facet, int step, double swell, int swellSize, int drop, double dropChance) {
        public static final Codec<Vault> CODEC = RecordCodecBuilder.create(i -> i.group(
                ExtraCodecs.nonEmptyList(Layer.CODEC.listOf()).fieldOf("layers").forGetter(Vault::layers),
                StrictCodecs.optional(Codec.intRange(1, 32), "facet", 1).forGetter(Vault::facet),
                StrictCodecs.optional(Codec.intRange(1, 16), "step", 1).forGetter(Vault::step),
                StrictCodecs.optional(Codec.doubleRange(0, 16), "swell", 0.0).forGetter(Vault::swell),
                StrictCodecs.optional(Codec.intRange(1, 128), "swell_size", 26).forGetter(Vault::swellSize),
                StrictCodecs.optional(Codec.intRange(0, 16), "drop", 0).forGetter(Vault::drop),
                StrictCodecs.optional(SHARE, "drop_chance", 0.0).forGetter(Vault::dropChance)
        ).apply(i, Vault::new));

        public ResourceLocation block(int y) {
            Layer best = layers.get(0);
            for (Layer layer : layers) {
                if (layer.from <= y && (best.from > y || layer.from > best.from)) {
                    best = layer;
                }
            }
            return best.block;
        }
    }

    public enum RimType implements StringRepresentable {
        COLUMNS("vaelith:columns", () -> Columns.CODEC),
        TIERS("vaelith:tiers", () -> Tiers.CODEC);

        static final Codec<RimType> CODEC = StringRepresentable.fromEnum(RimType::values);

        private final String id;
        private final Supplier<Codec<? extends Rim>> codec;

        RimType(String id, Supplier<Codec<? extends Rim>> codec) {
            this.id = id;
            this.codec = codec;
        }

        @Override
        public String getSerializedName() {
            return id;
        }
    }

    public sealed interface Rim permits Columns, Tiers {
        Codec<Rim> CODEC = RimType.CODEC.dispatch(Rim::type, type -> type.codec.get());

        RimType type();

        double start();

        Stream<ResourceLocation> blocks();
    }

    public record Columns(double start, int size, int height, ResourceLocation body, ResourceLocation top) implements Rim {
        public static final Codec<Columns> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.doubleRange(0.5, 0.999).fieldOf("start").forGetter(Columns::start),
                Codec.intRange(2, 16).fieldOf("size").forGetter(Columns::size),
                Codec.intRange(1, 48).fieldOf("height").forGetter(Columns::height),
                ResourceLocation.CODEC.fieldOf("body").forGetter(Columns::body),
                ResourceLocation.CODEC.fieldOf("top").forGetter(Columns::top)
        ).apply(i, Columns::new));

        @Override
        public RimType type() {
            return RimType.COLUMNS;
        }

        @Override
        public Stream<ResourceLocation> blocks() {
            return Stream.of(body, top);
        }
    }

    public record Tiers(double start, List<Integer> tiers, ResourceLocation body, ResourceLocation lip, double lipShare) implements Rim {
        public static final Codec<Tiers> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.doubleRange(0.5, 0.999).fieldOf("start").forGetter(Tiers::start),
                ExtraCodecs.nonEmptyList(Codec.intRange(1, 24).listOf()).fieldOf("tiers").forGetter(Tiers::tiers),
                ResourceLocation.CODEC.fieldOf("body").forGetter(Tiers::body),
                ResourceLocation.CODEC.fieldOf("lip").forGetter(Tiers::lip),
                StrictCodecs.optional(SHARE, "lip_share", 1.0).forGetter(Tiers::lipShare)
        ).apply(i, Tiers::new));

        @Override
        public RimType type() {
            return RimType.TIERS;
        }

        @Override
        public Stream<ResourceLocation> blocks() {
            return Stream.of(body, lip);
        }
    }

    public record Relief(int apart, int from, int to, InclusiveRange<Integer> tall, InclusiveRange<Integer> wide, ResourceLocation core, int cores, List<ResourceLocation> rim, Optional<Buttress> buttress) {
        public static final Codec<Relief> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.intRange(8, 40).fieldOf("apart").forGetter(Relief::apart),
                Codec.intRange(-20, 60).fieldOf("from").forGetter(Relief::from),
                Codec.intRange(-20, 60).fieldOf("to").forGetter(Relief::to),
                InclusiveRange.codec(Codec.INT, 2, 20).fieldOf("tall").forGetter(Relief::tall),
                StrictCodecs.optional(InclusiveRange.codec(Codec.INT, 1, 6), "wide", new InclusiveRange<>(2, 3)).forGetter(Relief::wide),
                ResourceLocation.CODEC.fieldOf("core").forGetter(Relief::core),
                Codec.intRange(1, 12).fieldOf("cores").forGetter(Relief::cores),
                ExtraCodecs.nonEmptyList(ResourceLocation.CODEC.listOf()).fieldOf("rim").forGetter(Relief::rim),
                StrictCodecs.optional(Buttress.CODEC, "buttress").forGetter(Relief::buttress)
        ).apply(i, Relief::new));

        Stream<ResourceLocation> blocks() {
            return Stream.of(Stream.of(core), rim.stream(), buttress.stream().flatMap(rock -> Stream.of(rock.body, rock.top))).flatMap(ids -> ids);
        }
    }

    public record Buttress(int apart, InclusiveRange<Integer> wide, InclusiveRange<Integer> height, ResourceLocation body, ResourceLocation top) {
        public static final Codec<Buttress> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.intRange(8, 40).fieldOf("apart").forGetter(Buttress::apart),
                InclusiveRange.codec(Codec.INT, 2, 16).fieldOf("wide").forGetter(Buttress::wide),
                InclusiveRange.codec(Codec.INT, 1, 48).fieldOf("height").forGetter(Buttress::height),
                ResourceLocation.CODEC.fieldOf("body").forGetter(Buttress::body),
                ResourceLocation.CODEC.fieldOf("top").forGetter(Buttress::top)
        ).apply(i, Buttress::new));
    }

    public record Ground(ResourceLocation block, ResourceLocation border) {
        public static final Codec<Ground> CODEC = RecordCodecBuilder.create(i -> i.group(
                ResourceLocation.CODEC.fieldOf("block").forGetter(Ground::block),
                ResourceLocation.CODEC.fieldOf("border").forGetter(Ground::border)
        ).apply(i, Ground::new));
    }

    public record Glow(ResourceLocation block, double from, double field, double density, int behindLandmark) {
        public static final Codec<Glow> CODEC = RecordCodecBuilder.create(i -> i.group(
                ResourceLocation.CODEC.fieldOf("block").forGetter(Glow::block),
                SHARE.fieldOf("from").forGetter(Glow::from),
                Codec.doubleRange(-1, 1).fieldOf("field").forGetter(Glow::field),
                SHARE.fieldOf("density").forGetter(Glow::density),
                Codec.intRange(0, 124).fieldOf("behind_landmark").forGetter(Glow::behindLandmark)
        ).apply(i, Glow::new));
    }

    public record Stars(int cell, double chance, double field, int band, double dead, double cross, double pair, ResourceLocation block) {
        public static final Codec<Stars> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.intRange(4, 64).fieldOf("cell").forGetter(Stars::cell),
                SHARE.fieldOf("chance").forGetter(Stars::chance),
                StrictCodecs.optional(Codec.doubleRange(-1, 1), "field", -1.0).forGetter(Stars::field),
                StrictCodecs.optional(Codec.intRange(0, 64), "band", 0).forGetter(Stars::band),
                SHARE.fieldOf("dead").forGetter(Stars::dead),
                SHARE.fieldOf("cross").forGetter(Stars::cross),
                StrictCodecs.optional(SHARE, "pair", 0.0).forGetter(Stars::pair),
                ResourceLocation.CODEC.fieldOf("block").forGetter(Stars::block)
        ).apply(i, Stars::new));
    }

    public record Crowns(int height) {
        public static final Codec<Crowns> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.intRange(8, 48).fieldOf("height").forGetter(Crowns::height)
        ).apply(i, Crowns::new));
    }

    public static final Codec<CavernSet> CODEC = RecordCodecBuilder.create(i -> i.group(
            InclusiveRange.codec(Codec.INT, MIN_RADIUS, MAX_RADIUS).fieldOf("radius").forGetter(CavernSet::radius),
            StrictCodecs.optional(InclusiveRange.codec(Codec.DOUBLE, 0.7, 1.0), "squash", new InclusiveRange<>(1.0, 1.0)).forGetter(CavernSet::squash),
            StrictCodecs.optional(Codec.doubleRange(2, 8), "corners", 2.0).forGetter(CavernSet::corners),
            Codec.intRange(24, HIGHEST).fieldOf("dome").forGetter(CavernSet::dome),
            StrictCodecs.optional(InclusiveRange.codec(Codec.INT, 4, 24), "rim_height", RIM_HEIGHT).forGetter(CavernSet::rimHeight),
            Vault.CODEC.fieldOf("vault").forGetter(CavernSet::vault),
            Rim.CODEC.fieldOf("rim").forGetter(CavernSet::rim),
            StrictCodecs.optional(Relief.CODEC, "relief").forGetter(CavernSet::relief),
            Ground.CODEC.fieldOf("ground").forGetter(CavernSet::ground),
            Glow.CODEC.fieldOf("glow").forGetter(CavernSet::glow),
            StrictCodecs.optional(Stars.CODEC, "stars").forGetter(CavernSet::stars),
            StrictCodecs.optional(Crowns.CODEC, "crowns").forGetter(CavernSet::crowns)
    ).apply(i, CavernSet::new));

    public Stream<ResourceLocation> blocks() {
        return Stream.of(vault.layers.stream().map(Layer::block), rim.blocks(), Stream.of(ground.block, ground.border, glow.block), stars.stream().map(Stars::block), relief.stream().flatMap(Relief::blocks))
                .flatMap(ids -> ids);
    }
}
