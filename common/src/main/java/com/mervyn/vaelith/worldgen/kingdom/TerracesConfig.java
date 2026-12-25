package com.mervyn.vaelith.worldgen.kingdom;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.ExtraCodecs;

import java.util.List;
import java.util.stream.Stream;

public record TerracesConfig(
        int townLevel,
        int lowLevel,
        double shore,
        Forum forum,
        Bastion bastion,
        double sideQuarterChance,
        List<Integer> lowerReach,
        Setback setback,
        ResourceLocation portal,
        List<ResourceLocation> bed,
        List<List<String>> orders
) implements LayoutConfig {

    private static final Codec<Double> CHANCE = Codec.doubleRange(0, 1);
    private static final List<ResourceLocation> LAKE_BED = List.of(ResourceLocation.withDefaultNamespace("deepslate"), ResourceLocation.withDefaultNamespace("gravel"));

    public record Forum(List<Integer> lengths, ResourceLocation arcade) {
        public static final Codec<Forum> CODEC = RecordCodecBuilder.create(i -> i.group(
                ExtraCodecs.nonEmptyList(Codec.intRange(24, 64).listOf()).fieldOf("lengths").forGetter(Forum::lengths),
                ResourceLocation.CODEC.fieldOf("arcade").forGetter(Forum::arcade)
        ).apply(i, Forum::new));
    }

    public record Bastion(int size, double northChance, double southChance) {
        public static final Codec<Bastion> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.intRange(21, 33).fieldOf("size").forGetter(Bastion::size),
                CHANCE.fieldOf("north_chance").forGetter(Bastion::northChance),
                CHANCE.fieldOf("south_chance").forGetter(Bastion::southChance)
        ).apply(i, Bastion::new));
    }

    public record Setback(int forum, int elsewhere) {
        public static final Codec<Setback> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.intRange(0, 6).fieldOf("forum").forGetter(Setback::forum),
                Codec.intRange(0, 6).fieldOf("elsewhere").forGetter(Setback::elsewhere)
        ).apply(i, Setback::new));
    }

    public static final MapCodec<TerracesConfig> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            Codec.intRange(-24, 0).fieldOf("town_level").forGetter(TerracesConfig::townLevel),
            Codec.intRange(-32, -2).fieldOf("low_level").forGetter(TerracesConfig::lowLevel),
            Codec.doubleRange(0.6, 0.95).fieldOf("shore").forGetter(TerracesConfig::shore),
            Forum.CODEC.fieldOf("forum").forGetter(TerracesConfig::forum),
            Bastion.CODEC.fieldOf("bastion").forGetter(TerracesConfig::bastion),
            CHANCE.fieldOf("side_quarter_chance").forGetter(TerracesConfig::sideQuarterChance),
            ExtraCodecs.nonEmptyList(Codec.intRange(26, 80).listOf()).fieldOf("lower_reach").forGetter(TerracesConfig::lowerReach),
            Setback.CODEC.fieldOf("setback").forGetter(TerracesConfig::setback),
            ResourceLocation.CODEC.fieldOf("portal").forGetter(TerracesConfig::portal),
            ExtraCodecs.nonEmptyList(ResourceLocation.CODEC.listOf()).optionalFieldOf("bed", LAKE_BED).forGetter(TerracesConfig::bed),
            Codec.STRING.listOf().listOf().optionalFieldOf("orders", List.of()).forGetter(TerracesConfig::orders)
    ).apply(i, TerracesConfig::new));

    @Override
    public LayoutType type() {
        return LayoutType.TERRACES;
    }

    @Override
    public int lowestStreet() {
        return lowLevel;
    }

    @Override
    public Stream<ResourceLocation> templates() {
        return Stream.of(forum.arcade, portal);
    }
}
