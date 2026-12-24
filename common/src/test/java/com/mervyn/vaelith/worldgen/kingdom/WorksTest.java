package com.mervyn.vaelith.worldgen.kingdom;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mervyn.vaelith.folk.FolkTheme;
import com.mervyn.vaelith.folk.FolkTheme.Fixture;
import com.mervyn.vaelith.folk.FolkTheme.Lodge;
import com.mervyn.vaelith.folk.FolkTheme.Spot;
import com.mervyn.vaelith.folk.Works;
import com.mervyn.vaelith.folk.Works.Building;
import com.mervyn.vaelith.folk.Works.Quarter;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Lot;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.LongFunction;
import java.util.stream.LongStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WorksTest {

    private static final FolkTheme THEME = theme("dominion");
    private static final FolkTheme PALE = theme("celestial");
    private static final Set<String> LANDMARKS = Set.of("vaelith:kingdom/palace", "vaelith:kingdom/landmark_citadel");
    private static final Set<String> BANNERS = Set.of("vaelith:dominion_banner", "vaelith:celestial_banner");
    private static final List<City> CITIES = List.of(new City("dominion", THEME, KingdomPlannerTest::plan), new City("celestial", PALE, FolkTest::planCelestial));

    private record City(String name, FolkTheme theme, LongFunction<KingdomLayout> layout) {
    }

    @Test
    void theOrderIsSmallestFirstAndThePalaceLast() {
        CITIES.forEach(WorksTest::theOrderIsSmallestFirstAndThePalaceLast);
    }

    private static void theOrderIsSmallestFirstAndThePalaceLast(City city) {
        int[] loads = LongStream.range(0, 400).parallel().mapToInt(seed -> {
            List<Quarter> plan = plan(city, seed);
            assertEquals(plan, plan(city, seed), "seed " + seed);
            assertEquals("landmark", plan.getLast().id(), "seed " + seed);
            assertEquals(8, plan.getLast().loads(), "seed " + seed);
            BlockPos plaza = BlockPos.ZERO;
            for (int i = 0; i + 1 < plan.size(); i++) {
                Quarter quarter = plan.get(i);
                assertTrue(i == 0 || quarter.loads() >= plan.get(i - 1).loads(), "seed " + seed);
                for (int j = 1; j < quarter.buildings().size(); j++) {
                    assertTrue(quarter.buildings().get(j).box().getCenter().atY(0).distSqr(plaza) >= quarter.buildings().get(j - 1).box().getCenter().atY(0).distSqr(plaza), "seed " + seed);
                }
            }
            return plan.stream().mapToInt(Quarter::loads).sum();
        }).sorted().toArray();
        System.out.println(city.name() + " loads per city " + loads[0] + " to " + loads[399] + ", median " + loads[200]);
        assertTrue(loads[0] >= 15 && loads[399] <= 60, loads[0] + " to " + loads[399]);
    }

    @Test
    void everyQuarterHasItsCommission() {
        CITIES.forEach(WorksTest::everyQuarterHasItsCommission);
    }

    private static void everyQuarterHasItsCommission(City city) {
        JsonObject lang = json("/assets/vaelith/lang/en_us.json");
        Set<String> quarters = new HashSet<>(Set.of("palace"));
        json("/data/vaelith/worldgen/structure/" + city.name() + "_kingdom.json").getAsJsonArray("districts").forEach(d -> quarters.add(d.getAsJsonObject().get("name").getAsString()));
        String palette = json("/data/vaelith/worldgen/processor_list/palette/" + city.name() + ".json").toString();
        for (String quarter : quarters) {
            JsonObject commission = json("/data/vaelith/vaelith/commissions/" + city.name() + "/" + quarter + ".json");
            String title = commission.has("title") ? commission.get("title").getAsString() : "commission.vaelith." + quarter;
            assertTrue(lang.has(title), title);
            for (JsonElement want : commission.getAsJsonArray("wants")) {
                assertTrue(want.getAsJsonObject().get("count").getAsInt() <= 64, quarter);
                String goods = want.getAsJsonObject().has("item") ? want.getAsJsonObject().get("item").getAsString() : null;
                assertFalse(goods != null && palette.contains('"' + goods + '"'), "the city is built from " + goods);
            }
            assertTrue(commission.getAsJsonObject("pays").get("count").getAsInt() <= 64, quarter);
        }
        for (List<String> posters : city.theme().works().orElseThrow().postedBy()) {
            assertTrue(lang.has("message.vaelith.altar.works." + String.join("_", posters)), posters.toString());
        }
        for (String key : List.of("container.vaelith.works", "folk.vaelith.works.one", "folk.vaelith.works.two", "message.vaelith.altar.later", "message.vaelith.altar.mending",
                "message.vaelith.altar.mended", "message.vaelith.works.mended", "message.vaelith.works.rebuilt." + city.name())) {
            assertTrue(lang.has(key), key);
        }
    }

    @Test
    void lightsStayOutOfTheWay() throws IOException {
        lightsStayOutOfTheWay(THEME);
        lightsStayOutOfTheWay(PALE);
    }

    @Test
    void bothCitiesHangTheirLightsInTheSameSpots() {
        Map<ResourceLocation, List<List<Fixture>>> dark = THEME.works().orElseThrow().adds();
        Map<ResourceLocation, List<List<Fixture>>> pale = new HashMap<>(PALE.works().orElseThrow().adds());
        pale.keySet().retainAll(dark.keySet());
        assertEquals(6, pale.size(), "shared templates " + pale.keySet());
        pale.forEach((template, groups) -> {
            List<List<BlockPos>> spots = lights(dark.get(template));
            assertEquals(spots, lights(groups).stream().limit(spots.size()).toList(), template.toString());
        });
    }

    private static List<List<BlockPos>> lights(List<List<Fixture>> groups) {
        return groups.stream().filter(group -> group.stream().noneMatch(fixture -> BANNERS.contains(fixture.block().getString("Name"))))
                .map(group -> group.stream().map(Fixture::pos).toList()).toList();
    }

    private static void lightsStayOutOfTheWay(FolkTheme theme) throws IOException {
        for (Map.Entry<ResourceLocation, List<List<Fixture>>> adds : theme.works().orElseThrow().adds().entrySet()) {
            var size = NbtIo.readCompressed(WorksTest.class.getResourceAsStream("/data/vaelith/structure/" + adds.getKey().getPath() + ".nbt"), NbtAccounter.unlimitedHeap()).getList("size", 3);
            List<BlockPos> spots = adds.getValue().stream().flatMap(List::stream).map(Fixture::pos).toList();
            assertTrue(spots.size() <= (LANDMARKS.contains(adds.getKey().toString()) ? 126 : 22), adds.getKey() + " has " + spots.size());
            assertEquals(spots.size(), new HashSet<>(spots).size(), adds.getKey() + " uses a spot twice");
            for (BlockPos pos : spots) {
                assertTrue(pos.getX() >= 0 && pos.getY() >= 0 && pos.getZ() >= 0 && pos.getX() < size.getInt(0) && pos.getY() < size.getInt(1) && pos.getZ() < size.getInt(2), adds.getKey() + " " + pos);
            }
            FolkTheme.Site site = theme.sites().get(adds.getKey());
            if (site != null) {
                List<BlockPos> walked = new ArrayList<>(site.allSpots().stream().map(FolkTheme.Spot::pos).toList());
                walked.add(site.door());
                walked.addAll(walked.stream().map(BlockPos::above).toList());
                assertTrue(Collections.disjoint(walked, spots), adds.getKey() + " has something where people stand");
            }
        }
    }

    @Test
    void bothCitiesPutTheirBuildersInTheSameSpots() {
        Map<ResourceLocation, List<Spot>> dark = THEME.works().orElseThrow().builders();
        Map<ResourceLocation, List<Spot>> pale = new HashMap<>(PALE.works().orElseThrow().builders());
        pale.keySet().retainAll(dark.keySet());
        assertEquals(4, pale.size(), "shared templates " + pale.keySet());
        pale.forEach((template, spots) -> assertEquals(dark.get(template), spots, template.toString()));
    }

    @Test
    void buildersStandAtTheWall() throws IOException {
        buildersStandAtTheWall(THEME);
        buildersStandAtTheWall(PALE);
    }

    private static void buildersStandAtTheWall(FolkTheme theme) throws IOException {
        assertEquals(theme.sites().keySet(), theme.works().orElseThrow().builders().keySet());
        for (Map.Entry<ResourceLocation, List<Spot>> builders : theme.works().orElseThrow().builders().entrySet()) {
            CompoundTag template = template(builders.getKey());
            Set<BlockPos> solid = solid(template);
            Set<BlockPos> hung = new HashSet<>();
            theme.works().orElseThrow().adds().getOrDefault(builders.getKey(), List.of()).forEach(group -> group.forEach(fixture -> hung.add(fixture.pos())));
            List<BlockPos> spots = builders.getValue().stream().map(Spot::pos).toList();
            assertEquals(3, spots.size(), builders.getKey().toString());
            for (BlockPos pos : spots) {
                String ctx = builders.getKey() + " " + pos;
                for (int z = pos.getZ(); z < template.getList("size", Tag.TAG_INT).getInt(2); z++) {
                    assertFalse(solid.contains(pos.south(z - pos.getZ())) || solid.contains(pos.above().south(z - pos.getZ())), ctx + " is blocked at " + z);
                }
                assertTrue(solid.contains(pos.north()), ctx + " has no wall");
                assertTrue(solid.contains(pos.north().above()), ctx + " has nothing to hit");
                assertTrue(Math.abs(pos.getX() - theme.sites().get(builders.getKey()).door().getX()) > 2, ctx + " is in front of the door");
                assertTrue(spots.stream().noneMatch(other -> other != pos && other.distManhattan(pos) < 2), ctx + " has somebody on top");
                assertFalse(hung.contains(pos) || hung.contains(pos.above()), ctx + " has a light in it");
            }
        }
    }

    @Test
    void nothingStandsInTheWayInTheHut() throws IOException {
        nothingStandsInTheWayInTheHut(THEME);
        nothingStandsInTheWayInTheHut(PALE);
    }

    private static void nothingStandsInTheWayInTheHut(FolkTheme theme) throws IOException {
        Lodge lodge = theme.works().orElseThrow().hut().orElseThrow();
        CompoundTag template = template(lodge.template());
        ListTag size = template.getList("size", Tag.TAG_INT);
        assertEquals(new Vec3i(size.getInt(0), size.getInt(1), size.getInt(2)), lodge.size());
        Set<BlockPos> solid = solid(template);
        List<BlockPos> walked = new ArrayList<>(lodge.spots().stream().map(Spot::pos).toList());
        assertEquals(3, new HashSet<>(walked).size());
        walked.add(lodge.door());
        for (BlockPos pos : walked) {
            for (int up = 0; up < 3; up++) {
                assertFalse(solid.contains(pos.above(up)), "something at " + pos.above(up));
            }
        }
        assertEquals(lodge.size().getZ() - 1, lodge.door().getZ(), "the way in isn't on the street side");
        for (Spot spot : lodge.spots().subList(1, 3)) {
            assertTrue(solid.contains(spot.pos().relative(spot.facing().getOpposite())), "no bench behind " + spot.pos());
        }
        assertTrue(solid.contains(lodge.spots().getFirst().pos().relative(lodge.spots().getFirst().facing())), "no grindstone in front of the first");
    }

    @Test
    void thePilesAreTheOnesInTheTemplate() throws IOException {
        thePilesAreTheOnesInTheTemplate(THEME);
        thePilesAreTheOnesInTheTemplate(PALE);
    }

    private static void thePilesAreTheOnesInTheTemplate(FolkTheme theme) throws IOException {
        Lodge lodge = theme.works().orElseThrow().hut().orElseThrow();
        CompoundTag template = template(lodge.template());
        Map<BlockPos, CompoundTag> yard = blocks(template);
        yard.entrySet().removeIf(block -> block.getKey().getX() < 7 || block.getValue().getString("Name").equals("minecraft:scaffolding"));
        assertEquals(4, lodge.stacks().size());
        for (List<Fixture> stack : lodge.stacks()) {
            Set<BlockPos> left = new HashSet<>(stack.stream().map(Fixture::pos).toList());
            for (Fixture fixture : stack) {
                assertEquals(yard.remove(fixture.pos()), fixture.block(), "at " + fixture.pos());
                left.remove(fixture.pos());
                assertFalse(left.contains(fixture.pos().above()), "takes " + fixture.pos() + " from under another");
            }
        }
        assertEquals(Map.of(), yard, "in no pile");
    }

    private static CompoundTag template(ResourceLocation id) throws IOException {
        return NbtIo.readCompressed(WorksTest.class.getResourceAsStream("/data/vaelith/structure/" + id.getPath() + ".nbt"), NbtAccounter.unlimitedHeap());
    }

    private static Set<BlockPos> solid(CompoundTag template) {
        return blocks(template).keySet();
    }

    private static Map<BlockPos, CompoundTag> blocks(CompoundTag template) {
        ListTag palette = template.getList("palette", Tag.TAG_COMPOUND);
        Map<BlockPos, CompoundTag> blocks = new HashMap<>();
        for (Tag tag : template.getList("blocks", Tag.TAG_COMPOUND)) {
            CompoundTag block = (CompoundTag) tag;
            ListTag at = block.getList("pos", Tag.TAG_INT);
            if (!palette.getCompound(block.getInt("state")).getString("Name").equals("minecraft:air")) {
                blocks.put(new BlockPos(at.getInt(0), at.getInt(1), at.getInt(2)), palette.getCompound(block.getInt("state")));
            }
        }
        return blocks;
    }

    private static List<Quarter> plan(City city, long seed) {
        KingdomLayout layout = city.layout().apply(seed);
        Map<String, List<Building>> quarters = new TreeMap<>();
        for (Lot lot : layout.lots()) {
            List<Building> buildings = quarters.computeIfAbsent("quarter#" + lot.district(), id -> new ArrayList<>());
            buildings.add(building(city, lot, buildings.size()));
        }
        return Works.plan(quarters.entrySet().stream().map(q -> new Quarter(q.getKey(), q.getValue())).toList(),
                new Quarter("landmark", List.of(building(city, layout.landmark(), 0))), BlockPos.ZERO);
    }

    private static Building building(City city, Lot lot, int place) {
        String name = FolkTest.name(lot.template());
        int loads = city.theme().works().orElseThrow().loads().entrySet().stream().filter(e -> e.getKey().getPath().endsWith("/" + name) || e.getKey().getPath().endsWith("_" + name))
                .map(Map.Entry::getValue).findFirst().orElse(1);
        return new Building(ResourceLocation.withDefaultNamespace(name), StreetsTest.box(lot.rect()), place, loads);
    }

    private static FolkTheme theme(String city) {
        return FolkTheme.CODEC.parse(JsonOps.INSTANCE, json("/data/vaelith/vaelith/kingdom_folk/" + city + ".json")).getOrThrow();
    }

    private static JsonObject json(String path) {
        return JsonParser.parseReader(new InputStreamReader(WorksTest.class.getResourceAsStream(path), StandardCharsets.UTF_8)).getAsJsonObject();
    }
}
