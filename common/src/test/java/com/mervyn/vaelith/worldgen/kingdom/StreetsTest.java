package com.mervyn.vaelith.worldgen.kingdom;

import com.google.gson.JsonParser;
import com.mervyn.vaelith.folk.Streets;
import com.mervyn.vaelith.folk.Streets.Stop;
import com.mervyn.vaelith.folk.Trip;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Lot;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Rect;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Road;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StreetsTest {

    static final RoadSet LIT = RoadSet.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString("{\"plaza\": {\"inner_lamps\": true}}")).getOrThrow();
    private static final int LATEST_START = 400;
    private static final int WORK_SLOT = 9500;
    private static final int PLAZA_SLOT = 3500;

    @Test
    void everyDoorReachesThePlazaAndTheArchiveInTime() {
        for (long seed = 0; seed < 400; seed++) {
            RandomSource random = RandomSource.create(seed * 31 + 7);
            KingdomLayout layout = KingdomPlanner.plan(RandomSource.create(seed), new KingdomPlanner.Input(92 + random.nextInt(21),
                    26 + random.nextInt(13), 3 + random.nextInt(2), KingdomPlannerTest.LANDMARK, KingdomPlannerTest.DISTRICTS, RoadSet.DEFAULT));
            Streets streets = streets(layout);
            Rect plaza = layout.plaza();
            Stop archive = layout.lots().stream().filter(l -> l.template() == KingdomPlannerTest.ARCHIVE.id()).findFirst().map(StreetsTest::stop).orElseThrow();
            for (Lot lot : layout.lots()) {
                String ctx = "seed " + seed + " lot " + lot.rect();
                assertTrue(ticks(streets.trip(stop(lot), nearSide(plaza, lot)), ctx) < PLAZA_SLOT / 2, ctx + " too far from the plaza");
                assertTrue(ticks(streets.trip(stop(lot), archive), ctx) < WORK_SLOT / 2, ctx + " too far from the archive");
            }
        }
    }

    @Test
    void walksRoundWhatIsInTheWay() {
        Streets streets = new Streets(new BoundingBox(0, 0, 0, 20, 0, 4), 5);
        streets.set(new BoundingBox(0, 0, 0, 20, 0, 4), true);
        streets.set(new BoundingBox(10, 0, 0, 10, 0, 3), false);
        List<BlockPos> route = streets.route(new BlockPos(0, 5, 2), new BlockPos(20, 5, 2));
        assertEquals(new BlockPos(0, 5, 2), route.getFirst());
        assertEquals(new BlockPos(20, 5, 2), route.getLast());
        assertTrue(route.contains(new BlockPos(10, 5, 4)));
        streets.set(new BoundingBox(10, 0, 4, 10, 0, 4), false);
        assertTrue(streets.route(new BlockPos(0, 5, 2), new BlockPos(20, 5, 2)).isEmpty());
    }

    @Test
    void staysInsideForTheSameBuilding() {
        Streets streets = new Streets(new BoundingBox(0, 0, 0, 9, 0, 9), 0);
        BlockPos door = new BlockPos(4, 0, 4);
        Trip trip = streets.trip(new Stop(new BlockPos(1, 0, 1), door), new Stop(new BlockPos(1, 0, 3), door));
        assertEquals(2.0, trip.length());
    }

    @Test
    void clockPositionFollowsTheTrip() {
        Trip trip = new Trip(List.of(new BlockPos(0, 0, 0), new BlockPos(6, 0, 0), new BlockPos(6, 0, 6), new BlockPos(6, 0, 12)));
        assertEquals(0, trip.reachedAfter(0));
        assertEquals(1, trip.reachedAfter(60));
        assertEquals(3, trip.reachedAfter(trip.ticks()));
        assertEquals(3, trip.reachedAfter(100000));
        assertEquals(1, trip.ahead(1, 5));
        assertEquals(2, trip.ahead(1, 6));
    }

    private static int ticks(Trip trip, String ctx) {
        assertNotNull(trip, ctx + " is cut off");
        return trip.ticks() + LATEST_START;
    }

    private static Stop nearSide(Rect plaza, Lot lot) {
        int x = lot.rect().minX() + lot.rect().maxX() < 0 ? plaza.minX() + 4 : plaza.maxX() - 4;
        int z = lot.rect().minZ() + lot.rect().maxZ() < 0 ? plaza.minZ() + 4 : plaza.maxZ() - 4;
        return new Stop(new BlockPos(x, 0, z), null);
    }

    private static Stop stop(Lot lot) {
        Rect r = lot.rect();
        int x = (r.minX() + r.maxX()) / 2;
        int z = (r.minZ() + r.maxZ()) / 2;
        BlockPos door = switch (lot.doorFacing()) {
            case 'S' -> new BlockPos(x, 1, r.maxZ());
            case 'W' -> new BlockPos(r.minX(), 1, z);
            case 'N' -> new BlockPos(x, 1, r.minZ());
            default -> new BlockPos(r.maxX(), 1, z);
        };
        return new Stop(new BlockPos(x, 1, z), door);
    }

    static Streets streets(KingdomLayout layout) {
        int reach = KingdomPlanner.MAX_EXTENT + 4;
        Streets streets = new Streets(new BoundingBox(-reach, 0, -reach, reach, 0, reach), 0);
        layout.roads().forEach(r -> streets.set(box(r.rect()), true));
        for (Road road : layout.roads()) {
            road.lamps().forEach(p -> streets.set(new BoundingBox(new BlockPos(p.x(), 0, p.z())), false));
        }
        RoadSet.DEFAULT.statueSpots(box(layout.plaza()), 0).keySet().forEach(p -> streets.set(new BoundingBox(p), false));
        LIT.innerLamps(layout.plaza(), layout.landmark().rect()).forEach(p -> streets.set(new BoundingBox(new BlockPos(p.x(), 0, p.z())), false));
        streets.set(box(layout.landmark().rect()), false);
        return streets;
    }

    static BoundingBox box(Rect r) {
        return new BoundingBox(r.minX(), 0, r.minZ(), r.maxX(), 0, r.maxZ());
    }
}
