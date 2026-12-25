package com.mervyn.vaelith.worldgen.kingdom;

import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Fixture;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Lot;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Point;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Rect;
import org.junit.jupiter.api.Test;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HandMadeCityTest {

    private static final Map<Lot, Integer> DOORS = Map.of(HandMadeCity.PALACE, 17, HandMadeCity.GABLED, 5, HandMadeCity.EAVES, 9,
            HandMadeCity.RESIDENTIAL_COURT, 5, HandMadeCity.TALL, 5, HandMadeCity.GARRISON_COURT, 5);

    @Test
    void everyDoorIsReachedInAllFourTurns() {
        List<Lot> lots = HandMadeCity.LAYOUT.lots();
        for (int turns = 0; turns < 4; turns++) {
            KingdomLayout city = HandMadeCity.LAYOUT.turned(turns);
            Set<Point> reached = walk(city.ground(), doorstep(city.landmark(), DOORS.get(HandMadeCity.PALACE)));
            for (int i = 0; i < lots.size(); i++) {
                Lot lot = city.lots().get(i);
                Point step = doorstep(lot, DOORS.get(lots.get(i)));
                assertTrue(reached.contains(step), lot + " is cut off after " + turns + " turns, its doorstep is " + step);
                assertEquals(lot.level(), city.ground().level(step.x(), step.z()));
            }
            assertTrue(reached.contains(city.portal().at()));
            assertTrue(reached.contains(city.portal().tunnelEnd()));
            assertTrue(reached.contains(new Point(city.hutPlot().rect().minX(), city.hutPlot().rect().minZ())));
        }
    }

    @Test
    void whatWasTurnedStaysOnItsGround() {
        for (int turns = 0; turns < 4; turns++) {
            KingdomLayout city = HandMadeCity.LAYOUT.turned(turns);
            KingdomGround ground = city.ground();
            city.lamps().forEach(lamp -> assertTrue(ground.blocked(lamp.at().x(), lamp.at().z())));
            city.trees().forEach(tree -> assertEquals(KingdomGround.Kind.GARDEN, ground.kind(tree.x(), tree.z())));
            city.walls().forEach(wall -> assertEquals(KingdomGround.Kind.WALL, ground.kind(wall.rect().minX(), wall.rect().minZ())));
            for (Fixture arch : city.fixtures()) {
                assertTrue(ground.blocked(arch.rect().minX(), arch.rect().minZ()) && ground.blocked(arch.rect().maxX(), arch.rect().maxZ()));
            }
            assertEquals(HandMadeCity.LAYOUT, city.turned(4 - turns));
        }
    }

    @Test
    void theCavernTurnsWithTheCity() {
        KingdomCavern cavern = HandMadeCity.LAYOUT.cavern().hollowed(new Rect(-4, 80, 4, 110), 30);
        for (int turns = 0; turns < 4; turns++) {
            KingdomCavern turned = cavern.turned(turns);
            for (int x = -115; x <= 115; x += 5) {
                for (int z = -115; z <= 115; z += 5) {
                    Point at = new Point(x, z).turned(turns);
                    assertEquals(cavern.inside(x, z), turned.inside(at.x(), at.z()));
                    assertEquals(cavern.ceiling(x, z), turned.ceiling(at.x(), at.z()));
                    assertEquals(cavern.rim(x, z, -3), turned.rim(at.x(), at.z(), -3));
                    assertEquals(cavern.outsideDistance(x, z), turned.outsideDistance(at.x(), at.z()));
                }
            }
            Rect hall = HandMadeCity.PALACE.rect().turned(turns);
            assertTrue(turned.ceiling(hall.minX(), hall.minZ()) >= 51);
            assertEquals(turned.hollowed(hall, 60), cavern.hollowed(HandMadeCity.PALACE.rect(), 60).turned(turns));
        }
    }

    private static Point doorstep(Lot lot, int door) {
        int depth = (lot.turns() & 1) == 0 ? lot.rect().sizeZ() : lot.rect().sizeX();
        return lot.inWorld(door, depth);
    }

    private static Set<Point> walk(KingdomGround ground, Point from) {
        Set<Point> reached = new HashSet<>(Set.of(from));
        Deque<Point> open = new ArrayDeque<>(reached);
        while (!open.isEmpty()) {
            Point here = open.poll();
            for (int side = 0; side < 4; side++) {
                Point next = here.step(side, 1);
                if (ground.walkable(next.x(), next.z()) && Math.abs(ground.level(next.x(), next.z()) - ground.level(here.x(), here.z())) <= 1 && reached.add(next)) {
                    open.add(next);
                }
            }
        }
        return reached;
    }
}
