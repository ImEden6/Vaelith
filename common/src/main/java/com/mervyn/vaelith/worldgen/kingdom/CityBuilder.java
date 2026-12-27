package com.mervyn.vaelith.worldgen.kingdom;

import com.mervyn.vaelith.worldgen.kingdom.CitySettings.BuildingEntry;
import com.mervyn.vaelith.worldgen.kingdom.CitySettings.DistrictEntry;
import com.mervyn.vaelith.worldgen.kingdom.KingdomGround.Kind;
import com.mervyn.vaelith.worldgen.kingdom.KingdomGround.Trait;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.District;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Fire;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Fixture;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.HutPlot;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Lamp;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Lot;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Market;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Point;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Portal;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Rect;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Side;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Statue;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Wall;
import com.mervyn.vaelith.worldgen.kingdom.KingdomPlanner.Template;
import com.google.common.collect.Iterables;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Deque;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.IntStream;
import java.util.stream.Stream;

abstract class CityBuilder {

    static final int EDGE = KingdomPlanner.MAX_EXTENT;
    static final int SOUTH = 0;
    static final int WEST = 1;
    static final int NORTH = 2;
    static final int EAST = 3;
    static final int STREET = 5;
    static final int PORTAL_HALF = 4;
    static final int PORTAL_FRONT = 9;
    static final Set<Kind> COURTYARD = EnumSet.of(Kind.COURT);

    private static final int SIZE = 2 * EDGE + 1;
    private static final Rect AREA = new Rect(-EDGE, -EDGE, EDGE, EDGE);
    private static final int LOWEST_CEILING = 9;
    static final int CLEARANCE = 2;
    private static final int LANDMARK_CLEARANCE = 3;
    private static final int TUNNEL = 9;
    static final int TUNNEL_HEIGHT = 10;
    private static final int DRAWN_ROWS = 40;
    private static final double CORNER_BONUS = 4;
    private static final double ONE_LEFT = 2;
    private static final double TWO_LEFT = 2.5;
    private static final double MORE_LEFT = 1;
    private static final double EACH_LEFT = 0.35;
    private static final int FARTHEST_LOOK = 12;
    private static final int FEWEST_IN_QUARTER = 3;
    private static final int LONGEST_JOINT = 2;
    private static final int LONGEST_HIGH_WALL = 7;
    private static final int WIDE_OPENING = 5;
    private static final double COVERED = 0.7;
    private static final int STREET_LAMPS_APART = 12;
    private static final int LAMPS_APART = 8;
    private static final int LAMP_TO_ARCH = 9;
    private static final int DEAD_LAMPS_APART = 25;
    private static final int LEFT_OF_A_WAY = 3;
    private static final int LEFT_OF_A_PATH = 2;
    private static final int CROSSING_ARMS = 3;
    private static final int ARM_FROM = 5;
    private static final int ARM_TO = 12;
    private static final int ARM_SWAY = 4;

    private static final Set<Kind> OPEN = EnumSet.of(Kind.STREET, Kind.AVENUE, Kind.PLAZA, Kind.ARCADE, Kind.PATH, Kind.QUAY);
    private static final Set<Kind> WAY = EnumSet.of(Kind.STREET, Kind.AVENUE, Kind.PLAZA, Kind.PATH, Kind.QUAY);
    private static final Set<Kind> CARRIAGEWAY = EnumSet.of(Kind.STREET, Kind.AVENUE);
    private static final Set<Kind> YARD = EnumSet.of(Kind.COURT, Kind.GARDEN, Kind.GRAVE);
    private static final Set<Kind> LAMP_BACKS = EnumSet.of(Kind.BUILDING, Kind.INFILL, Kind.HIGH_WALL, Kind.LOW_WALL, Kind.GARDEN, Kind.PARAPET, Kind.WALL);
    private static final Set<Kind> HOUSE_WALLS = EnumSet.of(Kind.BUILDING, Kind.INFILL);

    record House(ResourceLocation id, Template size, int door, int weight, Optional<ResourceLocation> palette) {

        int width() {
            return size.sizeX();
        }

        int depth() {
            return size.sizeZ();
        }

        Point doorstep(Rect rect, int side) {
            return frame(rect, side).inWorld(door, depth());
        }
    }

    record Row(int side, int quarter, List<House> pool, Set<Kind> free, int least, int most, int smallestGap, int widestGap, int setback) {
    }

    private record Home(House house, Rect rect) {
    }

    private record Stand(Rect rect, int side) {
    }

    final CitySettings city;
    final RandomSource random;
    final List<DistrictEntry> quarters;
    final KingdomGround.Draft draft = new KingdomGround.Draft(AREA);
    final KingdomGround ground = draft.look();
    final int low;
    final long seed;
    final House landmark;
    final Optional<House> court;
    final List<House> homes;
    final int deep;
    final int narrowest;
    final List<Point> doors = new ArrayList<>();
    final List<Lot> lots = new ArrayList<>();
    final List<Fixture> fixtures = new ArrayList<>();
    final List<Fixture> arches = new ArrayList<>();
    final List<Wall> walls = new ArrayList<>();
    final List<Fire> brackets = new ArrayList<>();
    final List<Point> crowns = new ArrayList<>();
    KingdomCavern cavern;
    Market market;

    private final Map<ResourceLocation, Template> templates;
    private final Optional<House> cornerEast;
    private final Optional<House> cornerWest;
    private final House plot;
    private final double[] depths = new double[SIZE * SIZE];
    private final int[] ceilings = new int[SIZE * SIZE];
    private final boolean[] claimed = new boolean[SIZE * SIZE];
    private final List<Stand> stands = new ArrayList<>();
    private final List<Rect> keptClear = new ArrayList<>();
    private final List<Lamp> lamps = new ArrayList<>();
    private final List<Point> trees = new ArrayList<>();
    private final List<Statue> statues = new ArrayList<>();
    private HutPlot hut;
    private Portal portal;

    CityBuilder(CitySettings city, Map<ResourceLocation, Template> templates, RandomSource random, int quarterCount) {
        this.city = city;
        this.templates = templates;
        this.random = random;
        this.quarters = drawQuarters(quarterCount);
        this.low = city.layout().lowestStreet();
        this.cavern = KingdomCavern.draw(city.cavern(), low + LOWEST_CEILING, random);
        this.seed = cavern.seed();
        this.landmark = house(city.landmark()).orElseThrow();
        this.court = house(city.altarCourt());
        this.plot = new House(null, new Template(city.hutPlot().width(), 0, city.hutPlot().depth(), List.of()), city.hutPlot().width() / 2, 1, Optional.empty());
        this.homes = houses(city.homes());
        this.cornerEast = house(city.cornerHomes().east());
        this.cornerWest = house(city.cornerHomes().west());
        this.deep = homes.stream().mapToInt(House::depth).max().orElse(plot.depth());
        this.narrowest = homes.stream().mapToInt(House::width).min().orElse(plot.width());
        everywhere((x, z) -> {
            depths[cell(x, z)] = cavern.depth(x, z);
            ceilings[cell(x, z)] = cavern.ceiling(x, z);
            draft.set(x, z, depth(x, z) < 1 ? Kind.BARE : Kind.ROCK, low, KingdomGround.LANDMARK);
        });
    }

    abstract boolean build();

    abstract int quarter(int x, int z);

    Optional<Integer> waterLevel() {
        return Optional.empty();
    }

    Optional<KingdomLayout> layout() {
        if (!build() || hut == null || !everyQuarterIsWhole() || !allIsInReach()) {
            return Optional.empty();
        }
        everywhere((x, z) -> {
            if (!claimed[cell(x, z)]) {
                draft.quarter(x, z, quarter(x, z));
            }
        });
        List<Fixture> landings = city.water().flatMap(WaterSet::landings)
                .flatMap(set -> template(set.template()).map(size -> LandingPlanner.plan(ground, doors, set, size, waterLevel().orElseThrow(), seed))).orElse(List.of());
        landings.stream().flatMap(landing -> landing.mouth().cells()).forEach(at -> draft.block(at.x(), at.z()));
        List<Lot> built = lots.stream().map(this::withFlanks).toList();
        List<Lamp> burning = city.lamps().map(this::thinned).orElseGet(() -> List.copyOf(lamps));
        return Optional.of(new KingdomLayout(
                cavern, draft.build(), waterLevel(), built.get(0),
                IntStream.range(0, quarters.size()).mapToObj(index -> new District(index, quarters.get(index).name())).toList(),
                built.subList(1, built.size()), Stream.of(fixtures, arches, landings).flatMap(List::stream).toList(), List.copyOf(walls), List.copyOf(brackets),
                burning, List.copyOf(trees), List.copyOf(statues), List.copyOf(crowns), market, hut, portal, List.copyOf(doors)
        ));
    }

    private List<Lamp> thinned(CitySettings.Lamps settings) {
        return settings instanceof CitySettings.Spaced spacing ? thinned(spacing)
                : LampTrail.lit(ground, lamps, lots.stream().filter(lot -> city.houses().contains(lot.template())).toList(), ((CitySettings.Places) settings).places(), seed);
    }

    private List<Lamp> thinned(CitySettings.Spaced spacing) {
        arches.replaceAll(arch -> new Fixture(arch.district(), arch.template(), arch.rect(), arch.turns(), arch.level(), true));
        List<Point> lights = Stream.concat(arches.stream().map(Fixture::rect), lots.stream().map(Lot::rect).filter(rect -> kind(rect.minX(), rect.minZ()) == Kind.ALTAR))
                .map(Rect::middle).toList();
        return StreetLamps.thinned(ground, lamps, lights, spacing, seed);
    }

    private List<DistrictEntry> drawQuarters(int count) {
        List<List<String>> orders = city.layout().orders();
        List<DistrictEntry> all = new ArrayList<>(city.districts());
        if (orders.isEmpty()) {
            shuffle(all);
        } else {
            List<String> order = pick(orders);
            all.sort(Comparator.comparingInt(district -> order.indexOf(district.name())));
        }
        if (all.size() > count) {
            all.sort(Comparator.comparing(district -> !district.required()));
        }
        return new ArrayList<>(IntStream.range(0, count).mapToObj(index -> all.get(index % all.size())).toList());
    }

    Optional<Template> template(ResourceLocation id) {
        return Optional.ofNullable(templates.get(id));
    }

    private Optional<House> house(ResourceLocation id) {
        return house(new BuildingEntry(id, 1, Optional.empty(), Optional.empty()));
    }

    Optional<House> house(BuildingEntry entry) {
        return template(entry.template()).map(size -> new House(entry.template(), size, entry.doorAt(size), entry.weight(), entry.palette()));
    }

    List<House> houses(List<BuildingEntry> entries) {
        return entries.stream().flatMap(entry -> house(entry).stream()).toList();
    }

    List<House> pool(int quarter) {
        return houses(city.homes(quarters.get(quarter)));
    }

    Optional<House> hero(int quarter) {
        DistrictEntry district = quarters.get(quarter);
        return quarters.indexOf(district) == quarter ? district.hero().flatMap(this::house) : Optional.empty();
    }

    interface Column {
        void at(int x, int z);
    }

    static void everywhere(Column column) {
        each(AREA, column);
    }

    static void each(Rect rect, Column column) {
        for (int x = Math.max(-EDGE, rect.minX()); x <= Math.min(EDGE, rect.maxX()); x++) {
            for (int z = Math.max(-EDGE, rect.minZ()); z <= Math.min(EDGE, rect.maxZ()); z++) {
                column.at(x, z);
            }
        }
    }

    private static int cell(int x, int z) {
        return (x + EDGE) * SIZE + z + EDGE;
    }

    static Rect rect(int x0, int z0, int x1, int z1) {
        return Rect.between(new Point(x0, z0), new Point(x1, z1));
    }

    static Rect standing(Template size, int x, int z, int side) {
        return alongX(side) ? Rect.centered(x, z, size.sizeX(), size.sizeZ()) : Rect.centered(x, z, size.sizeZ(), size.sizeX());
    }

    private static Lot frame(Rect rect, int side) {
        return new Lot(KingdomGround.LANDMARK, null, Optional.empty(), rect, side, 0, Set.of());
    }

    static boolean alongX(int side) {
        return (side & 1) == 0;
    }

    static double midX(Rect rect) {
        return (rect.minX() + rect.maxX()) / 2.0;
    }

    static double midZ(Rect rect) {
        return (rect.minZ() + rect.maxZ()) / 2.0;
    }

    static int start(Rect zone, int side) {
        return alongX(side) ? zone.minX() : zone.minZ();
    }

    static int end(Rect zone, int side) {
        return alongX(side) ? zone.maxX() : zone.maxZ();
    }

    static int length(Rect zone, int side) {
        return alongX(side) ? zone.sizeX() : zone.sizeZ();
    }

    static int across(Rect zone, int side) {
        return length(zone, side + 1);
    }

    static Rect part(Rect zone, int side, int from, int to) {
        return alongX(side) ? new Rect(from, zone.minZ(), to, zone.maxZ()) : new Rect(zone.minX(), from, zone.maxX(), to);
    }

    static Rect edge(Rect block, int side) {
        return switch (side) {
            case SOUTH -> new Rect(block.minX(), block.maxZ(), block.maxX(), block.maxZ());
            case WEST -> new Rect(block.minX(), block.minZ(), block.minX(), block.maxZ());
            case NORTH -> new Rect(block.minX(), block.minZ(), block.maxX(), block.minZ());
            default -> new Rect(block.maxX(), block.minZ(), block.maxX(), block.maxZ());
        };
    }

    static Rect shifted(Rect rect, int side, int far) {
        Point by = new Point(0, 0).step(side, far);
        return new Rect(rect.minX() + by.x(), rect.minZ() + by.z(), rect.maxX() + by.x(), rect.maxZ() + by.z());
    }

    static int walk(Point a, Point b) {
        return Math.abs(a.x() - b.x()) + Math.abs(a.z() - b.z());
    }

    static int reach(Point a, Point b) {
        return Math.max(Math.abs(a.x() - b.x()), Math.abs(a.z() - b.z()));
    }

    double depth(int x, int z) {
        return depths[cell(x, z)];
    }

    int ceiling(int x, int z) {
        return ceilings[cell(x, z)];
    }

    int firstAt(int side, double depth) {
        Point middle = new Point(0, 0);
        return IntStream.range(1, EDGE).filter(far -> {
            Point at = middle.step(side, far);
            return depth(at.x(), at.z()) >= depth;
        }).findFirst().orElse(EDGE);
    }

    Kind kind(int x, int z) {
        return ground.kind(x, z);
    }

    int level(int x, int z) {
        return ground.level(x, z);
    }

    void paint(Rect rect, Kind kind, int level) {
        each(rect, (x, z) -> {
            draft.kind(x, z, kind);
            draft.level(x, z, level);
        });
    }

    void paint(Rect rect, Kind kind, int level, Set<Kind> only) {
        each(rect, (x, z) -> {
            if (only.contains(kind(x, z))) {
                draft.kind(x, z, kind);
                draft.level(x, z, level);
            }
        });
    }

    void claim(Rect rect, int quarter) {
        each(rect, (x, z) -> {
            claimed[cell(x, z)] = true;
            draft.quarter(x, z, quarter);
        });
    }

    void hollow(Rect rect, int ceiling) {
        cavern = cavern.hollowed(rect, ceiling);
        each(rect, (x, z) -> ceilings[cell(x, z)] = cavern.ceiling(x, z));
    }

    boolean fits(House house, Rect rect, Set<Kind> free) {
        for (int x = rect.minX(); x <= rect.maxX(); x++) {
            for (int z = rect.minZ(); z <= rect.maxZ(); z++) {
                if (!free.contains(kind(x, z)) || ceiling(x, z) - level(x, z) < house.size.sizeY() + CLEARANCE) {
                    return false;
                }
            }
        }
        return true;
    }

    private int levelOf(Rect rect) {
        return level(Math.floorDiv(rect.minX() + rect.maxX(), 2), Math.floorDiv(rect.minZ() + rect.maxZ(), 2));
    }

    void place(House house, Rect rect, int side, int quarter) {
        lots.add(new Lot(quarter, house.id, house.palette, rect, side, levelOf(rect), Set.of()));
        doors.add(house.doorstep(rect, side));
        paint(rect, Kind.BUILDING, levelOf(rect));
        claim(rect, quarter);
        for (Point at = house.doorstep(rect, side); kind(at.x(), at.z()) == Kind.GARDEN; at = at.step(side, 1)) {
            draft.kind(at.x(), at.z(), Kind.PATH);
        }
    }

    void placeLandmark(Rect rect, int level) {
        paint(rect, Kind.BUILDING, level);
        place(landmark, rect, SOUTH, KingdomGround.LANDMARK);
        hollow(rect, level + landmark.size.sizeY() + LANDMARK_CLEARANCE);
    }

    boolean placeCourt(Rect zone, int side, int quarter, Set<Kind> free, int street, boolean endsMatter) {
        if (court.isEmpty()) {
            return false;
        }
        House house = court.get();
        Optional<Rect> spot = courtSpot(house, zone, side, free, street, endsMatter);
        spot.ifPresent(rect -> {
            place(house, rect, side, quarter);
            paint(rect, Kind.ALTAR, levelOf(rect));
            block(house.size, rect, side);
            keepClear(house.size, rect, side);
            stands.add(new Stand(rect, side));
        });
        return spot.isPresent();
    }

    boolean placeHut(Rect zone, int side, int quarter, Set<Kind> free, int street, boolean endsMatter) {
        Optional<Rect> spot = courtSpot(plot, zone, side, free, street, endsMatter);
        spot.ifPresent(rect -> {
            hut = new HutPlot(quarter, rect, side, levelOf(rect));
            doors.add(plot.doorstep(rect, side));
            paint(rect, Kind.PLOT, levelOf(rect));
            claim(rect, quarter);
            stands.add(new Stand(rect, side));
        });
        return spot.isPresent();
    }

    private Optional<Rect> courtSpot(House house, Rect zone, int side, Set<Kind> free, int street, boolean endsMatter) {
        int from = start(zone, side);
        int last = end(zone, side) - house.width() + 1;
        return IntStream.rangeClosed(from, last).boxed()
                .filter(at -> !endsMatter || leavesRoom(at - from) && leavesRoom(last - at))
                .sorted(Comparator.comparingInt(at -> Math.abs(2 * at - from - last)))
                .map(at -> front(house, zone, side, at))
                .filter(rect -> fits(house, rect, free) && opens(house, rect, side, 0) && streetBefore(house, rect, side) >= street)
                .findFirst();
    }

    private boolean leavesRoom(int left) {
        return left == 0 || left >= narrowest;
    }

    private long streetBefore(House house, Rect rect, int side) {
        Point door = house.doorstep(rect, side);
        return IntStream.range(0, FARTHEST_LOOK).mapToObj(far -> door.step(side, far)).takeWhile(at -> WAY.contains(kind(at.x(), at.z()))).count();
    }

    static Rect front(House house, Rect zone, int side, int at) {
        int width = house.width() - 1;
        int depth = house.depth() - 1;
        return switch (side) {
            case SOUTH -> new Rect(at, zone.maxZ() - depth, at + width, zone.maxZ());
            case WEST -> new Rect(zone.minX(), at, zone.minX() + depth, at + width);
            case NORTH -> new Rect(at, zone.minZ(), at + width, zone.minZ() + depth);
            default -> new Rect(zone.maxX() - depth, at, zone.maxX(), at + width);
        };
    }

    boolean opens(House house, Rect rect, int side, int setback) {
        Point door = house.doorstep(rect, side).step(side, setback);
        int level = levelOf(rect);
        for (int far = 0; far <= 2; far++) {
            for (int across = -1; across <= 1; across++) {
                Point at = door.step(side, far).step(side + 1, across);
                if (!OPEN.contains(kind(at.x(), at.z())) || level(at.x(), at.z()) != level) {
                    return false;
                }
            }
        }
        return true;
    }

    private boolean hasATwinBeside(House house, Rect rect, int side) {
        return lots.stream().anyMatch(other -> other.turns() == side && other.template().equals(house.id) && other.rect().inflate(1).intersects(rect));
    }

    void fillRow(Rect zone, Row row, boolean cornerFirst, boolean cornerLast) {
        int side = row.side;
        Optional<Rect> taken = stands.stream().filter(stand -> stand.side == side && stand.rect.intersects(zone)).map(Stand::rect).findFirst();
        if (taken.isPresent()) {
            int before = start(taken.get(), side) - 1;
            int after = end(taken.get(), side) + 1;
            if (before - start(zone, side) + 1 >= narrowest) {
                fillRow(part(zone, side, start(zone, side), before), row, cornerFirst, false);
            }
            if (end(zone, side) - after + 1 >= narrowest) {
                fillRow(part(zone, side, after, end(zone, side)), row, false, cornerLast);
            }
            return;
        }
        boolean westFirst = side == SOUTH || side == WEST;
        Optional<House> first = (westFirst ? cornerWest : cornerEast).filter(house -> cornerFirst);
        Optional<House> last = (westFirst ? cornerEast : cornerWest).filter(house -> cornerLast);
        List<Home> best = List.of();
        double least = Double.MAX_VALUE;
        for (int i = 0; i < DRAWN_ROWS; i++) {
            List<Home> drawn = new ArrayList<>();
            double score = drawRow(zone, row, first, last, drawn);
            if (!drawn.isEmpty() && score < least) {
                least = score;
                best = drawn;
            }
        }
        best.forEach(home -> place(home.house, home.rect, side, row.quarter));
    }

    private double drawRow(Rect zone, Row row, Optional<House> first, Optional<House> last, List<Home> drawn) {
        int side = row.side;
        int from = start(zone, side);
        int to = end(zone, side);
        int at = from;
        int run = 0;
        int most = between(row.least, row.most);
        int back = 0;
        double score = 0;
        while (at <= to) {
            int left = to - at + 1;
            if (run >= most && left > deep) {
                at += between(row.smallestGap, row.widestGap);
                run = 0;
                most = between(row.least, row.most);
                continue;
            }
            Optional<House> corner = at == from ? first.filter(house -> left >= house.width()) : last.filter(house -> left == house.width());
            if (corner.isPresent()) {
                House house = corner.get();
                Rect rect = front(house, zone, side, at);
                if (fits(house, rect, row.free) && opens(house, rect, side, 0) && !hasATwinBeside(house, rect, side)) {
                    drawn.add(new Home(house, rect));
                    score -= CORNER_BONUS;
                    back = 0;
                    at += house.width();
                    run++;
                    continue;
                }
            }
            ResourceLocation neighbour = run > 0 ? Iterables.getLast(drawn).house.id : null;
            List<House> can = row.pool.stream().filter(house -> house.width() <= left && !house.id.equals(neighbour)).toList();
            if (can.isEmpty()) {
                break;
            }
            House house = byWeight(can);
            back = run > 0 ? row.setback - back : random.nextBoolean() ? row.setback : 0;
            Rect rect = shifted(front(house, zone, side, at), side, -back);
            if (fits(house, rect, row.free) && opens(house, rect, side, back) && !hasATwinBeside(house, rect, side)) {
                drawn.add(new Home(house, rect));
                at += house.width();
                run++;
            } else {
                at++;
                score++;
                run = 0;
            }
        }
        int left = to - at + 1;
        return score + switch (left) {
            case 0 -> 0;
            case 1 -> ONE_LEFT;
            case 2 -> TWO_LEFT;
            default -> MORE_LEFT + EACH_LEFT * left;
        };
    }

    boolean anchor(House house, Rect zone, int side, int quarter, int at) {
        Rect rect = front(house, zone, side, at);
        if (at < start(zone, side) || at + house.width() - 1 > end(zone, side) || !fits(house, rect, COURTYARD) || !opens(house, rect, side, 0)) {
            return false;
        }
        place(house, rect, side, quarter);
        return true;
    }

    void fillSide(Rect block, int side, int quarter) {
        for (int at = start(block, side); at <= end(block, side); at++) {
            for (int i = 0; i < homes.size(); i++) {
                House home = homes.get(Math.floorMod(at + i, homes.size()));
                if (!hasATwinBeside(home, front(home, block, side, at), side) && anchor(home, block, side, quarter, at)) {
                    break;
                }
            }
        }
    }

    void close(Rect block) {
        for (int side = 0; side < 4; side++) {
            Rect edge = edge(block, side);
            List<Point> run = new ArrayList<>();
            for (int at = start(edge, side); at <= end(edge, side); at++) {
                Rect here = part(edge, side, at, at);
                if (YARD.contains(kind(here.minX(), here.minZ()))) {
                    run.add(new Point(here.minX(), here.minZ()));
                } else {
                    fence(run);
                    run.clear();
                }
            }
            fence(run);
        }
    }

    private void fence(List<Point> run) {
        int length = run.size();
        Kind kind = length <= LONGEST_JOINT ? Kind.INFILL : length <= LONGEST_HIGH_WALL ? Kind.HIGH_WALL : Kind.LOW_WALL;
        int half = length >= WIDE_OPENING ? 1 : 0;
        int middle = length >= WIDE_OPENING ? length / 2 : (length - 1) / 2;
        for (int i = 0; i < length; i++) {
            Point at = run.get(i);
            draft.kind(at.x(), at.z(), length > LONGEST_JOINT && Math.abs(i - middle) <= half ? Kind.PATH : kind);
        }
    }

    private Lot withFlanks(Lot lot) {
        if (homes.stream().noneMatch(home -> home.id.equals(lot.template()))) {
            return lot;
        }
        Set<Side> bare = EnumSet.noneOf(Side.class);
        if (standsOpen(lot, -1)) {
            bare.add(Side.LEFT);
        }
        if (standsOpen(lot, length(lot.rect(), lot.turns()))) {
            bare.add(Side.RIGHT);
        }
        return new Lot(lot.district(), lot.template(), lot.palette(), lot.rect(), lot.turns(), lot.level(), Set.copyOf(bare));
    }

    private boolean standsOpen(Lot lot, int x) {
        int middle = across(lot.rect(), lot.turns()) - 2;
        long covered = IntStream.rangeClosed(1, middle).mapToObj(z -> lot.inWorld(x, z)).filter(at -> HOUSE_WALLS.contains(kind(at.x(), at.z()))).count();
        return covered < COVERED * middle;
    }

    void block(Template template, Rect rect, int side) {
        Lot frame = frame(rect, side);
        template.blocked().stream().map(at -> frame.inWorld(at.x(), at.z())).filter(at -> AREA.contains(at.x(), at.z())).forEach(at -> draft.block(at.x(), at.z()));
    }

    void keepClear(Template template, Rect rect, int side) {
        Rect edge = edge(rect, side & 3);
        keptClear.add(Rect.between(new Point(edge.minX(), edge.minZ()).step(side, 1), new Point(edge.maxX(), edge.maxZ()).step(side, template.sizeZ())));
    }

    boolean isKeptClear(Rect rect) {
        return keptClear.stream().anyMatch(rect::intersects);
    }

    boolean isFree(Rect rect) {
        for (int x = rect.minX(); x <= rect.maxX(); x++) {
            for (int z = rect.minZ(); z <= rect.maxZ(); z++) {
                if (ground.blocked(x, z)) {
                    return false;
                }
            }
        }
        return true;
    }

    boolean occupy(Rect rect) {
        if (!isFree(rect)) {
            return false;
        }
        each(rect, draft::block);
        return true;
    }

    void statue(int x, int z) {
        if (occupy(new Rect(x, z, x, z))) {
            statues.add(new Statue(new Point(x, z), SOUTH));
        }
    }

    void tree(int x, int z) {
        if (occupy(new Rect(x, z, x, z))) {
            trees.add(new Point(x, z));
        }
    }

    void lamp(int x, int z, int side, boolean lit) {
        if (keptClear.stream().noneMatch(strip -> strip.contains(x, z))) {
            raise(x, z, side, lit);
        }
    }

    void raise(int x, int z, int side, boolean lit) {
        Point at = new Point(x, z);
        if ((ground.walkable(x, z) || kind(x, z) == Kind.GARDEN && !ground.blocked(x, z)) && doors.stream().allMatch(door -> reach(door, at) >= 2)) {
            lamps.add(new Lamp(at, side & 3, lit));
            draft.block(x, z);
        }
    }

    void streetLamps(Set<Kind> kinds) {
        List<Lamp> spots = new ArrayList<>();
        everywhere((x, z) -> {
            if (!kinds.contains(kind(x, z)) || ground.blocked(x, z)) {
                return;
            }
            Optional<Lamp> post = post(new Point(x, z));
            if (post.isEmpty()) {
                return;
            }
            Point at = post.get().at();
            if (spots.stream().noneMatch(other -> walk(other.at(), at) < STREET_LAMPS_APART)
                    && lamps.stream().noneMatch(lamp -> walk(lamp.at(), at) < LAMPS_APART) && doors.stream().noneMatch(door -> reach(door, at) < 3)
                    && arches.stream().noneMatch(arch -> walk(new Point(arch.rect().minX(), arch.rect().minZ()), at) < LAMP_TO_ARCH)) {
                spots.add(post.get());
            }
        });
        spots.forEach(spot -> lamp(spot.at().x(), spot.at().z(), spot.turns(), isCrossing(spot.at())
                || lamps.stream().anyMatch(lamp -> !lamp.lit() && walk(lamp.at(), spot.at()) <= DEAD_LAMPS_APART)));
    }

    private Optional<Lamp> post(Point at) {
        if (kind(at.x(), at.z()) == Kind.PATH) {
            Optional<Lamp> onTheKerb = IntStream.range(0, 4).mapToObj(side -> new Lamp(at.step(side, 1), side + 2, true))
                    .filter(lamp -> kind(lamp.at().x(), lamp.at().z()) == Kind.GARDEN && !ground.blocked(lamp.at().x(), lamp.at().z())).findFirst();
            if (onTheKerb.isPresent()) {
                return onTheKerb;
            }
        }
        return IntStream.range(0, 4).filter(side -> LAMP_BACKS.contains(kind(at.step(side, 1).x(), at.step(side, 1).z()))).mapToObj(side -> new Lamp(at, side + 2, true)).findFirst()
                .filter(lamp -> leavesRoom(at));
    }

    private boolean leavesRoom(Point at) {
        return isFree(new Rect(at.x(), at.z(), at.x(), at.z()).inflate(LEFT_OF_A_PATH)) && IntStream.of(SOUTH, WEST).allMatch(side -> {
            int one = open(at, side);
            int other = open(at, side + 2);
            return Math.max(one, other) >= Mth.clamp(one + other, LEFT_OF_A_PATH, LEFT_OF_A_WAY);
        });
    }

    private int open(Point at, int side) {
        return (int) IntStream.rangeClosed(1, LEFT_OF_A_WAY).mapToObj(far -> at.step(side, far)).takeWhile(next -> ground.walkable(next.x(), next.z())).count();
    }

    private boolean isCrossing(Point at) {
        return IntStream.range(0, 4).filter(side -> IntStream.rangeClosed(-ARM_SWAY, ARM_SWAY).mapToObj(across -> at.step(side + 1, across))
                .anyMatch(from -> IntStream.rangeClosed(ARM_FROM, ARM_TO).mapToObj(far -> from.step(side, far)).allMatch(next -> CARRIAGEWAY.contains(kind(next.x(), next.z())))))
                .count() >= CROSSING_ARMS;
    }

    static boolean leavesRoomForPortal(int rock) {
        return rock + TUNNEL < EDGE;
    }

    void openPortal(ResourceLocation id, int rock, int street, int rise) {
        int threshold = street + rise;
        Rect tunnel = new Rect(-PORTAL_HALF, rock, PORTAL_HALF, rock + TUNNEL);
        Optional<Template> template = template(id);
        Optional<Rect> stone = template.map(size -> Rect.centered(0, 0, size.sizeX(), size.sizeZ())).map(rect -> shifted(rect, SOUTH, rock - 1 - rect.minZ()));
        hollow(new Rect(-PORTAL_FRONT, rock - rise - 1, PORTAL_FRONT, rock - 1), threshold + template.map(Template::sizeY).orElse(TUNNEL_HEIGHT));
        hollow(tunnel, threshold + TUNNEL_HEIGHT);
        stone.ifPresent(rect -> each(rect, (x, z) -> {
            if (depth(x, z) < 1) {
                draft.set(x, z, Kind.WALL, threshold, KingdomGround.LANDMARK);
            }
        }));
        for (int down = 1; down <= rise; down++) {
            paint(new Rect(-PORTAL_HALF, rock - down, PORTAL_HALF, rock - down), Kind.STEPS, threshold - down);
        }
        paint(tunnel, Kind.PORTAL, threshold);
        stone.ifPresent(rect -> {
            block(template.get(), rect, NORTH);
            fixtures.add(new Fixture(KingdomGround.LANDMARK, id, rect, NORTH, threshold, true));
        });
        portal = new Portal(new Point(0, rock), threshold, SOUTH, TUNNEL);
    }

    private boolean everyQuarterIsWhole() {
        return IntStream.range(0, quarters.size()).allMatch(quarter -> lots.stream().filter(lot -> lot.district() == quarter).count() >= FEWEST_IN_QUARTER && hero(quarter).or(() -> court)
                .map(altar -> lots.stream().anyMatch(lot -> lot.district() == quarter && lot.template().equals(altar.id))).orElse(true));
    }

    private boolean allIsInReach() {
        Mask reached = new Mask();
        Deque<Point> open = new ArrayDeque<>(List.of(doors.get(0)));
        while (!open.isEmpty()) {
            Point here = open.poll();
            for (int side = 0; side < 4; side++) {
                Point next = here.step(side, 1);
                if (ground.walkable(next.x(), next.z()) && !reached.at(next.x(), next.z()) && Math.abs(level(next.x(), next.z()) - level(here.x(), here.z())) <= 1) {
                    reached.set(next.x(), next.z(), true);
                    open.add(next);
                }
            }
        }
        return Stream.concat(doors.stream(), Stream.of(portal.at(), portal.tunnelEnd())).allMatch(at -> reached.at(at.x(), at.z()));
    }

    <T> T pick(List<T> list) {
        return list.get(random.nextInt(list.size()));
    }

    int pick(int... values) {
        return values[random.nextInt(values.length)];
    }

    int between(int least, int most) {
        return random.nextIntBetweenInclusive(least, most);
    }

    boolean chance(double chance) {
        return random.nextDouble() < chance;
    }

    void shuffle(List<?> list) {
        for (int i = list.size(); i > 1; i--) {
            Collections.swap(list, i - 1, random.nextInt(i));
        }
    }

    private House byWeight(List<House> houses) {
        int roll = random.nextInt(houses.stream().mapToInt(House::weight).sum());
        int i = 0;
        while (roll >= houses.get(i).weight) {
            roll -= houses.get(i++).weight;
        }
        return houses.get(i);
    }

    static final class Mask {

        private final boolean[] cells;

        interface Test {
            boolean at(int x, int z);
        }

        Mask() {
            this(new boolean[SIZE * SIZE]);
        }

        private Mask(boolean[] cells) {
            this.cells = cells;
        }

        static Mask of(Test test) {
            Mask mask = new Mask();
            everywhere((x, z) -> mask.cells[cell(x, z)] = test.at(x, z));
            return mask;
        }

        boolean at(int x, int z) {
            return AREA.contains(x, z) && cells[cell(x, z)];
        }

        void set(int x, int z, boolean value) {
            cells[cell(x, z)] = value;
        }

        void set(Rect rect, boolean value) {
            each(rect, (x, z) -> set(x, z, value));
        }

        Mask copy() {
            return new Mask(cells.clone());
        }

        Mask and(Test test) {
            return of((x, z) -> cells[cell(x, z)] && test.at(x, z));
        }

        boolean covers(Rect rect) {
            for (int x = rect.minX(); x <= rect.maxX(); x++) {
                for (int z = rect.minZ(); z <= rect.maxZ(); z++) {
                    if (!at(x, z)) {
                        return false;
                    }
                }
            }
            return true;
        }

        Mask shrunk(int by) {
            return and((x, z) -> covers(new Rect(x - by, z - by, x + by, z + by)));
        }

        Rect bounds() {
            int[] far = {EDGE, EDGE, -EDGE, -EDGE};
            everywhere((x, z) -> {
                if (cells[cell(x, z)]) {
                    far[0] = Math.min(far[0], x);
                    far[1] = Math.min(far[1], z);
                    far[2] = Math.max(far[2], x);
                    far[3] = Math.max(far[3], z);
                }
            });
            return new Rect(far[0], far[1], far[2], far[3]);
        }

        List<Mask> pieces() {
            Mask left = copy();
            List<Mask> pieces = new ArrayList<>();
            everywhere((x, z) -> {
                if (!left.at(x, z)) {
                    return;
                }
                Mask piece = new Mask();
                Deque<Point> open = new ArrayDeque<>(List.of(new Point(x, z)));
                left.set(x, z, false);
                while (!open.isEmpty()) {
                    Point here = open.poll();
                    piece.set(here.x(), here.z(), true);
                    for (int side = 0; side < 4; side++) {
                        Point next = here.step(side, 1);
                        if (left.at(next.x(), next.z())) {
                            left.set(next.x(), next.z(), false);
                            open.add(next);
                        }
                    }
                }
                pieces.add(piece);
            });
            return pieces;
        }

        Distance distance() {
            int[] far = new int[SIZE * SIZE];
            Deque<Point> open = new ArrayDeque<>();
            everywhere((x, z) -> {
                far[cell(x, z)] = cells[cell(x, z)] ? 0 : Integer.MAX_VALUE;
                if (cells[cell(x, z)]) {
                    open.add(new Point(x, z));
                }
            });
            while (!open.isEmpty()) {
                Point here = open.poll();
                for (int side = 0; side < 4; side++) {
                    Point next = here.step(side, 1);
                    if (AREA.contains(next.x(), next.z()) && far[cell(next.x(), next.z())] == Integer.MAX_VALUE) {
                        far[cell(next.x(), next.z())] = far[cell(here.x(), here.z())] + 1;
                        open.add(next);
                    }
                }
            }
            return (x, z) -> far[cell(Mth.clamp(x, -EDGE, EDGE), Mth.clamp(z, -EDGE, EDGE))];
        }

        interface Distance {
            int at(int x, int z);
        }

        Optional<Rect> biggest(Rect in) {
            int[] run = new int[in.sizeZ() + 1];
            int most = 0;
            Rect biggest = null;
            for (int x = in.minX(); x <= in.maxX(); x++) {
                Deque<int[]> open = new ArrayDeque<>();
                for (int j = 0; j <= in.sizeZ(); j++) {
                    run[j] = j < in.sizeZ() && at(x, in.minZ() + j) ? run[j] + 1 : 0;
                    int from = j;
                    while (!open.isEmpty() && open.peek()[1] >= run[j]) {
                        int[] last = open.pop();
                        from = last[0];
                        if (last[1] * (j - from) > most) {
                            most = last[1] * (j - from);
                            biggest = new Rect(x - last[1] + 1, in.minZ() + from, x, in.minZ() + j - 1);
                        }
                    }
                    open.push(new int[]{from, run[j]});
                }
            }
            return Optional.ofNullable(biggest);
        }
    }
}
