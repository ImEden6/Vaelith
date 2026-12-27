package com.mervyn.vaelith.worldgen.kingdom;

import com.mervyn.vaelith.StrictCodecs;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.util.InclusiveRange;

import java.util.List;
import java.util.stream.Stream;

public record BastionConfig(
        int townLevel,
        int rise,
        Moat moat,
        Wall wall,
        Block block,
        Market market,
        Arches arches,
        ResourceLocation portal,
        List<List<String>> orders
) implements LayoutConfig {

    public record Moat(int width, int depth, List<ResourceLocation> bed) {
        public static final Codec<Moat> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.intRange(3, 15).fieldOf("width").forGetter(Moat::width),
                Codec.intRange(3, 24).fieldOf("depth").forGetter(Moat::depth),
                ExtraCodecs.nonEmptyList(ResourceLocation.CODEC.listOf()).fieldOf("bed").forGetter(Moat::bed)
        ).apply(i, Moat::new));
    }

    public record Wall(double limit, int thickness, int height, InclusiveRange<Integer> piece, int step, ResourceLocation tower, ResourceLocation gate) {
        public static final Codec<Wall> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.doubleRange(0.6, 0.97).fieldOf("limit").forGetter(Wall::limit),
                Codec.intRange(2, 8).fieldOf("thickness").forGetter(Wall::thickness),
                Codec.intRange(4, 24).fieldOf("height").forGetter(Wall::height),
                InclusiveRange.codec(Codec.INT, 12, 64).fieldOf("piece").forGetter(Wall::piece),
                Codec.intRange(1, 24).fieldOf("step").forGetter(Wall::step),
                ResourceLocation.CODEC.fieldOf("tower").forGetter(Wall::tower),
                ResourceLocation.CODEC.fieldOf("gate").forGetter(Wall::gate)
        ).apply(i, Wall::new));
    }

    public record Block(int longest, int deepest, int least, double narrowStreetChance) {
        public static final Codec<Block> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.intRange(26, 96).fieldOf("longest").forGetter(Block::longest),
                Codec.intRange(26, 96).fieldOf("deepest").forGetter(Block::deepest),
                Codec.intRange(9, 26).fieldOf("least").forGetter(Block::least),
                Codec.doubleRange(0, 1).fieldOf("narrow_street_chance").forGetter(Block::narrowStreetChance)
        ).apply(i, Block::new));
    }

    public record Market(int halfWidth, InclusiveRange<Integer> depth, ResourceLocation fountain) {
        public static final Codec<Market> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.intRange(12, 24).fieldOf("half_width").forGetter(Market::halfWidth),
                InclusiveRange.codec(Codec.INT, 20, 36).fieldOf("depth").forGetter(Market::depth),
                ResourceLocation.CODEC.fieldOf("fountain").forGetter(Market::fountain)
        ).apply(i, Market::new));
    }

    public record Arches(int apart, ResourceLocation wide, ResourceLocation narrow) {
        public static final Codec<Arches> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.intRange(8, 96).fieldOf("apart").forGetter(Arches::apart),
                ResourceLocation.CODEC.fieldOf("wide").forGetter(Arches::wide),
                ResourceLocation.CODEC.fieldOf("narrow").forGetter(Arches::narrow)
        ).apply(i, Arches::new));
    }

    public static final Codec<BastionConfig> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.intRange(-24, 0).fieldOf("town_level").forGetter(BastionConfig::townLevel),
            Codec.intRange(3, 18).fieldOf("rise").forGetter(BastionConfig::rise),
            Moat.CODEC.fieldOf("moat").forGetter(BastionConfig::moat),
            Wall.CODEC.fieldOf("wall").forGetter(BastionConfig::wall),
            Block.CODEC.fieldOf("block").forGetter(BastionConfig::block),
            Market.CODEC.fieldOf("market").forGetter(BastionConfig::market),
            Arches.CODEC.fieldOf("arches").forGetter(BastionConfig::arches),
            ResourceLocation.CODEC.fieldOf("portal").forGetter(BastionConfig::portal),
            StrictCodecs.optional(Codec.STRING.listOf().listOf(), "orders", List.of()).forGetter(BastionConfig::orders)
    ).apply(i, BastionConfig::new));

    @Override
    public LayoutType type() {
        return LayoutType.BASTION;
    }

    @Override
    public int lowestStreet() {
        return townLevel;
    }

    @Override
    public List<ResourceLocation> bed() {
        return moat.bed;
    }

    @Override
    public Stream<ResourceLocation> templates() {
        return Stream.of(wall.tower, wall.gate, market.fountain, arches.wide, arches.narrow, portal);
    }
}
