package com.mervyn.vaelith.worldgen.kingdom;

import com.mervyn.vaelith.worldgen.kingdom.KingdomGround.Trait;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Lamp;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Point;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Rect;
import com.mervyn.vaelith.worldgen.kingdom.KingdomWear.Kind;
import com.mervyn.vaelith.worldgen.kingdom.KingdomWear.Site;
import org.junit.jupiter.api.Test;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class KingdomWearTest {

    private static final Map<Kind, Integer> CHOICES = Map.of(Kind.ROADSIDE, 3, Kind.FALLEN_LAMP, 1, Kind.LITTER, 2, Kind.BED, 3, Kind.SMALL_BED, 2, Kind.TREE, 3);
    private static final Map<Kind, Integer> WITHOUT_GARDENS = Map.of(Kind.ROADSIDE, 3, Kind.FALLEN_LAMP, 1, Kind.LITTER, 2, Kind.BED, 0, Kind.SMALL_BED, 0, Kind.TREE, 0);

    private static final Set<KingdomGround.Kind> HEAP_BACKS = Set.of(KingdomGround.Kind.WALL, KingdomGround.Kind.HIGH_WALL, KingdomGround.Kind.LOW_WALL,
            KingdomGround.Kind.INFILL, KingdomGround.Kind.PARAPET);

    private static final Map<KingdomLayout, KingdomWear> WEAR = KingdomPlannerTest.CITIES.stream().map(KingdomPlannerTest::plans).flatMap(Collection::stream)
            .collect(Collectors.toMap(city -> city, city -> KingdomWear.plan(city, CHOICES)));

    private static Rect rect(Site site) {
        int wide = switch (site.kind()) {
            case ROADSIDE, BED -> KingdomWear.WIDE;
            case FALLEN_LAMP -> KingdomWear.FALLEN_LONG;
            case LITTER -> KingdomWear.LITTER_LONG;
            case SMALL_BED -> KingdomWear.SMALL_BED;
            case TREE -> 1;
        };
        int deep = switch (site.kind()) {
            case ROADSIDE -> KingdomWear.DEEP;
            case LITTER -> KingdomWear.LITTER_DEEP;
            case BED -> KingdomWear.BED_DEEP;
            case FALLEN_LAMP -> KingdomWear.FALLEN_DEEP;
            case SMALL_BED -> KingdomWear.SMALL_BED;
            case TREE -> 1;
        };
        Point far = new Point(wide - 1, deep - 1).turned(site.turns());
        return Rect.between(site.at(), new Point(site.at().x() + far.x(), site.at().z() + far.z()));
    }

    private static Stream<Point> cells(Rect rect) {
        return IntStream.rangeClosed(rect.minX(), rect.maxX()).boxed().flatMap(x -> IntStream.rangeClosed(rect.minZ(), rect.maxZ()).mapToObj(z -> new Point(x, z)));
    }

    @Test
    void propsStandOnTheRightGround() {
        KingdomPlannerTest.everyPlan((city, ctx) -> {
            KingdomGround ground = city.ground();
            for (Site site : WEAR.get(city).sites()) {
                Set<KingdomGround.Kind> kinds = switch (site.kind()) {
                    case ROADSIDE -> Set.of(KingdomGround.Kind.COURT, KingdomGround.Kind.GARDEN);
                    case FALLEN_LAMP, LITTER -> Set.of(KingdomGround.Kind.STREET);
                    case BED, SMALL_BED -> Set.of(KingdomGround.Kind.GARDEN);
                    case TREE -> Set.of(KingdomGround.Kind.GARDEN, KingdomGround.Kind.PLAZA);
                };
                Rect covered = site.kind() == Kind.ROADSIDE ? rect(site).inflate(1) : rect(site);
                cells(covered).forEach(at -> {
                    assertTrue(kinds.contains(ground.kind(at.x(), at.z())), ctx + " " + site + " covers " + ground.kind(at.x(), at.z()));
                    assertEquals(site.level(), ground.level(at.x(), at.z()), ctx + " " + site);
                    assertEquals(site.kind() == Kind.TREE, ground.blocked(at.x(), at.z()), ctx + " " + site + " at " + at);
                });
                assertTrue(site.pick() >= 0 && site.pick() < CHOICES.get(site.kind()), ctx + " " + site);
                assertEquals(ground.quarter(site.at().x(), site.at().z()), site.district(), ctx);
            }
        });
    }

    @Test
    void nothingLiesOnSomethingElse() {
        KingdomPlannerTest.everyPlan((city, ctx) -> {
            List<Rect> all = WEAR.get(city).sites().stream().map(KingdomWearTest::rect).toList();
            for (int i = 0; i < all.size(); i++) {
                for (int j = i + 1; j < all.size(); j++) {
                    assertFalse(all.get(i).intersects(all.get(j)), ctx + " " + all.get(i) + " and " + all.get(j));
                }
            }
        });
    }

    @Test
    void streetsStayOpen() {
        KingdomPlannerTest.everyPlan((city, ctx) -> {
            List<Rect> litter = WEAR.get(city).sites().stream().filter(site -> site.kind() == Kind.LITTER || site.kind() == Kind.FALLEN_LAMP).map(KingdomWearTest::rect).toList();
            for (KingdomLayout.Lot lot : KingdomPlannerTest.buildings(city)) {
                Point door = KingdomPlannerTest.doorstep(city, lot);
                assertTrue(litter.stream().noneMatch(rect -> rect.contains(door.x(), door.z())), ctx + " has something in front of the door at " + door);
            }
            Set<Point> open = cells(city.ground().area()).filter(at -> city.ground().walkable(at.x(), at.z()) && litter.stream().noneMatch(rect -> rect.contains(at.x(), at.z()))).collect(Collectors.toSet());
            Point from = KingdomPlannerTest.doorstep(city, city.landmark());
            Set<Point> reached = new HashSet<>(Set.of(from));
            ArrayDeque<Point> next = new ArrayDeque<>(reached);
            while (!next.isEmpty()) {
                Point here = next.poll();
                IntStream.range(0, 4).mapToObj(side -> here.step(side, 1))
                        .filter(at -> open.contains(at) && Math.abs(city.ground().level(at.x(), at.z()) - city.ground().level(here.x(), here.z())) <= 1 && reached.add(at)).forEach(next::add);
            }
            city.lots().forEach(lot -> assertTrue(reached.contains(KingdomPlannerTest.doorstep(city, lot)), ctx + " cuts off " + lot));
        });
    }

    @Test
    void litterLiesAgainstAWallNearALampAndFallenLampsLeaveAGap() {
        KingdomPlannerTest.everyPlan((city, ctx) -> WEAR.get(city).sites().forEach(site -> {
            Rect near = rect(site).inflate(6);
            if (site.kind() == Kind.LITTER) {
                assertTrue(city.lamps().stream().filter(Lamp::lit).anyMatch(lamp -> near.contains(lamp.at().x(), lamp.at().z())), ctx + " " + site);
                Rect heap = rect(site);
                cells(heap).map(at -> at.step(site.turns() + 2, 1)).filter(at -> !heap.contains(at.x(), at.z()))
                        .forEach(at -> assertTrue(HEAP_BACKS.contains(city.ground().kind(at.x(), at.z())), ctx + " " + site + " has " + city.ground().kind(at.x(), at.z()) + " behind it"));
                cells(heap).flatMap(at -> IntStream.rangeClosed(1, 3).mapToObj(far -> at.step(site.turns(), far))).filter(at -> !heap.contains(at.x(), at.z()))
                        .forEach(at -> assertTrue(city.ground().walkable(at.x(), at.z()), ctx + " " + site + " blocks the street"));
            }
            if (site.kind() == Kind.FALLEN_LAMP) {
                assertTrue(city.lamps().stream().noneMatch(lamp -> near.contains(lamp.at().x(), lamp.at().z())), ctx + " " + site);
                Point behind = site.at().step(site.turns() + 2, 1);
                assertFalse(city.ground().kind(behind.x(), behind.z()).is(Trait.WALKABLE), ctx + " " + site);
            }
        }));
    }

    @Test
    void everyCityLooksWorn() {
        for (String name : KingdomPlannerTest.CITIES) {
            Map<Kind, List<Long>> counts = new TreeMap<>();
            for (KingdomLayout city : KingdomPlannerTest.plans(name)) {
                for (Kind kind : Kind.values()) {
                    counts.computeIfAbsent(kind, key -> new ArrayList<>()).add(WEAR.get(city).sites().stream().filter(site -> site.kind() == kind).count());
                }
            }
            counts.forEach((kind, found) -> System.out.println(name + " " + kind + " " + found.stream().mapToLong(count -> count).summaryStatistics()));
            assertTrue(counts.entrySet().stream().allMatch(entry -> entry.getValue().stream().mapToLong(count -> count).sum() > 0), name + " " + counts);
        }
    }

    @Test
    void theSameCityWearsTheSameAndGardensWaitForTheirPlants() {
        for (String name : KingdomPlannerTest.CITIES) {
            for (KingdomLayout city : KingdomPlannerTest.plans(name).subList(0, 10)) {
                KingdomWear wear = KingdomWear.plan(city, CHOICES);
                assertEquals(WEAR.get(city), wear, name);
                assertEquals(wear.sites().stream().filter(site -> site.kind() != Kind.BED && site.kind() != Kind.SMALL_BED && site.kind() != Kind.TREE).toList(), KingdomWear.plan(city, WITHOUT_GARDENS).sites(), name);
                assertEquals(city.trees(), wear.sites().stream().filter(site -> site.kind() == Kind.TREE).map(Site::at).toList(), name);
            }
        }
    }
}
