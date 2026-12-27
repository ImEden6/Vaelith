package com.mervyn.vaelith.worldgen.kingdom;

import com.mervyn.vaelith.Constants;
import com.mervyn.vaelith.folk.FolkLife;
import com.mervyn.vaelith.worldgen.kingdom.Dressing.Look;
import com.mervyn.vaelith.worldgen.kingdom.Dressing.Rubble;
import com.mervyn.vaelith.worldgen.kingdom.KingdomGround.Kind;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Lot;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Point;
import com.mervyn.vaelith.worldgen.kingdom.KingdomPlanner.Template;
import com.mervyn.vaelith.worldgen.kingdom.RoadSet.Slab;
import com.mervyn.vaelith.worldgen.kingdom.WearSet.Part;
import com.mervyn.vaelith.worldgen.kingdom.WearSet.Placed;
import com.mervyn.vaelith.worldgen.kingdom.WearSet.Prop;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StreetWearTest {

    private static final List<Function<Prop, List<Part>>> STAGES = List.of(Prop::dead, Prop::revived, Prop::rebuilt);
    private static final int BEFORE_A_HOME = 13;
    private static final int FURNISHED_TWICE = 20;
    private static final int FEWEST_TREES = 14;
    private static final int BY_THE_AVENUE = 6;
    private static final Set<Kind> KEPT_CLEAR = EnumSet.of(Kind.STEPS, Kind.BRIDGE, Kind.GATE, Kind.PORTAL, Kind.ALTAR);

    private record City(String name, WearSet wear, Map<ResourceLocation, Template> templates, Map<KingdomLayout, List<Placed>> furnished) {

        private static City of(String name) {
            WearSet wear = WearSet.CODEC.parse(JsonOps.INSTANCE, FolkCity.json("/data/vaelith/worldgen/structure/" + name + "_kingdom.json").get("wear")).getOrThrow(false, Constants.LOG::error);
            Map<ResourceLocation, Template> templates = CityCodecTest.city(name).templates().distinct().collect(Collectors.toMap(Function.identity(), id -> Template.of(CityWorld.template(id), wear.heights())));
            return new City(name, wear, templates, KingdomPlannerTest.plans(name).parallelStream().collect(Collectors.toMap(Function.identity(), city -> KingdomPlanner.furnish(city, templates, wear, List.of(heaps(city, wear))))));
        }
    }

    private static City dominion;
    private static City celestial;
    private static WearSet wear;
    private static Map<ResourceLocation, Template> templates;
    private static Map<KingdomLayout, List<Placed>> furnished;

    @BeforeAll
    static void start() {
        CityWorld.start();
        dominion = City.of("dominion");
        celestial = City.of("celestial");
        wear = dominion.wear;
        templates = dominion.templates;
        furnished = dominion.furnished;
    }

    private static Map<Lot, Look> heaps(KingdomLayout city, WearSet wear) {
        return IntStream.range(0, wear.rubble().isEmpty() ? 0 : city.lots().size()).filter(i -> i % 3 == 0).boxed()
                .collect(Collectors.toMap(city.lots()::get, i -> new Look(List.of(), List.of(new Rubble(new Point(i % 2 * 4, BEFORE_A_HOME), i % wear.rubble().size())))));
    }

    private static void both(Consumer<City> check) {
        Stream.of(dominion, celestial).forEach(check);
    }

    private static Stream<Prop> sites() {
        return wear.sites().stream().flatMap(spots -> spots.props().stream());
    }

    private static Stream<Prop> props() {
        return Stream.of(wear.trees().stream(), wear.rubble().stream().flatMap(List::stream), sites(), wear.yards().stream().flatMap(yards -> yards.purposes().stream()).flatMap(List::stream),
                wear.yards().stream().flatMap(yards -> Stream.concat(yards.tufts().orElseThrow().props().stream(), yards.hedges().orElseThrow().props().stream()))).flatMap(Function.identity());
    }

    private static Set<Point> closed(List<Placed> placed) {
        return placed.stream().flatMap(one -> one.standing().stream()).collect(Collectors.toSet());
    }

    @Test
    void everythingHasItsOwnPlace() {
        both(kingdom -> kingdom.furnished.forEach((city, placed) -> {
            Set<BlockPos> anchors = new HashSet<>();
            placed.forEach(one -> assertTrue(anchors.add(one.at()), () -> "two things at " + one.at() + ", " + placed.stream().filter(other -> other.at().equals(one.at())).map(StreetWearTest::name).toList()));
        }));
        both(kingdom -> kingdom.furnished.entrySet().stream().limit(FURNISHED_TWICE).forEach(city -> assertEquals(city.getValue(), KingdomPlanner.furnish(city.getKey(), kingdom.templates, kingdom.wear, List.of(heaps(city.getKey(), kingdom.wear))))));
    }

    @Test
    void doorsStayFreeAndInReach() {
        both(kingdom -> kingdom.furnished.forEach((city, placed) -> {
            Set<Point> closed = closed(placed);
            Set<Point> before = SpotPlanner.beforeDoors(city);
            assertTrue(before.size() >= city.doors().size() * 9);
            before.forEach(at -> assertFalse(closed.contains(at), "something stands before a door at " + at));
            Set<Point> inAnEmptyCity = reached(city, Set.of());
            STAGES.forEach(stage -> {
                Set<Point> standing = standing(placed, stage);
                Set<Point> reached = reached(city, standing);
                city.doors().stream().filter(inAnEmptyCity::contains).forEach(door -> assertTrue(reached.contains(door), () -> "nobody gets to the door at " + door + between(standing, reached, reached(city, door, standing))
                        + placed.stream().filter(one -> below(one, stage).anyMatch(between(standing, reached, reached(city, door, standing))::contains)).map(one -> name(one) + below(one, stage).toList()).toList()));
            });
        }));
    }

    private static Set<Point> reached(KingdomLayout city, Set<Point> closed) {
        return reached(city, city.doors().get(0), closed);
    }

    private static Set<Point> reached(KingdomLayout city, Point start, Set<Point> closed) {
        KingdomGround ground = city.ground();
        Set<Point> reached = new HashSet<>(Set.of(start));
        ArrayDeque<Point> next = new ArrayDeque<>(reached);
        while (!next.isEmpty()) {
            Point here = next.poll();
            IntStream.range(0, 4).mapToObj(side -> here.step(side, 1)).filter(at -> ground.walkable(at.x(), at.z()) && !closed.contains(at)
                    && Math.abs(ground.level(at.x(), at.z()) - ground.level(here.x(), here.z())) <= 1 && reached.add(at)).forEach(next::add);
        }
        return reached;
    }

    private static Set<Point> between(Set<Point> closed, Set<Point> here, Set<Point> there) {
        return closed.stream().filter(at -> Stream.of(here, there).allMatch(side -> new KingdomLayout.Rect(at.x(), at.z(), at.x(), at.z()).inflate(1).cells().anyMatch(side::contains))).collect(Collectors.toSet());
    }

    @Test
    void twoCellsStayFreeBesideEverythingInAStreet() {
        both(kingdom -> {
            Set<List<Part>> looks = kingdom.wear.sites().stream().filter(spots -> spots.where() != WearSet.Where.BED).flatMap(spots -> spots.props().stream()).map(StreetWearTest::look).collect(Collectors.toSet());
            kingdom.furnished.forEach((city, placed) -> twoCellsStayFree(city, placed, looks));
        });
    }

    private static void twoCellsStayFree(KingdomLayout city, List<Placed> placed, Set<List<Part>> looks) {
        KingdomGround ground = city.ground();
        for (Function<Prop, List<Part>> stage : STAGES) {
            Set<Point> closed = standing(placed, stage);
            placed.stream().filter(one -> ground.kind(one.at().getX(), one.at().getZ()) == Kind.STREET && looks.contains(look(one.prop()))).forEach(one -> {
                Set<Point> own = below(one, stage).collect(Collectors.toSet());
                own.forEach(at -> IntStream.rangeClosed(1, 2).mapToObj(far -> at.step(one.turns(), far)).filter(front -> !own.contains(front))
                        .forEach(front -> assertTrue(!closed.contains(front) && !ground.kind(front.x(), front.z()).is(KingdomGround.Trait.SOLID), () -> name(one) + " leaves no way at " + front + ", " + placed.stream().filter(other -> below(other, stage).anyMatch(front::equals)).map(StreetWearTest::name).toList() + ground.kind(front.x(), front.z()))));
            });
        }
    }

    private static String name(Placed one) {
        return one.at().toShortString() + " turned " + one.turns() + " " + look(one.prop()).stream().limit(4).map(part -> part.block().getBlock().getDescriptionId()).toList();
    }

    private static List<Part> look(Prop prop) {
        return prop.rebuilt().isEmpty() ? prop.dead() : prop.rebuilt();
    }

    private static Set<Point> standing(List<Placed> placed, Function<Prop, List<Part>> stage) {
        return placed.stream().flatMap(one -> below(one, stage)).collect(Collectors.toSet());
    }

    private static Stream<Point> below(Placed one, Function<Prop, List<Part>> stage) {
        return new Placed(one.at(), one.turns(), one.district(), new Prop(stage.apply(one.prop()).stream().filter(part -> part.block().blocksMotion()).toList(), List.of(), List.of(), Optional.empty())).standing().stream();
    }

    @Test
    void spansHangBetweenTwoBuildings() {
        both(kingdom -> spansHang(kingdom.wear, kingdom.templates, kingdom.furnished));
    }

    private static void spansHang(WearSet wear, Map<ResourceLocation, Template> templates, Map<KingdomLayout, List<Placed>> furnished) {
        Map<String, Integer> made = new TreeMap<>();
        Set<Integer> turns = new HashSet<>();
        for (KingdomLayout city : furnished.keySet()) {
            for (WearSet.Span span : wear.spans()) {
                Map<Point, Lot> solid = new HashMap<>();
                city.lots().forEach(lot -> templates.get(lot.template()).solid().get(span.height()).forEach(at -> solid.put(lot.inWorld(at.x(), at.z()), lot)));
                for (Placed one : SpanPlanner.plan(city, templates, List.of(span), Set.of())) {
                    made.merge(span.height() + ", " + span.from() + " to " + span.to(), 1, Integer::sum);
                    turns.add(one.turns());
                    int last = one.prop().rebuilt().stream().mapToInt(part -> part.pos().getZ()).max().orElseThrow();
                    assertTrue(last + 1 >= span.from() && last + 1 <= span.to());
                    Set<Lot> ends = new HashSet<>();
                    for (int x = 0; x < span.wide(); x++) {
                        Point start = new Point(one.at().getX(), one.at().getZ()).step(one.turns() + 3, x);
                        Lot near = solid.get(start.step(one.turns(), -1));
                        Lot far = solid.get(start.step(one.turns(), last + 1));
                        assertTrue(near != null && far != null && near != far, one.at() + " ends in the air");
                        ends.add(near);
                        ends.add(far);
                    }
                    assertEquals(2, ends.size());
                    assertTrue(one.prop().rebuilt().stream().allMatch(part -> part.pos().getY() >= 4), "a span in the way");
                    int middle = last / 2;
                    assertTrue(span.stubs().isEmpty() && last + 1 <= 2 * span.deadEnds() || one.prop().dead().stream().noneMatch(part -> part.pos().getZ() == middle && part.pos().getY() >= 4), "a dead span is whole");
                }
            }
        }
        System.out.println("spans by height " + made + " over " + furnished.size() + " cities");
        assertEquals(wear.spans().size(), made.size());
        assertEquals(Set.of(CityBuilder.SOUTH, CityBuilder.EAST), turns);
    }

    @Test
    void yardsKeepTheirGatesOpen() {
        Set<Block> trunks = wear.trees().stream().map(tree -> tree.dead().stream().filter(part -> part.pos().equals(BlockPos.ZERO)).findFirst().orElseThrow().block().getBlock()).collect(Collectors.toSet());
        List<Integer> trees = new ArrayList<>();
        Map<Integer, Integer> purposes = new TreeMap<>();
        List<Double> fills = new ArrayList<>();
        List<List<Prop>> all = wear.yards().orElseThrow().purposes();
        for (KingdomLayout city : furnished.keySet()) {
            List<Placed> placed = YardPlanner.plan(city, wear.yards().orElseThrow(), wear.trees(), Set.of());
            List<Placed> grown = placed.stream().filter(one -> one.prop().dead().stream().anyMatch(part -> part.pos().equals(BlockPos.ZERO) && trunks.contains(part.block().getBlock()))).toList();
            List<Point> gates = placed.stream().filter(one -> one.prop().rebuilt().stream().allMatch(part -> part.pos().getY() == -1)).map(one -> new Point(one.at().getX(), one.at().getZ())).toList();
            assertFalse(gates.isEmpty());
            grown.forEach(tree -> gates.forEach(gate -> assertTrue(CityBuilder.reach(gate, new Point(tree.at().getX(), tree.at().getZ())) > 3, "a trunk in the gate at " + gate)));
            trees.add(grown.size());
            for (Placed yard : placed.stream().filter(one -> one.prop().rebuilt().stream().allMatch(part -> part.pos().getY() == -1)).toList()) {
                Set<Point> cells = yard.ground();
                double filled = placed.stream().filter(one -> all.stream().anyMatch(looks -> looks.contains(one.prop()))).flatMap(one -> one.ground().stream()).filter(cells::contains).count();
                fills.add(filled / cells.size());
            }
            IntStream.range(0, all.size()).forEach(i -> placed.stream().filter(one -> all.get(i).contains(one.prop())).forEach(one -> purposes.merge(i, 1, Integer::sum)));
        }
        System.out.println("yard trees " + trees.stream().mapToInt(count -> count).summaryStatistics() + ", purposes " + purposes + ", filled " + fills.stream().mapToDouble(fill -> fill).summaryStatistics() + ", idle " + fills.stream().filter(fill -> fill == 0).count());
        assertEquals(all.size(), purposes.size());
    }

    @Test
    void mendedThingsHoldNothingTheSweepWouldTouch() {
        Set<ResourceLocation> worn = new HashSet<>();
        FolkCity.json("/data/vaelith/tags/blocks/weathered.json").getAsJsonArray("values").forEach(block -> worn.add(new ResourceLocation(block.getAsString())));
        Stream.concat(props(), furnished.values().stream().flatMap(List::stream).map(Placed::prop).filter(prop -> !wear.roadsides().contains(prop) && prop.paving().isEmpty())).distinct()
                .flatMap(prop -> prop.revived().stream()).filter(part -> part.pos().getY() <= 0)
                .forEach(part -> assertFalse(worn.contains(BuiltInRegistries.BLOCK.getKey(part.block().getBlock())), part.toString()));
        wear.yards().orElseThrow().tufts().orElseThrow().props().forEach(tuft -> assertNotEquals(tuft.dead(), tuft.rebuilt()));
        assertTrue(Stream.of(wear.yards().orElseThrow().path(), wear.yards().orElseThrow().bed(), wear.yards().orElseThrow().rest()).flatMap(cover -> cover.revived().stream()).map(Slab::block).noneMatch(worn::contains));
    }

    @Test
    void groupsKeepToTheRules() {
        Set<Block> jobs = Set.of(Blocks.LOOM, Blocks.SMOKER, Blocks.BLAST_FURNACE, Blocks.STONECUTTER, Blocks.GRINDSTONE, Blocks.COMPOSTER, Blocks.LECTERN, Blocks.SMITHING_TABLE, Blocks.FLETCHING_TABLE,
                Blocks.CARTOGRAPHY_TABLE, Blocks.BREWING_STAND, Blocks.CAULDRON, Blocks.WATER_CAULDRON);
        props().forEach(prop -> Stream.of(prop.dead(), prop.revived(), prop.rebuilt()).forEach(parts -> {
            assertEquals(parts.size(), parts.stream().map(Part::pos).distinct().count(), "two blocks in one cell of " + parts);
            assertTrue(parts.stream().filter(part -> part.block().is(Blocks.BARREL)).count() <= 1, "barrels in " + parts);
            assertTrue(parts.stream().filter(part -> jobs.contains(part.block().getBlock())).count() <= 1, "jobs in " + parts);
            assertTrue(parts.stream().noneMatch(part -> part.block().is(Blocks.SWEET_BERRY_BUSH)));
        }));
        wear.sites().stream().filter(spots -> spots.size().wide() > 1).flatMap(spots -> spots.props().stream()).forEach(prop -> assertTrue(prop.dead().stream().filter(part -> part.pos().getY() == 0).count() >= 2, "a lone piece in " + prop.dead()));
        assertEquals(9, wear.rubble().size());
        wear.rubble().stream().flatMap(List::stream).forEach(heap -> {
            assertTrue(heap.rebuilt().isEmpty() && !heap.revived().isEmpty());
            assertTrue(heap.dead().stream().allMatch(part -> part.pos().getZ() >= 0));
            long cubes = heap.dead().stream().filter(part -> part.block().isSolidRender(EmptyBlockGetter.INSTANCE, BlockPos.ZERO) && !(part.block().getBlock() instanceof SlabBlock)).count();
            assertTrue(cubes * 4 <= heap.dead().size(), cubes + " cubes of " + heap.dead().size());
        });
    }

    @Test
    void cratesOnlyStandInForFoodOnAStall() {
        List<List<Prop>> markets = wear.sites().stream().map(WearSet.Spots::props).filter(props -> props.stream().anyMatch(StreetWearTest::takesCrates)).toList();
        assertEquals(3, markets.size());
        markets.forEach(looks -> {
            assertEquals(4, looks.size());
            List<Prop> food = looks.stream().filter(StreetWearTest::takesCrates).toList();
            assertEquals(2, food.size());
            assertTrue(food.stream().flatMap(prop -> prop.rebuilt().stream()).noneMatch(part -> part.block().is(Blocks.LOOM) || part.block().is(Blocks.MUD_BRICKS)));
        });
        assertEquals(2, markets.stream().flatMap(List::stream).filter(StreetWearTest::takesCrates).distinct().count());
        assertTrue(Stream.of(props(), wear.roadsides().stream(), Stream.of(wear.fallenLamp())).flatMap(Function.identity()).flatMap(prop -> prop.dead().stream()).allMatch(part -> part.from().isEmpty()));
        assertTrue(Stream.concat(wear.litter().stream(), wear.spans().stream().flatMap(span -> Stream.concat(Stream.of(span.end(), span.fallen()), span.middle().stream()))).flatMap(List::stream).allMatch(part -> part.from().isEmpty()));
        Stream.concat(props(), wear.roadsides().stream()).filter(StreetWearTest::takesCrates).forEach(prop -> {
            assertTrue(markets.stream().anyMatch(looks -> looks.contains(prop)), () -> "crates in " + prop);
            Stream.of(prop.revived(), prop.rebuilt()).forEach(parts -> parts.stream().filter(part -> part.from().isPresent()).forEach(part -> {
                assertEquals(FolkLife.PRODUCE, part.from().orElseThrow());
                assertTrue(part.block().isSolidRender(EmptyBlockGetter.INSTANCE, BlockPos.ZERO), part.toString());
                assertTrue(part.pos().getY() == 0 || parts.stream().anyMatch(below -> below.pos().equals(part.pos().below()) && below.block().isFaceSturdy(EmptyBlockGetter.INSTANCE, BlockPos.ZERO, Direction.UP)), () -> part + " hangs in the air");
            }));
        });
    }

    private static boolean takesCrates(Prop prop) {
        return Stream.concat(prop.revived().stream(), prop.rebuilt().stream()).anyMatch(part -> part.from().isPresent());
    }

    @Test
    void everyCityGetsItsShare() {
        both(kingdom -> itsShare(kingdom.name, kingdom.wear, kingdom.furnished));
    }

    private static void itsShare(String name, WearSet wear, Map<KingdomLayout, List<Placed>> furnished) {
        Map<String, List<Integer>> counts = new TreeMap<>();
        furnished.forEach((city, placed) -> IntStream.range(0, wear.sites().size()).forEach(i -> {
            Set<List<Part>> looks = wear.sites().get(i).props().stream().map(StreetWearTest::look).collect(Collectors.toSet());
            counts.computeIfAbsent(i + " " + wear.sites().get(i).where() + " " + wear.sites().get(i).size(), key -> new ArrayList<>())
                    .add((int) placed.stream().filter(one -> looks.contains(look(one.prop()))).count());
        }));
        counts.forEach((kind, found) -> System.out.println(name + " " + kind + " " + found.stream().mapToInt(count -> count).summaryStatistics()));
        assertTrue(counts.values().stream().allMatch(found -> found.stream().mapToInt(count -> count).sum() > 0), counts.toString());
    }

    private static Map<BlockPos, String> blocks(ResourceLocation id) {
        CompoundTag saved = CityWorld.template(id);
        ListTag states = saved.getList("palette", Tag.TAG_COMPOUND);
        return saved.getList("blocks", Tag.TAG_COMPOUND).stream().map(CompoundTag.class::cast).collect(Collectors.toMap(block -> {
            ListTag at = block.getList("pos", Tag.TAG_INT);
            return new BlockPos(at.getInt(0), at.getInt(1), at.getInt(2));
        }, block -> states.getCompound(block.getInt("state")).getString("Name")));
    }

    @Test
    void archesRestOnStoneAndNeverOnAWindow() {
        Map<ResourceLocation, Map<BlockPos, String>> homes = celestial.wear.spans().get(0).rests().keySet().stream().collect(Collectors.toMap(Function.identity(), StreetWearTest::blocks));
        Set<String> notStone = Set.of("minecraft:air", "minecraft:cave_air", "minecraft:structure_void");
        int arches = 0;
        int refused = 0;
        for (KingdomLayout city : celestial.furnished.keySet()) {
            for (WearSet.Span span : celestial.wear.spans()) {
                Map<Point, Map.Entry<Lot, Point>> columns = new HashMap<>();
                city.lots().forEach(lot -> {
                    Template size = celestial.templates.get(lot.template());
                    IntStream.range(0, size.sizeX()).forEach(x -> IntStream.range(0, size.sizeZ()).forEach(z -> columns.put(lot.inWorld(x, z), Map.entry(lot, new Point(x, z)))));
                });
                List<Placed> made = SpanPlanner.plan(city, celestial.templates, List.of(span), Set.of());
                arches += made.size();
                for (Placed arch : made) {
                    List<Part> whole = arch.prop().rebuilt().stream().filter(part -> part.pos().getX() == span.wide() / 2).toList();
                    int last = whole.stream().mapToInt(part -> part.pos().getZ()).max().orElseThrow();
                    for (Part part : whole.stream().filter(part -> part.pos().getZ() == 0 || part.pos().getZ() == last).toList()) {
                        Point at = new Point(arch.at().getX(), arch.at().getZ()).step(arch.turns() + 3, part.pos().getX()).step(arch.turns(), part.pos().getZ() == 0 ? -1 : last + 1);
                        Map.Entry<Lot, Point> wall = columns.get(at);
                        assertTrue(wall != null, "an arch ends in the air at " + at);
                        Map<BlockPos, String> home = homes.get(wall.getKey().template());
                        String behind = home.getOrDefault(new BlockPos(wall.getValue().x(), part.pos().getY(), wall.getValue().z()), "minecraft:air");
                        assertFalse(notStone.contains(behind) || behind.contains("glass"), "an arch leans on " + behind + " at " + at);
                        assertTrue(IntStream.range(1, span.height() + 3).noneMatch(y -> home.getOrDefault(new BlockPos(wall.getValue().x(), y, wall.getValue().z()), "").contains("glass")), "an arch over a window at " + at);
                    }
                }
                refused += SpanPlanner.plan(city, celestial.templates, List.of(anywhere(span)), Set.of()).size() - made.size();
            }
        }
        System.out.println("arches " + arches + " over " + celestial.furnished.size() + " cities, " + refused + " more without the check");
        assertTrue(arches > celestial.furnished.size() && refused > 0);
    }

    private static WearSet.Span anywhere(WearSet.Span span) {
        return new WearSet.Span(span.from(), span.to(), span.height(), span.wide(), span.apart(), span.share(), span.deadEnds(), span.ragged(), span.end(), span.middle(), span.fallen(), span.centre(), span.stubs(), span.overGardens(), Map.of());
    }

    @Test
    void theListedWindowsAreTheOnesInTheHomes() {
        celestial.wear.treeRoom().orElseThrow().windows().forEach((id, listed) -> assertEquals(
                blocks(id).entrySet().stream().filter(block -> block.getKey().getY() >= 1 && block.getKey().getY() <= 4 && block.getValue().contains("glass")).map(block -> new Point(block.getKey().getX(), block.getKey().getZ())).collect(Collectors.toSet()),
                Set.copyOf(listed), "run gen_celestial_props.py again, " + id + " changed"));
    }

    @Test
    void neighboursAreNeverOfTheSameKind() {
        celestial.wear.sites().stream().filter(spots -> spots.mixed().isPresent() && spots.where() == WearSet.Where.WALL && spots.props().size() > 4).forEach(spots -> celestial.furnished.forEach((city, placed) -> {
            Map<Point, Integer> kinds = new HashMap<>();
            placed.forEach(one -> IntStream.range(0, spots.props().size()).filter(i -> look(spots.props().get(i)).equals(look(one.prop()))).findFirst()
                    .ifPresent(i -> kinds.put(new Point(one.at().getX(), one.at().getZ()), spots.mixed().orElseThrow().kind(i))));
            kinds.forEach((at, kind) -> kinds.forEach((other, same) -> assertTrue(at.equals(other) || !kind.equals(same) || CityBuilder.reach(at, other) > 2 * spots.apart(), "two of a kind at " + at + " and " + other)));
        }));
    }

    @Test
    void treesLeaveWindowsAndWallsAlone() {
        List<Integer> trees = new ArrayList<>();
        List<Integer> byTheAvenue = new ArrayList<>();
        celestial.furnished.forEach((city, placed) -> {
            Set<Point> windows = city.lots().stream().flatMap(lot -> celestial.wear.treeRoom().orElseThrow().windows().getOrDefault(lot.template(), List.of()).stream().map(at -> lot.inWorld(at.x(), at.z()))).collect(Collectors.toSet());
            Set<Point> built = city.lots().stream().flatMap(lot -> celestial.templates.get(lot.template()).solid().values().stream().flatMap(Set::stream).map(at -> lot.inWorld(at.x(), at.z()))).collect(Collectors.toSet());
            List<Placed> grown = placed.stream().filter(one -> celestial.wear.trees().stream().anyMatch(tree -> tree.dead().equals(one.prop().dead()))).toList();
            trees.add(grown.size());
            byTheAvenue.add((int) grown.stream().filter(tree -> KingdomLayout.Rect.between(at(tree), at(tree)).inflate(BY_THE_AVENUE).cells().anyMatch(next -> city.ground().kind(next.x(), next.z()) == Kind.AVENUE)).count());
            grown.forEach(tree -> {
                Point trunk = at(tree);
                assertTrue(windows.stream().noneMatch(window -> SpotPlanner.isInTheLight(window, trunk, 3)), "a tree before a window at " + trunk);
                assertTrue(columns(tree, Prop::rebuilt).noneMatch(built::contains), "a crown in a wall at " + trunk);
            });
        });
        System.out.println("beds " + celestial.furnished.values().stream().mapToInt(placed -> (int) placed.stream().filter(one -> celestial.wear.beds().contains(one.prop()) || celestial.wear.smallBeds().contains(one.prop())).count()).summaryStatistics());
        System.out.println("trees " + trees.stream().mapToInt(count -> count).summaryStatistics());
        System.out.println("trees by the avenue " + byTheAvenue.stream().mapToInt(count -> count).summaryStatistics());
        assertTrue(trees.stream().allMatch(count -> count >= FEWEST_TREES), trees.toString());
        assertTrue(byTheAvenue.stream().allMatch(count -> count > 0), byTheAvenue.toString());
    }

    private static Point at(Placed one) {
        return new Point(one.at().getX(), one.at().getZ());
    }

    private static Stream<Point> columns(Placed one, Function<Prop, List<Part>> stage) {
        return cells(one, stage).map(at -> new Point(at.getX(), at.getZ()));
    }

    private static Stream<BlockPos> cells(Placed one, Function<Prop, List<Part>> stage) {
        return stage.apply(one.prop()).stream().map(part -> one.at().offset(part.pos().rotate(KingdomStructure.rotation(one.turns()))));
    }

    @Test
    void twoPeopleCanWalkSideBySideToEveryCelestialDoor() {
        celestial.furnished.forEach((city, placed) -> {
            Set<Point> before = wide(city, Set.of());
            STAGES.forEach(stage -> {
                Set<Point> after = wide(city, standing(placed, stage));
                city.doors().forEach(door -> assertEquals(isNear(door, before), isNear(door, after), () -> "no way two wide to the door at " + door + ", " + placed.stream()
                        .filter(one -> CityBuilder.reach(new Point(one.at().getX(), one.at().getZ()), door) < 9).map(StreetWearTest::name).toList()));
            });
        });
    }

    private static boolean isNear(Point door, Set<Point> squares) {
        return new KingdomLayout.Rect(door.x() - 1, door.z() - 1, door.x(), door.z()).inflate(1).cells().anyMatch(squares::contains);
    }

    private static Set<Point> wide(KingdomLayout city, Set<Point> closed) {
        KingdomGround ground = city.ground();
        Set<Point> reached = new HashSet<>();
        ArrayDeque<Point> next = new ArrayDeque<>();
        Predicate<Point> open = at -> {
            List<Point> square = List.of(at, new Point(at.x() + 1, at.z()), new Point(at.x(), at.z() + 1), new Point(at.x() + 1, at.z() + 1));
            return square.stream().allMatch(one -> ground.walkable(one.x(), one.z()) && !closed.contains(one) && Math.abs(ground.level(one.x(), one.z()) - ground.level(at.x(), at.z())) <= 1);
        };
        Point start = city.doors().get(0);
        new KingdomLayout.Rect(start.x() - 1, start.z() - 1, start.x(), start.z()).inflate(2).cells().filter(open).filter(reached::add).forEach(next::add);
        while (!next.isEmpty()) {
            Point here = next.poll();
            IntStream.range(0, 4).mapToObj(side -> here.step(side, 1)).filter(at -> Math.abs(ground.level(at.x(), at.z()) - ground.level(here.x(), here.z())) <= 1 && open.test(at) && reached.add(at)).forEach(next::add);
        }
        return reached;
    }

    @Test
    void celestialThingsKeepOutOfEachOther() {
        celestial.furnished.forEach((city, placed) -> {
            KingdomGround ground = city.ground();
            Set<Point> lamps = city.lamps().stream().map(KingdomLayout.Lamp::at).collect(Collectors.toSet());
            Set<Point> landings = city.fixtures().stream().filter(fixture -> fixture.landing().isPresent()).flatMap(fixture -> fixture.rect().cells()).collect(Collectors.toSet());
            STAGES.forEach(stage -> {
                Map<BlockPos, Placed> owner = new HashMap<>();
                for (Placed one : placed) {
                    cells(one, stage).forEach(cell -> {
                        Placed other = owner.put(cell, one);
                        assertTrue(other == null, () -> name(one) + " and " + name(other) + " share " + cell);
                        Point at = new Point(cell.getX(), cell.getZ());
                        assertFalse(lamps.contains(at) || landings.contains(at), () -> name(one) + " stands in a lamp or a landing at " + cell);
                        if (cell.getY() - one.at().getY() < 4) {
                            assertFalse(KEPT_CLEAR.contains(ground.kind(at.x(), at.z())), () -> name(one) + " on " + ground.kind(at.x(), at.z()));
                        }
                        if (cell.getY() == one.at().getY()) {
                            assertEquals(one.at().getY(), ground.level(at.x(), at.z()), () -> name(one) + " floats or sinks at " + cell);
                            assertFalse(ground.kind(at.x(), at.z()) == Kind.QUAY && CityGlow.beside(at).anyMatch(next -> ground.kind(next.x(), next.z()) == Kind.WATER), () -> name(one) + " stands in the kerb at " + cell);
                        }
                    });
                }
            });
        });
    }

    @Test
    void celestialThingsAreForLookingAtOnly() {
        Set<Block> kept = Set.of(Blocks.BARREL, Blocks.COMPOSTER, Blocks.CAULDRON, Blocks.WATER_CAULDRON, Blocks.LAVA_CAULDRON, Blocks.LECTERN, Blocks.LOOM, Blocks.SMOKER, Blocks.BLAST_FURNACE, Blocks.STONECUTTER,
                Blocks.GRINDSTONE, Blocks.SMITHING_TABLE, Blocks.FLETCHING_TABLE, Blocks.CARTOGRAPHY_TABLE, Blocks.BREWING_STAND, Blocks.BELL,
                Blocks.CAMPFIRE, Blocks.SOUL_CAMPFIRE, Blocks.MAGMA_BLOCK, Blocks.FIRE, Blocks.SWEET_BERRY_BUSH, Blocks.WITHER_ROSE, Blocks.CACTUS, Blocks.POINTED_DRIPSTONE, Blocks.POWDER_SNOW, Blocks.LAVA);
        celestial.furnished.values().stream().flatMap(List::stream).map(Placed::prop).distinct().forEach(prop -> STAGES.stream().flatMap(stage -> stage.apply(prop).stream())
                .forEach(part -> assertFalse(kept.contains(part.block().getBlock()), part.toString())));
        celestial.wear.sites().stream().flatMap(spots -> spots.props().stream()).forEach(prop -> assertTrue(!prop.dead().isEmpty() && !prop.revived().isEmpty() && !prop.dead().equals(prop.rebuilt())));
        assertEquals(2, celestial.wear.sites().stream().map(WearSet.Spots::props).filter(props -> props.stream().anyMatch(StreetWearTest::takesCrates)).filter(props -> props.size() == 4).count());
    }
}
