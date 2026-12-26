package com.mervyn.vaelith.worldgen.kingdom;

import com.mervyn.vaelith.worldgen.kingdom.CityBuilder.Mask;
import com.mervyn.vaelith.worldgen.kingdom.KingdomGround.Kind;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Point;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;

public record WaterLights(Optional<BedStars> stars, List<Glow> glows) {

    static final WaterLights NONE = new WaterLights(Optional.empty(), List.of());

    public record Star(Point at, boolean lit) {
        public static final Codec<Star> CODEC = RecordCodecBuilder.create(i -> i.group(
                Point.CODEC.fieldOf("at").forGetter(Star::at),
                Codec.BOOL.fieldOf("lit").forGetter(Star::lit)
        ).apply(i, Star::new));
    }

    public record BedStars(ResourceLocation block, int darkens, List<Star> all) {
        public static final Codec<BedStars> CODEC = RecordCodecBuilder.create(i -> i.group(
                ResourceLocation.CODEC.fieldOf("block").forGetter(BedStars::block),
                Codec.INT.fieldOf("darkens").forGetter(BedStars::darkens),
                Star.CODEC.listOf().fieldOf("all").forGetter(BedStars::all)
        ).apply(i, BedStars::new));
    }

    public static WaterLights plan(KingdomLayout layout, WaterSet settings) {
        Planner planner = new Planner(layout);
        settings.stars().ifPresent(set -> {
            planner.lakeStars(set);
            planner.poolStars(set);
        });
        settings.glow().ifPresent(planner::lakeGlow);
        return new WaterLights(settings.stars().map(set -> new BedStars(set.block(), set.darkens(), List.copyOf(planner.stars))), List.copyOf(planner.glows));
    }

    private static final class Planner {

        private static final int WAYS = 8;
        private static final long GROUP_SALT = 75;
        private static final long SHAPE_SALT = 76;
        private static final long POOL_SALT = 77;
        private static final long SWAY_SALT = 78;

        private final KingdomLayout layout;
        private final KingdomGround ground;
        private final Mask lake;
        private final Mask.Distance fromShore;
        private final List<Star> stars = new ArrayList<>();
        private final List<Glow> glows = new ArrayList<>();

        private Planner(KingdomLayout layout) {
            this.layout = layout;
            this.ground = layout.ground();
            this.lake = Mask.of((x, z) -> ground.kind(x, z) == Kind.WATER && layout.fixtures().stream().noneMatch(fixture -> fixture.rect().contains(x, z)));
            this.fromShore = Mask.of(ground::walkable).distance();
        }

        private void lakeStars(WaterSet.Stars set) {
            Mask open = lake.shrunk(1);
            List<Point> spots = new ArrayList<>();
            CityBuilder.everywhere((x, z) -> {
                if (open.at(x, z)) {
                    spots.add(new Point(x, z));
                }
            });
            spots.sort(Comparator.<Point, Boolean>comparing(at -> !isInSight(at, set)).thenComparingDouble(at -> roll(GROUP_SALT, at)));
            List<Point> taken = new ArrayList<>();
            for (Point at : spots) {
                if (taken.size() < set.rebuilt() && taken.stream().noneMatch(other -> CityBuilder.walk(other, at) < set.apart())) {
                    List<Point> group = turned(set.shapes(), (int) (roll(SHAPE_SALT, at) * set.shapes().size() * WAYS)).stream().map(off -> new Point(at.x() + off.x(), at.z() + off.z())).toList();
                    if (group.stream().allMatch(star -> open.at(star.x(), star.z()) && stars.stream().noneMatch(other -> CityBuilder.walk(other.at(), star) <= set.darkens()))) {
                        add(group, ground.level(at.x(), at.z()), taken.size() < set.dead(), set.bright());
                        taken.add(at);
                    }
                }
            }
        }

        private boolean isInSight(Point at, WaterSet.Stars set) {
            return set.fromShore().isValueInRange(fromShore.at(at.x(), at.z()));
        }

        private void poolStars(WaterSet.Stars set) {
            Mask pools = Mask.of((x, z) -> ground.kind(x, z) == Kind.POOL && CityGlow.beside(new Point(x, z)).allMatch(at -> ground.kind(at.x(), at.z()) == Kind.POOL));
            int ways = set.pools().size() * WAYS;
            pools.pieces().forEach(pool -> {
                Point middle = pool.bounds().middle();
                int first = (int) (roll(POOL_SALT, middle) * ways);
                IntStream.range(0, ways).mapToObj(way -> around(middle, turned(set.pools(), (first + way) % ways))).filter(group -> group.stream().allMatch(star -> pool.at(star.x(), star.z()))).findFirst()
                        .ifPresent(group -> add(group, ground.level(middle.x(), middle.z()) - KingdomGroundPiece.POOL_DEPTH, false, set.bright()));
            });
        }

        private static List<Point> turned(List<List<Point>> shapes, int way) {
            return shapes.get(way / WAYS).stream().map(at -> (way % WAYS < 4 ? at : new Point(-at.x(), at.z())).turned(way)).toList();
        }

        private static List<Point> around(Point middle, List<Point> group) {
            int x = middle.x() - (int) Math.round(group.stream().mapToInt(Point::x).average().orElseThrow());
            int z = middle.z() - (int) Math.round(group.stream().mapToInt(Point::z).average().orElseThrow());
            return group.stream().map(at -> new Point(at.x() + x, at.z() + z)).toList();
        }

        private void add(List<Point> group, int overTheBed, boolean lit, int bright) {
            group.forEach(at -> stars.add(new Star(at, lit)));
            glows.add(new Glow(new BlockPos(group.getFirst().x(), overTheBed, group.getFirst().z()), lit ? bright : 0, bright, bright, true));
        }

        private void lakeGlow(WaterSet.LakeGlow set) {
            int surface = layout.waterLevel().orElseThrow();
            CityBuilder.everywhere((x, z) -> {
                if (Math.floorMod(x, set.apart()) != 0 || Math.floorMod(z, set.apart()) != 0) {
                    return;
                }
                Point corner = new Point(x, z);
                Point at = new Point(x + (int) (roll(SWAY_SALT, corner) * set.sway()), z + (int) (roll(SWAY_SALT + 1, corner) * set.sway()));
                if (lake.at(at.x(), at.z()) && fromShore.at(at.x(), at.z()) >= set.fromShore()) {
                    int most = CityGlow.toTheGround(ground, at, surface, Math.max(set.dead(), set.rebuilt()));
                    int rebuilt = Math.min(most, set.rebuilt());
                    glows.add(new Glow(new BlockPos(at.x(), surface, at.z()), Math.min(most, set.dead()), rebuilt, rebuilt));
                }
            });
        }

        private double roll(long salt, Point at) {
            return KingdomCavern.hash01(layout.cavern().seed() + salt, at.x(), at.z());
        }
    }
}
