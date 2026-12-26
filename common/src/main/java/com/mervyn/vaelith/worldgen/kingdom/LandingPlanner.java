package com.mervyn.vaelith.worldgen.kingdom;

import com.mervyn.vaelith.worldgen.kingdom.KingdomGround.Kind;
import com.mervyn.vaelith.worldgen.kingdom.KingdomGround.Trait;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Fixture;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Landing;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Point;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Rect;
import com.mervyn.vaelith.worldgen.kingdom.KingdomPlanner.Template;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.IntStream;

final class LandingPlanner {

    private static final int OPEN_WATER = 3;
    private static final int WAY = 3;
    private static final long LANDING_SALT = 74;
    private static final Set<Kind> CROSSINGS = EnumSet.of(Kind.BRIDGE, Kind.STEPS);

    private final KingdomGround ground;
    private final List<Point> doors;
    private final WaterSet.Landings set;
    private final Template size;
    private final int surface;

    private LandingPlanner(KingdomGround ground, List<Point> doors, WaterSet.Landings set, Template size, int surface) {
        this.ground = ground;
        this.doors = doors;
        this.set = set;
        this.size = size;
        this.surface = surface;
    }

    static List<Fixture> plan(KingdomGround ground, List<Point> doors, WaterSet.Landings set, Template size, int surface, long seed) {
        LandingPlanner planner = new LandingPlanner(ground, doors, set, size, surface);
        List<Fixture> open = new ArrayList<>();
        CityBuilder.everywhere((x, z) -> {
            if (ground.kind(x, z) == Kind.QUAY && ground.quarter(x, z) != KingdomGround.LANDMARK) {
                IntStream.range(0, 4).forEach(side -> planner.at(new Point(x, z), side).ifPresent(open::add));
            }
        });
        open.sort(Comparator.comparingDouble(landing -> KingdomCavern.hash01(seed + LANDING_SALT, landing.rect().minX(), landing.rect().minZ())));
        List<Fixture> chosen = new ArrayList<>();
        for (boolean oneEach : new boolean[]{true, false}) {
            for (Fixture landing : open) {
                if (chosen.size() < set.most() && chosen.stream().noneMatch(other -> oneEach && other.district() == landing.district() || CityBuilder.walk(other.rect().middle(), landing.rect().middle()) < set.apart())) {
                    chosen.add(landing);
                }
            }
        }
        return chosen;
    }

    private Optional<Fixture> at(Point middle, int side) {
        Point left = middle.step(side + 1, (size.sizeX() - 1) / 2);
        Point right = middle.step(side + 3, size.sizeX() / 2);
        Rect rect = Rect.between(left.step(side, 1), right.step(side, size.sizeZ()));
        Rect water = Rect.between(left.step(side + 1, OPEN_WATER).step(side, 1), right.step(side + 3, OPEN_WATER).step(side, size.sizeZ() + OPEN_WATER));
        int level = ground.level(middle.x(), middle.z());
        boolean fits = Rect.between(left, right).cells().allMatch(at -> isMouth(at, level) && isStreet(at.step(side + 2, 1), level))
                && Rect.between(left, right).inflate(WAY).cells().noneMatch(at -> ground.kind(at.x(), at.z()).is(Trait.WALKABLE) && ground.blocked(at.x(), at.z()))
                && water.cells().allMatch(at -> ground.kind(at.x(), at.z()) == Kind.WATER)
                && doors.stream().anyMatch(door -> ground.level(door.x(), door.z()) == level && CityBuilder.walk(door, middle) <= set.fromDoor());
        int bed = ground.level(rect.minX(), rect.minZ());
        return fits ? Optional.of(new Fixture(ground.quarter(middle.x(), middle.z()), set.dead().orElse(set.template()), rect, side, bed, false, Optional.of(new Landing(set.template(), surface - bed, set.boat())))) : Optional.empty();
    }

    private boolean isMouth(Point at, int level) {
        return ground.kind(at.x(), at.z()) == Kind.QUAY && isStreet(at, level) && CityGlow.beside(at).noneMatch(next -> CROSSINGS.contains(ground.kind(next.x(), next.z())));
    }

    private boolean isStreet(Point at, int level) {
        return ground.walkable(at.x(), at.z()) && ground.level(at.x(), at.z()) == level;
    }
}
