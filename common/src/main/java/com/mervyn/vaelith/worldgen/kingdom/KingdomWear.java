package com.mervyn.vaelith.worldgen.kingdom;

import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Lamp;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Lot;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Point;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Rect;
import com.mervyn.vaelith.worldgen.kingdom.WearSet.Placed;
import com.mervyn.vaelith.worldgen.kingdom.WearSet.Spots;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.IntStream;
import java.util.stream.Stream;

public record KingdomWear(List<Site> sites) {

    public enum Kind { ROADSIDE, FALLEN_LAMP, LITTER, BED, SMALL_BED, TREE }

    public record Site(Kind kind, int pick, Point at, int turns, int level, int district) {
    }

    static final int WIDE = 5;
    static final int DEEP = 3;
    static final int BED_DEEP = 4;
    static final int SMALL_BED = 3;
    static final int LITTER_LONG = 4;
    static final int LITTER_DEEP = 2;
    static final int CLEAR_OF_LITTER = 3;
    static final int FALLEN_LONG = 5;
    static final int FALLEN_DEEP = 2;
    private static final int ROADSIDES_APART = 14;
    private static final int LITTER_APART = 18;
    private static final int FALLEN_APART = 24;
    private static final int BEDS_APART = 2;
    private static final int TO_STREET = 3;
    private static final int LAMP_REACH = 6;
    private static final long ROADSIDE_SALT = 22;
    private static final long LITTER_SALT = 23;
    private static final long FALLEN_SALT = 25;
    private static final long BED_SALT = 26;
    private static final long TREE_SALT = 27;
    private static final long SMALL_BED_SALT = 29;

    private static final Set<KingdomGround.Kind> STREET = EnumSet.of(KingdomGround.Kind.STREET);
    private static final Set<KingdomGround.Kind> LAWN = EnumSet.of(KingdomGround.Kind.GARDEN);
    private static final Set<KingdomGround.Kind> YARD = EnumSet.of(KingdomGround.Kind.COURT, KingdomGround.Kind.GARDEN);
    private static final Set<KingdomGround.Kind> KERBED = EnumSet.of(KingdomGround.Kind.STREET, KingdomGround.Kind.QUAY, KingdomGround.Kind.PATH, KingdomGround.Kind.AVENUE);
    private static final Set<KingdomGround.Kind> YARD_WALLS = EnumSet.of(KingdomGround.Kind.WALL, KingdomGround.Kind.HIGH_WALL, KingdomGround.Kind.LOW_WALL,
            KingdomGround.Kind.PARAPET, KingdomGround.Kind.GARDEN);
    private static final Set<KingdomGround.Kind> HEAP_BACKS = EnumSet.of(KingdomGround.Kind.WALL, KingdomGround.Kind.HIGH_WALL, KingdomGround.Kind.LOW_WALL,
            KingdomGround.Kind.INFILL, KingdomGround.Kind.PARAPET);
    private static final Set<KingdomGround.Kind> CROWDED = EnumSet.of(KingdomGround.Kind.BUILDING, KingdomGround.Kind.INFILL, KingdomGround.Kind.WALL, KingdomGround.Kind.HIGH_WALL,
            KingdomGround.Kind.ROCK, KingdomGround.Kind.BARE);

    public record Choices(Map<Kind, Integer> counts, List<Set<Point>> trees) {
    }

    private record Open(Kind kind, Rect rect, int turns) {

        private Point corner() {
            return new Point(turns == 0 || turns == 3 ? rect.minX() : rect.maxX(), turns < 2 ? rect.minZ() : rect.maxZ());
        }
    }

    private interface Fits {
        boolean at(Rect rect, int turns);
    }

    public static KingdomWear plan(KingdomLayout layout, Map<Kind, Integer> choices) {
        return plan(layout, new Choices(choices, List.of()));
    }

    public static KingdomWear plan(KingdomLayout layout, Choices choices) {
        return plan(layout, choices, Set.of());
    }

    public static KingdomWear plan(KingdomLayout layout, Choices choices, Set<Point> built) {
        return new Planner(layout, choices, built).plan();
    }

    public static List<Placed> planSpots(KingdomLayout layout, List<Spots> spots, Set<Point> built) {
        return List.of();
    }

    private static final class Planner {

        private final KingdomLayout layout;
        private final KingdomGround ground;
        private final Map<Kind, Integer> choices;
        private final List<Set<Point>> trees;
        private final Set<Point> built;
        private final List<Rect> fronts;
        private final List<Rect> taken = new ArrayList<>();
        private final List<Site> sites = new ArrayList<>();

        private Planner(KingdomLayout layout, Choices choices, Set<Point> built) {
            this.layout = layout;
            this.ground = layout.ground();
            this.choices = choices.counts;
            this.trees = choices.trees;
            this.built = built;
            this.fronts = Stream.of(Stream.of(layout.landmark().rect(), layout.hutPlot().rect()), layout.lots().stream().map(Lot::rect), layout.fixtures().stream().map(KingdomLayout.Fixture::rect))
                    .flatMap(rects -> rects).toList();
        }

        private KingdomWear plan() {
            scatter(Kind.ROADSIDE, WIDE, DEEP, ROADSIDES_APART, ROADSIDE_SALT, this::isBesideAStreet);
            scatter(Kind.FALLEN_LAMP, FALLEN_LONG, FALLEN_DEEP, FALLEN_APART, FALLEN_SALT, this::isAlongAWall);
            scatter(Kind.LITTER, LITTER_LONG, LITTER_DEEP, LITTER_APART, LITTER_SALT, this::isAHeap);
            scatter(Kind.BED, WIDE, BED_DEEP, BEDS_APART, BED_SALT, (rect, turns) -> isFree(rect, LAWN) && !hasAKerb(rect));
            scatter(Kind.SMALL_BED, SMALL_BED, SMALL_BED, BEDS_APART, SMALL_BED_SALT, (rect, turns) -> isFree(rect, LAWN) && !hasAKerb(rect));
            if (choices.get(Kind.TREE) > 0) {
                layout.trees().forEach(this::plant);
            }
            return new KingdomWear(List.copyOf(sites));
        }

        private void plant(Point tree) {
            int first = (int) (hash(TREE_SALT, tree) * 4);
            int pick = (int) (hash(TREE_SALT + 1, tree) * choices.get(Kind.TREE));
            int shapes = trees.size();
            int best = shapes == 0 ? 0 : IntStream.range(0, 4 * shapes).boxed()
                    .min(Comparator.comparingLong(way -> crowding(tree, trees.get((pick + way / 4) % shapes), first + way))).orElseThrow();
            add(new Open(Kind.TREE, new Rect(tree.x(), tree.z(), tree.x(), tree.z()), first + best & 3), (pick + best / 4) % choices.get(Kind.TREE));
        }

        private long crowding(Point tree, Set<Point> shape, int turns) {
            return shape.stream().map(off -> off.turned(turns)).map(off -> new Point(tree.x() + off.x(), tree.z() + off.z())).filter(at -> !at.equals(tree))
                    .filter(at -> CROWDED.contains(ground.kind(at.x(), at.z())) || ground.blocked(at.x(), at.z()) || ground.level(at.x(), at.z()) > ground.level(tree.x(), tree.z())).count();
        }

        private void scatter(Kind kind, int wide, int deep, int apart, long salt, Fits fits) {
            if (choices.get(kind) == 0) {
                return;
            }
            List<Open> open = new ArrayList<>();
            Rect area = ground.area();
            for (int turns = 0; turns < 4; turns++) {
                int sizeX = (turns & 1) == 0 ? wide : deep;
                int sizeZ = (turns & 1) == 0 ? deep : wide;
                for (int x = area.minX(); x + sizeX - 1 <= area.maxX(); x++) {
                    for (int z = area.minZ(); z + sizeZ - 1 <= area.maxZ(); z++) {
                        Rect rect = new Rect(x, z, x + sizeX - 1, z + sizeZ - 1);
                        if (fits.at(rect, turns)) {
                            open.add(new Open(kind, rect, turns));
                        }
                    }
                }
            }
            open.sort(Comparator.comparingDouble(site -> hash(salt, site.corner())));
            List<Rect> placed = new ArrayList<>();
            for (Open site : open) {
                if (placed.stream().noneMatch(site.rect.inflate(apart)::intersects) && taken.stream().noneMatch(site.rect.inflate(1)::intersects)) {
                    add(site, placed.size() % choices.get(kind));
                    placed.add(site.rect);
                    taken.add(site.rect);
                }
            }
        }

        private void add(Open site, int pick) {
            Point at = site.corner();
            sites.add(new Site(site.kind, pick, at, site.turns, ground.level(at.x(), at.z()), ground.quarter(at.x(), at.z())));
        }

        private double hash(long salt, Point at) {
            return KingdomCavern.hash01(layout.cavern().seed() + salt, at.x(), at.z());
        }

        private boolean isBesideAStreet(Rect rect, int turns) {
            Point middle = new Point((rect.minX() + rect.maxX()) / 2, (rect.minZ() + rect.maxZ()) / 2).step(turns, DEEP / 2 + TO_STREET);
            return ground.kind(middle.x(), middle.z()).is(KingdomGround.Trait.PAVED) && ground.level(middle.x(), middle.z()) == ground.level(rect.minX(), rect.minZ())
                    && isFree(rect.inflate(1), YARD) && !hasAKerb(rect.inflate(1));
        }

        private boolean isAlongAWall(Rect rect, int turns) {
            return isFree(rect, STREET)
                    && ends(rect, turns + 2).allMatch(at -> YARD_WALLS.contains(ground.kind(at.x(), at.z())))
                    && isOffTheFronts(rect)
                    && ends(rect, turns).allMatch(at -> ground.walkable(at.x(), at.z()))
                    && layout.lamps().stream().map(Lamp::at).noneMatch(lamp -> rect.inflate(LAMP_REACH).contains(lamp.x(), lamp.z()));
        }

        private boolean isAHeap(Rect rect, int turns) {
            return isFree(rect, STREET)
                    && ends(rect, turns + 2).allMatch(at -> HEAP_BACKS.contains(ground.kind(at.x(), at.z())))
                    && isOffTheFronts(rect)
                    && ends(rect, turns).allMatch(at -> IntStream.range(0, CLEAR_OF_LITTER).mapToObj(far -> at.step(turns, far))
                            .allMatch(front -> ground.walkable(front.x(), front.z()) && ground.level(front.x(), front.z()) == ground.level(rect.minX(), rect.minZ())))
                    && layout.lamps().stream().filter(Lamp::lit).map(Lamp::at).anyMatch(lamp -> rect.inflate(LAMP_REACH).contains(lamp.x(), lamp.z()));
        }

        private boolean isOffTheFronts(Rect rect) {
            return fronts.stream().noneMatch(rect.inflate(1)::intersects);
        }

        private static Stream<Point> ends(Rect rect, int side) {
            return cells(rect).map(at -> at.step(side, 1)).filter(at -> !rect.contains(at.x(), at.z()));
        }

        private boolean isFree(Rect rect, Set<KingdomGround.Kind> kinds) {
            int level = ground.level(rect.minX(), rect.minZ());
            for (int x = rect.minX(); x <= rect.maxX(); x++) {
                for (int z = rect.minZ(); z <= rect.maxZ(); z++) {
                    if (!kinds.contains(ground.kind(x, z)) || ground.blocked(x, z) || ground.level(x, z) != level || built.contains(new Point(x, z))) {
                        return false;
                    }
                }
            }
            return true;
        }

        private boolean hasAKerb(Rect rect) {
            return cells(rect).filter(at -> ground.kind(at.x(), at.z()) == KingdomGround.Kind.GARDEN)
                    .anyMatch(at -> IntStream.range(0, 4).mapToObj(side -> at.step(side, 1)).anyMatch(next -> KERBED.contains(ground.kind(next.x(), next.z()))));
        }

        private static Stream<Point> cells(Rect rect) {
            return IntStream.rangeClosed(rect.minX(), rect.maxX()).boxed().flatMap(x -> IntStream.rangeClosed(rect.minZ(), rect.maxZ()).mapToObj(z -> new Point(x, z)));
        }
    }
}
