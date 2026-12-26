package com.mervyn.vaelith.worldgen.kingdom;

import com.mervyn.vaelith.block.LampBlock;
import com.mervyn.vaelith.registry.VaelithBlocks;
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
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CelestialWaterTest {

    private static final int SEEDS = 12;
    private static final ResourceLocation LANDING = ResourceLocation.parse("vaelith:gametest/landing");
    private static final Template PIER = new Template(3, 6, 5, List.of());
    private static final CitySettings DRAWN = CityCodecTest.city("celestial", """
            {"lamps": {"places": [{"near": "water", "reach": 6, "apart": 14}, {"near": "homes", "reach": 8, "apart": 14}, {"near": "axis", "reach": 10, "apart": 14}, {"apart": 24}]},
             "glow": {
               "upper_walls": [
                 {"height": 4, "level": 4, "out": 1, "apart": 3}, {"height": 7, "level": 7, "out": 1, "apart": 4}, {"height": 9, "level": 9, "out": 1, "apart": 5},
                 {"height": 12, "level": 12, "out": 2, "apart": 5}, {"height": 15, "level": 9, "out": 2, "apart": 6}],
               "street_fill": {"steps": 8, "level": 6, "height": 3, "apart": 7}, "lamp_pools": {"dead": 11, "rebuilt": 15, "sides": 3, "dead_sides": 2},
               "fade": {"near": 8, "per": 3, "most": 4}},
             "water": {
               "stars": {"block": "vaelith:pale_stone_lamp", "bright": 14, "darkens": 3, "apart": 16, "dead": 14, "rebuilt": 45, "from_shore": [4, 24],
                 "shapes": [[[0, 0], [2, 1], [4, 1], [6, 2]], [[0, 0], [3, 1], [1, 3]]], "pools": [[[0, 0], [2, -2], [-1, -3], [1, -5], [-2, -6]], [[0, 0], [2, 1], [-1, 2]]]},
               "glow": {"apart": 15, "sway": 9, "from_shore": 7, "dead": 10, "rebuilt": 13},
               "landings": {"template": "vaelith:gametest/landing", "most": 4, "apart": 40, "from_door": 26, "boat": {"at": [-1, 2, 2], "wood": "birch"}}}}""");
    private static List<KingdomLayout> plans;
    private static List<KingdomLayout> bare;

    @BeforeAll
    static void plan() {
        Map<ResourceLocation, Template> templates = KingdomPlannerTest.templates(CityCodecTest.city("celestial"));
        templates.put(LANDING, PIER);
        CitySettings without = CityCodecTest.cityWithout("celestial", "lamps", "glow", "water");
        bare = IntStream.range(0, SEEDS).mapToObj(seed -> KingdomPlanner.plan(without, templates, seed).orElseThrow()).toList();
        plans = IntStream.range(0, SEEDS).mapToObj(seed -> KingdomPlanner.plan(DRAWN, templates, seed).orElseThrow()).toList();
    }

    private static void everyPlan(KingdomPlannerTest.Check check) {
        IntStream.range(0, SEEDS).forEach(seed -> check.of(plans.get(seed), "seed " + seed));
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
        GlowSet drawn = DRAWN.glow();
        GlowSet rows = new GlowSet(drawn.upperWalls(), List.of(), Optional.empty(), Optional.empty(), drawn.fade());
        everyPlan((city, ctx) -> {
            List<Glow> glows = CityGlow.plan(city, rows, template -> 14);
            assertTrue(glows.stream().map(Glow::dead).distinct().count() > 5, ctx);
            int street = city.lots().stream().mapToInt(KingdomLayout.Lot::level).max().orElseThrow();
            for (Glow glow : glows) {
                Point at = new Point(glow.pos().getX(), glow.pos().getZ());
                assertTrue(glow.dead() >= 3 && glow.pos().getY() < street + 14, ctx + " " + glow);
                CityGlow.around(at, glow.dead()).filter(near -> city.ground().walkable(near.x(), near.z()))
                        .forEach(near -> assertTrue(CityBuilder.walk(near, at) + Math.abs(city.ground().level(near.x(), near.z()) - glow.pos().getY()) >= glow.dead(), ctx + " lights " + near + " with " + glow));
            }
        });
    }

    @Test
    void onlyBurningLampsHaveAPoolInADeadCity() {
        GlowSet pools = new GlowSet(List.of(), List.of(), Optional.empty(), DRAWN.glow().lampPools(), Optional.empty());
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
            WaterLights lights = WaterLights.plan(city, DRAWN.water().orElseThrow());
            assertEquals(lights, WaterLights.plan(city, DRAWN.water().orElseThrow()), ctx);
            KingdomGround ground = city.ground();
            List<Star> stars = lights.stars().orElseThrow().all();
            List<Glow> over = lights.glows().stream().filter(Glow::wet).toList();
            Set<Point> cells = new HashSet<>();
            stars.forEach(star -> assertTrue(ground.kind(star.at().x(), star.at().z()).is(KingdomGround.Trait.WET) && cells.add(star.at()), ctx + " " + star));
            long pools = over.stream().filter(glow -> ground.kind(glow.pos().getX(), glow.pos().getZ()) == Kind.POOL).count();
            System.out.println(ctx + " " + over.size() + " groups, " + pools + " in the pools, " + (lights.glows().size() - over.size()) + " lights over the lake");
            assertEquals(14, over.stream().filter(glow -> glow.dead() > 0).count(), ctx);
            assertEquals(45, over.size() - pools, ctx);
            assertTrue(pools >= 1 && stars.stream().filter(star -> ground.kind(star.at().x(), star.at().z()) == Kind.POOL).noneMatch(Star::lit), ctx);
            assertTrue(lights.glows().size() - over.size() > 20, ctx);
        });
    }

    @Test
    void theStarsLieInTheBed() {
        for (int seed : new int[]{0, 3}) {
            KingdomLayout city = plans.get(seed);
            WaterLights lights = WaterLights.plan(city, DRAWN.water().orElseThrow());
            List<StructurePiece> pieces = CityWorld.pieces(city, "celestial", DRAWN);
            CityWorld world = new CityWorld(at -> Blocks.STONE.defaultBlockState()).draw(pieces, CityWorld.chunks(pieces));
            KingdomGroundPiece landmark = pieces.stream().filter(KingdomGroundPiece.class::isInstance).map(KingdomGroundPiece.class::cast).filter(piece -> piece.quarter().equals(KingdomLayout.LANDMARK)).findFirst().orElseThrow();
            Set<BlockPos> dead = new HashSet<>(landmark.deadLights());
            Set<Point> seen = new HashSet<>();
            for (Star star : lights.stars().orElseThrow().all()) {
                BlockPos column = CityWorld.CENTRE.offset(star.at().x(), 0, star.at().z());
                BlockPos at = IntStream.rangeClosed(-20, 10).mapToObj(column::above).filter(pos -> world.block(pos).is(VaelithBlocks.PALE_STONE_LAMP.get())).findFirst().orElseThrow();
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
            assertTrue(landings.size() >= 3 && landings.size() <= 4, ctx + " has " + landings.size());
            assertTrue(landings.stream().map(Fixture::district).distinct().count() >= 2 && landings.stream().noneMatch(landing -> landing.district() == KingdomGround.LANDMARK), ctx);
            for (Fixture landing : landings) {
                assertTrue(landing.rect().cells().allMatch(at -> ground.kind(at.x(), at.z()) == Kind.WATER), ctx + " " + landing);
                assertTrue(landing.mouth().cells().allMatch(at -> ground.kind(at.x(), at.z()) == Kind.QUAY && ground.blocked(at.x(), at.z())), ctx + " " + landing);
                assertEquals(3, landing.mouth().sizeX() * landing.mouth().sizeZ(), ctx + " " + landing);
                assertEquals(3, landing.landing().orElseThrow().deep(), ctx);
                assertTrue(city.doors().stream().anyMatch(door -> CityBuilder.walk(door, landing.mouth().middle()) <= 26), ctx + " " + landing);
                assertTrue(landings.stream().allMatch(other -> other == landing || CityBuilder.walk(other.rect().middle(), landing.rect().middle()) >= 40), ctx + " " + landing);
            }
            WaterLights.plan(city, DRAWN.water().orElseThrow()).glows().forEach(glow -> assertTrue(landings.stream().map(Fixture::rect).noneMatch(rect -> rect.contains(glow.pos().getX(), glow.pos().getZ())), ctx + " " + glow));
        });
    }

    @Test
    void theKerbIsOpenAtALanding() {
        KingdomLayout city = plans.getFirst();
        List<StructurePiece> pieces = CityWorld.pieces(city, "celestial", DRAWN);
        CityWorld world = new CityWorld(at -> Blocks.STONE.defaultBlockState()).draw(pieces, CityWorld.chunks(pieces));
        city.fixtures().stream().filter(fixture -> fixture.landing().isPresent()).map(Fixture::mouth).flatMap(Rect::cells)
                .forEach(at -> assertTrue(world.block(CityWorld.CENTRE.offset(at.x(), city.ground().level(at.x(), at.z()), at.z())).isAir(), at.toString()));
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
    void theSettingsSurvive() {
        CitySettings again = CitySettings.CODEC.codec().parse(JsonOps.INSTANCE, CitySettings.CODEC.codec().encodeStart(JsonOps.INSTANCE, DRAWN).getOrThrow()).getOrThrow();
        assertEquals(DRAWN, again);
    }
}
