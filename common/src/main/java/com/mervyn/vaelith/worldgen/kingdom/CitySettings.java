package com.mervyn.vaelith.worldgen.kingdom;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.ExtraCodecs;

import java.util.HashSet;
import java.util.List;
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
        GlowSet glow
) {

    public record BuildingEntry(ResourceLocation template, int weight, Optional<Integer> door, Optional<ResourceLocation> palette) {
        private static final Codec<BuildingEntry> FULL = RecordCodecBuilder.create(i -> i.group(
                ResourceLocation.CODEC.fieldOf("template").forGetter(BuildingEntry::template),
                Codec.intRange(1, 1000).optionalFieldOf("weight", 1).forGetter(BuildingEntry::weight),
                Codec.intRange(0, 47).optionalFieldOf("door").forGetter(BuildingEntry::door),
                ResourceLocation.CODEC.optionalFieldOf("palette").forGetter(BuildingEntry::palette)
        ).apply(i, BuildingEntry::new));
        public static final Codec<BuildingEntry> CODEC = Codec.withAlternative(FULL, ResourceLocation.CODEC,
                template -> new BuildingEntry(template, 1, Optional.empty(), Optional.empty()));

        public int doorAt(KingdomPlanner.Template size) {
            return door.orElse(size.sizeX() / 2);
        }
    }

    public record DistrictEntry(String name, boolean required, Optional<BuildingEntry> hero, List<BuildingEntry> anchors, List<BuildingEntry> homes,
                                KingdomGround.Kind yard) {
        public static final Codec<DistrictEntry> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("name").forGetter(DistrictEntry::name),
                Codec.BOOL.optionalFieldOf("required", false).forGetter(DistrictEntry::required),
                BuildingEntry.CODEC.optionalFieldOf("hero").forGetter(DistrictEntry::hero),
                BuildingEntry.CODEC.listOf().optionalFieldOf("anchors", List.of()).forGetter(DistrictEntry::anchors),
                BuildingEntry.CODEC.listOf().optionalFieldOf("homes", List.of()).forGetter(DistrictEntry::homes),
                KingdomGround.Kind.CODEC.optionalFieldOf("yard", KingdomGround.Kind.GARDEN).forGetter(DistrictEntry::yard)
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
        public static final Codec<PlotSize> CODEC = SIDE.listOf(2, 2).xmap(size -> new PlotSize(size.get(0), size.get(1)), size -> List.of(size.width, size.depth));
    }

    public record Lamps(int apart, int least, int avenueReach) {
        public static final Codec<Lamps> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.intRange(1, 64).fieldOf("apart").forGetter(Lamps::apart),
                Codec.intRange(1, 64).fieldOf("least").forGetter(Lamps::least),
                Codec.intRange(0, 64).fieldOf("avenue_reach").forGetter(Lamps::avenueReach)
        ).apply(i, Lamps::new));
    }

    public static final MapCodec<CitySettings> CODEC = RecordCodecBuilder.<CitySettings>mapCodec(i -> i.group(
            CavernSet.CODEC.fieldOf("cavern").forGetter(CitySettings::cavern),
            LayoutConfig.CODEC.fieldOf("layout").forGetter(CitySettings::layout),
            RoadSet.CODEC.fieldOf("roads").forGetter(CitySettings::roads),
            ResourceLocation.CODEC.fieldOf("landmark").forGetter(CitySettings::landmark),
            ExtraCodecs.nonEmptyList(DistrictEntry.CODEC.listOf()).fieldOf("districts").forGetter(CitySettings::districts),
            ExtraCodecs.nonEmptyList(BuildingEntry.CODEC.listOf()).fieldOf("homes").forGetter(CitySettings::homes),
            CornerHomes.CODEC.fieldOf("corner_homes").forGetter(CitySettings::cornerHomes),
            ResourceLocation.CODEC.listOf().optionalFieldOf("house_styles", List.of()).forGetter(CitySettings::houseStyles),
            ResourceLocation.CODEC.fieldOf("altar_court").forGetter(CitySettings::altarCourt),
            PlotSize.CODEC.fieldOf("hut_plot").forGetter(CitySettings::hutPlot),
            Lamps.CODEC.optionalFieldOf("lamps").forGetter(CitySettings::lamps),
            GlowSet.CODEC.optionalFieldOf("glow", GlowSet.NONE).forGetter(CitySettings::glow)
    ).apply(i, CitySettings::new)).validate(CitySettings::ordersNameTheDistricts);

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
        return Stream.concat(walkedThrough(), Stream.concat(Stream.of(landmark),
                Stream.of(districts.stream().flatMap(DistrictEntry::buildings), homes.stream(), Stream.of(cornerHomes.east, cornerHomes.west))
                        .flatMap(entries -> entries).map(BuildingEntry::template))).distinct();
    }

    public Stream<ResourceLocation> walkedThrough() {
        return Stream.concat(Stream.of(altarCourt), layout.templates());
    }

    public Stream<ResourceLocation> blocks() {
        return Stream.of(cavern.blocks(), layout.bed().stream(), roads.blocks()).flatMap(ids -> ids);
    }
}
