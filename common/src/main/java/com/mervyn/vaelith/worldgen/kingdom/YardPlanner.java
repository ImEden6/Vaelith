package com.mervyn.vaelith.worldgen.kingdom;

import com.mervyn.vaelith.worldgen.kingdom.KingdomGround.Kind;
import com.mervyn.vaelith.worldgen.kingdom.KingdomGround.Trait;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Lot;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Point;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Rect;
import com.mervyn.vaelith.worldgen.kingdom.RoadSet.Slab;
import com.mervyn.vaelith.worldgen.kingdom.WearSet.Cover;
import com.mervyn.vaelith.worldgen.kingdom.WearSet.Part;
import com.mervyn.vaelith.worldgen.kingdom.WearSet.Placed;
import com.mervyn.vaelith.worldgen.kingdom.WearSet.Prop;
import com.mervyn.vaelith.worldgen.kingdom.WearSet.Yards;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;

public final class YardPlanner {

    private static final int FROM_THE_GATE = 4;
    private static final int FROM_THE_TREE = 3;
    private static final int CROWN = 2;
    private static final int CLUMPS = 2;
    private static final int CLUMP_REACH = 2;
    private static final double THICK = 0.75;
    private static final double THINNER = 0.2;
    private static final double LOOSE = 0.08;
    private static final double RAGGED = 1.9;
    private static final long COVER_SALT = 63;
    private static final long EDGE_SALT = 64;
    private static final long TREE_SALT = 65;
    private static final long PURPOSE_SALT = 66;
    private static final long TUFT_SALT = 67;

    private static final Set<Kind> YARD = EnumSet.of(Kind.COURT, Kind.GARDEN);
    private static final Set<Kind> BACKS = EnumSet.of(Kind.BUILDING, Kind.INFILL, Kind.WALL, Kind.HIGH_WALL);
    private static final Set<Kind> SOLID = EnumSet.of(Kind.BUILDING, Kind.INFILL, Kind.WALL, Kind.HIGH_WALL, Kind.ROCK, Kind.BARE);

    private record Yard(Lot home, Set<Point> cells, Point gate, Set<Point> path) {
    }

    private final KingdomLayout layout;
    private final KingdomGround ground;
    private final Yards yards;
    private final List<Prop> trees;
    private final Set<Point> taken;
    private final List<Point> gates = new ArrayList<>();
    private final List<Placed> placed = new ArrayList<>();

    private YardPlanner(KingdomLayout layout, Yards yards, List<Prop> trees, Set<Point> taken) {
        this.layout = layout;
        this.ground = layout.ground();
        this.yards = yards;
        this.trees = trees;
        this.taken = taken;
    }

    public static List<Placed> plan(KingdomLayout layout, Yards yards, List<Prop> trees, Set<Point> taken) {
        YardPlanner planner = new YardPlanner(layout, yards, trees, taken);
        Map<Integer, Integer> turns = new HashMap<>();
        List<Yard> found = planner.find();
        found.forEach(yard -> planner.gates.add(yard.gate));
        found.forEach(yard -> planner.furnish(yard, turns.merge(yard.home.district(), 1, Integer::sum) - 1));
        return planner.placed;
    }

    private List<Yard> find() {
        Set<Point> cells = new LinkedHashSet<>();
        ground.area().cells().filter(at -> ground.kind(at.x(), at.z()) == Kind.GARDEN).forEach(soil -> new Rect(soil.x(), soil.z(), soil.x(), soil.z()).inflate(yards.reach()).cells()
                .filter(at -> YARD.contains(ground.kind(at.x(), at.z())) && ground.level(at.x(), at.z()) == ground.level(soil.x(), soil.z())
                        && (!ground.blocked(at.x(), at.z()) || layout.trees().contains(at))).forEach(cells::add));
        Map<Integer, Set<Point>> owned = new TreeMap<>();
        for (Point at : cells) {
            int district = ground.quarter(at.x(), at.z());
            IntStream.range(0, layout.lots().size()).filter(lot -> layout.lots().get(lot).district() == district).boxed()
                    .min(Comparator.comparingInt(lot -> gap(at, layout.lots().get(lot).rect()))).ifPresent(lot -> owned.computeIfAbsent(lot, key -> new LinkedHashSet<>()).add(at));
        }
        List<Yard> found = new ArrayList<>();
        owned.forEach((lot, all) -> {
            Set<Point> left = new LinkedHashSet<>(all);
            while (!left.isEmpty()) {
                Set<Point> piece = spread(left.iterator().next(), left).keySet();
                left.removeAll(piece);
                if (piece.size() >= yards.least()) {
                    yard(layout.lots().get(lot), new LinkedHashSet<>(piece)).ifPresent(found::add);
                }
            }
        });
        return found;
    }

    private Optional<Yard> yard(Lot home, Set<Point> cells) {
        double middleX = cells.stream().mapToInt(Point::x).average().orElseThrow();
        double middleZ = cells.stream().mapToInt(Point::z).average().orElseThrow();
        Comparator<Point> inTheMiddle = Comparator.<Point>comparingDouble(at -> Math.abs(at.x() - middleX) + Math.abs(at.z() - middleZ)).thenComparingInt(Point::x).thenComparingInt(Point::z);
        Point back = cells.stream().filter(at -> sides(at).anyMatch(next -> home.rect().contains(next.x(), next.z()))).min(inTheMiddle).orElseGet(() -> cells.stream().min(inTheMiddle).orElseThrow());
        Optional<Point> way = cells.stream().filter(at -> !taken.contains(at) && sides(at).anyMatch(next -> !cells.contains(next) && ground.walkable(next.x(), next.z())))
                .min(Comparator.<Point>comparingLong(at -> -sides(at).filter(next -> isAWay(ground.kind(next.x(), next.z()))).count()).thenComparing(inTheMiddle));
        if (way.isEmpty()) {
            return Optional.empty();
        }
        Point gate = way.get();
        Map<Point, Point> from = spread(gate, cells);
        Set<Point> path = Stream.iterate(back, at -> !at.equals(gate), from::get).collect(Collectors.toCollection(LinkedHashSet::new));
        path.add(gate);
        return Optional.of(new Yard(home, cells, gate, path));
    }

    private static boolean isAWay(Kind kind) {
        return kind == Kind.PATH || kind.is(Trait.WALKABLE) && kind.is(Trait.PAVED);
    }

    private static Map<Point, Point> spread(Point start, Set<Point> cells) {
        Map<Point, Point> from = new LinkedHashMap<>(Map.of(start, start));
        Deque<Point> next = new ArrayDeque<>(List.of(start));
        while (!next.isEmpty()) {
            Point here = next.poll();
            sides(here).filter(at -> cells.contains(at) && !from.containsKey(at)).forEach(at -> {
                from.put(at, here);
                next.add(at);
            });
        }
        return from;
    }

    private void furnish(Yard yard, int turn) {
        Set<Point> free = new LinkedHashSet<>(yard.cells);
        free.removeAll(yard.path);
        free.removeAll(taken);
        Optional<Placed> tree = layout.trees().stream().anyMatch(yard.cells::contains) ? tree(yard, free) : Optional.empty();
        Point heart = tree.map(one -> new Point(one.at().getX(), one.at().getZ()))
                .orElseGet(() -> free.stream().max(Comparator.comparingInt(at -> CityBuilder.walk(at, yard.gate))).orElse(yard.gate));
        tree.ifPresent(one -> free.removeAll(one.ground()));
        Optional<Placed> purpose = purpose(yard, turn, tree.map(one -> heart), free);
        purpose.ifPresent(one -> free.removeAll(one.ground()));
        Set<Point> bed = yard.cells.stream().filter(at -> !yard.path.contains(at) && Math.hypot(at.x() - heart.x(), at.z() - heart.z()) < yards.bedRadius() + RAGGED * (patch(EDGE_SALT, at) - 0.5))
                .collect(Collectors.toCollection(LinkedHashSet::new));
        placed.add(ground(yard, bed, free));
        tree.ifPresent(placed::add);
        purpose.ifPresent(placed::add);
        tufts(yard, bed.stream().filter(free::contains).toList());
    }

    private Placed ground(Yard yard, Set<Point> bed, Set<Point> free) {
        BlockPos at = new BlockPos(yard.gate.x(), ground.level(yard.gate.x(), yard.gate.z()), yard.gate.z());
        List<Part> dead = new ArrayList<>();
        List<Part> revived = new ArrayList<>();
        List<Part> rebuilt = new ArrayList<>();
        for (Point cell : yard.cells) {
            BlockPos pos = new BlockPos(cell.x() - yard.gate.x(), 0, cell.z() - yard.gate.z());
            if (ground.kind(cell.x(), cell.z()) == Kind.GARDEN && free.contains(cell)) {
                dead.add(new Part(pos, Blocks.CAVE_AIR.defaultBlockState()));
            }
            Cover cover = yard.path.contains(cell) ? yards.path() : bed.contains(cell) ? yards.bed() : yards.rest();
            dead.add(soil(pos.below(), cover.dead(), cell));
            revived.add(soil(pos.below(), cover.revived(), cell));
            rebuilt.add(soil(pos.below(), cover.rebuilt(), cell));
        }
        return new Placed(at, 0, yard.home.district(), new Prop(dead, revived, rebuilt, Optional.empty()));
    }

    private Part soil(BlockPos pos, List<Slab> mix, Point at) {
        return new Part(pos, Brush.block(RoadSet.pick(mix, patch(COVER_SALT, at))));
    }

    private Optional<Placed> tree(Yard yard, Set<Point> free) {
        List<Placed> fits = new ArrayList<>();
        List<Point> openings = yard.cells.stream().filter(at -> sides(at).anyMatch(next -> isAWay(ground.kind(next.x(), next.z())))).toList();
        Point spot = free.stream().filter(at -> isInside(at) && openings.stream().allMatch(way -> CityBuilder.reach(at, way) >= FROM_THE_GATE) && sides(at).allMatch(yard.cells::contains))
                .max(Comparator.<Point, Boolean>comparing(at -> Math.min(Math.abs(at.x() - yard.gate.x()), Math.abs(at.z() - yard.gate.z())) > 1).thenComparingLong(at -> new Rect(at.x(), at.z(), at.x(), at.z()).inflate(CROWN).cells().filter(yard.cells::contains).count())
                        .thenComparingInt(at -> -gap(at, yard.home.rect()))
                        .thenComparingDouble(at -> roll(TREE_SALT, at))).orElse(null);
        if (spot == null) {
            return Optional.empty();
        }
        int first = (int) (roll(TREE_SALT + 1, spot) * trees.size());
        for (int next = 0; next < trees.size(); next++) {
            for (int turns = 0; turns < 4; turns++) {
                fits.add(new Placed(new BlockPos(spot.x(), ground.level(yard.gate.x(), yard.gate.z()), spot.z()), turns, yard.home.district(), trees.get((first + next) % trees.size())));
            }
        }
        return fits.stream().min(Comparator.comparingLong(tree -> crowding(tree, free))).map(tree -> clipped(tree, free));
    }

    private boolean isInside(Point at) {
        return gates.stream().allMatch(gate -> CityBuilder.reach(at, gate) >= FROM_THE_GATE);
    }

    private long crowding(Placed tree, Set<Point> free) {
        return Stream.concat(tree.prop().dead().stream(), tree.prop().rebuilt().stream()).filter(part -> !hasRoom(tree, part, free)).count();
    }

    private boolean hasRoom(Placed tree, Part part, Set<Point> free) {
        Point off = new Point(part.pos().getX(), part.pos().getZ()).turned(tree.turns());
        Point at = new Point(tree.at().getX() + off.x(), tree.at().getZ() + off.z());
        return part.pos().getY() <= 1 ? free.contains(at) : !SOLID.contains(ground.kind(at.x(), at.z()));
    }

    private Placed clipped(Placed tree, Set<Point> free) {
        Prop prop = tree.prop();
        return new Placed(tree.at(), tree.turns(), tree.district(), new Prop(prop.dead().stream().filter(part -> hasRoom(tree, part, free)).toList(),
                prop.revived().stream().filter(part -> hasRoom(tree, part, free)).toList(), prop.rebuilt().stream().filter(part -> hasRoom(tree, part, free)).toList(), prop.paving(), prop.glows(), prop.joins()));
    }

    private Optional<Placed> purpose(Yard yard, int turn, Optional<Point> tree, Set<Point> free) {
        List<Point> spots = free.stream().sorted(Comparator.comparingDouble(at -> roll(PURPOSE_SALT, at))).toList();
        for (int next = 0; next < yards.purposes().size(); next++) {
            List<Prop> looks = yards.purposes().get((turn + next) % yards.purposes().size());
            int first = (int) (roll(PURPOSE_SALT + 1, yard.gate) * looks.size());
            for (int look = 0; look < looks.size(); look++) {
                Prop prop = looks.get((first + look) % looks.size());
                Set<Point> body = prop.cells().stream().map(cell -> new Point(cell.getX(), cell.getZ())).collect(Collectors.toSet());
                for (Point spot : spots) {
                    for (int turns = 0; turns < 4; turns++) {
                        int side = turns;
                        if (body.stream().map(off -> off.turned(side)).map(off -> new Point(spot.x() + off.x(), spot.z() + off.z())).allMatch(at -> free.contains(at)
                                && isInside(at) && tree.stream().allMatch(trunk -> CityBuilder.reach(at, trunk) >= FROM_THE_TREE))
                                && body.stream().filter(off -> off.z() == 0).map(off -> new Point(off.x(), -1).turned(side))
                                .allMatch(off -> BACKS.contains(ground.kind(spot.x() + off.x(), spot.z() + off.z())))) {
                            return Optional.of(new Placed(new BlockPos(spot.x(), ground.level(yard.gate.x(), yard.gate.z()), spot.z()), turns, yard.home.district(), prop));
                        }
                    }
                }
            }
        }
        return Optional.empty();
    }

    private void tufts(Yard yard, List<Point> bed) {
        if (yards.tufts().isEmpty()) {
            return;
        }
        List<Point> clumps = bed.stream().sorted(Comparator.comparingDouble(at -> roll(TUFT_SALT, at))).limit(CLUMPS).toList();
        for (Point at : bed) {
            int near = clumps.stream().mapToInt(clump -> CityBuilder.walk(at, clump)).min().orElseThrow();
            if (roll(TUFT_SALT + 1, at) < (near <= CLUMP_REACH ? THICK - THINNER * near : LOOSE)) {
                Prop tuft = yards.tufts().get((int) (roll(TUFT_SALT + 2, at) * yards.tufts().size()));
                placed.add(new Placed(new BlockPos(at.x(), ground.level(yard.gate.x(), yard.gate.z()), at.z()), 0, yard.home.district(), tuft));
            }
        }
    }

    private static int gap(Point at, Rect rect) {
        return Math.max(0, Math.max(rect.minX() - at.x(), at.x() - rect.maxX())) + Math.max(0, Math.max(rect.minZ() - at.z(), at.z() - rect.maxZ()));
    }

    private static Stream<Point> sides(Point at) {
        return IntStream.range(0, 4).mapToObj(side -> at.step(side, 1));
    }

    private double roll(long salt, Point at) {
        return KingdomCavern.hash01(layout.cavern().seed() + salt, at.x(), at.z());
    }

    private double patch(long salt, Point at) {
        return KingdomCavern.hash01(layout.cavern().seed() + salt, at.x() >> 1, at.z() >> 1);
    }
}
