package com.mervyn.vaelith.worldgen.kingdom;

import com.mervyn.vaelith.worldgen.kingdom.KingdomGround.Kind;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Point;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Rect;
import org.junit.jupiter.api.Test;

import java.util.OptionalInt;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class KingdomGroundTest {

    private static final Rect AREA = new Rect(-9, -4, 12, 7);

    @Test
    void everyKindAndLevelSurvivesASave() {
        for (long seed = 0; seed < 20; seed++) {
            KingdomGround ground = scattered(seed);
            assertEquals(ground, KingdomGround.load(ground.save()));
        }
        assertEquals(HandMadeCity.LAYOUT.ground(), KingdomGround.load(HandMadeCity.LAYOUT.ground().save()));
        assertNotEquals(scattered(1), scattered(2));
    }

    @Test
    void aCropKeepsItsCellsAndIsRockOutside() {
        KingdomGround ground = scattered(3);
        Rect part = new Rect(-12, 0, 2, 9);
        KingdomGround crop = ground.crop(part);
        assertEquals(part, crop.area());
        for (int x = -14; x <= 14; x++) {
            for (int z = -6; z <= 11; z++) {
                if (part.contains(x, z)) {
                    assertSameCell(ground, x, z, crop, new Point(x, z));
                } else {
                    assertEquals(Kind.ROCK, crop.kind(x, z));
                }
            }
        }
    }

    @Test
    void aTurnMovesEveryCellWithItsPoint() {
        KingdomGround ground = scattered(4);
        for (int turns = 0; turns < 4; turns++) {
            KingdomGround turned = ground.turned(turns);
            for (int x = AREA.minX(); x <= AREA.maxX(); x++) {
                for (int z = AREA.minZ(); z <= AREA.maxZ(); z++) {
                    assertSameCell(ground, x, z, turned, new Point(x, z).turned(turns));
                }
            }
            assertEquals(ground, turned.turned(4 - turns));
            assertEquals(ground.lowest(), turned.lowest());
            assertEquals(ground.highest(), turned.highest());
        }
        assertEquals(ground, ground.turned(1).turned(1).turned(1).turned(1));
        assertEquals(ground.turned(3), ground.turned(1).turned(2));
    }

    @Test
    void rockCountsForNoLevel() {
        KingdomGround.Draft draft = new KingdomGround.Draft(AREA);
        draft.set(0, 0, Kind.STREET, -3, 0);
        draft.set(1, 0, Kind.CHASM, -16, 0);
        draft.set(2, 0, Kind.ROCK, 40, 0);
        assertEquals(-16, draft.build().lowest());
        assertEquals(-3, draft.build().highest());
        assertEquals(new Rect(0, 0, 1, 0), draft.build().bounds(0));
    }

    @Test
    void somethingInTheWayStopsPeople() {
        KingdomGround.Draft draft = new KingdomGround.Draft(AREA).paint(new Rect(0, 0, 3, 3), Kind.STREET, 0, 0).block(1, 1);
        KingdomGround ground = draft.build();
        assertTrue(ground.walkable(0, 1));
        assertFalse(ground.walkable(1, 1));
        assertFalse(ground.walkable(4, 1));
        draft.block(0, 1);
        assertTrue(ground.walkable(0, 1), "a built ground changed with its draft");
    }

    @Test
    void stairsFaceTheWayUp() {
        KingdomGround ground = new KingdomGround.Draft(AREA).paint(new Rect(0, 0, 2, 0), Kind.PLAZA, 0, 0)
                .paint(new Rect(0, 1, 2, 1), Kind.STEPS, -1, 0).paint(new Rect(0, 2, 2, 2), Kind.STEPS, -2, 0).paint(new Rect(0, 3, 2, 3), Kind.STREET, -2, 0).build();
        for (int turns = 0; turns < 4; turns++) {
            KingdomGround turned = ground.turned(turns);
            for (int z = 1; z <= 2; z++) {
                Point step = new Point(1, z).turned(turns);
                assertEquals(OptionalInt.of(2 + turns & 3), turned.stairFacing(step.x(), step.z()));
            }
        }
        assertEquals(OptionalInt.empty(), ground.stairFacing(1, 3));
    }

    private static void assertSameCell(KingdomGround ground, int x, int z, KingdomGround other, Point at) {
        assertEquals(ground.kind(x, z), other.kind(at.x(), at.z()));
        assertEquals(ground.level(x, z), other.level(at.x(), at.z()));
        assertEquals(ground.quarter(x, z), other.quarter(at.x(), at.z()));
        assertEquals(ground.walkable(x, z), other.walkable(at.x(), at.z()));
        assertEquals(ground.blocked(x, z), other.blocked(at.x(), at.z()));
    }

    private static KingdomGround scattered(long seed) {
        Random random = new Random(seed);
        KingdomGround.Draft draft = new KingdomGround.Draft(AREA);
        for (int x = AREA.minX(); x <= AREA.maxX(); x++) {
            for (int z = AREA.minZ(); z <= AREA.maxZ(); z++) {
                draft.set(x, z, Kind.values()[random.nextInt(Kind.values().length)], random.nextInt(60) - 40, random.nextInt(5) - 1);
                if (random.nextInt(4) == 0) {
                    draft.block(x, z);
                }
            }
        }
        return draft.build();
    }
}
