package com.mervyn.vaelith.worldgen.kingdom;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mervyn.vaelith.Constants;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Point;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Rect;
import com.mervyn.vaelith.worldgen.kingdom.StairPlanner.Land;
import com.mervyn.vaelith.worldgen.kingdom.StairPlanner.Spot;
import com.mervyn.vaelith.worldgen.kingdom.StairPlanner.Stairs;
import com.mervyn.vaelith.worldgen.kingdom.StairPlanner.Step;
import com.mervyn.vaelith.worldgen.kingdom.WayUp.Corner;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.IntBinaryOperator;
import java.util.function.IntFunction;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StairPlannerTest {

    static final Map<String, Vec3i> SIZES = Map.of("dominion", new Vec3i(20, 26, 18), "celestial", new Vec3i(21, 21, 21));
    private static final BlockPos CENTRE = CityWorld.CENTRE;
    private static final int SEA = 63;
    private static final int LAND = 80;
    private static final int CITIES_TRIED = 20;
    private static final int HEADROOM = 5;
    private static final Map<String, WayUp> WAYS = KingdomPlannerTest.CITIES.stream().collect(Collectors.toMap(city -> city, city -> WayUp.CODEC.parse(JsonOps.INSTANCE, json(city)).getOrThrow(false, Constants.LOG::error)));

    private interface Check {
        void of(String city, WayUp way, KingdomLayout layout, String ctx);
    }

    static JsonObject json(String city) {
        return JsonParser.parseReader(new InputStreamReader(Objects.requireNonNull(StairPlannerTest.class.getResourceAsStream("/way_up.json")), StandardCharsets.UTF_8)).getAsJsonObject().getAsJsonObject(city);
    }

    private static WayUp changed(String city, Consumer<JsonObject> change) {
        JsonObject json = json(city);
        change.accept(json);
        return WayUp.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow(false, Constants.LOG::error);
    }

    private static void everyCity(Check check) {
        KingdomPlannerTest.CITIES.forEach(city -> KingdomPlannerTest.plans(city).stream().limit(CITIES_TRIED)
                .forEach(layout -> check.of(city, WAYS.get(city), layout, city + " " + layout.portal())));
    }

    private static Land land(IntBinaryOperator surface) {
        return land(surface, surface);
    }

    private static Land land(IntBinaryOperator surface, IntBinaryOperator bed) {
        return new Land() {
            @Override
            public int surface(int x, int z) {
                return surface.applyAsInt(x - CENTRE.getX(), z - CENTRE.getZ());
            }

            @Override
            public int bed(int x, int z) {
                return bed.applyAsInt(x - CENTRE.getX(), z - CENTRE.getZ());
            }

            @Override
            public int seaLevel() {
                return SEA;
            }
        };
    }

    private static Optional<Spot> plan(String city, WayUp way, KingdomLayout layout, Land land) {
        return StairPlanner.plan(way, SIZES.get(city), layout.cavern(), layout.portal(), CENTRE, land);
    }

    @Test
    void settingsReadBackAsTheyWere() {
        WAYS.values().forEach(way -> {
            assertEquals(way, WayUp.CODEC.parse(JsonOps.INSTANCE, WayUp.CODEC.encodeStart(JsonOps.INSTANCE, way).getOrThrow(false, Constants.LOG::error)).getOrThrow(false, Constants.LOG::error));
            assertEquals(way, WayUp.CODEC.parse(NbtOps.INSTANCE, WayUp.CODEC.encodeStart(NbtOps.INSTANCE, way).getOrThrow(false, Constants.LOG::error)).getOrThrow(false, Constants.LOG::error));
        });
    }

    @Test
    void settingsThatCantBeBuiltAreRefused() {
        List<Consumer<JsonObject>> wrong = List.of(
                json -> json.getAsJsonObject("spiral").addProperty("core", 2),
                json -> json.getAsJsonObject("passage").addProperty("width", 2),
                json -> json.getAsJsonObject("shift").addProperty("from", 5),
                json -> json.getAsJsonObject("ruin").addProperty("falls", "up"));
        wrong.forEach(change -> {
            JsonObject json = json("dominion");
            change.accept(json);
            assertTrue(WayUp.CODEC.parse(JsonOps.INSTANCE, json).error().isPresent(), json.toString());
        });
    }

    @Test
    void stairsLeadFromTheTunnelToTheRuinAtEveryDepth() {
        Set<Boolean> hands = new HashSet<>();
        Set<Integer> sides = new HashSet<>();
        Set<Integer> turns = new HashSet<>();
        everyCity((city, way, layout, ctx) -> IntStream.range(LAND, LAND + 4 * way.spiral().rise()).forEach(height -> {
            Spot spot = plan(city, way, layout, land((x, z) -> height)).orElseThrow(() -> new AssertionError(ctx + " has no way up to " + height));
            Stairs stairs = spot.stairs();
            Set<BlockPos> feet = feet(way, stairs);
            Point end = layout.portal().tunnelEnd();
            Set<BlockPos> reached = walk(feet, CENTRE.offset(end.x(), layout.portal().level(), end.z()));
            int flights = stairs.drop() / way.spiral().rise();
            Corner out = stairs.landingAfter(flights);
            assertTrue(reached.containsAll(corner(way, stairs, out, stairs.top())), ctx + " doesn't come out at " + height + ": " + spot);
            assertEquals(way.ruin().landings().get(0).turned(spot.turns()), out, ctx);
            assertTrue(Math.abs(stairs.top() - 1 - height) <= way.spiral().rise() / 2, ctx + " floor " + stairs.top() + " on land " + height);
            hands.add(stairs.clockwise());
            sides.add(stairs.side());
            turns.add(spot.turns());
        }));
        assertEquals(Set.of(true, false), hands);
        assertEquals(Set.of(0, 1, 2, 3), sides);
        assertEquals(Set.of(0, 1, 2, 3), turns);
    }

    @Test
    void stairsAreSavedWhole() {
        StructurePieceSerializationContext none = new StructurePieceSerializationContext(null, null, null);
        everyCity((city, way, layout, ctx) -> {
            CompoundTag saved = new KingdomStairPiece(plan(city, way, layout, land((x, z) -> LAND)).orElseThrow().stairs(), way, "vaelith:palette/" + city).createTag(none);
            assertEquals(saved, new KingdomStairPiece(saved).createTag(none), ctx);
        });
    }

    @Test
    void theDoorOpensOnLevelGround() {
        everyCity((city, way, layout, ctx) -> IntStream.range(LAND, LAND + 4 * way.spiral().rise()).forEach(height -> {
            Spot spot = plan(city, way, layout, land((x, z) -> height)).orElseThrow();
            Stairs stairs = spot.stairs();
            BlockPos in = stairs.gate().relative(Direction.from2DDataValue(stairs.side()));
            Direction along = Direction.from2DDataValue(stairs.side()).getClockWise();
            int half = way.passage().width() / 2;
            assertTrue(feet(way, stairs).containsAll(IntStream.rangeClosed(-half, half).mapToObj(across -> in.relative(along, across)).toList()), ctx + " opens on a step: " + spot);
        }));
    }

    private static Set<BlockPos> corner(WayUp way, Stairs stairs, Corner corner, int y) {
        int near = way.spiral().core() / 2 + 1;
        int far = way.spiral().inside() / 2;
        return IntStream.rangeClosed(near, far).boxed().flatMap(a -> IntStream.rangeClosed(near, far).mapToObj(b -> new Point(-a, b).turned(corner.ordinal())))
                .map(at -> new BlockPos(stairs.foot().getX() + at.x(), y, stairs.foot().getZ() + at.z())).collect(Collectors.toSet());
    }

    private static Set<BlockPos> feet(WayUp way, Stairs stairs) {
        int half = way.passage().width() / 2;
        int core = way.spiral().core() / 2;
        int inside = way.spiral().inside() / 2;
        BlockPos foot = stairs.foot();
        Set<BlockPos> feet = new HashSet<>();
        for (int i = 0; i < stairs.passage().size(); i++) {
            BlockPos from = stairs.passage().get(Math.max(0, i - 1));
            BlockPos to = stairs.passage().get(i);
            Direction side = Direction.from2DDataValue(stairs.side());
            Direction across = from.getX() == to.getX() && from.getZ() == to.getZ() || side.getAxis().choose(from.getX() - to.getX(), 0, from.getZ() - to.getZ()) != 0 ? side.getClockWise() : side;
            BlockPos.betweenClosed(from, to).forEach(at -> IntStream.rangeClosed(-half, half).forEach(off -> feet.add(at.relative(across, off).immutable())));
        }
        new Rect(-inside, -inside, inside, inside).cells().filter(at -> Math.max(Math.abs(at.x()), Math.abs(at.z())) > core).forEach(at -> feet.add(foot.offset(at.x(), 0, at.z())));
        int flights = stairs.drop() / way.spiral().rise();
        for (int flight = 0; flight <= flights; flight++) {
            Corner landing = stairs.landingAfter(flight);
            int level = foot.getY() + flight * way.spiral().rise();
            feet.addAll(corner(way, stairs, landing, level));
            if (flight < flights) {
                int side = stairs.clockwise() ? landing.ordinal() + 1 : landing.ordinal();
                for (int step = 0; step < way.spiral().core(); step++) {
                    int along = (stairs.clockwise() ? 1 : -1) * (step - core);
                    int up = step + 1;
                    IntStream.rangeClosed(core + 1, inside).mapToObj(out -> new Point(0, 0).step(side, out).step(side + 1, along)).forEach(at -> {
                        feet.remove(foot.offset(at.x(), 0, at.z()).atY(level));
                        feet.add(new BlockPos(foot.getX() + at.x(), level + up, foot.getZ() + at.z()));
                    });
                }
            }
        }
        Set<BlockPos> low = feet.stream().filter(at -> at.getY() == foot.getY() && IntStream.rangeClosed(1, HEADROOM).anyMatch(up -> feet.contains(at.above(up)))).collect(Collectors.toSet());
        feet.removeAll(low);
        return feet;
    }

    private static Set<BlockPos> walk(Set<BlockPos> feet, BlockPos from) {
        Set<BlockPos> reached = new HashSet<>();
        Deque<BlockPos> open = new ArrayDeque<>(List.of(from));
        while (!open.isEmpty()) {
            BlockPos here = open.poll();
            Direction.Plane.HORIZONTAL.stream().flatMap(side -> IntStream.rangeClosed(-1, 1).mapToObj(up -> here.relative(side).above(up)))
                    .filter(next -> feet.contains(next) && reached.add(next)).forEach(open::add);
        }
        return reached;
    }

    @Test
    void shaftAndPassageStayInRockAndInReach() {
        everyCity((city, way, layout, ctx) -> {
            Spot spot = plan(city, way, layout, land((x, z) -> LAND)).orElseThrow();
            Stairs stairs = spot.stairs();
            Rect reach = new Rect(-StairPlanner.START_REACH, -StairPlanner.START_REACH, StairPlanner.START_REACH, StairPlanner.START_REACH);
            Point foot = new Point(stairs.foot().getX() - CENTRE.getX(), stairs.foot().getZ() - CENTRE.getZ());
            Rect walls = Rect.centered(foot.x(), foot.z(), way.spiral().inside(), way.spiral().inside()).inflate(1);
            assertTrue(walls.cells().allMatch(at -> !layout.cavern().inside(at.x(), at.z()) && reach.contains(at.x(), at.z())), ctx);
            assertTrue(feet(way, stairs).stream().filter(at -> !stairs.passage().get(0).closerThan(at, 2))
                    .allMatch(at -> Direction.Plane.HORIZONTAL.stream().map(at::relative).noneMatch(beside -> layout.cavern().inside(beside.getX() - CENTRE.getX(), beside.getZ() - CENTRE.getZ()))), ctx);
            assertTrue(spot.ruin().cells().allMatch(at -> reach.contains(at.x(), at.z())), ctx);
            assertTrue(spot.ruin().contains(walls.minX(), walls.minZ()) && spot.ruin().contains(walls.maxX(), walls.maxZ()), ctx + " stairs come up beside " + spot);
        });
    }

    @Test
    void ruinStandsOneStepAboveTheSea() {
        everyCity((city, way, layout, ctx) -> IntStream.of(1, 10, way.footings().deepestInWater()).forEach(deep -> {
            Spot spot = plan(city, way, layout, land((x, z) -> SEA, (x, z) -> SEA - deep)).orElseThrow(() -> new AssertionError(ctx + " in water " + deep));
            assertEquals(Optional.of(SEA - 1), spot.surface(), ctx);
            assertEquals(0, spot.shift(), ctx);
            assertTrue(spot.stairs().top() > SEA && spot.stairs().top() <= SEA + way.spiral().rise(), ctx + " " + spot);
            Set<Point> columns = spot.approach().stream().map(step -> new Point(step.at().getX(), step.at().getZ())).collect(Collectors.toSet());
            int wide = way.approach().orElseThrow().to() - way.approach().get().from() + 1;
            int first = spot.floor() + way.approach().get().height();
            int last = Math.max(SEA - 1 - way.approach().get().underWater(), SEA - deep);
            assertEquals(wide * (first - last + 1), columns.size(), ctx + " " + spot);
            assertEquals(last, spot.approach().stream().mapToInt(step -> step.at().getY()).min().orElseThrow(), ctx);
            assertTrue(spot.approach().stream().noneMatch(Step::dug), ctx);
        }));
    }

    @Test
    void waterTooDeepAndPondsCarryNoRuin() {
        everyCity((city, way, layout, ctx) -> {
            assertEquals(Optional.empty(), plan(city, way, layout, land((x, z) -> SEA, (x, z) -> SEA - way.footings().deepestInWater() - 1)), ctx + " in the deep");
            assertEquals(Optional.empty(), plan(city, way, layout, land((x, z) -> LAND, (x, z) -> LAND - 2)), ctx + " in a pond");
            WayUp dry = changed(city, json -> json.getAsJsonObject("footings").remove("deepest_in_water"));
            assertEquals(Optional.empty(), plan(city, dry, layout, land((x, z) -> SEA, (x, z) -> SEA - 1)), ctx + " only on land");
        });
    }

    @Test
    void ruinStandsHalfInTheWaterOnAShore() {
        everyCity((city, way, layout, ctx) -> {
            Point out = new Point(0, 0).step(layout.portal().side(), 1);
            Point end = layout.portal().tunnelEnd();
            int shore = end.x() * out.x() + end.z() * out.z() + way.spiral().inside() / 2 + 2;
            IntBinaryOperator beyond = (x, z) -> x * out.x() + z * out.z() - shore;
            Spot spot = plan(city, way, layout, land((x, z) -> beyond.applyAsInt(x, z) > 0 ? SEA : SEA + 1, (x, z) -> beyond.applyAsInt(x, z) > 0 ? SEA - 6 : SEA + 1)).orElseThrow(() -> new AssertionError(ctx));
            assertEquals(Optional.of(SEA - 1), spot.surface(), ctx);
            assertTrue(spot.floor() >= SEA, ctx + " " + spot);
        });
    }

    @Test
    void rubbleLiesOnTheLedgesOrTheBed() {
        everyCity((city, way, layout, ctx) -> {
            WayUp ledges = changed(city, json -> json.add("fallen", JsonParser.parseString("""
                    [{"over":[-2,12,-2,12],"parts":[{"pos":[-2,1,12],"block":{"Name":"minecraft:stone"}}]},
                     {"over":[-2,11,-2,11],"parts":[{"pos":[-2,1,11],"block":{"Name":"minecraft:stone"}}]},
                     {"over":[-2,11,-2,12],"parts":[{"pos":[-2,1,12],"block":{"Name":"minecraft:stone"}}]}]""")));
            assertEquals(List.of(SEA, SEA - 11, SEA - 11), plan(city, ledges, layout, land((x, z) -> SEA, (x, z) -> SEA - 10)).orElseThrow().fallen(), ctx);
        });
    }

    @Test
    void longPassageOnlyWhenNothingNearWillDo() {
        int[] far = new int[1];
        everyCity((city, way, layout, ctx) -> {
            int near = way.shift().near().orElseThrow();
            Point along = new Point(0, 0).step(layout.portal().side() + 1, 1);
            Point end = layout.portal().tunnelEnd();
            int door = end.x() * along.x() + end.z() * along.z();
            IntFunction<Land> bumps = high -> land((x, z) -> Math.abs(x * along.x() + z * along.z() - door) < near + way.spiral().inside() && (Math.floorDiv(x, 4) + Math.floorDiv(z, 4) & 1) == 0 ? LAND + high : LAND);
            assertTrue(Math.abs(plan(city, way, layout, bumps.apply(way.ground().slope() + 1)).orElseThrow(() -> new AssertionError(ctx)).shift()) <= near, ctx);
            plan(city, way, layout, bumps.apply(way.ground().steepest() + 1)).ifPresent(spot -> {
                far[0]++;
                assertTrue(Math.abs(spot.shift()) > near, ctx + " " + spot);
            });
        });
        assertTrue(far[0] > 0);
    }

    @Test
    void cliffsCarryNoRuin() {
        int cliff = 20;
        everyCity((city, way, layout, ctx) -> {
            Point edge = new Point(0, 0).step(layout.portal().side() + 1, 1);
            Land land = land((x, z) -> LAND + (x * edge.x() + z * edge.z() > 0 ? cliff : 0));
            Spot spot = plan(city, way, layout, land).orElseThrow(() -> new AssertionError(ctx));
            assertEquals(0, spot.slope(), ctx + " " + spot);
            assertTrue(spot.shift() != 0, ctx);
            assertEquals(Optional.empty(), plan(city, way, layout, land((x, z) -> LAND + Math.floorMod(x + z, 2 * cliff))), ctx + " on crags");
        });
    }

    @Test
    void stairsHaveALongestDrop() {
        KingdomPlannerTest.CITIES.forEach(city -> {
            KingdomLayout layout = KingdomPlannerTest.plan(city, 1);
            int bottom = CENTRE.getY() + layout.portal().level();
            WayUp way = WAYS.get(city);
            int deepest = way.ground().deepest();
            assertEquals(deepest, plan(city, way, layout, land((x, z) -> bottom + deepest - 1)).orElseThrow().stairs().drop());
            assertEquals(Optional.empty(), plan(city, way, layout, land((x, z) -> bottom + deepest + way.spiral().rise())));
        });
    }

    @Test
    void ruinStaysInReachOfItsStart() {
        KingdomLayout layout = KingdomPlannerTest.plan("dominion", 1);
        assertEquals(Optional.empty(), StairPlanner.plan(WAYS.get("dominion"), new Vec3i(280, 26, 280), layout.cavern(), layout.portal(), CENTRE, land((x, z) -> LAND)));
    }

    @Test
    void ruinTurnsItsBrokenSideDownhill() {
        int[] level = new int[1];
        int[] all = new int[1];
        everyCity((city, way, layout, ctx) -> IntStream.range(0, 4).forEach(side -> {
            Point down = new Point(0, 0).step(side, 1);
            plan(city, way, layout, land((x, z) -> LAND + 40 - Math.floorDiv((x * down.x() + z * down.z()), 4))).ifPresent(spot -> {
                all[0]++;
                level[0] += (way.ruin().falls().get2DDataValue() + spot.turns() & 3) == side ? 1 : 0;
            });
        }));
        assertTrue(level[0] * 10 > all[0] * 9, level[0] + " of " + all[0]);
    }

    @Test
    void approachGoesOneStepARowUntilItMeetsTheGround() {
        everyCity((city, way, layout, ctx) -> {
            Land land = land((x, z) -> LAND + (int) (4 * KingdomCavern.noise(5, x, z, 24)));
            plan(city, way, layout, land).ifPresent(spot -> {
                int first = spot.floor() + way.approach().orElseThrow().height();
                Set<BlockPos> steps = spot.approach().stream().map(Step::at).collect(Collectors.toSet());
                spot.approach().forEach(step -> {
                    int row = Math.abs(step.at().getY() - first);
                    int ground = land.surface(step.at().getX(), step.at().getZ()) - 1;
                    assertTrue(row < way.approach().get().rows() && (step.dug() ? ground > step.at().getY() : ground < step.at().getY()), ctx + " " + step + " on " + ground);
                    assertTrue(row == 0 || Direction.Plane.HORIZONTAL.stream().anyMatch(side -> steps.stream().anyMatch(at -> at.atY(0).equals(step.at().relative(side).atY(0)) && Math.abs(at.getY() - step.at().getY()) <= 2)), ctx + " " + step);
                });
                assertEquals(way.fallen().size(), spot.fallen().size());
            });
        });
    }

    @Test
    void footingsHaveADeepestToo() {
        everyCity((city, way, layout, ctx) -> {
            WayUp shallow = changed(city, json -> json.getAsJsonObject("footings").addProperty("deepest", 3));
            Land land = land((x, z) -> LAND + (int) (8 * KingdomCavern.noise(9, x, z, 24)));
            plan(city, shallow, layout, land).ifPresent(spot -> assertTrue(spot.ruin().cells().filter(at -> (at.x() - spot.ruin().minX()) % way.ground().sample() == 0 && (at.z() - spot.ruin().minZ()) % way.ground().sample() == 0)
                    .allMatch(at -> spot.floor() - land.surface(CENTRE.getX() + at.x(), CENTRE.getZ() + at.z()) + 1 <= 3), ctx + " " + spot));
        });
    }

    @Test
    void aTurnedCityGetsTheSameStairsTurned() {
        KingdomLayout layout = KingdomPlannerTest.plan("celestial", 3);
        WayUp way = WAYS.get("celestial");
        IntBinaryOperator hills = (x, z) -> LAND + (int) (5 * KingdomCavern.noise(7, x, z, 40));
        Spot spot = plan("celestial", way, layout, land(hills)).orElseThrow();
        for (int by = 1; by < 4; by++) {
            int turn = by;
            Spot turned = plan("celestial", way, layout.turned(by), land((x, z) -> {
                Point at = new Point(x, z).turned(-turn);
                return hills.applyAsInt(at.x(), at.z());
            })).orElseThrow();
            assertEquals(spot.ruin().turned(by), turned.ruin());
            assertEquals(spot.turns() + by & 3, turned.turns());
            assertEquals(spot.shift(), turned.shift());
            assertEquals(spot.stairs().top(), turned.stairs().top());
            assertEquals(spot.stairs().clockwise(), turned.stairs().clockwise());
            assertEquals(spot.stairs().landing().turned(by), turned.stairs().landing());
        }
    }

    @Test
    void theSameLandGivesTheSameStairs() {
        everyCity((city, way, layout, ctx) -> {
            Land land = land((x, z) -> LAND + (int) (5 * KingdomCavern.noise(3, x, z, 30)));
            assertEquals(plan(city, way, layout, land), plan(city, way, layout, land), ctx);
        });
    }
}
