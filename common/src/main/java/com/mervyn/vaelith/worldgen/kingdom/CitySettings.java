package com.mervyn.vaelith.worldgen.kingdom;

import com.mervyn.vaelith.StrictCodecs;
import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.util.StringRepresentable;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

public record CitySettings(
        CavernSet cavern,
        LayoutConfig layout,
        RoadSet roads,
        ResourceLocation landmark,
        List<DistrictEntry> districts,
        List<BuildingEntry> homes,
        CornerHomes cornerHomes,
        List<ResourceLocation> houseStyles,
        ResourceLocation altarCourt,
        PlotSize hutPlot,
        Optional<Lamps> lamps,
        GlowSet glow,
        Optional<WaterSet> water
) {

    public record BuildingEntry(ResourceLocation template, int weight, Optional<Integer> door, Optional<ResourceLocation> palette) {
        private static final Codec<BuildingEntry> FULL = RecordCodecBuilder.create(i -> i.group(
                ResourceLocation.CODEC.fieldOf("template").forGetter(BuildingEntry::template),
                StrictCodecs.optional(Codec.intRange(1, 1000), "weight", 1).forGetter(BuildingEntry::weight),
                StrictCodecs.optional(Codec.intRange(0, 47), "door").forGetter(BuildingEntry::door),
                StrictCodecs.optional(ResourceLocation.CODEC, "palette").forGetter(BuildingEntry::palette)
        ).apply(i, BuildingEntry::new));
        public static final Codec<BuildingEntry> CODEC = Codec.either(FULL, ResourceLocation.CODEC).xmap(
                either -> either.map(full -> full, template -> new BuildingEntry(template, 1, Optional.empty(), Optional.empty())), Either::left);

        public int doorAt(KingdomPlanner.Template size) {
            return door.orElse(size.sizeX() / 2);
        }
    }

    public record DistrictEntry(String name, boolean required, Optional<BuildingEntry> hero, List<BuildingEntry> anchors, List<BuildingEntry> homes,
                                KingdomGround.Kind yard) {
        public static final Codec<DistrictEntry> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("name").forGetter(DistrictEntry::name),
                StrictCodecs.optional(Codec.BOOL, "required", false).forGetter(DistrictEntry::required),
                StrictCodecs.optional(BuildingEntry.CODEC, "hero").forGetter(DistrictEntry::hero),
                StrictCodecs.optional(BuildingEntry.CODEC.listOf(), "anchors", List.of()).forGetter(DistrictEntry::anchors),
                StrictCodecs.optional(BuildingEntry.CODEC.listOf(), "homes", List.of()).forGetter(DistrictEntry::homes),
                StrictCodecs.optional(KingdomGround.Kind.CODEC, "yard", KingdomGround.Kind.GARDEN).forGetter(DistrictEntry::yard)
        ).apply(i, DistrictEntry::new));

        public Stream<BuildingEntry> buildings() {
            return Stream.of(hero.stream(), anchors.stream(), homes.stream()).flatMap(entries -> entries);
        }
    }

    public record CornerHomes(BuildingEntry east, BuildingEntry west) {
        public static final Codec<CornerHomes> CODEC = RecordCodecBuilder.create(i -> i.group(
                BuildingEntry.CODEC.fieldOf("east").forGetter(CornerHomes::east),
                BuildingEntry.CODEC.fieldOf("west").forGetter(CornerHomes::west)
        ).apply(i, CornerHomes::new));
    }

    public record PlotSize(int width, int depth) {
        private static final Codec<Integer> SIDE = Codec.intRange(5, 32);
        public static final Codec<PlotSize> CODEC = StrictCodecs.sized(SIDE, 2, 2).xmap(size -> new PlotSize(size.get(0), size.get(1)), size -> List.of(size.width, size.depth));
    }

    public sealed interface Lamps permits Spaced, Places {
        Codec<Lamps> CODEC = Codec.either(Spaced.CODEC, Places.CODEC).xmap(either -> either.map(spaced -> spaced, places -> places),
                lamps -> lamps instanceof Spaced spaced ? Either.left(spaced) : Either.right((Places) lamps));
    }

    public record Spaced(int apart, int least, int avenueReach) implements Lamps {
        public static final Codec<Spaced> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.intRange(1, 64).fieldOf("apart").forGetter(Spaced::apart),
                Codec.intRange(1, 64).fieldOf("least").forGetter(Spaced::least),
                Codec.intRange(0, 64).fieldOf("avenue_reach").forGetter(Spaced::avenueReach)
        ).apply(i, Spaced::new));
    }

    public record Places(List<LampPlace> places) implements Lamps {
        public static final Codec<Places> CODEC = RecordCodecBuilder.create(i -> i.group(
                ExtraCodecs.nonEmptyList(LampPlace.CODEC.listOf()).fieldOf("places").forGetter(Places::places)
        ).apply(i, Places::new));
    }

    public record LampPlace(Near near, int reach, int apart) {
        public static final Codec<LampPlace> CODEC = RecordCodecBuilder.create(i -> i.group(
                StrictCodecs.optional(Near.CODEC, "near", Near.ANYWHERE).forGetter(LampPlace::near),
                StrictCodecs.optional(Codec.intRange(0, 64), "reach", 0).forGetter(LampPlace::reach),
                Codec.intRange(1, 64).fieldOf("apart").forGetter(LampPlace::apart)
        ).apply(i, LampPlace::new));
    }

    public enum Near implements StringRepresentable {
        WATER, HOMES, AXIS, ANYWHERE;

        public static final Codec<Near> CODEC = StringRepresentable.fromEnum(Near::values);

        @Override
        public String getSerializedName() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    public static final MapCodec<CitySettings> CODEC = ExtraCodecs.validate(RecordCodecBuilder.<CitySettings>mapCodec(i -> i.group(
            CavernSet.CODEC.fieldOf("cavern").forGetter(CitySettings::cavern),
            LayoutConfig.CODEC.fieldOf("layout").forGetter(CitySettings::layout),
            RoadSet.CODEC.fieldOf("roads").forGetter(CitySettings::roads),
            ResourceLocation.CODEC.fieldOf("landmark").forGetter(CitySettings::landmark),
            ExtraCodecs.nonEmptyList(DistrictEntry.CODEC.listOf()).fieldOf("districts").forGetter(CitySettings::districts),
            ExtraCodecs.nonEmptyList(BuildingEntry.CODEC.listOf()).fieldOf("homes").forGetter(CitySettings::homes),
            CornerHomes.CODEC.fieldOf("corner_homes").forGetter(CitySettings::cornerHomes),
            StrictCodecs.optional(ResourceLocation.CODEC.listOf(), "house_styles", List.of()).forGetter(CitySettings::houseStyles),
            ResourceLocation.CODEC.fieldOf("altar_court").forGetter(CitySettings::altarCourt),
            PlotSize.CODEC.fieldOf("hut_plot").forGetter(CitySettings::hutPlot),
            StrictCodecs.optional(Lamps.CODEC, "lamps").forGetter(CitySettings::lamps),
            StrictCodecs.optional(GlowSet.CODEC, "glow", GlowSet.NONE).forGetter(CitySettings::glow),
            StrictCodecs.optional(WaterSet.CODEC, "water").forGetter(CitySettings::water)
    ).apply(i, CitySettings::new)), CitySettings::ordersNameTheDistricts);

    private static DataResult<CitySettings> ordersNameTheDistricts(CitySettings city) {
        Set<String> names = city.districts.stream().map(DistrictEntry::name).collect(Collectors.toSet());
        return city.layout.orders().stream().filter(order -> order.size() != names.size() || !new HashSet<>(order).equals(names)).findFirst()
                .<DataResult<CitySettings>>map(order -> DataResult.error(() -> "quarter order " + order + " doesn't name every district once"))
                .orElseGet(() -> DataResult.success(city));
    }

    public List<BuildingEntry> homes(DistrictEntry district) {
        return district.homes.isEmpty() ? homes : district.homes;
    }

    public Set<ResourceLocation> houses() {
        return Stream.concat(homes.stream(), Stream.of(cornerHomes.east, cornerHomes.west)).map(BuildingEntry::template).collect(Collectors.toSet());
    }

    public Stream<ResourceLocation> templates() {
        return Stream.concat(Stream.concat(walkedThrough(), water.stream().flatMap(WaterSet::templates)), Stream.concat(Stream.of(landmark),
                Stream.of(districts.stream().flatMap(DistrictEntry::buildings), homes.stream(), Stream.of(cornerHomes.east, cornerHomes.west))
                        .flatMap(entries -> entries).map(BuildingEntry::template))).distinct();
    }

    public Stream<ResourceLocation> walkedThrough() {
        return Stream.concat(Stream.of(altarCourt), layout.templates());
    }

    public Stream<ResourceLocation> blocks() {
        return Stream.of(cavern.blocks(), layout.bed().stream(), roads.blocks(), water.stream().flatMap(WaterSet::blocks)).flatMap(ids -> ids);
    }
}
