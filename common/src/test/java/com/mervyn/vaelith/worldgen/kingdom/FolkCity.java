package com.mervyn.vaelith.worldgen.kingdom;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mervyn.vaelith.Constants;
import com.mervyn.vaelith.folk.FolkTheme;
import com.mervyn.vaelith.folk.FolkTheme.Spot;
import com.mervyn.vaelith.folk.Hut;
import com.mervyn.vaelith.folk.Streets;
import com.mervyn.vaelith.folk.Streets.Stop;
import com.mervyn.vaelith.folk.Town;
import com.mervyn.vaelith.folk.Town.Place;
import com.mervyn.vaelith.folk.Town.Stall;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Lot;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Point;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Rect;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.IntStream;
import java.util.stream.LongStream;
import java.util.stream.Stream;

record FolkCity(String name, long seed, FolkTheme theme, KingdomLayout layout) {

    private static final int SEEDS = 20;
    private static final Map<KingdomWear.Kind, Integer> PROPS = Map.of(KingdomWear.Kind.ROADSIDE, 3, KingdomWear.Kind.FALLEN_LAMP, 1, KingdomWear.Kind.LITTER, 2, KingdomWear.Kind.BED, 0, KingdomWear.Kind.SMALL_BED, 0, KingdomWear.Kind.TREE, 0);
    private static final Map<String, List<FolkCity>> PLANNED = new ConcurrentHashMap<>();

    static {
        CityWorld.start();
    }

    static List<FolkCity> dominion() {
        return PLANNED.computeIfAbsent("dominion", FolkCity::planned);
    }

    static List<FolkCity> celestial() {
        return PLANNED.computeIfAbsent("celestial", FolkCity::planned);
    }

    static List<FolkCity> planned() {
        return Stream.concat(dominion().stream(), celestial().stream()).toList();
    }

    static List<FolkCity> handMade() {
        return IntStream.range(0, 4).mapToObj(turns -> new FolkCity("hand made", turns, theme("dominion"), HandMadeCity.LAYOUT.turned(turns))).toList();
    }

    private static List<FolkCity> planned(String name) {
        CitySettings city = CityCodecTest.city(name);
        FolkTheme theme = theme(name);
        Map<ResourceLocation, KingdomPlanner.Template> templates = new HashMap<>();
        city.templates().forEach(id -> templates.put(id, KingdomPlanner.Template.of(template(id))));
        return LongStream.range(0, SEEDS).parallel().mapToObj(seed -> new FolkCity(name, seed, theme,
                KingdomPlanner.plan(city, templates, seed).orElseThrow(() -> new AssertionError(name + " has no plan for seed " + seed)))).toList();
    }

    static CompoundTag template(ResourceLocation id) {
        try {
            return NbtIo.readCompressed(FolkCity.class.getResourceAsStream("/data/vaelith/structures/" + id.getPath() + ".nbt"));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    static FolkTheme theme(String name) {
        return FolkTheme.CODEC.parse(JsonOps.INSTANCE, json("/data/vaelith/vaelith/kingdom_folk/" + name + ".json")).getOrThrow(false, Constants.LOG::error);
    }

    static JsonObject json(String path) {
        return JsonParser.parseReader(new InputStreamReader(FolkCity.class.getResourceAsStream(path), StandardCharsets.UTF_8)).getAsJsonObject();
    }

    List<Lot> buildings() {
        return Stream.concat(Stream.of(layout.landmark()), layout.lots().stream()).toList();
    }

    Town town() {
        List<Place> places = new ArrayList<>();
        List<Stall> stalls = new ArrayList<>();
        for (Lot lot : buildings()) {
            FolkTheme.Site site = theme.sites().get(lot.template());
            if (site == null) {
                continue;
            }
            BlockPos door = inWorld(lot, site.door());
            site.benches().forEach((job, bench) -> stalls.add(new Stall(job, bench.template(), BoundingBox.fromCorners(inWorld(lot, bench.from()), inWorld(lot, bench.to())),
                    Rotation.values()[lot.turns()], stops(lot, door, List.of(bench.stand())).get(0), true)));
            Map<String, List<Stop>> work = new LinkedHashMap<>();
            site.work().forEach((job, spots) -> work.put(job, stops(lot, door, spots)));
            places.add(new Place(layout.quarter(lot.district()), door, stops(lot, door, site.homes()), work, stops(lot, door, site.visit())));
        }
        stalls.addAll(Town.planStalls(layout.market().stalls().stream()
                .map(stall -> new KingdomGroundPiece.Place(flat(stall.rect(), layout.market().level()), Rotation.values()[stall.turns()])).toList(), theme));
        Streets streets = new Streets(layout.ground(), BlockPos.ZERO);
        streets.close(Stream.concat(Stream.of(flat(layout.hutPlot().rect(), layout.hutPlot().level())), wear()).toList());
        return new Town(streets, flat(layout.market().square(), layout.market().level()), places, stalls, Map.of());
    }

    private Stream<BoundingBox> wear() {
        return KingdomWear.plan(layout, PROPS).sites().stream().map(site -> {
            Point size = switch (site.kind()) {
                case FALLEN_LAMP -> new Point(KingdomWear.FALLEN_LONG, KingdomWear.FALLEN_DEEP);
                case LITTER -> new Point(KingdomWear.LITTER_LONG, KingdomWear.LITTER_DEEP);
                default -> new Point(KingdomWear.WIDE, KingdomWear.DEEP);
            };
            Point far = new Point(size.x() - 1, size.z() - 1).turned(site.turns());
            Rect rect = Rect.between(site.at(), new Point(site.at().x() + far.x(), site.at().z() + far.z()));
            return flat(site.kind() == KingdomWear.Kind.ROADSIDE ? rect.inflate(1) : rect, site.level());
        });
    }

    Hut hut() {
        KingdomGroundPiece.Place plot = new KingdomGroundPiece.Place(flat(layout.hutPlot().rect(), layout.hutPlot().level()), Rotation.values()[layout.hutPlot().turns()]);
        return Hut.on(plot, theme.works().orElseThrow().hut().orElseThrow().size());
    }

    static BoundingBox flat(Rect r, int level) {
        return new BoundingBox(r.minX(), level, r.minZ(), r.maxX(), level, r.maxZ());
    }

    static BlockPos inWorld(Lot lot, BlockPos pos) {
        Point at = lot.inWorld(pos.getX(), pos.getZ());
        return new BlockPos(at.x(), lot.level() + pos.getY(), at.z());
    }

    static List<Stop> stops(Lot lot, BlockPos door, List<Spot> spots) {
        return spots.stream().map(s -> new Stop(inWorld(lot, s.pos()), s.outside() ? null : door, Rotation.values()[lot.turns()].rotate(s.facing()))).toList();
    }

    @Override
    public String toString() {
        return name + " seed " + seed;
    }
}
