package com.mervyn.vaelith.worldgen.kingdom;

import com.mervyn.vaelith.folk.FolkTheme;
import com.mervyn.vaelith.folk.Hut;
import com.mervyn.vaelith.folk.Resident;
import com.mervyn.vaelith.folk.Streets;
import com.mervyn.vaelith.folk.Streets.Stop;
import com.mervyn.vaelith.folk.Town;
import com.mervyn.vaelith.folk.Town.Place;
import com.mervyn.vaelith.folk.Town.Stall;
import com.mervyn.vaelith.folk.Trip;
import com.mervyn.vaelith.worldgen.kingdom.KingdomGround.Kind;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Lot;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Point;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Portal;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Rect;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.junit.jupiter.api.Test;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StreetsTest {

    private static final int LATEST_START = 400;
    private static final int WORK_SLOT = 9500;
    private static final int PLAZA_SLOT = 3500;
    private static final int PORCH = 5;

    @Test
    void everythingIsReachedFromThePortalAndFromTheLandmark() {
        Stream.concat(FolkCity.handMade().stream(), FolkCity.planned().stream()).parallel().forEach(city -> {
            Town town = city.town();
            Portal portal = city.layout().portal();
            BlockPos gate = new BlockPos(portal.at().x(), portal.level(), portal.at().z());
            BlockPos hall = FolkCity.inWorld(city.layout().landmark(), city.theme().sites().get(city.layout().landmark().template()).door());
            targets(city, town).forEach((what, pos) -> {
                for (BlockPos from : List.of(gate, hall)) {
                    List<BlockPos> route = town.streets().route(from, pos);
                    String ctx = city + ", " + what + " at " + pos + " from " + from;
                    assertFalse(route.isEmpty(), ctx + " is cut off");
                    assertTrue(isAt(route.get(0), from), ctx + " starts at " + route.get(0));
                    assertTrue(isAt(route.get(route.size() - 1), pos), ctx + " ends at " + route.get(route.size() - 1));
                    for (int i = 1; i < route.size(); i++) {
                        checkStep(city, route.get(i - 1), route.get(i), ctx);
                    }
                }
            });
        });
    }

    private static boolean isAt(BlockPos end, BlockPos wanted) {
        int dx = Math.abs(end.getX() - wanted.getX());
        int dz = Math.abs(end.getZ() - wanted.getZ());
        return Math.abs(end.getY() - wanted.getY()) <= 1 && Math.max(dx, dz) <= PORCH && Math.min(dx, dz) <= 1;
    }

    private static void checkStep(FolkCity city, BlockPos from, BlockPos to, String ctx) {
        int dx = to.getX() - from.getX();
        int dz = to.getZ() - from.getZ();
        assertTrue(Math.abs(dx) <= 1 && Math.abs(dz) <= 1 && city.layout().ground().walkable(to.getX(), to.getZ()), ctx + " jumps to " + to);
        assertEquals(city.layout().ground().level(to.getX(), to.getZ()), to.getY(), ctx);
        int climb = Math.abs(to.getY() - from.getY());
        assertTrue(climb == 0 || climb == 1 && (dx == 0 || dz == 0), ctx + " climbs " + climb + " at " + to);
        for (BlockPos corner : List.of(from.east(dx), from.south(dz))) {
            assertTrue(city.layout().ground().walkable(corner.getX(), corner.getZ()), ctx + " cuts the corner at " + corner);
        }
    }

    private static Map<String, BlockPos> targets(FolkCity city, Town town) {
        Map<String, BlockPos> targets = new LinkedHashMap<>();
        for (Lot lot : city.buildings()) {
            FolkTheme.Site site = city.theme().sites().get(lot.template());
            if (site != null) {
                targets.put("the door of " + lot, FolkCity.inWorld(lot, site.door()));
            }
            if (city.layout().ground().kind(lot.rect().minX(), lot.rect().minZ()) == Kind.ALTAR) {
                targets.put("the altar of " + lot, FolkCity.inWorld(lot, altar(FolkCity.template(lot.template())).orElseThrow()));
            }
        }
        for (Stall stall : town.stalls()) {
            targets.put("the " + stall.job(), stall.stand().door());
        }
        Hut hut = city.hut();
        targets.put("the hut", hut.toWorld(city.theme().works().orElseThrow().hut().orElseThrow().door()));
        for (KingdomLayout.Stall stall : city.layout().market().stalls()) {
            Point middle = new Point((stall.rect().minX() + stall.rect().maxX()) / 2, (stall.rect().minZ() + stall.rect().maxZ()) / 2);
            for (int side : new int[]{stall.turns(), stall.turns() + 2}) {
                Point at = middle.step(side, stall.rect().sizeX() / 2 + 1);
                targets.put("side " + side + " of " + stall, new BlockPos(at.x(), city.layout().market().level(), at.z()));
            }
        }
        for (List<Stop> round : town.rounds("lampkeeper")) {
            for (Stop stop : round) {
                targets.put("a stop " + stop, stop.door() == null ? stop.spot() : stop.door());
            }
        }
        return targets;
    }

    static Optional<BlockPos> altar(CompoundTag template) {
        ListTag states = template.getList("palette", Tag.TAG_COMPOUND);
        return template.getList("blocks", Tag.TAG_COMPOUND).stream().map(CompoundTag.class::cast)
                .filter(block -> states.getCompound(block.getInt("state")).getString("Name").equals("vaelith:oath_altar"))
                .map(block -> block.getList("pos", Tag.TAG_INT)).map(at -> new BlockPos(at.getInt(0), at.getInt(1), at.getInt(2))).findFirst();
    }

    @Test
    void everyDoorReachesTheMarketAndEveryDeskInTime() {
        FolkCity.planned().parallelStream().forEach(city -> {
            Town town = city.town();
            List<Stop> desks = town.places().stream().flatMap(place -> place.work().entrySet().stream()).filter(work -> !city.theme().job(work.getKey()).perQuarter())
                    .flatMap(work -> work.getValue().stream()).toList();
            Set<Stop> beds = FolkTest.settle(city, town).stream().map(Resident::home).collect(Collectors.toSet());
            for (Place place : town.places()) {
                Stop home = new Stop(place.door(), place.door());
                String ctx = city + " door " + place.door();
                Stop near = town.plaza().stream().min(Comparator.comparingDouble(stop -> stop.spot().distSqr(place.door()))).orElseThrow();
                boolean livedIn = place.homes().stream().anyMatch(beds::contains);
                assertTrue(ticks(town.streets().trip(home, near), ctx) < (livedIn ? PLAZA_SLOT : WORK_SLOT) / 2, ctx + " too far from the market");
                for (Stop desk : desks) {
                    assertTrue(ticks(town.streets().trip(home, desk), ctx) < WORK_SLOT / 2, ctx + " too far from " + desk);
                }
            }
        });
    }

    @Test
    void walksRoundWhatIsInTheWay() {
        KingdomGround ground = new KingdomGround.Draft(new Rect(0, 0, 20, 4)).paint(new Rect(0, 0, 20, 4), Kind.STREET, 5, 0).build();
        Streets streets = new Streets(ground, BlockPos.ZERO);
        streets.close(List.of(new BoundingBox(10, 0, 0, 10, 0, 3)));
        List<BlockPos> route = streets.route(new BlockPos(0, 5, 2), new BlockPos(20, 5, 2));
        assertEquals(new BlockPos(0, 5, 2), route.get(0));
        assertEquals(new BlockPos(20, 5, 2), route.get(route.size() - 1));
        assertTrue(route.contains(new BlockPos(10, 5, 4)));
        streets.close(List.of(new BoundingBox(9, 0, 4, 9, 0, 4)));
        assertEquals(new BlockPos(10, 5, 4), streets.route(new BlockPos(20, 5, 2), new BlockPos(0, 5, 2)).get(streets.route(new BlockPos(20, 5, 2), new BlockPos(0, 5, 2)).size() - 1));
    }

    @Test
    void takesTheStepsUpAndNotTheLedge() {
        KingdomGround ground = new KingdomGround.Draft(new Rect(0, 0, 20, 20))
                .paint(new Rect(0, 0, 9, 20), Kind.STREET, 0, 0)
                .paint(new Rect(10, 0, 20, 20), Kind.PLAZA, 3, 0)
                .paint(new Rect(10, 18, 10, 20), Kind.STEPS, 0, 0)
                .paint(new Rect(11, 18, 11, 20), Kind.STEPS, 1, 0)
                .paint(new Rect(12, 18, 12, 20), Kind.STEPS, 2, 0).build();
        Streets streets = new Streets(ground, new BlockPos(100, 40, 100));
        List<BlockPos> route = streets.route(new BlockPos(102, 40, 102), new BlockPos(118, 43, 102));
        assertEquals(List.of(40, 41, 42), route.stream().filter(pos -> pos.getX() >= 110 && pos.getX() <= 112 && pos.getZ() >= 118).map(BlockPos::getY).distinct().toList());
        assertEquals(new BlockPos(118, 43, 102), route.get(route.size() - 1));
        for (int i = 1; i < route.size(); i++) {
            assertTrue(Math.abs(route.get(i).getY() - route.get(i - 1).getY()) <= 1);
        }
    }

    @Test
    void looksForTheStreetInFrontOfTheDoorAndNotTheOneAbove() {
        KingdomGround.Draft draft = new KingdomGround.Draft(new Rect(0, 0, 20, 20))
                .paint(new Rect(0, 0, 4, 20), Kind.STREET, 0, 0)
                .paint(new Rect(5, 0, 11, 19), Kind.BUILDING, 0, 0)
                .paint(new Rect(12, 0, 20, 20), Kind.PLAZA, 6, 0);
        IntStream.rangeClosed(5, 11).forEach(x -> draft.set(x, 20, Kind.STEPS, x - 5, 0));
        Streets streets = new Streets(draft.build(), BlockPos.ZERO);
        assertEquals(new BlockPos(4, 0, 2), streets.nearestOpen(new BlockPos(10, 1, 2)));
        assertEquals(new BlockPos(12, 6, 2), streets.nearestOpen(new BlockPos(6, 7, 2)));
    }

    @Test
    void nobodyEndsUpInACourtWithoutAWayIn() {
        Rect all = Rect.centered(0, 0, 20, 20);
        KingdomGround.Draft draft = new KingdomGround.Draft(all).paint(all, Kind.BUILDING, 0, 0).paint(new Rect(-10, 4, 9, 7), Kind.STREET, 0, 0).paint(new Rect(-2, -2, 2, 1), Kind.COURT, 0, 0);
        Streets streets = new Streets(draft.build(), BlockPos.ZERO);
        assertFalse(streets.isOpen(0, 0));
        assertEquals(new BlockPos(0, 0, 4), streets.nearestOpen(new BlockPos(0, 0, 2)));
        streets.close(List.of(new BoundingBox(5, 0, 4, 5, 0, 7)));
        assertFalse(streets.isOpen(7, 5));
        assertEquals(new BlockPos(4, 0, 5), streets.nearestOpen(new BlockPos(7, 0, 5)));
    }

    @Test
    void staysInsideForTheSameBuilding() {
        Streets streets = new Streets(new KingdomGround.Draft(new Rect(0, 0, 9, 9)).build(), BlockPos.ZERO);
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

    static BoundingBox box(Rect r) {
        return FolkCity.flat(r, 0);
    }
}
