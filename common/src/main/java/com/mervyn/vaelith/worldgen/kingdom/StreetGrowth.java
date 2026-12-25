package com.mervyn.vaelith.worldgen.kingdom;

import com.mervyn.vaelith.worldgen.kingdom.KingdomGround.Kind;
import com.mervyn.vaelith.worldgen.kingdom.KingdomGround.Trait;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Lamp;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Point;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Rect;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.List;
import java.util.stream.IntStream;
import java.util.stream.Stream;

final class StreetGrowth {

    private static final int FAR = 99;
    private static final long PATCH_SALT = 42;

    private final KingdomGround ground;
    private final Rect area;
    private final RoadSet.Growth growth;
    private final long seed;
    private final int[] fromLamp;
    private final int[] fromPatch;

    private StreetGrowth(KingdomLayout layout, RoadSet.Growth growth) {
        this.ground = layout.ground();
        this.area = ground.area();
        this.growth = growth;
        this.seed = layout.cavern().seed() + PATCH_SALT;
        this.fromLamp = new int[area.sizeX() * area.sizeZ()];
        this.fromPatch = new int[fromLamp.length];
        Arrays.fill(fromLamp, FAR);
        Arrays.fill(fromPatch, FAR);
        spread(fromLamp, layout.lamps().stream().filter(Lamp::lit).map(Lamp::at).toList(), growth.fromLight());
    }

    static List<Point> plan(KingdomLayout layout, RoadSet.Growth growth) {
        return new StreetGrowth(layout, growth).plan();
    }

    private List<Point> plan() {
        List<Point> open = new ArrayList<>();
        for (int x = area.minX(); x <= area.maxX(); x++) {
            for (int z = area.minZ(); z <= area.maxZ(); z++) {
                Point at = new Point(x, z);
                if (isStreet(at) && fromLamp[cell(at)] >= growth.fromLight() && sides(at).anyMatch(this::isEdge)) {
                    open.add(at);
                }
            }
        }
        List<Point> grown = new ArrayList<>();
        for (Point at : open) {
            if (fromPatch[cell(at)] >= growth.apart()) {
                int turn = (int) (KingdomCavern.hash01(seed, at.x(), at.z()) * 4);
                List<Point> patch = Stream.concat(Stream.of(at), IntStream.range(0, 4).mapToObj(side -> at.step(side + turn, 1)).filter(near -> isStreet(near) && level(near) == level(at)))
                        .limit(growth.size()).toList();
                grown.addAll(patch);
                spread(fromPatch, List.of(at), growth.apart());
            }
        }
        return grown;
    }

    private void spread(int[] steps, List<Point> from, int far) {
        Deque<Point> next = new ArrayDeque<>(from);
        from.forEach(at -> steps[cell(at)] = 0);
        while (!next.isEmpty()) {
            Point here = next.poll();
            int step = steps[cell(here)] + 1;
            if (step > far) {
                continue;
            }
            for (int side = 0; side < 4; side++) {
                Point at = here.step(side, 1);
                if (area.contains(at.x(), at.z()) && steps[cell(at)] > step && !ground.kind(at.x(), at.z()).is(Trait.SOLID) && Math.abs(level(at) - level(here)) <= 1) {
                    steps[cell(at)] = step;
                    next.add(at);
                }
            }
        }
    }

    private boolean isStreet(Point at) {
        return ground.kind(at.x(), at.z()) == Kind.STREET && !ground.blocked(at.x(), at.z());
    }

    private boolean isEdge(Point at) {
        Kind kind = ground.kind(at.x(), at.z());
        return ground.blocked(at.x(), at.z()) || !kind.is(Trait.WALKABLE) && kind != Kind.ROCK && kind != Kind.BARE;
    }

    private int level(Point at) {
        return ground.level(at.x(), at.z());
    }

    private static Stream<Point> sides(Point at) {
        return IntStream.range(0, 4).mapToObj(side -> at.step(side, 1));
    }

    private int cell(Point at) {
        return (at.z() - area.minZ()) * area.sizeX() + at.x() - area.minX();
    }
}
