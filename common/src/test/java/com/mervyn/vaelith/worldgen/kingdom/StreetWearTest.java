package com.mervyn.vaelith.worldgen.kingdom;

import com.google.gson.JsonObject;
import com.mervyn.vaelith.folk.FolkLife;
import com.mervyn.vaelith.worldgen.kingdom.Dressing.Look;
import com.mervyn.vaelith.worldgen.kingdom.Dressing.Rubble;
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
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Function;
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

    private static WearSet wear;
    private static Map<ResourceLocation, Template> templates;
    private static Map<KingdomLayout, List<Placed>> furnished;

    @BeforeAll
    static void start() {
        CityWorld.start();
        JsonObject structure = FolkCity.json("/data/vaelith/worldgen/structure/dominion_kingdom.json");
        wear = WearSet.CODEC.parse(JsonOps.INSTANCE, structure.get("wear")).getOrThrow();
        templates = CityCodecTest.city("dominion").templates().distinct().collect(Collectors.toMap(Function.identity(), id -> Template.of(CityWorld.template(id), wear.heights())));
        furnished = KingdomPlannerTest.plans("dominion").stream().collect(Collectors.toMap(Function.identity(), city -> KingdomPlanner.furnish(city, templates, wear, List.of(heaps(city)))));
    }

    private static Map<Lot, Look> heaps(KingdomLayout city) {
        return IntStream.range(0, city.lots().size()).filter(i -> i % 3 == 0).boxed()
                .collect(Collectors.toMap(city.lots()::get, i -> new Look(List.of(), List.of(new Rubble(new Point(i % 2 * 4, BEFORE_A_HOME), i % wear.rubble().size())))));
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
        furnished.forEach((city, placed) -> {
            Set<BlockPos> anchors = new HashSet<>();
            placed.forEach(one -> assertTrue(anchors.add(one.at()), () -> "two things at " + one.at() + ", " + placed.stream().filter(other -> other.at().equals(one.at())).map(StreetWearTest::name).toList()));
            assertEquals(placed, KingdomPlanner.furnish(city, templates, wear, List.of(heaps(city))));
        });
    }

    @Test
    void doorsStayFreeAndInReach() {
        furnished.forEach((city, placed) -> {
            Set<Point> closed = closed(placed);
            KingdomGround ground = city.ground();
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
        });
    }

    private static Set<Point> reached(KingdomLayout city, Set<Point> closed) {
        return reached(city, city.doors().getFirst(), closed);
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
        Set<List<Part>> looks = sites().map(StreetWearTest::look).collect(Collectors.toSet());
        furnished.forEach((city, placed) -> {
            KingdomGround ground = city.ground();
            for (Function<Prop, List<Part>> stage : STAGES) {
                Set<Point> closed = standing(placed, stage);
                placed.stream().filter(one -> ground.kind(one.at().getX(), one.at().getZ()) == KingdomGround.Kind.STREET && looks.contains(look(one.prop()))).forEach(one -> {
                    Set<Point> own = below(one, stage).collect(Collectors.toSet());
                    own.forEach(at -> IntStream.rangeClosed(1, 2).mapToObj(far -> at.step(one.turns(), far)).filter(front -> !own.contains(front))
                            .forEach(front -> assertTrue(!closed.contains(front) && !ground.kind(front.x(), front.z()).is(KingdomGround.Trait.SOLID), () -> name(one) + " leaves no way at " + front + ", " + placed.stream().filter(other -> below(other, stage).anyMatch(front::equals)).map(StreetWearTest::name).toList() + ground.kind(front.x(), front.z()))));
                });
            }
        });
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
        Map<Integer, Integer> made = new TreeMap<>();
        Set<Integer> turns = new HashSet<>();
        for (KingdomLayout city : furnished.keySet()) {
            for (WearSet.Span span : wear.spans()) {
                Map<Point, Lot> solid = new HashMap<>();
                city.lots().forEach(lot -> templates.get(lot.template()).solid().get(span.height()).forEach(at -> solid.put(lot.inWorld(at.x(), at.z()), lot)));
                for (Placed one : SpanPlanner.plan(city, templates, List.of(span), Set.of())) {
                    made.merge(span.height(), 1, Integer::sum);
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
                    assertTrue(last + 1 <= 2 * span.deadEnds() || one.prop().dead().stream().noneMatch(part -> part.pos().getZ() == middle && part.pos().getY() >= 4), "a dead span is whole");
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
        FolkCity.json("/data/vaelith/tags/block/weathered.json").getAsJsonArray("values").forEach(block -> worn.add(ResourceLocation.parse(block.getAsString())));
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
        Map<String, List<Integer>> counts = new TreeMap<>();
        furnished.forEach((city, placed) -> IntStream.range(0, wear.sites().size()).forEach(i -> {
            Set<List<Part>> looks = wear.sites().get(i).props().stream().map(StreetWearTest::look).collect(Collectors.toSet());
            counts.computeIfAbsent(i + " " + wear.sites().get(i).where() + " " + wear.sites().get(i).size(), key -> new ArrayList<>())
                    .add((int) placed.stream().filter(one -> looks.contains(look(one.prop()))).count());
        }));
        counts.forEach((kind, found) -> System.out.println(kind + " " + found.stream().mapToInt(count -> count).summaryStatistics()));
        assertTrue(counts.values().stream().allMatch(found -> found.stream().mapToInt(count -> count).sum() > 0), counts.toString());
    }
}
