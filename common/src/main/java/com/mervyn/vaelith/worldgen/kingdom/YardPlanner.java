package com.mervyn.vaelith.worldgen.kingdom;

import com.mervyn.vaelith.worldgen.kingdom.KingdomGround.Kind;
import com.mervyn.vaelith.worldgen.kingdom.KingdomGround.Trait;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Lot;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Point;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Rect;
import com.mervyn.vaelith.worldgen.kingdom.RoadSet.Slab;
import com.mervyn.vaelith.worldgen.kingdom.WearSet.Cover;
import com.mervyn.vaelith.worldgen.kingdom.WearSet.Hedges;
import com.mervyn.vaelith.worldgen.kingdom.WearSet.Part;
import com.mervyn.vaelith.worldgen.kingdom.WearSet.Placed;
import com.mervyn.vaelith.worldgen.kingdom.WearSet.Prop;
import com.mervyn.vaelith.worldgen.kingdom.WearSet.Tufts;
import com.mervyn.vaelith.worldgen.kingdom.WearSet.Yards;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Deque;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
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
    private static final int LOW_FROM_THE_GATE = 3;
    private static final int FROM_THE_JOB = 2;
    private static final int KNEE_HIGH = 1;
    private static final int UNDER_THE_CROWN = 3;
    private static final int CROWN = 2;
    private static final long COVER_SALT = 63;
    private static final long EDGE_SALT = 64;
    private static final long TREE_SALT = 65;
    private static final long PURPOSE_SALT = 66;
    private static final long TUFT_SALT = 67;
    private static final long HEDGE_SALT = 72;

    private static final Set<Kind> YARD = EnumSet.of(Kind.COURT, Kind.GARDEN);
    private static final Set<Kind> LOW_WALLS = EnumSet.of(Kind.LOW_WALL, Kind.PARAPET);
    private static final Set<Kind> BACKS = EnumSet.of(Kind.BUILDING, Kind.INFILL, Kind.WALL, Kind.HIGH_WALL, Kind.LOW_WALL, Kind.PARAPET);
    private static final Set<Kind> SOLID = EnumSet.of(Kind.BUILDING, Kind.INFILL, Kind.WALL, Kind.HIGH_WALL, Kind.ROCK, Kind.BARE);

    private record Yard(Lot home, Set<Point> cells, Point gate, Set<Point> path) {
    }

    private final KingdomLayout layout;
    private final KingdomGround ground;
    private final Yards yards;
    private final List<Prop> trees;
    private final Set<Point> taken;
    private final List<Point> keptClear = new ArrayList<>();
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
        found.forEach(yard -> planner.keptClear.add(yard.gate));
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

    private boolean leavesAWay(Yard yard, Set<Point> closed) {
        Set<Point> outside = yard.cells.stream().flatMap(YardPlanner::sides).filter(at -> !yard.cells.contains(at) && ground.walkable(at.x(), at.z())).collect(Collectors.toSet());
        Set<Point> open = Stream.concat(yard.cells.stream(), outside.stream()).filter(at -> !taken.contains(at)).collect(Collectors.toSet());
        Set<Point> before = spread(yard.gate, open).keySet();
        open.removeAll(closed);
        Set<Point> after = spread(yard.gate, open).keySet();
        return before.stream().filter(outside::contains).allMatch(after::contains);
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
        List<Placed> job = new ArrayList<>();
        Set<Point> busy = new HashSet<>();
        List<Prop> looks = List.of();
        for (int next = 0; job.isEmpty() && next < yards.purposes().size(); next++) {
            looks = new ArrayList<>(yards.purposes().get((turn + next) % yards.purposes().size()));
            Collections.rotate(looks, (int) (roll(PURPOSE_SALT + 1, yard.gate) * looks.size()));
            add(yard, job, looks, free, busy);
        }
        Optional<Placed> tree = layout.trees().stream().anyMatch(yard.cells::contains) ? tree(yard, free, busy) : Optional.empty();
        Point heart = tree.map(one -> new Point(one.at().getX(), one.at().getZ()))
                .orElseGet(() -> free.stream().max(Comparator.comparingInt(at -> CityBuilder.walk(at, yard.gate))).orElse(yard.gate));
        tree.ifPresent(one -> {
            free.removeAll(one.ground());
            keptClear.add(heart);
        });
        while (!job.isEmpty() && busy.size() < yards.filled() * yard.cells.size() && add(yard, job, looks, free, busy)) {
            Collections.rotate(looks, 1);
        }
        List<Placed> hedge = yards.hedges().map(hedges -> hedge(yard, hedges, free)).orElse(List.of());
        Set<Point> bed = yard.cells.stream().filter(at -> !yard.path.contains(at) && Math.hypot(at.x() - heart.x(), at.z() - heart.z()) < yards.bedRadius() + yards.ragged() * (patch(EDGE_SALT, at) - 0.5))
                .collect(Collectors.toCollection(LinkedHashSet::new));
        hedge.forEach(one -> bed.addAll(one.ground()));
        placed.add(ground(yard, bed, free));
        tree.ifPresent(placed::add);
        placed.addAll(job);
        placed.addAll(hedge);
        yards.tufts().ifPresent(tufts -> tufts(yard, tufts, bed.stream().filter(free::contains).toList()));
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

    private Optional<Placed> tree(Yard yard, Set<Point> free, Set<Point> busy) {
        List<Placed> fits = new ArrayList<>();
        List<Point> openings = yard.cells.stream().filter(at -> sides(at).anyMatch(next -> isAWay(ground.kind(next.x(), next.z())))).toList();
        Point spot = free.stream().filter(at -> isAway(at, FROM_THE_GATE) && busy.stream().allMatch(one -> CityBuilder.reach(at, one) >= FROM_THE_JOB) && openings.stream().allMatch(way -> CityBuilder.reach(at, way) >= FROM_THE_GATE) && sides(at).allMatch(yard.cells::contains))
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
        return fits.stream().min(Comparator.comparingLong(tree -> crowding(tree, free, busy))).map(tree -> clipped(tree, free, busy));
    }

    private boolean isAway(Point at, int far) {
        return keptClear.stream().allMatch(kept -> CityBuilder.reach(at, kept) >= far);
    }

    private long crowding(Placed tree, Set<Point> free, Set<Point> busy) {
        return Stream.concat(tree.prop().dead().stream(), tree.prop().rebuilt().stream()).filter(part -> !hasRoom(tree, part, free, busy)).count();
    }

    private boolean hasRoom(Placed tree, Part part, Set<Point> free, Set<Point> busy) {
        Point at = moved(new Point(tree.at().getX(), tree.at().getZ()), new Point(part.pos().getX(), part.pos().getZ()), tree.turns());
        return part.pos().getY() <= 1 ? free.contains(at) : !SOLID.contains(ground.kind(at.x(), at.z())) && (part.pos().getY() > UNDER_THE_CROWN || !busy.contains(at));
    }

    private Placed clipped(Placed tree, Set<Point> free, Set<Point> busy) {
        Prop prop = tree.prop();
        return new Placed(tree.at(), tree.turns(), tree.district(), new Prop(prop.dead().stream().filter(part -> hasRoom(tree, part, free, busy)).toList(),
                prop.revived().stream().filter(part -> hasRoom(tree, part, free, busy)).toList(), prop.rebuilt().stream().filter(part -> hasRoom(tree, part, free, busy)).toList(), prop.paving(), prop.glows(), prop.joins()));
    }

    private boolean add(Yard yard, List<Placed> job, List<Prop> looks, Set<Point> free, Set<Point> busy) {
        Optional<Placed> found = corner(yard, looks, free, busy);
        found.ifPresent(one -> {
            job.add(one);
            free.removeAll(one.ground());
            busy.addAll(one.ground());
        });
        return found.isPresent();
    }

    private Optional<Placed> corner(Yard yard, List<Prop> looks, Set<Point> free, Set<Point> busy) {
        List<Point> spots = free.stream().sorted(Comparator.comparingDouble(at -> roll(PURPOSE_SALT, at))).toList();
        for (Prop prop : looks) {
            Set<Point> body = prop.cells().stream().map(cell -> new Point(cell.getX(), cell.getZ())).collect(Collectors.toSet());
            Set<Point> tall = prop.cells().stream().filter(cell -> cell.getY() > KNEE_HIGH).map(cell -> new Point(cell.getX(), cell.getZ())).collect(Collectors.toSet());
            for (Point spot : spots) {
                for (int turns = 0; turns < 4; turns++) {
                    int side = turns;
                    if (body.stream().allMatch(off -> free.contains(moved(spot, off, side)) && isAway(moved(spot, off, side), tall.contains(off) ? FROM_THE_GATE : LOW_FROM_THE_GATE))
                            && body.stream().filter(off -> off.z() == 0).map(off -> moved(spot, new Point(off.x(), -1), side))
                            .allMatch(at -> busy.contains(at) || BACKS.contains(ground.kind(at.x(), at.z())))
                            && leavesAWay(yard, Stream.concat(busy.stream(), body.stream().map(off -> moved(spot, off, side))).collect(Collectors.toSet()))) {
                        return Optional.of(new Placed(new BlockPos(spot.x(), ground.level(yard.gate.x(), yard.gate.z()), spot.z()), turns, yard.home.district(), prop));
                    }
                }
            }
        }
        return Optional.empty();
    }

    private List<Placed> hedge(Yard yard, Hedges hedges, Set<Point> free) {
        List<Placed> hedge = new ArrayList<>();
        Set<Point> closed = new HashSet<>(yard.cells);
        closed.removeAll(free);
        closed.removeAll(yard.path);
        for (Point at : List.copyOf(free)) {
            if (patch(HEDGE_SALT, at) < hedges.share() && sides(at).anyMatch(next -> LOW_WALLS.contains(ground.kind(next.x(), next.z()))) && yard.path.stream().noneMatch(way -> CityBuilder.reach(at, way) <= 1)) {
                closed.add(at);
                if (leavesAWay(yard, closed)) {
                    hedge.add(plant(yard, at, hedges.props(), HEDGE_SALT + 1));
                    free.remove(at);
                } else {
                    closed.remove(at);
                }
            }
        }
        return hedge;
    }

    private Placed plant(Yard yard, Point at, List<Prop> props, long salt) {
        return new Placed(new BlockPos(at.x(), ground.level(yard.gate.x(), yard.gate.z()), at.z()), 0, yard.home.district(), props.get((int) (roll(salt, at) * props.size())));
    }

    private void tufts(Yard yard, Tufts tufts, List<Point> bed) {
        List<Point> clumps = bed.stream().sorted(Comparator.comparingDouble(at -> roll(TUFT_SALT, at))).limit(tufts.clumps()).toList();
        for (Point at : bed) {
            int near = clumps.stream().mapToInt(clump -> CityBuilder.walk(at, clump)).min().orElseThrow();
            if (roll(TUFT_SALT + 1, at) < tufts.share(near)) {
                placed.add(plant(yard, at, tufts.props(), TUFT_SALT + 2));
            }
        }
    }

    private static int gap(Point at, Rect rect) {
        return Math.max(0, Math.max(rect.minX() - at.x(), at.x() - rect.maxX())) + Math.max(0, Math.max(rect.minZ() - at.z(), at.z() - rect.maxZ()));
    }

    private static Point moved(Point at, Point off, int turns) {
        Point way = off.turned(turns);
        return new Point(at.x() + way.x(), at.z() + way.z());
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
