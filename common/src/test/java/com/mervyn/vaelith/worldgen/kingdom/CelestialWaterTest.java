package com.mervyn.vaelith.worldgen.kingdom;

import com.mervyn.vaelith.Constants;
import com.mervyn.vaelith.block.LampBlock;
import com.mervyn.vaelith.registry.VaelithBlocks;
import com.mervyn.vaelith.revival.KingdomRevivalData.KingdomRecord;
import com.mervyn.vaelith.revival.KingdomRevivalData.QuarterState;
import com.mervyn.vaelith.worldgen.kingdom.KingdomGround.Kind;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Fixture;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Lamp;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Point;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Rect;
import com.mervyn.vaelith.worldgen.kingdom.KingdomPlanner.Template;
import com.mervyn.vaelith.worldgen.kingdom.WaterLights.Star;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.LongStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CelestialWaterTest {

    private static final long[] SEEDS = LongStream.concat(LongStream.range(0, 12), LongStream.of(77, 12345)).toArray();
    private static final int TALLEST_HOME = 27;
    private static final long[] PICTURED = {8, 77, 12345};
    private static final CitySettings CITY = CityCodecTest.city("celestial");
    private static final WaterSet WATER = CITY.water().orElseThrow();
    private static final WaterSet.Landings LANDINGS = WATER.landings().orElseThrow();
    private static List<KingdomLayout> plans;
    private static List<KingdomLayout> bare;

    @BeforeAll
    static void plan() {
        Map<ResourceLocation, Template> templates = KingdomPlannerTest.templates(CITY);
        CitySettings without = CityCodecTest.cityWithout("celestial", "lamps", "glow", "water");
        bare = LongStream.of(SEEDS).mapToObj(seed -> KingdomPlanner.plan(without, templates, seed).orElseThrow()).toList();
        plans = LongStream.of(SEEDS).mapToObj(seed -> KingdomPlanner.plan(CITY, templates, seed).orElseThrow()).toList();
    }

    private static void everyPlan(KingdomPlannerTest.Check check) {
        IntStream.range(0, SEEDS.length).forEach(i -> check.of(plans.get(i), "seed " + SEEDS[i]));
    }

    private static CityWorld drawn(KingdomLayout city) {
        List<StructurePiece> pieces = CityWorld.pieces(city, "celestial");
        return new CityWorld(at -> Blocks.STONE.defaultBlockState()).draw(pieces, CityWorld.chunks(pieces));
    }

    @Test
    void theLastLampsFollowTheLake() {
        everyPlan((city, ctx) -> {
            List<Point> burning = city.lamps().stream().filter(Lamp::lit).map(Lamp::at).toList();
            System.out.println(ctx + " " + burning.size() + " of " + city.lamps().size() + " lamps burn, " + city.fixtures().stream().filter(fixture -> fixture.landing().isPresent()).count() + " landings");
            assertTrue(burning.size() >= 40 && burning.size() <= 56, ctx + " has " + burning.size());
            burning.forEach(lamp -> assertTrue(burning.stream().allMatch(other -> other.equals(lamp) || CityBuilder.walk(other, lamp) >= 14), ctx + " " + lamp));
            city.lamps().stream().map(Lamp::at).filter(lamp -> CityGlow.around(lamp, 6).anyMatch(at -> city.ground().kind(at.x(), at.z()) == Kind.WATER))
                    .forEach(lamp -> assertTrue(burning.stream().anyMatch(other -> CityBuilder.walk(other, lamp) < 14), ctx + " is dark by the lake at " + lamp));
        });
    }

    @Test
    void onlyTheLampsAreAnotherPick() {
        everyPlan((city, ctx) -> {
            KingdomLayout today = bare.get(plans.indexOf(city));
            assertEquals(today.lots(), city.lots(), ctx);
            assertEquals(today.lamps().stream().map(Lamp::at).toList(), city.lamps().stream().map(Lamp::at).toList(), ctx);
            assertEquals(today.fixtures(), city.fixtures().stream().filter(fixture -> fixture.landing().isEmpty()).toList(), ctx);
        });
    }

    @Test
    void wallLightRunsOutBeforeTheGround() {
        GlowSet all = CITY.glow();
        GlowSet rows = new GlowSet(all.upperWalls(), List.of(), Optional.empty(), Optional.empty(), all.fade());
        everyPlan((city, ctx) -> {
            List<Glow> glows = CityGlow.plan(city, rows, template -> TALLEST_HOME);
            assertTrue(glows.stream().map(Glow::dead).distinct().count() > 5, ctx);
            int street = city.lots().stream().mapToInt(KingdomLayout.Lot::level).max().orElseThrow();
            for (Glow glow : glows) {
                Point at = new Point(glow.pos().getX(), glow.pos().getZ());
                assertTrue(glow.dead() >= 3 && glow.pos().getY() < street + TALLEST_HOME, ctx + " " + glow);
                CityGlow.around(at, glow.dead()).filter(near -> city.ground().walkable(near.x(), near.z()))
                        .forEach(near -> assertTrue(CityBuilder.walk(near, at) + Math.abs(city.ground().level(near.x(), near.z()) - glow.pos().getY()) >= glow.dead(), ctx + " lights " + near + " with " + glow));
            }
        });
    }

    @Test
    void onlyBurningLampsHaveAPoolInADeadCity() {
        GlowSet pools = new GlowSet(List.of(), List.of(), Optional.empty(), CITY.glow().lampPools(), Optional.empty());
        everyPlan((city, ctx) -> {
            Set<Point> burning = city.lamps().stream().filter(Lamp::lit).map(Lamp::at).collect(Collectors.toSet());
            List<Glow> glows = CityGlow.plan(city, pools, template -> 0);
            glows.stream().filter(glow -> glow.dead() > 0).forEach(glow -> assertTrue(CityGlow.beside(new Point(glow.pos().getX(), glow.pos().getZ())).anyMatch(burning::contains), ctx + " " + glow));
            assertTrue(glows.stream().filter(glow -> glow.dead() > 0).count() > burning.size() * 3L / 2, ctx);
            assertTrue(glows.stream().filter(glow -> glow.rebuilt() > 0).count() > city.lamps().size() * 2L, ctx);
        });
    }

    @Test
    void theLakeHasItsStars() {
        everyPlan((city, ctx) -> {
            WaterLights lights = WaterLights.plan(city, WATER);
            assertEquals(lights, WaterLights.plan(city, WATER), ctx);
            KingdomGround ground = city.ground();
            List<Star> stars = lights.stars().orElseThrow().all();
            List<Glow> over = lights.glows().stream().filter(Glow::wet).toList();
            Set<Point> cells = new HashSet<>();
            stars.forEach(star -> assertTrue(ground.kind(star.at().x(), star.at().z()).is(KingdomGround.Trait.WET) && cells.add(star.at()), ctx + " " + star));
            long pools = over.stream().filter(glow -> ground.kind(glow.pos().getX(), glow.pos().getZ()) == Kind.POOL).count();
            System.out.println(ctx + " " + over.size() + " groups, " + pools + " in the pools, " + (lights.glows().size() - over.size()) + " lights over the lake");
            assertEquals(WATER.stars().orElseThrow().dead(), over.stream().filter(glow -> glow.dead() > 0).count(), ctx);
            assertEquals(WATER.stars().orElseThrow().rebuilt(), over.size() - pools, ctx);
            assertTrue(pools >= 1 && stars.stream().filter(star -> ground.kind(star.at().x(), star.at().z()) == Kind.POOL).noneMatch(Star::lit), ctx);
            assertTrue(lights.glows().size() - over.size() > 20, ctx);
        });
    }

    @Test
    void theStarsLieInTheBed() {
        for (long seed : PICTURED) {
            KingdomLayout city = plans.get(Arrays.binarySearch(SEEDS, seed));
            WaterLights lights = WaterLights.plan(city, WATER);
            List<StructurePiece> pieces = CityWorld.pieces(city, "celestial", CITY);
            CityWorld world = new CityWorld(at -> Blocks.STONE.defaultBlockState()).draw(pieces, CityWorld.chunks(pieces));
            KingdomGroundPiece landmark = pieces.stream().filter(KingdomGroundPiece.class::isInstance).map(KingdomGroundPiece.class::cast).filter(piece -> piece.quarter().equals(KingdomLayout.LANDMARK)).findFirst().orElseThrow();
            Set<BlockPos> dead = new HashSet<>(landmark.deadLights());
            Set<Point> seen = new HashSet<>();
            for (Star star : lights.stars().orElseThrow().all()) {
                BlockPos column = CityWorld.CENTRE.offset(star.at().x(), 0, star.at().z());
                BlockPos at = IntStream.rangeClosed(-20, 10).mapToObj(column::above).filter(pos -> world.block(pos).is(VaelithBlocks.CELESTIAL_LAKE_STAR.get())).findFirst().orElseThrow();
                assertEquals(star.lit(), world.block(at).getValue(LampBlock.LIT), star.toString());
                assertEquals(star.lit(), !dead.contains(at), star.toString());
                assertTrue(!world.block(at.above()).getFluidState().isEmpty() && !world.block(at.below()).is(Blocks.WATER), star.toString());
                seen.add(star.at());
            }
            assertFalse(seen.isEmpty());
            lights.glows().stream().filter(Glow::wet).forEach(glow -> assertTrue(world.block(CityWorld.CENTRE.offset(glow.pos())).is(Blocks.WATER), glow.toString()));
            KingdomGlowPiece glows = new KingdomGlowPiece(KingdomLayout.LANDMARK, lights.glows().stream().map(glow -> glow.moved(CityWorld.CENTRE.offset(glow.pos()))).toList());
            world.draw(List.of(glows), CityWorld.chunks(List.of(glows)));
            glows.glows().stream().filter(glow -> glow.dead() > 0).forEach(glow -> {
                BlockState light = world.block(glow.pos());
                assertTrue(light.is(Blocks.LIGHT) && light.getFluidState().isEmpty() != glow.wet(), glow + " is " + light);
            });
        }
    }

    @Test
    void landingsStandInOpenWaterByAHome() {
        everyPlan((city, ctx) -> {
            KingdomGround ground = city.ground();
            List<Fixture> landings = city.fixtures().stream().filter(fixture -> fixture.landing().isPresent()).toList();
            assertTrue(landings.size() >= 4 && landings.size() <= LANDINGS.most(), ctx + " has " + landings.size());
            assertTrue(landings.stream().map(Fixture::district).distinct().count() >= 2 && landings.stream().noneMatch(landing -> landing.district() == KingdomGround.LANDMARK), ctx);
            for (Fixture landing : landings) {
                assertTrue(landing.rect().cells().allMatch(at -> ground.kind(at.x(), at.z()) == Kind.WATER), ctx + " " + landing);
                assertTrue(landing.mouth().cells().allMatch(at -> ground.kind(at.x(), at.z()) == Kind.QUAY && ground.blocked(at.x(), at.z())), ctx + " " + landing);
                assertEquals(3, landing.mouth().sizeX() * landing.mouth().sizeZ(), ctx + " " + landing);
                assertEquals(3, landing.landing().orElseThrow().deep(), ctx);
                assertTrue(city.doors().stream().anyMatch(door -> CityBuilder.walk(door, landing.mouth().middle()) <= LANDINGS.fromDoor()), ctx + " " + landing);
                assertTrue(landings.stream().allMatch(other -> other == landing || CityBuilder.walk(other.rect().middle(), landing.rect().middle()) >= LANDINGS.apart()), ctx + " " + landing);
            }
            WaterLights.plan(city, WATER).glows().forEach(glow -> assertTrue(landings.stream().map(Fixture::rect).noneMatch(rect -> rect.contains(glow.pos().getX(), glow.pos().getZ())), ctx + " " + glow));
        });
    }

    @Test
    void aLandingLeavesTheQuayOpen() {
        everyPlan((city, ctx) -> {
            KingdomGround ground = city.ground();
            for (Fixture landing : city.fixtures().stream().filter(fixture -> fixture.landing().isPresent()).toList()) {
                Rect mouth = landing.mouth();
                int back = landing.turns() + 2;
                IntStream.rangeClosed(1, 2).mapToObj(far -> CityBuilder.shifted(mouth, back, far)).flatMap(Rect::cells)
                        .forEach(at -> assertTrue(ground.walkable(at.x(), at.z()) && !ground.blocked(at.x(), at.z()), ctx + " is blocked at " + at + " behind " + landing));
                StreetSteps way = new StreetSteps(ground);
                way.startAt(mouth.middle());
                assertTrue(city.doors().stream().allMatch(door -> way.beside(door) != StreetSteps.CUT_OFF), ctx + " " + landing);
            }
        });
    }

    @Test
    void aLandingGoesFromTheKerbToTheBed() {
        Map<BlockPos, String> whole = blocks(LANDINGS.template());
        Map<BlockPos, String> dead = blocks(LANDINGS.dead().orElseThrow());
        int deck = whole.entrySet().stream().filter(block -> block.getValue().endsWith("slab")).mapToInt(block -> block.getKey().getY()).max().orElseThrow();
        assertTrue(dead.size() < whole.size() && dead.values().stream().noneMatch(block -> block.endsWith("lantern")));
        assertEquals(1, whole.values().stream().filter(block -> block.endsWith("lantern")).count());
        for (long seed : PICTURED) {
            KingdomLayout city = plans.get(Arrays.binarySearch(SEEDS, seed));
            CityWorld world = drawn(city);
            for (Fixture landing : city.fixtures().stream().filter(fixture -> fixture.landing().isPresent()).toList()) {
                int deep = landing.landing().orElseThrow().deep();
                landing.mouth().cells().forEach(at -> {
                    int street = city.ground().level(at.x(), at.z());
                    assertEquals(landing.level() + deck + 1, street, seed + " " + landing);
                    assertTrue(world.at(at.x(), street, at.z()).isAir() && !world.at(at.x(), street - 1, at.z()).isAir(), seed + " has a kerb at " + at);
                });
                landing.rect().cells().forEach(at -> {
                    assertTrue(world.at(at.x(), landing.level() - 1, at.z()).isSolid(), seed + " has no bed at " + at);
                    assertTrue(IntStream.range(0, deep).allMatch(y -> world.at(at.x(), landing.level() + y, at.z()).getFluidState().isSource()) && world.at(at.x(), landing.level() + deep, at.z()).isAir(), seed + " has no water at " + at);
                });
            }
        }
    }

    private static Map<BlockPos, String> blocks(ResourceLocation template) {
        CompoundTag saved = CityWorld.template(template);
        ListTag palette = saved.getList("palette", Tag.TAG_COMPOUND);
        return saved.getList("blocks", Tag.TAG_COMPOUND).stream().map(CompoundTag.class::cast).collect(Collectors.toMap(block -> {
            ListTag pos = block.getList("pos", Tag.TAG_INT);
            return new BlockPos(pos.getInt(0), pos.getInt(1), pos.getInt(2));
        }, block -> palette.getCompound(block.getInt("state")).getString("Name")));
    }

    @Test
    void aBoatIsWaitedForUntilItCame() {
        Mooring boat = new Mooring(new BlockPos(-300, 61, 7), Direction.EAST, Boat.Type.BIRCH);
        QuarterState quarter = new QuarterState("residential#0", "residential", BlockPos.ZERO, List.of(new BoundingBox(BlockPos.ZERO)), List.of(), List.of(), Set.of(), List.of(), List.of(boat));
        QuarterState loaded = QuarterState.load(quarter.save());
        assertEquals(List.of(boat), loaded.moorings());
        assertTrue(loaded.intersectsChunk(new ChunkPos(boat.pos())));
        loaded.moorings().clear();
        assertEquals(List.of(), QuarterState.load(loaded.save()).moorings());
    }

    @Test
    void aCityFromBeforeTheLakeWasLitGoesOn() {
        List<Glow> glows = List.of(new Glow(new BlockPos(3, 60, 7), 11, 0, 0), new Glow(new BlockPos(5, 60, 7), 0, 15, 15));
        QuarterState quarter = new QuarterState("landmark", "palace", BlockPos.ZERO, List.of(new BoundingBox(BlockPos.ZERO)), List.of(new BlockPos(1, 60, 1)), List.of(), Set.of(), glows, List.of());
        KingdomRecord record = new KingdomRecord("celestial:-3:12", "celestial", BlockPos.ZERO, new BoundingBox(BlockPos.ZERO), quarter, Map.of());
        CompoundTag old = record.save();
        CompoundTag palace = old.getCompound("Palace");
        assertTrue(palace.contains("Moorings"), palace.getAllKeys().toString());
        palace.remove("Moorings");
        palace.getList("Glows", Tag.TAG_COMPOUND).forEach(glow -> assertFalse(((CompoundTag) glow).contains("wet")));
        KingdomRecord loaded = KingdomRecord.load(old);
        assertEquals(glows, loaded.palace().glows());
        assertEquals(List.of(), loaded.palace().moorings());
        loaded.palace().setRevivalStage(2);
        assertEquals(record.save().getCompound("Palace").getAllKeys(), loaded.save().getCompound("Palace").getAllKeys());

        KingdomLayout city = bare.get(0);
        CitySettings before = CityCodecTest.cityWithout("celestial", "lamps", "glow", "water");
        for (StructurePiece piece : CityWorld.pieces(city, "celestial", before)) {
            if (piece instanceof KingdomGroundPiece ground) {
                CompoundTag saved = ground.createTag(null);
                assertFalse(saved.toString().contains("stars"));
                assertEquals(saved, new KingdomGroundPiece(saved).createTag(null));
            }
        }
    }

    @Test
    void theSettingsSurvive() {
        CitySettings again = CitySettings.CODEC.codec().parse(JsonOps.INSTANCE, CitySettings.CODEC.codec().encodeStart(JsonOps.INSTANCE, CITY).getOrThrow(false, Constants.LOG::error)).getOrThrow(false, Constants.LOG::error);
        assertEquals(CITY, again);
    }
}
