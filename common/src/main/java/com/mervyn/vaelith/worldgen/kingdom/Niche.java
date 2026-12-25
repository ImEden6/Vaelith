package com.mervyn.vaelith.worldgen.kingdom;

import com.mervyn.vaelith.worldgen.kingdom.KingdomGround.Kind;
import com.mervyn.vaelith.worldgen.kingdom.KingdomGround.Trait;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Point;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Rect;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.IntStream;

public record Niche(Point at, int side, int foot, boolean light) {

    public static final Codec<Niche> CODEC = RecordCodecBuilder.create(i -> i.group(
            Point.CODEC.fieldOf("at").forGetter(Niche::at),
            Codec.intRange(0, 3).fieldOf("side").forGetter(Niche::side),
            Codec.INT.fieldOf("foot").forGetter(Niche::foot),
            Codec.BOOL.fieldOf("light").forGetter(Niche::light)
    ).apply(i, Niche::new));

    static final int BAY = 9;
    static final int OPEN_FROM = 2;
    static final int OPEN_TO = BAY - 2;
    static final int LEAST_DROP = 5;
    private static final int LIGHT_EVERY = 3;
    private static final Set<Kind> HOLLOW = EnumSet.of(Kind.ROCK, Kind.BARE, Kind.CHASM, Kind.WATER, Kind.POOL, Kind.BRIDGE, Kind.STEPS);

    public Point along(int far) {
        return at.step(side + 1, far);
    }

    static List<Niche> plan(KingdomLayout layout) {
        KingdomGround ground = layout.ground();
        Rect area = ground.area();
        Set<Point> hung = new HashSet<>();
        layout.brackets().forEach(fire -> hung.add(fire.at()));
        List<Niche> niches = new ArrayList<>();
        for (int side = 0; side < 4; side++) {
            for (int x = area.minX(); x <= area.maxX(); x++) {
                for (int z = area.minZ(); z <= area.maxZ(); z++) {
                    Point start = new Point(x, z);
                    int drop = drop(ground, start, side);
                    if (drop >= LEAST_DROP && !goesOn(ground, start, start.step(side + 3, 1), side, drop)) {
                        fill(ground, start, side, drop, hung, niches);
                    }
                }
            }
        }
        return niches;
    }

    private static void fill(KingdomGround ground, Point start, int side, int drop, Set<Point> hung, List<Niche> niches) {
        int length = 1;
        while (goesOn(ground, start, start.step(side + 1, length), side, drop)) {
            length++;
        }
        int foot = ground.level(start.x(), start.z()) - drop;
        int placed = 0;
        for (int from = (length - 1) % BAY / 2; from + BAY < length; ) {
            Niche niche = new Niche(start.step(side + 1, from), side, foot, placed % LIGHT_EVERY == 1);
            if (IntStream.rangeClosed(OPEN_FROM, OPEN_TO).mapToObj(niche::along).map(at -> at.step(side, 1)).anyMatch(hung::contains)) {
                from++;
            } else {
                niches.add(niche);
                placed++;
                from += BAY;
            }
        }
    }

    private static boolean goesOn(KingdomGround ground, Point from, Point to, int side, int drop) {
        return drop(ground, to, side) == drop && ground.level(from.x(), from.z()) == ground.level(to.x(), to.z()) && ground.quarter(from.x(), from.z()) == ground.quarter(to.x(), to.z());
    }

    private static int drop(KingdomGround ground, Point at, int side) {
        int level = ground.level(at.x(), at.z());
        Point front = at.step(side, 1);
        if (level - ground.level(front.x(), front.z()) < LEAST_DROP) {
            return 0;
        }
        Kind below = ground.kind(front.x(), front.z());
        boolean seen = below == Kind.CHASM || below == Kind.GARDEN || below.is(Trait.WALKABLE) && !HOLLOW.contains(below);
        return seen && IntStream.rangeClosed(0, 2).mapToObj(in -> at.step(side, -in)).allMatch(in -> !HOLLOW.contains(ground.kind(in.x(), in.z())) && ground.level(in.x(), in.z()) == level)
                ? level - ground.level(front.x(), front.z()) : 0;
    }
}
