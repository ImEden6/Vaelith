package com.mervyn.vaelith.worldgen.kingdom;

import com.mervyn.vaelith.worldgen.kingdom.CitySettings.BuildingEntry;
import com.mervyn.vaelith.worldgen.kingdom.CitySettings.DistrictEntry;
import com.mervyn.vaelith.worldgen.kingdom.KingdomGround.Kind;
import com.mervyn.vaelith.worldgen.kingdom.KingdomGround.Trait;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Fire;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Fixture;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Lot;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Point;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Rect;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Wall;
import com.mervyn.vaelith.worldgen.kingdom.KingdomPlanner.Template;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Deque;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.LongStream;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class KingdomPlannerTest {

    static final List<String> CITIES = List.of("dominion", "celestial");
    static final int SEEDS = 100;
    private static final int DRAWN = 4;
    private static final int LONGEST_WALK = 200;
    private static final int SURFACE_MARGIN = 12;
    private static final int DEAD_LAMPS_APART = 20;
    private static final int BY_THE_FOUNTAIN = 6;
    private static final int ABOVE_THE_VOID = 5;
    private static final Map<String, Integer> LAND_NEEDED = Map.of("dominion", 37, "celestial", 44);
    private static final Map<String, Integer> LOWEST = Map.of("dominion", -10, "celestial", -15);

    private static final Map<String, CitySettings> SETTINGS = CITIES.stream().collect(Collectors.toMap(name -> name, CityCodecTest::city));
    private static final Map<String, Map<ResourceLocation, Template>> TEMPLATES = SETTINGS.entrySet().stream().collect(Collectors.toMap(Map.Entry::getKey, city -> templates(city.getValue())));
    private static final Map<String, List<KingdomLayout>> PLANS = new ConcurrentHashMap<>();

    interface Check {
        void of(KingdomLayout city, String ctx);
    }

    static KingdomLayout plan(String city, long seed) {
        return KingdomPlanner.plan(SETTINGS.get(city), TEMPLATES.get(city), seed).orElseThrow(() -> new AssertionError("no plan for " + city + " " + seed));
    }

    static List<KingdomLayout> plans(String city) {
        return PLANS.computeIfAbsent(city, name -> LongStream.range(0, SEEDS).mapToObj(seed -> plan(name, seed)).toList());
    }

    static void everyPlan(Check check) {
        CITIES.forEach(name -> everyPlan(name, check));
    }

    private static void everyPlan(String name, Check check) {
        for (int seed = 0; seed < SEEDS; seed++) {
            check.of(plans(name).get(seed), name + " seed " + seed);
        }
    }

    private static void everyOldLampPlan(Check check) {
        CitySettings settings = CityCodecTest.cityWithout("celestial", "lamps");
        for (int seed = 0; seed < SEEDS; seed++) {
            check.of(KingdomPlanner.plan(settings, TEMPLATES.get("celestial"), seed).orElseThrow(), "celestial seed " + seed);
        }
    }

    static Map<ResourceLocation, Template> templates(CitySettings city) {
        Map<ResourceLocation, Template> templates = new HashMap<>();
        Set<ResourceLocation> walkedThrough = city.walkedThrough().collect(Collectors.toSet());
        city.templates().forEach(id -> {
            Template saved = saved(id);
            templates.put(id, walkedThrough.contains(id) ? saved : new Template(saved.sizeX(), saved.sizeY(), saved.sizeZ(), List.of()));
        });
        return templates;
    }

    private static Template saved(ResourceLocation id) {
        try {
            return CityCodecTest.template(id);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    static List<Lot> buildings(KingdomLayout city) {
        return Stream.concat(Stream.of(city.landmark()), city.lots().stream()).toList();
    }

    private static List<Rect> plots(KingdomLayout city) {
        return Stream.concat(buildings(city).stream().map(Lot::rect), Stream.of(city.hutPlot().rect())).toList();
    }

    static Point doorstep(KingdomLayout city, Lot lot) {
        CitySettings settings = SETTINGS.get(name(city));
        Template size = TEMPLATES.get(name(city)).get(lot.template());
        int door = Stream.of(settings.homes().stream(), Stream.of(settings.cornerHomes().east(), settings.cornerHomes().west()), settings.districts().stream().flatMap(DistrictEntry::buildings))
                .flatMap(entries -> entries).filter(entry -> entry.template().equals(lot.template())).findFirst().map(entry -> entry.doorAt(size)).orElse(size.sizeX() / 2);
        return lot.inWorld(door, size.sizeZ());
    }

    private static String name(KingdomLayout city) {
        return CITIES.stream().filter(name -> SETTINGS.get(name).landmark().equals(city.landmark().template())).findFirst().orElseThrow();
    }

    private static Point hutDoor(KingdomLayout city) {
        Rect rect = city.hutPlot().rect();
        Point middle = new Point((rect.minX() + rect.maxX()) / 2, (rect.minZ() + rect.maxZ()) / 2);
        for (int far = 0; ; far++) {
            Point at = middle.step(city.hutPlot().turns(), far);
            if (!rect.contains(at.x(), at.z())) {
                return at;
            }
        }
    }

    private static Map<Point, Integer> walk(KingdomGround ground, Point from) {
        Map<Point, Integer> far = new HashMap<>(Map.of(from, 0));
        Deque<Point> open = new ArrayDeque<>(far.keySet());
        while (!open.isEmpty()) {
            Point here = open.poll();
            for (int side = 0; side < 4; side++) {
                Point next = here.step(side, 1);
                if (!far.containsKey(next) && ground.walkable(next.x(), next.z()) && Math.abs(ground.level(next.x(), next.z()) - ground.level(here.x(), here.z())) <= 1) {
                    far.put(next, far.get(here) + 1);
                    open.add(next);
                }
            }
        }
        return far;
    }

    private static Stream<Point> cells(Rect rect) {
        return IntStream.rangeClosed(rect.minX(), rect.maxX()).boxed().flatMap(x -> IntStream.rangeClosed(rect.minZ(), rect.maxZ()).mapToObj(z -> new Point(x, z)));
    }

    @Test
    void everythingIsReachedOnFoot() {
        Map<String, Integer> longest = new TreeMap<>();
        everyPlan((city, ctx) -> {
            Map<Point, Integer> far = walk(city.ground(), doorstep(city, city.landmark()));
            List<Point> goals = new ArrayList<>(city.lots().stream().map(lot -> doorstep(city, lot)).toList());
            goals.add(hutDoor(city));
            goals.add(city.portal().at());
            goals.add(city.portal().tunnelEnd());
            goals.forEach(goal -> assertTrue(far.containsKey(goal), ctx + " can't reach " + goal));
            longest.merge(name(city), goals.stream().mapToInt(far::get).max().orElseThrow(), Math::max);
            CitySettings settings = SETTINGS.get(name(city));
            city.lots().stream().filter(lot -> lot.template().equals(settings.altarCourt())).map(lot -> lot.inWorld(5, 8))
                    .forEach(before -> assertTrue(far.containsKey(before), ctx + " can't reach the altar at " + before));
            Set<Point> steps = cells(city.ground().area()).filter(at -> city.ground().kind(at.x(), at.z()) == Kind.STEPS).collect(Collectors.toSet());
            steps.forEach(step -> assertTrue(far.containsKey(step), ctx + " has stairs that lead nowhere at " + step));
        });
        System.out.println("longest walk " + longest);
        assertTrue(longest.values().stream().allMatch(walk -> walk <= LONGEST_WALK), longest.toString());
    }

    @Test
    void everyQuarterHasItsHeroOrItsCourt() {
        everyPlan((city, ctx) -> {
            CitySettings settings = SETTINGS.get(name(city));
            assertEquals(settings.districts().size(), city.districts().size(), ctx);
            for (KingdomLayout.District district : city.districts()) {
                Optional<ResourceLocation> hero = settings.districts().stream().filter(entry -> entry.name().equals(district.name())).findFirst().orElseThrow().hero().map(BuildingEntry::template);
                List<ResourceLocation> here = city.lots().stream().filter(lot -> lot.district() == district.index()).map(Lot::template).toList();
                assertEquals(1, here.stream().filter(hero.orElse(settings.altarCourt())::equals).count(), ctx + " " + district.label() + " has " + here);
                assertTrue(here.size() >= 3, ctx + " " + district.label() + " only has " + here);
            }
            Rect plot = city.hutPlot().rect();
            assertEquals(settings.hutPlot().width() * settings.hutPlot().depth(), plot.sizeX() * plot.sizeZ(), ctx);
            assertTrue(cells(plot).allMatch(at -> city.ground().kind(at.x(), at.z()) == Kind.PLOT && city.ground().level(at.x(), at.z()) == city.hutPlot().level()), ctx);
        });
    }

    @Test
    void noNeighboursAreAlike() {
        everyPlan((city, ctx) -> {
            for (Lot lot : city.lots()) {
                assertTrue(city.lots().stream().noneMatch(other -> other != lot && other.template().equals(lot.template()) && other.turns() == lot.turns() && other.rect().inflate(1).intersects(lot.rect())),
                        ctx + " has a twin beside " + lot);
            }
        });
    }

    @Test
    void levelsOnlyChangeOnStairs() {
        everyPlan((city, ctx) -> {
            KingdomGround ground = city.ground();
            cells(ground.area()).filter(at -> ground.kind(at.x(), at.z()).is(Trait.WALKABLE)).forEach(at -> {
                if (ground.kind(at.x(), at.z()) == Kind.STEPS) {
                    assertTrue(ground.stairFacing(at.x(), at.z()).isPresent(), ctx + " has a step without a way up at " + at);
                }
                for (int side = 0; side < 4; side++) {
                    Point next = at.step(side, 1);
                    int up = ground.level(next.x(), next.z()) - ground.level(at.x(), at.z());
                    if (ground.kind(next.x(), next.z()).is(Trait.WALKABLE) && up > 0) {
                        assertTrue(up == 1 && ground.kind(at.x(), at.z()) == Kind.STEPS, ctx + " rises by " + up + " from " + at + " " + ground.kind(at.x(), at.z()) + " to " + next + " " + ground.kind(next.x(), next.z()));
                    }
                }
            });
        });
    }

    @Test
    void buildingsStandInsideAndUnderTheCeiling() {
        everyPlan((city, ctx) -> {
            Rect area = new Rect(-KingdomPlanner.MAX_EXTENT, -KingdomPlanner.MAX_EXTENT, KingdomPlanner.MAX_EXTENT, KingdomPlanner.MAX_EXTENT);
            KingdomGround ground = city.ground();
            assertTrue(cells(area).allMatch(at -> city.cavern().inside(at.x(), at.z()) == (ground.kind(at.x(), at.z()) != Kind.ROCK)), ctx + " has ground outside the cavern");
            assertTrue(city.cavern().extent() <= KingdomPlanner.MAX_EXTENT, ctx + " reaches " + city.cavern().extent());
            for (Lot lot : buildings(city)) {
                Template size = TEMPLATES.get(name(city)).get(lot.template());
                int room = cells(lot.rect()).mapToInt(at -> city.cavern().ceiling(at.x(), at.z())).min().orElseThrow() - lot.level() - size.sizeY();
                assertTrue(room >= (lot.district() == KingdomGround.LANDMARK ? 3 : 2), ctx + " leaves " + room + " over " + lot);
                assertEquals(size.sizeX(), (lot.turns() & 1) == 0 ? lot.rect().sizeX() : lot.rect().sizeZ(), ctx);
                assertTrue(cells(lot.rect()).allMatch(at -> area.contains(at.x(), at.z()) && ground.level(at.x(), at.z()) == lot.level() && ground.quarter(at.x(), at.z()) == lot.district()), ctx + " " + lot);
            }
            List<Rect> plots = plots(city);
            for (int i = 0; i < plots.size(); i++) {
                for (int j = i + 1; j < plots.size(); j++) {
                    assertFalse(plots.get(i).intersects(plots.get(j)), ctx + " " + plots.get(i) + " and " + plots.get(j) + " overlap");
                }
            }
        });
    }

    @Test
    void fixturesHaveRoom() {
        Map<String, Integer> tight = new TreeMap<>();
        everyPlan((city, ctx) -> {
            for (Fixture fixture : city.fixtures()) {
                Template size = TEMPLATES.get(name(city)).get(fixture.template());
                assertEquals(size.sizeX() * size.sizeZ(), fixture.rect().sizeX() * fixture.rect().sizeZ(), ctx);
                assertTrue(cells(fixture.rect()).allMatch(at -> city.ground().area().contains(at.x(), at.z())), ctx + " " + fixture);
                assertTrue(plots(city).stream().noneMatch(fixture.rect()::intersects), ctx + " " + fixture + " stands in a building");
                int room = cells(fixture.rect()).filter(at -> city.cavern().inside(at.x(), at.z())).mapToInt(at -> city.cavern().ceiling(at.x(), at.z())).min().orElseThrow() - fixture.level() - size.sizeY();
                tight.merge(name(city) + " " + fixture.template().getPath(), room, Math::min);
            }
        });
        everyPlan((city, ctx) -> city.walls().forEach(wall -> tight.merge("wall", cells(wall.rect()).mapToInt(at -> city.cavern().ceiling(at.x(), at.z())).min().orElseThrow() - wall.level() - wall.height(), Math::min)));
        System.out.println("least room over fixtures " + tight);
    }

    @Test
    void theDominionHasNoBareGroundInsideItsWall() {
        everyPlan("dominion", (city, ctx) -> {
            KingdomGround ground = city.ground();
            Set<Point> outside = new HashSet<>();
            Deque<Point> open = new ArrayDeque<>();
            cells(ground.area()).filter(at -> ground.kind(at.x(), at.z()) == Kind.ROCK).forEach(open::add);
            while (!open.isEmpty()) {
                Point here = open.poll();
                for (int side = 0; side < 4; side++) {
                    Point next = here.step(side, 1);
                    if (ground.kind(next.x(), next.z()) == Kind.BARE && outside.add(next)) {
                        open.add(next);
                    }
                }
            }
            cells(ground.area()).filter(at -> ground.kind(at.x(), at.z()) == Kind.BARE)
                    .forEach(at -> assertTrue(outside.contains(at), ctx + " has bare ground at " + at));
            assertTrue(cells(ground.area()).noneMatch(at -> ground.kind(at.x(), at.z()) == Kind.STREET && IntStream.range(0, 4).mapToObj(side -> at.step(side, 1))
                    .anyMatch(next -> ground.kind(next.x(), next.z()) == Kind.BARE)), ctx + " has a street that isn't behind the wall");
        });
    }

    @Test
    void theTownWallIsWhole() {
        everyPlan("dominion", (city, ctx) -> {
            List<Rect> stone = Stream.concat(city.walls().stream().map(Wall::rect), city.fixtures().stream().map(Fixture::rect)).toList();
            KingdomGround ground = city.ground();
            cells(ground.area()).filter(at -> ground.kind(at.x(), at.z()) == Kind.WALL)
                    .forEach(at -> assertTrue(stone.stream().anyMatch(rect -> rect.contains(at.x(), at.z())) || ground.level(at.x(), at.z()) == city.portal().level(), ctx + " has no wall on " + at));
            for (Wall wall : city.walls()) {
                cells(wall.rect()).forEach(at -> assertEquals(Kind.WALL, ground.kind(at.x(), at.z()), ctx + " " + at + " in " + wall.rect()));
                assertTrue(wall.buttresses().stream().allMatch(post -> !wall.rect().contains(post.at().x(), post.at().z())
                        && wall.rect().contains(post.at().step(post.side() + 2, 1).x(), post.at().step(post.side() + 2, 1).z())), ctx);
                assertTrue(wall.fires().stream().allMatch(fire -> wall.rect().contains(fire.at().step(fire.side() + 2, 1).x(), fire.at().step(fire.side() + 2, 1).z())), ctx);
            }
            List<Point> burning = Stream.concat(city.brackets().stream(), city.walls().stream().flatMap(wall -> wall.fires().stream())).filter(Fire::lit).map(Fire::at).toList();
            assertTrue(burning.size() > 20, ctx + " has " + burning.size() + " fires");
        });
    }

    @Test
    void theArrivalIsLitInADeadCity() {
        everyPlan("dominion", (city, ctx) -> {
            KingdomLayout south = city.turned(-city.portal().side());
            Fixture gate = south.fixtures().stream().filter(fixture -> fixture.turns() == 0 && fixture.template().getPath().equals("kingdom/gatehouse")).findFirst().orElseThrow();
            assertTrue(gate.lit(), ctx + " has a dark gate");
            for (int way : new int[]{-1, 1}) {
                Fire nearest = south.walls().stream().filter(wall -> wall.outward() == 0).flatMap(wall -> wall.fires().stream()).filter(fire -> fire.side() == 0 && way * fire.at().x() > 0)
                        .min(Comparator.comparingInt(fire -> Math.abs(fire.at().x()))).orElseThrow(() -> new AssertionError(ctx + " has no fire beside the gate"));
                assertTrue(nearest.lit(), ctx + " has no fire burning at " + nearest.at());
            }
        });
    }

    @Test
    void highWallsStayShort() {
        everyPlan((city, ctx) -> {
            KingdomGround ground = city.ground();
            cells(ground.area()).filter(at -> ground.kind(at.x(), at.z()) == Kind.HIGH_WALL).forEach(at -> IntStream.of(0, 3).forEach(side ->
                    assertFalse(IntStream.rangeClosed(0, 7).mapToObj(far -> at.step(side, far)).allMatch(next -> ground.kind(next.x(), next.z()) == Kind.HIGH_WALL), ctx + " at " + at)));
        });
    }

    @Test
    void waterHasNoOpenSide() {
        everyPlan((city, ctx) -> {
            KingdomGround ground = city.ground();
            cells(ground.area()).filter(at -> ground.kind(at.x(), at.z()).is(Trait.WET)).forEach(at -> {
                Kind kind = ground.kind(at.x(), at.z());
                int surface = kind == Kind.POOL ? ground.level(at.x(), at.z()) : city.waterLevel().orElseThrow();
                for (int side = 0; side < 4; side++) {
                    Point next = at.step(side, 1);
                    Kind other = ground.kind(next.x(), next.z());
                    assertTrue(other == Kind.ROCK || other == kind && ground.level(next.x(), next.z()) == ground.level(at.x(), at.z()) || !other.is(Trait.WET) && ground.level(next.x(), next.z()) >= surface,
                            ctx + " spills from " + at + " to " + next + " " + other);
                }
            });
        });
    }

    @Test
    void propsStandWhereTheyBelong() {
        everyPlan((city, ctx) -> {
            KingdomGround ground = city.ground();
            List<Point> doors = buildings(city).stream().map(lot -> doorstep(city, lot)).toList();
            Set<Point> taken = new HashSet<>();
            Stream.of(city.lamps().stream().map(KingdomLayout.Lamp::at), city.trees().stream(), city.statues().stream().map(KingdomLayout.Statue::at)).flatMap(props -> props).forEach(at -> {
                assertTrue(taken.add(at), ctx + " has two things on " + at);
                assertTrue(ground.blocked(at.x(), at.z()), ctx + " walks through " + at);
                assertFalse(ground.kind(at.x(), at.z()).is(Trait.SOLID) || ground.kind(at.x(), at.z()) == Kind.STEPS, ctx + " " + at);
                assertTrue(doors.stream().allMatch(door -> CityBuilder.reach(door, at) >= 1), ctx + " blocks a door at " + at);
            });
            city.lamps().forEach(lamp -> assertTrue(doors.stream().allMatch(door -> CityBuilder.reach(door, lamp.at()) >= 2), ctx + " has a lamp in front of a door at " + lamp));
            assertTrue(city.lamps().stream().anyMatch(lamp -> !lamp.lit()), ctx);
            city.market().stalls().forEach(stall -> {
                assertTrue(cells(stall.rect()).allMatch(at -> city.market().square().contains(at.x(), at.z()) && ground.blocked(at.x(), at.z()) && !taken.contains(at)), ctx + " " + stall);
            });
        });
        everyPlan((city, ctx) -> assertEquals(3, city.market().stalls().size(), ctx));
    }

    @Test
    void lampsStayOutOfTheWayIntoGatesAndCourts() {
        everyPlan((city, ctx) -> {
            CitySettings settings = SETTINGS.get(name(city));
            List<Rect> open = new ArrayList<>(city.lots().stream().filter(lot -> lot.template().equals(settings.altarCourt())).map(lot -> inFront(lot.rect(), lot.turns())).toList());
            if (settings.layout() instanceof BastionConfig bastion) {
                city.fixtures().stream().filter(fixture -> fixture.template().equals(bastion.wall().gate()))
                        .forEach(gate -> Stream.of(gate.turns(), gate.turns() + 2).map(side -> inFront(gate.rect(), side)).forEach(open::add));
            }
            Set<Point> byTheFountain = fountain(city).map(rect -> rect.inflate(2)).stream().flatMap(rect -> cells(rect).filter(at -> (at.x() == rect.minX() || at.x() == rect.maxX()) && (at.z() == rect.minZ() || at.z() == rect.maxZ()))).collect(Collectors.toSet());
            city.lamps().stream().filter(lamp -> !byTheFountain.contains(lamp.at())).forEach(lamp -> assertTrue(open.stream().noneMatch(strip -> strip.contains(lamp.at().x(), lamp.at().z())), ctx + " has a lamp in the way at " + lamp));
        });
    }

    @Test
    void deadLampsHaveNoDeadNeighbour() {
        everyOldLampPlan((city, ctx) -> {
            List<Point> dead = city.lamps().stream().filter(lamp -> !lamp.lit()).map(KingdomLayout.Lamp::at).toList();
            for (Point lamp : dead) {
                Set<Point> near = near(city.ground(), lamp, DEAD_LAMPS_APART - 1);
                assertTrue(dead.stream().noneMatch(other -> !other.equals(lamp) && IntStream.range(0, 4).anyMatch(side -> near.contains(other.step(side, 1)))), ctx + " has two dead lamps in a row at " + lamp);
            }
        });
    }

    static Set<Point> near(KingdomGround ground, Point from, int far) {
        Set<Point> seen = new HashSet<>(Set.of(from));
        List<Point> edge = List.of(from);
        for (int i = 0; i < far; i++) {
            edge = edge.stream().flatMap(here -> IntStream.range(0, 4).mapToObj(side -> here.step(side, 1))
                    .filter(next -> ground.walkable(next.x(), next.z()) && Math.abs(ground.level(next.x(), next.z()) - ground.level(here.x(), here.z())) <= 1)).filter(seen::add).toList();
        }
        return seen;
    }

    @Test
    void lampsLeaveTheWayOpen() {
        everyPlan((city, ctx) -> {
            KingdomGround ground = city.ground();
            city.lamps().stream().map(KingdomLayout.Lamp::at).filter(at -> ground.kind(at.x(), at.z()).is(Trait.WALKABLE)).forEach(at -> {
                for (int side = 0; side < 2; side++) {
                    int one = clear(ground, endOfRow(ground, at, side), side);
                    int other = clear(ground, endOfRow(ground, at, side + 2), side + 2);
                    assertTrue(Math.max(one, other) >= Mth.clamp(one + other, 2, 3), ctx + " leaves " + one + " and " + other + " beside the lamp at " + at);
                }
            });
        });
    }

    private static Point endOfRow(KingdomGround ground, Point at, int side) {
        Point next = at.step(side, 1);
        return ground.kind(next.x(), next.z()).is(Trait.WALKABLE) && ground.blocked(next.x(), next.z()) ? endOfRow(ground, next, side) : at;
    }

    private static int clear(KingdomGround ground, Point from, int side) {
        return (int) IntStream.rangeClosed(1, 3).mapToObj(far -> from.step(side, far)).takeWhile(at -> ground.walkable(at.x(), at.z())).count();
    }

    @Test
    void waysAreWideEnough() {
        everyPlan((city, ctx) -> {
            KingdomGround ground = city.ground();
            ResourceLocation court = SETTINGS.get(name(city)).altarCourt();
            Set<Point> roads = reachedBy(ground, city.portal().at(), 3);
            Set<Point> paths = reachedBy(ground, city.portal().at(), 2);
            assertTrue(roads.contains(doorstep(city, city.landmark())), ctx + " has no road to its landmark");
            for (Lot lot : city.lots()) {
                Point door = doorstep(city, lot);
                assertTrue(cells(new Rect(door.x(), door.z(), door.x(), door.z()).inflate(3)).anyMatch(lot.template().equals(court) ? roads::contains : paths::contains), ctx + " has no way to " + lot);
            }
        });
    }

    private static Set<Point> reachedBy(KingdomGround ground, Point from, int width) {
        Set<Point> corners = new HashSet<>();
        Deque<Point> open = new ArrayDeque<>();
        cells(new Rect(from.x() - width + 1, from.z() - width + 1, from.x(), from.z())).filter(at -> hasRoom(ground, at, width)).forEach(at -> {
            corners.add(at);
            open.add(at);
        });
        while (!open.isEmpty()) {
            Point here = open.poll();
            for (int side = 0; side < 4; side++) {
                Point next = here.step(side, 1);
                if (!corners.contains(next) && hasRoom(ground, next, width)) {
                    corners.add(next);
                    open.add(next);
                }
            }
        }
        return corners.stream().flatMap(at -> cells(square(at, width))).collect(Collectors.toSet());
    }

    private static Rect square(Point corner, int width) {
        return new Rect(corner.x(), corner.z(), corner.x() + width - 1, corner.z() + width - 1);
    }

    private static boolean hasRoom(KingdomGround ground, Point corner, int width) {
        int lowest = Integer.MAX_VALUE;
        int highest = Integer.MIN_VALUE;
        for (int x = corner.x(); x < corner.x() + width; x++) {
            for (int z = corner.z(); z < corner.z() + width; z++) {
                if (!ground.walkable(x, z)) {
                    return false;
                }
                lowest = Math.min(lowest, ground.level(x, z));
                highest = Math.max(highest, ground.level(x, z));
            }
        }
        return highest - lowest < width;
    }

    @Test
    void stallsLeaveTheMarketOpen() {
        everyPlan((city, ctx) -> {
            KingdomGround ground = city.ground();
            ResourceLocation court = SETTINGS.get(name(city)).altarCourt();
            for (KingdomLayout.Stall stall : city.market().stalls()) {
                cells(stall.rect()).filter(at -> !stall.rect().contains(at.step(stall.turns(), 1).x(), at.step(stall.turns(), 1).z()))
                        .forEach(at -> assertEquals(3, clear(ground, at, stall.turns()), ctx + " is too narrow in front of " + stall));
                assertTrue(cells(stall.rect().inflate(3)).noneMatch(at -> Set.of(Kind.POOL, Kind.AVENUE).contains(ground.kind(at.x(), at.z()))), ctx + " " + stall);
                assertTrue(city.lots().stream().filter(lot -> lot.template().equals(court)).noneMatch(lot -> lot.rect().intersects(stall.rect().inflate(3))), ctx + " has a stall too close to an altar");
            }
        });
    }

    @Test
    void theMiddleOfTheDeadMarketCanBeSeen() {
        everyPlan("dominion", (city, ctx) -> {
            Rect fountain = fountain(city).orElseThrow();
            assertTrue(city.lamps().stream().anyMatch(lamp -> lamp.lit() && fountain.inflate(BY_THE_FOUNTAIN).contains(lamp.at().x(), lamp.at().z())), ctx + " is dark");
        });
    }

    @Test
    void lampsLeadUpToTheLandmark() {
        everyOldLampPlan((city, ctx) -> {
            KingdomLayout south = city.turned(-city.landmark().turns());
            Rect hall = south.landmark().rect();
            Map<Integer, Set<Integer>> pairs = south.lamps().stream().filter(lamp -> lamp.lit() && Math.abs(lamp.at().x()) <= 7 && lamp.at().z() > hall.maxZ() && lamp.at().z() <= hall.maxZ() + 12)
                    .collect(Collectors.groupingBy(lamp -> lamp.at().z(), Collectors.mapping(lamp -> lamp.at().x(), Collectors.toSet())));
            assertEquals(2, pairs.size(), ctx + " " + pairs);
            pairs.values().forEach(pair -> assertTrue(pair.size() == 2 && pair.stream().mapToInt(x -> x).sum() == 0, ctx + " " + pairs));
        });
        everyPlan("dominion", (city, ctx) -> {
            KingdomLayout south = city.turned(-city.landmark().turns());
            int foot = south.market().square().minZ() - 2;
            assertEquals(Set.of(-5, 5), south.lamps().stream().filter(lamp -> lamp.at().z() == foot && Math.abs(lamp.at().x()) <= 7).map(lamp -> lamp.at().x()).collect(Collectors.toSet()), ctx + " has no lamps at the steps");
            List<Integer> avenue = south.lamps().stream().filter(lamp -> lamp.lit() && Math.abs(lamp.at().x()) <= 8).sorted(Comparator.comparingInt(lamp -> lamp.at().z())).map(lamp -> Integer.signum(lamp.at().x())).toList();
            assertTrue(avenue.size() > 3 && avenue.contains(-1) && avenue.contains(1), ctx + " burns on one side only " + avenue);
            assertTrue(cells(new Rect(-5, south.landmark().rect().maxZ() + 1, 5, south.market().square().minZ() - 1)).allMatch(at -> Set.of(Kind.AVENUE, Kind.BRIDGE, Kind.STEPS, Kind.STREET).contains(south.ground().kind(at.x(), at.z()))), ctx);
        });
    }

    private static Optional<Rect> fountain(KingdomLayout city) {
        return city.fixtures().stream().filter(fixture -> fixture.template().getPath().equals("kingdom/market_fountain")).map(Fixture::rect).findFirst();
    }

    private static Rect inFront(Rect rect, int side) {
        int deep = (side & 1) == 0 ? rect.sizeZ() : rect.sizeX();
        Point by = new Point(0, 0).step(side, deep);
        return new Rect(rect.minX() + by.x(), rect.minZ() + by.z(), rect.maxX() + by.x(), rect.maxZ() + by.z());
    }

    @Test
    void everyRoadBelongsToTheLandmark() {
        Set<Kind> roads = Set.of(Kind.AVENUE, Kind.BRIDGE, Kind.GATE);
        everyPlan((city, ctx) -> cells(city.ground().area()).filter(at -> roads.contains(city.ground().kind(at.x(), at.z())))
                .forEach(at -> assertEquals(KingdomGround.LANDMARK, city.ground().quarter(at.x(), at.z()), ctx + " " + at)));
    }

    @Test
    void theSameSeedGivesTheSamePlan() {
        for (String name : CITIES) {
            for (int seed = 0; seed < SEEDS; seed += 5) {
                assertEquals(plans(name).get(seed), plan(name, seed), name + " seed " + seed);
            }
            assertEquals(SEEDS, plans(name).stream().map(KingdomLayout::lots).distinct().count(), name);
        }
    }

    @Test
    void citiesFaceEveryWay() {
        for (String name : CITIES) {
            assertEquals(Set.of(0, 1, 2, 3), plans(name).stream().map(city -> city.landmark().turns()).collect(Collectors.toSet()));
            KingdomLayout city = plans(name).get(0);
            KingdomLayout again = city;
            for (int i = 0; i < 4; i++) {
                again = again.turned(1);
                Map<Point, Integer> far = walk(again.ground(), doorstep(again, again.landmark()));
                for (Lot lot : again.lots()) {
                    assertTrue(far.containsKey(doorstep(again, lot)), name + " " + lot);
                }
            }
            assertEquals(city, again);
        }
    }

    @Test
    void theLandNeededIsWhatWasMeasured() {
        for (String name : CITIES) {
            int lowest = plans(name).stream().mapToInt(city -> city.ground().lowest()).min().orElseThrow();
            assertEquals(LOWEST.get(name), lowest, name);
            int needed = plans(name).stream().mapToInt(city -> ABOVE_THE_VOID + KingdomCavern.FOUNDATION - 64 - city.ground().lowest() + city.cavern().top() + SURFACE_MARGIN).max().orElseThrow();
            System.out.println(name + " needs land at " + needed + ", lowest " + lowest + ", highest " + plans(name).stream().mapToInt(city -> city.ground().highest()).max().orElseThrow());
            assertTrue(needed <= LAND_NEEDED.get(name), name + " needs land at " + needed);
        }
    }

    private enum Share {
        BUILT(Kind.BUILDING, Kind.WALL, Kind.GATE, Kind.HIGH_WALL, Kind.LOW_WALL, Kind.INFILL),
        PAVED(Kind.AVENUE, Kind.STREET, Kind.PLAZA, Kind.BRIDGE, Kind.COURT, Kind.QUAY, Kind.STEPS, Kind.PARAPET, Kind.PATH, Kind.ARCADE, Kind.PORTAL),
        PLANTED(Kind.GARDEN, Kind.GRAVE),
        WET(Kind.WATER, Kind.POOL, Kind.CHASM),
        BARE(Kind.BARE);

        private final Set<Kind> kinds;

        Share(Kind... kinds) {
            this.kinds = Set.copyOf(Arrays.asList(kinds));
        }
    }

    @Test
    void citiesAreAsDenseAsTheDrawnOnes() {
        for (String name : CITIES) {
            Map<Share, List<Double>> shares = new EnumMap<>(Share.class);
            for (KingdomLayout city : plans(name)) {
                List<Kind> kinds = cells(city.ground().area()).map(at -> city.ground().kind(at.x(), at.z())).filter(kind -> kind != Kind.ROCK).toList();
                for (Share share : Share.values()) {
                    shares.computeIfAbsent(share, key -> new ArrayList<>()).add(100.0 * kinds.stream().filter(share.kinds::contains).count() / kinds.size());
                }
            }
            shares.forEach((share, values) -> System.out.println(name + " " + share + " " + summary(values)));
            List<Double> lots = plans(name).stream().map(city -> city.lots().size() + 2.0).toList();
            System.out.println(name + " lots " + summary(lots));
            Map<String, Double> names = new TreeMap<>(plans(name).stream().flatMap(city -> city.lots().stream()).collect(Collectors.groupingBy(lot -> lot.template().getPath(), Collectors.summingDouble(lot -> 1.0 / SEEDS))));
            System.out.println(name + " " + names);
            assertTrue(mean(lots) > (name.equals("dominion") ? 44 : 31), name + " has " + mean(lots) + " lots");
        }
    }

    private static double mean(List<Double> values) {
        return values.stream().mapToDouble(value -> value).average().orElseThrow();
    }

    private static String summary(List<Double> values) {
        return "min %.1f mean %.1f max %.1f".formatted(values.stream().min(Double::compare).orElseThrow(), mean(values), values.stream().max(Double::compare).orElseThrow());
    }

    @Test
    void drawPlans() throws IOException {
        Path folder = Path.of("build", "kingdom-plans");
        Files.createDirectories(folder);
        for (String name : CITIES) {
            for (int seed = 1; seed <= DRAWN; seed++) {
                KingdomLayout city = plans(name).get(seed);
                KingdomLayoutRenderer.write(city.turned(-city.landmark().turns() & 3), SETTINGS.get(name), folder.resolve(name + "_" + seed + ".png"));
                Files.writeString(folder.resolve(name + "_" + seed + ".txt"), city.describe());
            }
        }
    }
}
