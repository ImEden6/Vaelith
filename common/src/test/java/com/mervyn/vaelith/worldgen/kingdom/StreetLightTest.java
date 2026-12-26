package com.mervyn.vaelith.worldgen.kingdom;

import com.mervyn.vaelith.worldgen.kingdom.KingdomGround.Kind;
import com.mervyn.vaelith.worldgen.kingdom.KingdomGround.Trait;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Lamp;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Point;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Rect;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;
import java.util.function.ToIntFunction;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StreetLightTest {

    private static final CitySettings DOMINION = CityCodecTest.city("dominion");
    private static final ToIntFunction<ResourceLocation> TALL = template -> Integer.MAX_VALUE;
    private static final int MOST_LIGHTS = 3000;
    private static final int LONGEST_DARK_WALK = 40;

    private static void everyPlan(KingdomPlannerTest.Check check) {
        List<KingdomLayout> plans = KingdomPlannerTest.plans("dominion");
        IntStream.range(0, plans.size()).forEach(seed -> check.of(plans.get(seed), "seed " + seed));
    }

    private static boolean isBeside(Set<Point> walked, Point lamp) {
        return walked.contains(lamp) || IntStream.range(0, 4).anyMatch(side -> walked.contains(lamp.step(side, 1)));
    }

    @Test
    void burningLampsKeepTheirDistance() {
        CitySettings.Spaced spacing = (CitySettings.Spaced) DOMINION.lamps().orElseThrow();
        everyPlan((city, ctx) -> {
            List<Point> burning = city.lamps().stream().filter(Lamp::lit).map(Lamp::at).toList();
            for (Point lamp : burning) {
                Set<Point> near = KingdomPlannerTest.near(city.ground(), lamp, spacing.least() - 1);
                assertEquals(List.of(), burning.stream().filter(other -> !other.equals(lamp) && isBeside(near, other)).toList(), ctx + " is too close to " + lamp);
            }
        });
    }

    @Test
    void theNextLightIsNeverFar() {
        everyPlan((city, ctx) -> {
            List<Point> lights = Stream.concat(city.lamps().stream().filter(Lamp::lit).map(Lamp::at),
                    Stream.concat(city.fixtures().stream().map(KingdomLayout.Fixture::rect), city.lots().stream().map(KingdomLayout.Lot::rect).filter(rect -> city.ground().kind(rect.minX(), rect.minZ()) == Kind.ALTAR)).map(Rect::middle)).toList();
            for (Lamp lamp : city.lamps()) {
                Set<Point> near = KingdomPlannerTest.near(city.ground(), lamp.at(), LONGEST_DARK_WALK);
                assertTrue(lights.stream().anyMatch(light -> isBeside(near, light)), ctx + " has no light near " + lamp);
            }
        });
    }

    @Test
    void lampsAreChosenTheSameWayTwice() {
        assertEquals(KingdomPlannerTest.plan("dominion", 5).lamps(), KingdomPlannerTest.plan("dominion", 5).lamps());
    }

    @Test
    void everyGlowHangsInTheOpen() {
        everyPlan((city, ctx) -> {
            KingdomGround ground = city.ground();
            List<Glow> glows = CityGlow.plan(city, DOMINION.glow(), TALL);
            assertTrue(glows.size() < MOST_LIGHTS, ctx + " has " + glows.size());
            for (Glow glow : glows) {
                Kind kind = ground.kind(glow.pos().getX(), glow.pos().getZ());
                assertTrue(kind != Kind.ROCK && !kind.is(Trait.SOLID), ctx + " has a glow in " + kind + " at " + glow.pos());
                assertTrue(glow.pos().getY() > ground.level(glow.pos().getX(), glow.pos().getZ()), ctx + " has a glow in the ground at " + glow.pos());
            }
        });
    }

    @Test
    void highGlowsNeverReachTheFloor() {
        GlowSet high = new GlowSet(DOMINION.glow().upperWalls(), DOMINION.glow().yards(), Optional.empty(), Optional.empty(), Optional.empty());
        everyPlan((city, ctx) -> CityGlow.plan(city, high, TALL).forEach(glow ->
                assertTrue(glow.dead() > 0 && glow.dead() <= glow.pos().getY() - city.ground().level(glow.pos().getX(), glow.pos().getZ()), ctx + " lights the floor under " + glow)));
    }

    @Test
    void poolsLieBesideTheirLampAndOnlyOnceRebuilt() {
        GlowSet pools = new GlowSet(List.of(), List.of(), Optional.empty(), DOMINION.glow().lampPools(), Optional.empty());
        everyPlan((city, ctx) -> {
            Set<Point> posts = new HashSet<>(city.lamps().stream().map(Lamp::at).toList());
            List<Glow> glows = CityGlow.plan(city, pools, TALL);
            assertFalse(glows.isEmpty());
            for (Glow glow : glows) {
                Point at = new Point(glow.pos().getX(), glow.pos().getZ());
                assertTrue(IntStream.range(0, 4).mapToObj(side -> at.step(side, 1)).anyMatch(posts::contains), ctx + " has a pool without a lamp at " + at);
                assertTrue(glow.dead() == 0 && glow.revived() == 0 && glow.rebuilt() > 0, ctx + " " + glow);
            }
        });
    }

    @Test
    void aCityWithoutGlowsStaysDark() {
        Predicate<KingdomLayout> dark = city -> CityGlow.plan(city, GlowSet.NONE, TALL).isEmpty();
        assertTrue(KingdomPlannerTest.plans("celestial").subList(0, 4).stream().allMatch(dark));
    }
}
