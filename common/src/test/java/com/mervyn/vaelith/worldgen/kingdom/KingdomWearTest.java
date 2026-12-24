package com.mervyn.vaelith.worldgen.kingdom;

import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Junction;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Lot;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Point;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Rect;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Road;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.RoadKind;
import com.mervyn.vaelith.worldgen.kingdom.KingdomWear.Kind;
import com.mervyn.vaelith.worldgen.kingdom.KingdomWear.RoadWear;
import com.mervyn.vaelith.worldgen.kingdom.KingdomWear.Site;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.function.LongFunction;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class KingdomWearTest {

    private static final int SEEDS = 100;
    private static final int ROADSIDES = 3;
    private static final int LITTER = 2;

    private record City(String name, LongFunction<KingdomLayout> plan) {
    }

    private interface Check {
        void of(KingdomLayout layout, KingdomWear wear, String ctx);
    }

    private static final List<City> CITIES = List.of(new City("dominion", KingdomPlannerTest::plan), new City("celestial", FolkTest::planCelestial));

    private static KingdomWear wear(KingdomLayout layout) {
        return KingdomWear.plan(layout, ROADSIDES, LITTER);
    }

    private static void everyCity(Check check) {
        for (City city : CITIES) {
            for (long seed = 0; seed < SEEDS; seed++) {
                KingdomLayout layout = city.plan().apply(seed);
                check.of(layout, wear(layout), city.name() + " seed " + seed);
            }
        }
    }

    @Test
    void someStreetLampsAreOutButNeverTwoInARow() {
        everyCity((layout, wear, ctx) -> {
            for (Road road : layout.roads()) {
                RoadWear age = wear.roads().get(road.id());
                String at = ctx + " " + road.label();
                if (road.kind() != RoadKind.STREET) {
                    assertEquals(new RoadWear(road.lamps(), List.of(), List.of(), 0), age, at);
                    continue;
                }
                assertTrue(age.lamps().containsAll(age.dead()) && age.dead().containsAll(age.fallen()), at + " " + age);
                for (int i = 1; i < age.lamps().size(); i++) {
                    assertFalse(age.dead().contains(age.lamps().get(i - 1)) && age.dead().contains(age.lamps().get(i)), at + " has two dead lamps in a row at " + age.lamps().get(i));
                }
            }
            assertTrue(wear.roads().stream().anyMatch(age -> !age.dead().isEmpty()), ctx + " has every lamp lit");
            assertTrue(wear.roads().stream().anyMatch(age -> !age.fallen().isEmpty()), ctx + " has every lamp standing");
            assertEquals(wear.roads().stream().mapToInt(age -> age.fallen().size()).sum(), wear.sites().stream().filter(site -> site.kind() == Kind.FALLEN_LAMP).count(), ctx);
        });
    }

    @Test
    void propsKeepOutOfTheWay() {
        everyCity((layout, wear, ctx) -> {
            List<Lot> buildings = new ArrayList<>(layout.lots());
            buildings.add(layout.landmark());
            List<Rect> waysIn = layout.lots().stream().map(lot -> wayIn(layout, lot)).toList();
            assertTrue(waysIn.stream().allMatch(way -> way.sizeX() > 1 && way.sizeZ() > 1), ctx + " has a door facing away from its road");
            for (Site site : wear.sites()) {
                String at = ctx + " " + site;
                assertTrue(wear.sites().stream().noneMatch(other -> other != site && other.rect().intersects(site.rect())), at + " lies on another");
                switch (site.kind()) {
                    case ROADSIDE -> {
                        assertTrue(layout.roads().stream().noneMatch(road -> road.rect().inflate(1).intersects(site.rect())), at + " is on a road");
                        assertTrue(buildings.stream().noneMatch(lot -> lot.rect().inflate(2).intersects(site.rect())), at + " leans on a building");
                        assertTrue(waysIn.stream().noneMatch(site.rect()::intersects), at + " stands in front of a door");
                    }
                    case LITTER -> {
                        assertTrue(layout.roads().stream().flatMap(road -> road.lamps().stream()).noneMatch(lamp -> site.rect().contains(lamp.x(), lamp.z())), at + " is on a lamp");
                        assertTrue(layout.junctions().stream().map(Junction::rect).noneMatch(site.rect()::intersects), at + " is on a crossing");
                        assertTrue(isInAStreet(layout, site.rect()), at + " is off the street");
                    }
                    case FALLEN_LAMP -> assertTrue(isInAStreet(layout, site.rect()), at + " is off the street");
                }
            }
        });
    }

    @Test
    void frayedEndsHoldNoLampAndNoDoor() {
        int[] frayed = {0};
        everyCity((layout, wear, ctx) -> {
            for (Road road : layout.roads()) {
                RoadWear age = wear.roads().get(road.id());
                if (age.fray() == 0) {
                    assertEquals(road.lamps(), age.lamps(), ctx + " " + road.label() + " lost a lamp");
                    continue;
                }
                frayed[0]++;
                String at = ctx + " " + road.label() + " frays by " + age.fray();
                assertTrue(age.lamps().stream().allMatch(lamp -> fromEnd(road, lamp) >= age.fray()), at + " with a lamp in it");
                assertTrue(layout.lots().stream().filter(lot -> lot.road() == road.id()).allMatch(lot -> fromEnd(road, middle(lot.rect())) >= age.fray() + 2), at + " in front of a door");
                assertTrue(layout.junctions().stream().filter(j -> j.through() == road.id() || j.branch() == road.id()).map(Junction::rect)
                        .allMatch(r -> Math.min(fromEnd(road, new Point(r.minX(), r.minZ())), fromEnd(road, new Point(r.maxX(), r.maxZ()))) >= age.fray()), at + " into a crossing");
            }
        });
        assertTrue(frayed[0] > SEEDS, "only " + frayed[0] + " frayed streets");
    }

    @Test
    void sameWearForSameSeedAndTheLayoutStays() {
        for (City city : CITIES) {
            for (long seed = 0; seed < SEEDS; seed++) {
                KingdomLayout layout = city.plan().apply(seed);
                assertEquals(wear(layout), wear(layout), city.name() + " seed " + seed);
                assertEquals(city.plan().apply(seed), layout, city.name() + " seed " + seed);
            }
        }
    }

    private static boolean isInAStreet(KingdomLayout layout, Rect rect) {
        return layout.roads().stream().filter(road -> road.kind() == RoadKind.STREET).map(Road::rect)
                .anyMatch(road -> road.contains(rect.minX(), rect.minZ()) && road.contains(rect.maxX(), rect.maxZ()));
    }

    private static Rect wayIn(KingdomLayout layout, Lot lot) {
        Rect r = lot.rect();
        Rect road = layout.roads().stream().filter(other -> other.id() == lot.road()).findFirst().orElseThrow().rect();
        Point door = middle(r);
        return switch (lot.doorFacing()) {
            case 'S' -> new Rect(door.x() - 1, r.maxZ(), door.x() + 1, road.minZ());
            case 'W' -> new Rect(road.maxX(), door.z() - 1, r.minX(), door.z() + 1);
            case 'N' -> new Rect(door.x() - 1, road.maxZ(), door.x() + 1, r.minZ());
            default -> new Rect(r.maxX(), door.z() - 1, road.minX(), door.z() + 1);
        };
    }

    private static Point middle(Rect r) {
        return new Point((r.minX() + r.maxX()) / 2, (r.minZ() + r.maxZ()) / 2);
    }

    private static int fromEnd(Road road, Point p) {
        Rect r = road.rect();
        int out = road.alongX() ? r.minX() + r.maxX() : r.minZ() + r.maxZ();
        int low = road.alongX() ? p.x() - r.minX() : p.z() - r.minZ();
        int high = road.alongX() ? r.maxX() - p.x() : r.maxZ() - p.z();
        return out > 0 ? high : low;
    }
}
