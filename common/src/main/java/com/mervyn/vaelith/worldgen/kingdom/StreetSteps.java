package com.mervyn.vaelith.worldgen.kingdom;

import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Point;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Rect;

import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Deque;
import java.util.stream.IntStream;

final class StreetSteps {

    static final int CUT_OFF = Integer.MAX_VALUE;

    private final KingdomGround ground;
    private final Rect area;
    private final int[] steps;

    StreetSteps(KingdomGround ground) {
        this.ground = ground;
        this.area = ground.area();
        this.steps = new int[area.sizeX() * area.sizeZ()];
        Arrays.fill(steps, CUT_OFF);
    }

    void startAt(Point start) {
        Deque<Point> next = new ArrayDeque<>();
        steps[cell(start.x(), start.z())] = 0;
        next.add(start);
        while (!next.isEmpty()) {
            Point here = next.poll();
            int far = at(here.x(), here.z()) + 1;
            for (int side = 0; side < 4; side++) {
                Point to = here.step(side, 1);
                if (ground.walkable(to.x(), to.z()) && at(to.x(), to.z()) > far && Math.abs(ground.level(to.x(), to.z()) - ground.level(here.x(), here.z())) <= 1) {
                    steps[cell(to.x(), to.z())] = far;
                    next.add(to);
                }
            }
        }
    }

    int at(int x, int z) {
        return area.contains(x, z) ? steps[cell(x, z)] : CUT_OFF;
    }

    int beside(Point post) {
        return IntStream.rangeClosed(-1, 1).flatMap(dx -> IntStream.rangeClosed(-1, 1).map(dz -> at(post.x() + dx, post.z() + dz))).min().orElse(CUT_OFF);
    }

    private int cell(int x, int z) {
        return (x - area.minX()) * area.sizeZ() + z - area.minZ();
    }
}
