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
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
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
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WorksTest {

    private static final FolkTheme THEME = FolkCity.theme("dominion");
    private static final FolkTheme PALE = FolkCity.theme("celestial");
    private static final Set<String> LANDMARKS = Set.of("vaelith:kingdom/palace", "vaelith:kingdom/landmark_citadel");
    private static final Set<String> BANNERS = Set.of("vaelith:dominion_banner", "vaelith:celestial_banner");
    private static final int HALL_FRONT = 29;
    private static final int ROW_EAVES = 7;
    private static final Map<String, FolkTheme> THEMES = Map.of("dominion", THEME, "celestial", PALE);

    @Test
    void theOrderIsSmallestFirstAndThePalaceLast() {
        for (List<FolkCity> cities : List.of(FolkCity.dominion(), FolkCity.celestial())) {
            int[] loads = cities.stream().mapToInt(WorksTest::loadsInOrder).sorted().toArray();
            System.out.println(cities.getFirst().name() + " loads per city " + loads[0] + " to " + loads[loads.length - 1] + ", median " + loads[loads.length / 2]);
            assertTrue(loads[0] >= 15 && loads[loads.length - 1] <= 60, loads[0] + " to " + loads[loads.length - 1]);
        }
    }

    private static int loadsInOrder(FolkCity city) {
        List<Quarter> plan = plan(city);
        assertEquals(plan, plan(city), city.toString());
        assertEquals("landmark", plan.getLast().id(), city.toString());
        assertEquals(8, plan.getLast().loads(), city.toString());
        for (int i = 0; i + 1 < plan.size(); i++) {
            Quarter quarter = plan.get(i);
            assertTrue(i == 0 || quarter.loads() >= plan.get(i - 1).loads(), city.toString());
            for (int j = 1; j < quarter.buildings().size(); j++) {
                Building before = quarter.buildings().get(j - 1);
                Building next = quarter.buildings().get(j);
                assertTrue(before.loads() > 0 || next.loads() == 0, city + " mends something unpaid before " + next);
                assertTrue(before.loads() > 0 != next.loads() > 0 || fromMarket(next) >= fromMarket(before), city.toString());
            }
        }
        return plan.stream().mapToInt(Quarter::loads).sum();
    }

    private static double fromMarket(Building building) {
        return building.box().getCenter().atY(0).distSqr(BlockPos.ZERO);
    }

    @Test
    void aQuarterOfHomesStillWantsOneLoad() {
        BoundingBox box = new BoundingBox(BlockPos.ZERO);
        ResourceLocation home = ResourceLocation.withDefaultNamespace("home");
        assertEquals(1, new Quarter("residential#0", List.of(new Building(home, box, 0, 0), new Building(home, box, 1, 0))).loads());
        assertEquals(3, new Quarter("residential#0", List.of(new Building(home, box, 0, 0), new Building(home, box, 1, 3))).loads());
    }

    @Test
    void everyQuarterHasItsCommission() {
        THEMES.forEach(WorksTest::everyQuarterHasItsCommission);
    }

    private static void everyQuarterHasItsCommission(String city, FolkTheme theme) {
        JsonObject lang = json("/assets/vaelith/lang/en_us.json");
        Set<String> quarters = new HashSet<>(Set.of("palace"));
        json("/data/vaelith/worldgen/structure/" + city + "_kingdom.json").getAsJsonArray("districts").forEach(d -> quarters.add(d.getAsJsonObject().get("name").getAsString()));
        String palette = Stream.concat(Stream.of("vaelith:palette/" + city), CityCodecTest.city(city).houseStyles().stream().map(ResourceLocation::toString))
                .map(id -> json("/data/vaelith/worldgen/processor_list/" + ResourceLocation.parse(id).getPath() + ".json").toString()).collect(Collectors.joining());
        for (String quarter : quarters) {
            JsonObject commission = json("/data/vaelith/vaelith/commissions/" + city + "/" + quarter + ".json");
            String title = commission.has("title") ? commission.get("title").getAsString() : "commission.vaelith." + quarter;
            assertTrue(lang.has(title), title);
            for (JsonElement want : commission.getAsJsonArray("wants")) {
                assertTrue(want.getAsJsonObject().get("count").getAsInt() <= 64, quarter);
                String goods = want.getAsJsonObject().has("item") ? want.getAsJsonObject().get("item").getAsString() : null;
                assertFalse(goods != null && palette.contains('"' + goods + '"'), "the city is built from " + goods);
            }
            assertTrue(commission.getAsJsonObject("pays").get("count").getAsInt() <= 64, quarter);
        }
        for (List<String> posters : theme.works().orElseThrow().postedBy()) {
            assertTrue(lang.has("message.vaelith.altar.works." + String.join("_", posters)), posters.toString());
        }
        for (String key : List.of("container.vaelith.works", "folk.vaelith.works.one", "folk.vaelith.works.two", "message.vaelith.altar.later", "message.vaelith.altar.mending",
                "message.vaelith.altar.mended", "message.vaelith.works.mended", "message.vaelith.works.rebuilt." + city)) {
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
            var size = NbtIo.readCompressed(WorksTest.class.getResourceAsStream("/data/vaelith/structures/" + adds.getKey().getPath() + ".nbt"), NbtAccounter.unlimitedHeap()).getList("size", 3);
            List<BlockPos> spots = adds.getValue().stream().flatMap(List::stream).map(Fixture::pos).toList();
            assertTrue(spots.size() <= (LANDMARKS.contains(adds.getKey().toString()) ? 170 : 24), adds.getKey() + " has " + spots.size());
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
    void peopleBringTheirThings() throws IOException {
        peopleBringTheirThings(THEME);
        peopleBringTheirThings(PALE);
    }

    private static void peopleBringTheirThings(FolkTheme theme) throws IOException {
        for (Map.Entry<ResourceLocation, FolkTheme.Site> entry : theme.sites().entrySet()) {
            String ctx = entry.getKey().toString();
            FolkTheme.Site site = entry.getValue();
            assertEquals(site.homes().size(), site.furniture().size(), ctx);
            List<List<Fixture>> groups = new ArrayList<>(site.furniture());
            groups.addAll(theme.works().orElseThrow().adds().getOrDefault(entry.getKey(), List.of()));
            List<BlockPos> put = groups.stream().flatMap(List::stream).map(Fixture::pos).toList();
            assertEquals(put.size(), new HashSet<>(put).size(), ctx + " uses a spot twice");
            Set<BlockPos> full = solid(template(entry.getKey()));
            full.retainAll(put);
            assertEquals(Set.of(), full, ctx + " puts something in a block");
            Set<BlockPos> kept = new HashSet<>(site.allSpots().stream().map(Spot::pos).toList());
            kept.add(site.door());
            kept.addAll(kept.stream().map(BlockPos::above).toList());
            site.homes().forEach(home -> kept.add(home.pos().relative(home.facing())));
            site.benches().values().forEach(bench -> BlockPos.betweenClosed(bench.from(), bench.to()).forEach(pos -> kept.add(pos.immutable())));
            kept.retainAll(put);
            assertEquals(Set.of(), kept, ctx + " puts something on a bed, a spot or a bench");
        }
    }

    @Test
    void doorsStandOpenBesideTheWay() throws IOException {
        for (FolkTheme theme : THEMES.values()) {
            for (Map.Entry<ResourceLocation, List<List<Fixture>>> adds : theme.works().orElseThrow().adds().entrySet()) {
                if (!adds.getKey().getPath().startsWith("kingdom/home_")) {
                    continue;
                }
                Set<BlockPos> solid = solid(template(adds.getKey()));
                BlockPos door = theme.sites().get(adds.getKey()).door();
                boolean hasLeaves = solid.contains(door.north().west()) && solid.contains(door.north().east());
                int hung = 0;
                for (Fixture fixture : adds.getValue().stream().flatMap(List::stream).toList()) {
                    String ctx = adds.getKey() + " " + fixture;
                    BlockPos pos = fixture.pos();
                    CompoundTag state = fixture.block().getCompound("Properties");
                    boolean isLeaf = state.contains("hinge");
                    if (isLeaf) {
                        hung++;
                        assertEquals(1, Math.abs(pos.getX() - door.getX()), ctx);
                        assertEquals(pos.getX() < door.getX() ? "left" : "right", state.getString("hinge"), ctx);
                        assertTrue(solid.contains(pos.north()) && state.getString("facing").equals("south") && state.getString("open").equals("false"), ctx + " isn't flat against the wall");
                        assertTrue(state.getString("half").equals("upper") || solid.contains(pos.below()), ctx + " hangs in the air");
                    }
                    assertFalse(!isLeaf && pos.getZ() >= door.getZ() && pos.getY() < door.getY() + 2 && Math.abs(pos.getX() - door.getX()) < 2, ctx + " is on the steps");
                    assertEquals(fixture.block().contains("Properties") ? Set.of("Name", "Properties") : Set.of("Name"), fixture.block().getAllKeys(), ctx + " has something in it");
                }
                assertEquals(hasLeaves ? 4 : 0, hung, adds.getKey().toString());
            }
        }
    }

    @Test
    void repairPutsTheRightBrickBack() {
        Set<String> worn = new HashSet<>();
        FolkCity.json("/data/vaelith/tags/blocks/weathered.json").getAsJsonArray("values").forEach(block -> worn.add(block.getAsString()));
        THEMES.forEach((city, theme) -> {
            Map<ResourceLocation, ResourceLocation> clean = theme.works().orElseThrow().clean();
            Map<ResourceLocation, ResourceLocation> renewed = theme.works().orElseThrow().worn();
            renewed.forEach((from, to) -> assertTrue(worn.contains(from.toString()) && !worn.contains(to.toString()), from + " can't turn into " + to));
            clean.keySet().stream().filter(from -> from.getNamespace().equals("minecraft")).forEach(from -> assertTrue(worn.contains(from.toString()), from + " never gets cleaned"));
            for (String palette : city.equals("dominion") ? List.of("dominion", "dominion_scholars", "dominion_garrison", "dominion_homes", "dominion_scholars_homes", "dominion_garrison_homes",
                    "dominion_house_brick", "dominion_house_timber", "dominion_house_tuff", "dominion_house_black") : List.of("celestial", "celestial_pale_roof")) {
                for (JsonElement rule : FolkCity.json("/data/vaelith/worldgen/processor_list/palette/" + palette + ".json").getAsJsonArray("processors").get(0).getAsJsonObject().getAsJsonArray("rules")) {
                    ResourceLocation from = ResourceLocation.parse(rule.getAsJsonObject().get("from").getAsString());
                    List<String> blocks = rule.getAsJsonObject().getAsJsonArray("to").asList().stream().map(to -> to.getAsJsonObject().get("block").getAsString()).toList();
                    List<String> whole = blocks.stream().filter(block -> !worn.contains(block)).toList();
                    for (String block : blocks) {
                        ResourceLocation back = renewed.getOrDefault(ResourceLocation.parse(block), clean.get(from));
                        assertTrue(!worn.contains(block) || clean.containsKey(from) && whole.contains(back.toString()), palette + " " + from + " " + block);
                        assertTrue(!worn.contains(block) || !palette.startsWith("dominion_house") || whole.equals(List.of(back.toString())), palette + " " + from + " has " + whole);
                    }
                }
            }
        });
    }

    @Test
    void theRoofIsAGable() throws IOException {
        Set<BlockPos> solid = solid(kingdom("dwelling_row"));
        for (int z = 2; z <= 9; z++) {
            for (int x = 1; x <= 11; x++) {
                int slope = ROW_EAVES + Math.min(x - 1, 11 - x);
                assertTrue(solid.contains(new BlockPos(x, slope, z)), "a hole in the roof at " + x + " " + z);
                BlockPos ridge = new BlockPos(x, slope + (x == 6 ? 1 : 0), z);
                assertEquals(List.of(), solid.stream().filter(pos -> pos.getX() == ridge.getX() && pos.getZ() == ridge.getZ() && pos.getY() > ridge.getY()).toList());
            }
        }
    }

    @Test
    void porchesHaveNoGaps() throws IOException {
        for (Map.Entry<String, BlockPos> porch : Map.of("dwelling_row", new BlockPos(6, 4, 13), "dwelling_tower", new BlockPos(5, 4, 12)).entrySet()) {
            Map<BlockPos, CompoundTag> blocks = blocks(kingdom(porch.getKey()));
            assertTrue(named(blocks, porch.getValue(), "placeholder_trim_slab"), porch.getKey() + " has its arch somewhere else");
            assertTrue(blocks.containsKey(porch.getValue().west()) && blocks.containsKey(porch.getValue().east()), porch.getKey() + " has a gap in its arch");
        }
    }

    @Test
    void everyWindowHasALight() throws IOException {
        for (String home : List.of("dwelling_row", "dwelling_tower")) {
            Map<BlockPos, CompoundTag> blocks = blocks(kingdom(home));
            List<BlockPos> lowest = blocks.keySet().stream().filter(pos -> named(blocks, pos, "placeholder_glass_pane") && !named(blocks, pos.below(), "placeholder_glass_pane")).toList();
            assertFalse(lowest.isEmpty(), home + " has no windows");
            for (BlockPos pane : lowest) {
                for (BlockPos lit : List.of(pane, pane.above())) {
                    assertTrue(Direction.Plane.HORIZONTAL.stream().map(lit::relative).anyMatch(pos -> named(blocks, pos, "placeholder_light") || named(blocks, pos, "placeholder_lantern")), home + " is dark behind " + lit);
                }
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
        Set<ResourceLocation> wanted = new HashSet<>(theme.sites().keySet());
        for (ResourceLocation site : theme.sites().keySet()) {
            boolean unpaid = theme.works().orElseThrow().loads().getOrDefault(site, 1) == 0;
            if (unpaid && StreetsTest.altar(template(site)).isPresent()) {
                wanted.remove(site);
            }
        }
        assertEquals(wanted, theme.works().orElseThrow().builders().keySet());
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

    @Test
    void dominionDoorsShowTheirQuarter() throws IOException {
        assertEquals("minecraft:bookshelf", blocks(kingdom("archive")).get(new BlockPos(12, 6, 32)).getString("Name"));
        assertEquals("minecraft:bookshelf", blocks(kingdom("scriptorium")).get(new BlockPos(7, 5, 18)).getString("Name"));
        for (Map.Entry<String, BlockPos> tomb : Map.of("sanctuary", new BlockPos(13, 6, 33), "mausoleum", new BlockPos(6, 5, 15)).entrySet()) {
            CompoundTag skull = blocks(kingdom(tomb.getKey())).getOrDefault(tomb.getValue(), new CompoundTag());
            assertEquals("minecraft:skeleton_wall_skull", skull.getString("Name"), tomb.getKey());
            assertEquals("south", skull.getCompound("Properties").getString("facing"), tomb.getKey());
        }
        for (String home : List.of("dwelling_row", "dwelling_tower")) {
            assertTrue(blocks(kingdom(home)).values().stream().map(block -> block.getString("Name"))
                    .noneMatch(Set.of("minecraft:bookshelf", "minecraft:skeleton_wall_skull")::contains), home + " has a sign");
        }
    }

    @Test
    void frontWindowsAreGlass() throws IOException {
        frontWindowIsGlass("archive", 44, 44);
        frontWindowIsGlass("sanctuary", 10, 7);
    }

    private static void frontWindowIsGlass(String hall, int panes, int lamps) throws IOException {
        Map<BlockPos, CompoundTag> blocks = blocks(kingdom(hall));
        List<BlockPos> glass = blocks.keySet().stream().filter(pos -> pos.getZ() == HALL_FRONT && named(blocks, pos, "placeholder_glass_pane")).toList();
        assertEquals(panes, glass.size(), hall + " panes");
        assertEquals(lamps, glass.stream().filter(pos -> named(blocks, pos.north(), "placeholder_light")).count(), hall + " lamps");
    }

    private static boolean named(Map<BlockPos, CompoundTag> blocks, BlockPos pos, String name) {
        return blocks.containsKey(pos) && blocks.get(pos).getString("Name").equals("vaelith:" + name);
    }

    private static CompoundTag kingdom(String name) throws IOException {
        return template(ResourceLocation.fromNamespaceAndPath("vaelith", "kingdom/" + name));
    }

    private static CompoundTag template(ResourceLocation id) throws IOException {
        return NbtIo.readCompressed(WorksTest.class.getResourceAsStream("/data/vaelith/structures/" + id.getPath() + ".nbt"), NbtAccounter.unlimitedHeap());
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

    private static List<Quarter> plan(FolkCity city) {
        Map<String, List<Building>> quarters = new TreeMap<>();
        for (Lot lot : city.layout().lots()) {
            List<Building> buildings = quarters.computeIfAbsent(city.layout().quarter(lot.district()), id -> new ArrayList<>());
            buildings.add(building(city, lot, buildings.size()));
        }
        return Works.plan(quarters.entrySet().stream().map(q -> new Quarter(q.getKey(), q.getValue())).toList(),
                new Quarter("landmark", List.of(building(city, city.layout().landmark(), 0))), BlockPos.ZERO);
    }

    private static Building building(FolkCity city, Lot lot, int place) {
        return new Building(lot.template(), FolkCity.flat(lot.rect(), lot.level()), place, city.theme().works().orElseThrow().loads().getOrDefault(lot.template(), 1));
    }

    private static JsonObject json(String path) {
        return JsonParser.parseReader(new InputStreamReader(WorksTest.class.getResourceAsStream(path), StandardCharsets.UTF_8)).getAsJsonObject();
    }
}
