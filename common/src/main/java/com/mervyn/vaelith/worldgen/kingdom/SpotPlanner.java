package com.mervyn.vaelith.worldgen.kingdom;

import com.mervyn.vaelith.worldgen.kingdom.KingdomGround.Kind;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Lot;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Point;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Rect;
import com.mervyn.vaelith.worldgen.kingdom.KingdomPlanner.Template;
import com.mervyn.vaelith.worldgen.kingdom.WearSet.Part;
import com.mervyn.vaelith.worldgen.kingdom.WearSet.Placed;
import com.mervyn.vaelith.worldgen.kingdom.WearSet.Prop;
import com.mervyn.vaelith.worldgen.kingdom.WearSet.Size;
import com.mervyn.vaelith.worldgen.kingdom.WearSet.Spots;
import com.mervyn.vaelith.worldgen.kingdom.WearSet.Where;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;

final class SpotPlanner {

    static final Set<Integer> WALL_HEIGHTS = Set.of(0, 1);
    static final int DOOR_HALF = 1;
    static final int DOOR_REACH = 3;
    private static final int GATE_REACH = 3;
    private static final int AROUND_A_HEAP = 2;
    private static final int TO_THE_EDGE = 5;
    private static final int SAME_TRADE_APART = 30;
    private static final long SPOT_SALT = 60;
    private static final long SHARE_SALT = 61;
    private static final long TRADE_SALT = 71;
    private static final long GROWTH_SALT = 140;

    private static final Set<Kind> WALLS = EnumSet.of(Kind.WALL, Kind.HIGH_WALL, Kind.INFILL);
    private static final Set<Kind> LOW_WALLS = EnumSet.of(Kind.LOW_WALL, Kind.PARAPET);
    private static final Set<Kind> STREET = EnumSet.of(Kind.STREET, Kind.COURT);
    private static final Set<Kind> ALONG_A_WALL = EnumSet.of(Kind.STREET, Kind.COURT, Kind.AVENUE, Kind.PLAZA, Kind.QUAY);
    private static final Set<Kind> AVENUE = EnumSet.of(Kind.AVENUE);
    private static final Set<Kind> SQUARE = EnumSet.of(Kind.PLAZA);
    private static final Set<Kind> YARD = EnumSet.of(Kind.COURT, Kind.GARDEN);
    private static final Set<Kind> IN_FRONT = EnumSet.of(Kind.STREET, Kind.COURT, Kind.AVENUE, Kind.PLAZA, Kind.PATH, Kind.QUAY, Kind.GARDEN);
    private static final Set<Kind> KERB = EnumSet.of(Kind.QUAY);
    private static final Set<Kind> BED = EnumSet.of(Kind.GARDEN);
    private static final Set<Kind> KERBED = EnumSet.of(Kind.STREET, Kind.QUAY, Kind.PATH, Kind.AVENUE);
    private static final Set<Kind> GATE = EnumSet.of(Kind.PATH, Kind.STREET);

    private record Stand(Point at, int turns, int level, Size size) {

        private Stream<Point> cells(int from, int to) {
            return IntStream.rangeClosed(from, to).boxed().flatMap(deep -> IntStream.range(0, size.wide()).mapToObj(along -> at.step(turns + 3, along).step(turns, deep)));
        }

        private Stream<Point> body() {
            return cells(0, size.deep() - 1);
        }

        private Stream<Point> front(int clear) {
            return cells(size.deep(), size.deep() + clear - 1);
        }

        private Stream<Point> corners(int clear) {
            return IntStream.range(0, clear).boxed().flatMap(far -> Stream.of(-1, size.wide()).map(along -> at.step(turns + 3, along).step(turns, size.deep() + far)));
        }

        private Rect rect() {
            return Rect.between(at, at.step(turns + 3, size.wide() - 1).step(turns, size.deep() - 1));
        }
    }

    private final KingdomLayout layout;
    private final KingdomGround ground;
    private final Map<Point, Lot> porches = new HashMap<>();
    private final Set<Point> walls = new HashSet<>();
    private final Set<Point> taken = new HashSet<>();
    private final Set<Point> clearedLater = new HashSet<>();
    private final Set<Point> laid;
    private final Set<Point> aroundThings;
    private final Set<Point> aroundHeaps;
    private final Set<Point> kept;
    private final Set<BlockPos> anchors;
    private final List<Rect> buildings;
    private final List<Rect> stands = new ArrayList<>();
    private final List<Rect> heaps = new ArrayList<>();
    private final List<Placed> placed = new ArrayList<>();
    private final List<Point> trees;
    private final Set<BlockPos> filled;

    private SpotPlanner(KingdomLayout layout, Map<ResourceLocation, Template> templates, Set<Point> doors, List<Placed> before) {
        this.layout = layout;
        this.ground = layout.ground();
        this.kept = new HashSet<>(doors);
        this.buildings = Stream.concat(buildings(layout), layout.fixtures().stream().map(KingdomLayout.Fixture::rect)).toList();
        this.anchors = before.stream().map(Placed::at).collect(Collectors.toSet());
        before.forEach(one -> (one.prop().rebuilt().isEmpty() ? clearedLater : taken).addAll(one.standing()));
        this.laid = before.stream().flatMap(one -> one.ground().stream()).collect(Collectors.toSet());
        this.aroundThings = around(taken);
        this.aroundHeaps = around(clearedLater);
        this.trees = before.stream().map(one -> new Point(one.at().getX(), one.at().getZ())).filter(layout.trees()::contains).collect(Collectors.toCollection(ArrayList::new));
        this.filled = before.stream().flatMap(SpotPlanner::cells).collect(Collectors.toSet());
        layout.lots().forEach(lot -> survey(lot, templates.get(lot.template())));
    }

    static List<Placed> plan(KingdomLayout layout, Map<ResourceLocation, Template> templates, List<Spots> spots, Set<Point> doors, List<Placed> before) {
        if (spots.isEmpty()) {
            return List.of();
        }
        SpotPlanner planner = new SpotPlanner(layout, templates, doors, before);
        for (int i = 0; i < spots.size(); i++) {
            Spots wanted = spots.get(i);
            switch (wanted.where()) {
                case DOORSTEP -> planner.besideDoors(wanted, i);
                case GARDEN -> planner.inGardens(wanted, i);
                default -> planner.alongWalls(wanted, i);
            }
        }
        return planner.placed;
    }

    static Set<Point> beforeDoors(KingdomLayout layout) {
        List<Rect> buildings = buildings(layout).toList();
        Stream<Point> landings = layout.fixtures().stream().filter(fixture -> fixture.landing().isPresent())
                .flatMap(landing -> IntStream.range(0, DOOR_REACH).boxed().flatMap(far -> CityBuilder.shifted(landing.mouth(), landing.turns() + 2, far).cells()));
        return Stream.concat(landings, layout.doors().stream().flatMap(door -> Stream.concat(Rect.between(door, door).inflate(DOOR_HALF).cells(),
                IntStream.range(0, 4).filter(side -> buildings.stream().anyMatch(rect -> isIn(rect, door.step(side + 2, 1)))).boxed().flatMap(side -> IntStream.range(0, DOOR_REACH).boxed()
                        .flatMap(far -> IntStream.rangeClosed(-DOOR_HALF, DOOR_HALF).mapToObj(along -> door.step(side, far).step(side + 1, along))))))).collect(Collectors.toSet());
    }

    private static Stream<Rect> buildings(KingdomLayout layout) {
        return Stream.concat(Stream.of(layout.landmark().rect(), layout.hutPlot().rect()), layout.lots().stream().map(Lot::rect));
    }

    private Set<Point> around(Set<Point> things) {
        return things.stream().filter(at -> ground.walkable(at.x(), at.z())).flatMap(at -> Rect.between(at, at).inflate(AROUND_A_HEAP).cells()).collect(Collectors.toSet());
    }

    private void survey(Lot lot, Template template) {
        Set<Point> solid = new HashSet<>(template.solid().getOrDefault(0, Set.of()));
        Set<Point> porch = IntStream.range(0, template.sizeX()).mapToObj(x -> new Point(x, template.sizeZ() - 1))
                .filter(at -> WALL_HEIGHTS.stream().noneMatch(height -> template.solid().getOrDefault(height, Set.of()).contains(at))).collect(Collectors.toSet());
        solid.retainAll(template.solid().getOrDefault(1, Set.of()));
        solid.forEach(at -> walls.add(lot.inWorld(at.x(), at.z())));
        porch.forEach(at -> porches.put(lot.inWorld(at.x(), at.z()), lot));
    }

    private void besideDoors(Spots spots, int entry) {
        Map<Point, Integer> trades = new LinkedHashMap<>();
        for (Lot lot : layout.lots()) {
            Point first = lot.inWorld(0, 0);
            int wide = (lot.turns() & 1) == 0 ? lot.rect().sizeX() : lot.rect().sizeZ();
            int deep = (lot.turns() & 1) == 0 ? lot.rect().sizeZ() : lot.rect().sizeX();
            if (roll(SHARE_SALT + entry, first) >= spots.share()) {
                continue;
            }
            int trade = IntStream.range(0, spots.props().size()).boxed().min(Comparator.<Integer>comparingInt(one -> -apart(trades, one, first, SAME_TRADE_APART)).thenComparingDouble(one -> roll(TRADE_SALT + one, first))).orElseThrow();
            layout.doors().stream().filter(door -> isIn(lot.rect(), door.step(lot.turns() + 2, 1))).findFirst().flatMap(door -> IntStream.rangeClosed(0, wide - spots.size().wide())
                            .mapToObj(x -> new Stand(lot.inWorld(x, deep - 1), lot.turns(), lot.level(), spots.size()))
                            .filter(stand -> stand.cells(0, 0).allMatch(at -> porches.get(at) == lot) && fits(stand, spots, STREET))
                            .min(Comparator.comparingInt(stand -> stand.body().mapToInt(at -> CityBuilder.walk(at, door)).max().orElseThrow())))
                    .ifPresent(stand -> {
                        place(stand, lot.district(), spots.props().get(trade));
                        trades.put(first, trade);
                    });
        }
    }

    private static int apart(Map<Point, Integer> trades, int trade, Point at, int most) {
        return trades.entrySet().stream().filter(one -> one.getValue() == trade).mapToInt(one -> CityBuilder.reach(one.getKey(), at)).filter(far -> far < most).min().orElse(most);
    }

    private int unlike(Spots spots, Point at, Map<Point, Integer> before, int entry) {
        WearSet.Mixed mixed = spots.mixed().orElseThrow();
        return IntStream.range(0, spots.props().size()).boxed().min(Comparator.<Integer>comparingInt(one -> -apart(before, mixed.kind(one), at, mixed.apart()))
                .thenComparingDouble(one -> roll(TRADE_SALT + entry + one, at))).orElseThrow();
    }

    private void alongWalls(Spots spots, int entry) {
        Set<Kind> kinds = switch (spots.where()) {
            case YARD -> YARD;
            case SQUARE -> SQUARE;
            case AVENUE -> AVENUE;
            case KERB -> KERB;
            case BED -> BED;
            default -> ALONG_A_WALL;
        };
        List<Stand> open = new ArrayList<>();
        CityBuilder.everywhere((x, z) -> {
            Point at = new Point(x, z);
            if (kinds.contains(ground.kind(x, z))) {
                IntStream.range(0, 4).mapToObj(turns -> new Stand(at, turns, ground.level(x, z), spots.size())).filter(stand -> fits(stand, spots, kinds)).forEach(open::add);
            }
        });
        open.sort(Comparator.comparingDouble(stand -> roll(SPOT_SALT + entry, stand.at)));
        Map<Integer, Integer> counts = new HashMap<>();
        Map<Point, Integer> before = new LinkedHashMap<>();
        int turn = 0;
        for (Stand stand : open) {
            int district = district(stand.at);
            if (roll(SHARE_SALT + entry, stand.at) < spots.share() && counts.getOrDefault(district, 0) < spots.most().orElse(Integer.MAX_VALUE)
                    && isApart(stand, spots) && fits(stand, spots, kinds)) {
                int next = spots.mixed().isPresent() ? unlike(spots, stand.at, before, entry) : turn++ % spots.props().size();
                Prop prop = spots.props().get(next);
                spots.mixed().ifPresent(mixed -> before.put(stand.at, mixed.kind(next)));
                place(stand, district, prop);
                (prop.rebuilt().isEmpty() ? heaps : stands).add(stand.rect());
                counts.merge(district, 1, Integer::sum);
            }
        }
    }

    private void inGardens(Spots spots, int entry) {
        WearSet.Growth growth = spots.growth().orElseThrow();
        Set<Point> windows = layout.lots().stream().flatMap(lot -> growth.windows().getOrDefault(lot.template(), List.of()).stream().map(at -> lot.inWorld(at.x(), at.z()))).collect(Collectors.toSet());
        List<Point> open = new ArrayList<>();
        CityBuilder.everywhere((x, z) -> {
            Point at = new Point(x, z);
            if (isSoil(at, ground.level(x, z)) && growth.near().stream().allMatch(near -> Rect.between(at, at).inflate(near.within()).cells().anyMatch(next -> near.kinds().contains(ground.kind(next.x(), next.z()))))
                    && windows.stream().noneMatch(window -> isInTheLight(window, at, growth.fromWindows()))) {
                open.add(at);
            }
        });
        open.sort(Comparator.comparingDouble(at -> roll(GROWTH_SALT + entry, at)));
        Map<Integer, Integer> counts = new HashMap<>();
        for (Point at : open) {
            int district = district(at);
            if (counts.getOrDefault(district, 0) >= spots.most().orElse(Integer.MAX_VALUE) || trees.stream().anyMatch(other -> CityBuilder.walk(other, at) < spots.apart())) {
                continue;
            }
            Prop whole = spots.props().get(trees.size() % spots.props().size());
            IntStream.range(0, 4).mapToObj(turns -> new Placed(new BlockPos(at.x(), ground.level(at.x(), at.z()), at.z()), turns, district, whole)).flatMap(tree -> trimmed(tree, growth.trimmed()).stream())
                    .max(Comparator.comparingInt(tree -> tree.prop().rebuilt().size())).ifPresent(tree -> {
                        placed.add(tree);
                        anchors.add(tree.at());
                        trees.add(at);
                        taken.addAll(tree.ground());
                        cells(tree).forEach(filled::add);
                        counts.merge(district, 1, Integer::sum);
                    });
        }
    }

    private Optional<Placed> trimmed(Placed tree, double most) {
        Prop prop = tree.prop();
        if (!tree.ground().stream().allMatch(at -> isSoil(at, tree.at().getY())) || !prop.dead().stream().allMatch(part -> hasAir(tree, part))) {
            return Optional.empty();
        }
        List<Part> rebuilt = prop.rebuilt().stream().filter(part -> hasAir(tree, part)).toList();
        return rebuilt.size() < prop.rebuilt().size() * (1 - most) ? Optional.empty() : Optional.of(new Placed(tree.at(), tree.turns(), tree.district(),
                new Prop(prop.dead(), prop.revived().stream().filter(part -> hasAir(tree, part)).toList(), rebuilt, prop.paving(), prop.glows(), prop.joins())));
    }

    private boolean isSoil(Point at, int level) {
        return isFree(at, level, BED) && !laid.contains(at) && !kept.contains(at) && !hasAKerb(at);
    }

    private boolean hasAir(Placed tree, Part part) {
        BlockPos cell = inWorld(tree, part);
        Point at = new Point(cell.getX(), cell.getZ());
        Kind kind = ground.kind(at.x(), at.z());
        return !filled.contains(cell) && !kept.contains(at) && !KingdomWear.CROWDED.contains(kind) && !KingdomWear.KEPT_CLEAR.contains(kind) && ground.level(at.x(), at.z()) <= tree.at().getY()
                && (!ground.blocked(at.x(), at.z()) || layout.trees().contains(at)) && buildings.stream().noneMatch(rect -> isIn(rect, at));
    }

    static boolean isInTheLight(Point window, Point tree, int far) {
        int x = Math.abs(window.x() - tree.x());
        int z = Math.abs(window.z() - tree.z());
        return Math.max(x, z) <= far && Math.min(x, z) <= 1;
    }

    private static Stream<BlockPos> cells(Placed one) {
        return Stream.of(one.prop().dead(), one.prop().revived(), one.prop().rebuilt()).flatMap(List::stream).map(part -> inWorld(one, part));
    }

    private static BlockPos inWorld(Placed one, Part part) {
        return one.at().offset(part.pos().rotate(KingdomStructure.rotation(one.turns())));
    }

    private boolean isApart(Stand stand, Spots spots) {
        return (waits(stand) ? stands.stream() : Stream.concat(stands.stream(), heaps.stream())).noneMatch(stand.rect().inflate(spots.apart())::intersects);
    }

    private boolean fits(Stand stand, Spots spots, Set<Kind> kinds) {
        return !anchors.contains(new BlockPos(stand.at.x(), stand.level, stand.at.z()))
                && switch (spots.where()) {
                    case SQUARE -> isAtTheEdge(stand);
                    case AVENUE -> stand.cells(-1, -1).allMatch(at -> isWall(at) || porches.containsKey(at));
                    case KERB -> stand.cells(-1, -1).allMatch(this::isAtTheWater);
                    case BED -> stand.cells(-1, -1).allMatch(walls::contains) && stand.body().noneMatch(at -> laid.contains(at) || hasAKerb(at));
                    default -> hasAWall(stand);
                }
                && (waits(stand) ? spots.props().stream().noneMatch(prop -> prop.rebuilt().isEmpty()) : stand.body().noneMatch(aroundHeaps::contains))
                && stand.body().noneMatch(at -> aroundThings.contains(at) || isAtTheWater(at))
                && stand.body().allMatch(at -> isFree(at, stand.level, kinds) && !kept.contains(at))
                && stand.front(spots.clear()).allMatch(at -> !porches.containsKey(at) && isFree(at, stand.level, IN_FRONT) && (waits(stand) || !clearedLater.contains(at)))
                && (stand.size.deep() <= spots.clear() || stand.corners(spots.clear()).allMatch(at -> isFree(at, stand.level, IN_FRONT)))
                && (spots.fromAltars() == 0 || stand.rect().inflate(spots.fromAltars()).cells().noneMatch(at -> ground.kind(at.x(), at.z()) == Kind.ALTAR))
                && (spots.where() != Where.YARD || stand.rect().inflate(GATE_REACH).cells().noneMatch(at -> GATE.contains(ground.kind(at.x(), at.z()))));
    }

    private boolean hasAWall(Stand stand) {
        return stand.cells(-1, -1).allMatch(this::isWall) || stand.cells(-1, -1).allMatch(at -> LOW_WALLS.contains(ground.kind(at.x(), at.z())))
                && IntStream.range(-GATE_REACH, stand.size.wide() + GATE_REACH).mapToObj(along -> stand.at.step(stand.turns + 3, along).step(stand.turns, -1)).noneMatch(at -> ground.walkable(at.x(), at.z()));
    }

    private boolean isAtTheEdge(Stand stand) {
        return stand.rect().inflate(AROUND_A_HEAP).cells().allMatch(at -> isFree(at, stand.level, IN_FRONT)) && !stand.cells(-TO_THE_EDGE, -1).allMatch(at -> SQUARE.contains(ground.kind(at.x(), at.z())));
    }

    private boolean isAtTheWater(Point at) {
        return ground.kind(at.x(), at.z()) == Kind.QUAY && CityGlow.beside(at).anyMatch(next -> ground.kind(next.x(), next.z()) == Kind.WATER);
    }

    private boolean hasAKerb(Point at) {
        return CityGlow.beside(at).anyMatch(next -> KERBED.contains(ground.kind(next.x(), next.z())));
    }

    private int district(Point at) {
        int quarter = ground.quarter(at.x(), at.z());
        return quarter != KingdomGround.LANDMARK ? quarter : layout.lots().stream().filter(lot -> lot.district() != KingdomGround.LANDMARK)
                .min(Comparator.comparingInt(lot -> CityBuilder.reach(at, lot.inWorld(0, 0)))).orElseThrow().district();
    }

    private boolean waits(Stand stand) {
        return stand.body().anyMatch(clearedLater::contains);
    }

    private static boolean isIn(Rect rect, Point at) {
        return rect.contains(at.x(), at.z());
    }

    private boolean isWall(Point at) {
        return walls.contains(at) || WALLS.contains(ground.kind(at.x(), at.z()));
    }

    private boolean isFree(Point at, int level, Set<Kind> kinds) {
        return (kinds.contains(ground.kind(at.x(), at.z())) || porches.containsKey(at)) && !ground.blocked(at.x(), at.z()) && ground.level(at.x(), at.z()) == level && !taken.contains(at);
    }

    private void place(Stand stand, int district, Prop prop) {
        Placed one = new Placed(new BlockPos(stand.at.x(), stand.level, stand.at.z()), stand.turns, district, prop);
        placed.add(waits(stand) ? new Placed(one.at(), one.turns(), district, new Prop(List.of(), List.of(), prop.rebuilt(), prop.paving(), prop.glows(), prop.joins())) : one);
        anchors.add(one.at());
        stand.body().forEach((prop.rebuilt().isEmpty() ? clearedLater : taken)::add);
        stand.front(DOOR_REACH - 1).forEach(kept::add);
    }

    private double roll(long salt, Point at) {
        return KingdomCavern.hash01(layout.cavern().seed() + salt, at.x(), at.z());
    }
}
