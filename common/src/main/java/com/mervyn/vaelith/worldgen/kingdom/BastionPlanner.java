package com.mervyn.vaelith.worldgen.kingdom;

import com.mervyn.vaelith.worldgen.kingdom.KingdomGround.Kind;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Buttress;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Fire;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Fixture;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Market;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Point;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Rect;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Stall;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Wall;
import com.mervyn.vaelith.worldgen.kingdom.KingdomPlanner.Template;
import com.google.common.collect.Lists;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;

final class BastionPlanner extends CityBuilder {

    private static final int QUARTERS = 4;
    private static final double PORTAL_DEPTH = 0.965;
    private static final int NORTHMOST_HALL = -52;
    private static final int TERRACE = 5;
    private static final int STAIR_FROM_CORNER = 4;
    private static final int QUARTER_LINE = 12;
    private static final int HEART = 10;
    private static final int FORECOURT = 12;
    private static final int LANE = 3;
    private static final int GATE_TO_STEPS = 8;
    private static final int AVENUE_HALF = 5;
    private static final int SIDE_AVENUE_HALF = 3;
    private static final int SIDE_BRIDGE_HALF = 2;
    private static final int STRAIGHT_FOR_GATE = 14;
    private static final int AVENUES_APART = 7;
    private static final int NORTH_CUT = 12;
    private static final int LEAST_CORNER = 38;
    private static final int MOST_CORNER = 56;
    private static final int LEAST_STEP = 8;
    private static final int BLOCKS_PER_PART = 4;
    private static final int LEAST_SCRAP = 6;
    private static final int LEAST_SCRAP_AREA = 60;
    private static final int NARROW_STREET = 3;
    private static final double LEAST_CUT = 0.1;
    private static final double MOST_CUT = 0.9;
    private static final int HERO_ROOM = 2;
    private static final double CORNER_HOMES = 0.7;
    private static final int FEWEST_IN_ROW = 2;
    private static final int MOST_IN_ROW = 5;
    private static final int LEAST_GAP = 3;
    private static final int MOST_GAP = 6;
    private static final int LEAST_BED = 3;
    private static final int BED_GAP = 2;
    private static final int GRAVE_WIDE = 3;
    private static final int GRAVE_DEEP = 4;
    private static final int GRAVE_GAP = 1;
    private static final int STALLS = 3;
    private static final int STALL = 5;
    private static final int STALL_STEP = 7;
    private static final int STALL_FROM_AXIS = 9;
    private static final int STATUES_FROM_AXIS = 8;
    private static final int LAMPS_FROM_AXIS = 12;
    private static final int AVENUE_LAMPS = 9;
    private static final int FORECOURT_LAMPS_FROM_AXIS = AVENUE_HALF + 2;
    private static final int LAMPS_FROM_FOUNTAIN = 2;
    private static final int SIDE_LAMPS = 10;
    private static final int TERRACE_LAMPS = 12;
    private static final int WALL_BAY = 8;
    private static final int POST_TO_TOWER = 2;
    private static final int POST_TO_GATE = 3;
    private static final int POST_TO_DOOR = 3;
    private static final int CHASM_FIRES = 7;
    private static final int CHASM_FIRE_DROP = 3;
    private static final double BURNING = 0.65;
    private static final long FIRE_SALT = 15;
    private static final int ARCH_TO_DOOR = 6;
    private static final long ARCH_SALT = 50;
    private static final int ROCK_FROM = 4;
    private static final double ROCK_SLOPE = 1.5;
    private static final int ROCK_ROUGH = 5;
    private static final int ROCK_FROM_AXIS = 10;
    private static final int CEILING_OVER_ROCK = 8;
    private static final double OUTER_RIM = 0.96;
    private static final Set<Kind> SOLID = EnumSet.of(Kind.BUILDING, Kind.INFILL, Kind.HIGH_WALL);

    private final BastionConfig config;
    private final int town;
    private final int moat;
    private final int thickness;
    private final List<Rect> blocks = new ArrayList<>();
    private final Map<Integer, Rect> heroPlots = new HashMap<>();
    private final List<Rect> towers = new ArrayList<>();
    private final List<Rect> gates = new ArrayList<>();
    private Rect hall;
    private Rect terrace;
    private Rect square;
    private Mask walled;
    private int south;
    private int jog;
    private int rock;

    private record Hero(double waste, double far, Rect rect) {
    }

    private record Bridge(int side, int middle, int half) {
    }

    BastionPlanner(CitySettings city, BastionConfig config, Map<ResourceLocation, Template> templates, RandomSource random) {
        super(city, templates, random, QUARTERS);
        this.config = config;
        this.town = config.townLevel();
        this.moat = config.moat().width();
        this.thickness = config.wall().thickness();
    }

    @Override
    int quarter(int x, int z) {
        return kind(x, z) == Kind.STREET ? quarterAt(x, z) : KingdomGround.LANDMARK;
    }

    private int quarterOf(Rect block) {
        return quarterAt(midX(block), midZ(block));
    }

    private int quarterAt(double x, double z) {
        return z >= hall.maxZ() - QUARTER_LINE ? x >= 0 ? 0 : 1 : x >= 0 ? 3 : 2;
    }

    @Override
    boolean build() {
        rock = firstAt(SOUTH, PORTAL_DEPTH);
        if (!leavesRoomForPortal(rock)) {
            return false;
        }
        int north = -firstAt(NORTH, config.wall().limit());
        int hallZ = Math.max(north + thickness + LANE + config.block().least() + between(4, 6) + STREET + moat + TERRACE, NORTHMOST_HALL);
        int hallX = -landmark.width() / 2;
        hall = new Rect(hallX, hallZ, hallX + landmark.width() - 1, hallZ + landmark.depth() - 1);
        terrace = new Rect(hall.minX() - TERRACE, hall.minZ() - TERRACE, hall.maxX() + TERRACE, hall.maxZ() + FORECOURT);
        Rect chasm = terrace.inflate(moat);
        Rect ring = chasm.inflate(STREET);
        outline(rock - config.rise() - GATE_TO_STEPS);
        if (!walled.covers(ring.inflate(thickness))) {
            return false;
        }
        layWall();

        int marketEnd = chasm.maxZ() + between(config.market().depth().minInclusive(), config.market().depth().maxInclusive());
        int half = config.market().halfWidth();
        square = new Rect(-half, chasm.maxZ() + 1, half, marketEnd);
        jog = random.nextBoolean() ? 1 : -1;
        int westZ = pick(straight(WEST));
        List<Integer> east = straight(EAST);
        List<Integer> farFromWest = east.stream().filter(z -> Math.abs(z - westZ) >= AVENUES_APART).toList();
        int eastZ = pick(farFromWest.isEmpty() ? east : farFromWest);

        int gateWest = -outerEdge(WEST, westZ);
        int gateEast = outerEdge(EAST, eastZ);
        gates.add(gateAt(0, south - thickness / 2, SOUTH));
        gates.add(gateAt(gateWest + thickness / 2, westZ, WEST));
        gates.add(gateAt(gateEast - thickness / 2, eastZ, EAST));
        Mask lane = walled.shrunk(thickness + LANE).and((x, z) -> Stream.concat(towers.stream(), gates.stream()).map(stone -> stone.inflate(LANE)).noneMatch(stone -> stone.contains(x, z)));

        List<Rect> parts = parts(lane.bounds(), chasm, ring, westZ, eastZ);
        turnUntilHeroesFit(parts, lane);
        parts.stream().sorted(Comparator.comparingInt(part -> -part.sizeX() * part.sizeZ())).forEach(part -> cutBlocks(part, lane));

        paint(square, Kind.PLAZA, town);
        paint(new Rect(-AVENUE_HALF, marketEnd + 1, AVENUE_HALF, south - thickness), Kind.AVENUE, town);
        paint(new Rect(gateWest + thickness, westZ - SIDE_AVENUE_HALF, ring.minX() - 1, westZ + SIDE_AVENUE_HALF), Kind.AVENUE, town);
        paint(new Rect(ring.maxX() + 1, eastZ - SIDE_AVENUE_HALF, gateEast - thickness, eastZ + SIDE_AVENUE_HALF), Kind.AVENUE, town);

        paint(chasm, Kind.CHASM, town - config.moat().depth());
        paint(terrace, Kind.PLAZA, 0);
        paint(new Rect(-AVENUE_HALF, hall.maxZ() + 1, AVENUE_HALF, terrace.maxZ()), Kind.AVENUE, 0);
        placeLandmark(hall, 0);
        List<Bridge> bridges = List.of(new Bridge(SOUTH, 0, AVENUE_HALF), new Bridge(WEST, westZ, SIDE_BRIDGE_HALF), new Bridge(EAST, eastZ, SIDE_BRIDGE_HALF));
        bridges.forEach(this::layBridge);
        layParapet(chasm.inflate(1), bridges);
        layParapet(terrace, bridges);
        layStairsOutOfTheChasm(chasm);
        claim(chasm.inflate(1), KingdomGround.LANDMARK);
        claim(square, KingdomGround.LANDMARK);

        layGate(gates.get(0), SOUTH, 0, true);
        layGate(gates.get(1), WEST, westZ, false);
        layGate(gates.get(2), EAST, eastZ, false);
        paint(new Rect(-PORTAL_FRONT, gates.get(0).maxZ() + 1, PORTAL_FRONT, rock - 1), Kind.BARE, town, EnumSet.of(Kind.BARE, Kind.ROCK));
        paint(new Rect(-SIDE_AVENUE_HALF, gates.get(0).maxZ() + 1, SIDE_AVENUE_HALF, rock - config.rise() - 1), Kind.AVENUE, town);
        growRock();
        openPortal(config.portal(), rock, town, config.rise());

        blocks.forEach(block -> {
            paint(block, Kind.COURT, town);
            claim(block, quarterOf(block));
        });
        if (!placeHeroes()) {
            return false;
        }
        placeCourts();
        placeAnchors();
        blocks.forEach(this::fillBlock);
        furnish();
        return true;
    }

    private void outline(int southEdge) {
        double limit = config.wall().limit();
        int step = config.wall().step();
        int[][] ends = new int[2][2];
        int[][] corners = new int[2][2];
        for (int sx = 0; sx < 2; sx++) {
            for (int sz = 0; sz < 2; sz++) {
                int signX = sx * 2 - 1;
                int signZ = sz * 2 - 1;
                corners[sx][sz] = between(LEAST_CORNER, MOST_CORNER);
                ends[sx][sz] = IntStream.rangeClosed(0, corners[sx][sz]).map(z -> insideFrom(signZ * z, limit, signX, true)).min().orElseThrow();
            }
            if (Math.abs(ends[sx][0] - ends[sx][1]) < LEAST_STEP) {
                ends[sx][0] = Math.min(ends[sx][0], ends[sx][1]);
                ends[sx][1] = ends[sx][0];
            }
        }
        walled = new Mask();
        for (int sz = 0; sz < 2; sz++) {
            int signZ = sz * 2 - 1;
            int middle = piece();
            int edge = signZ > 0 ? southEdge : IntStream.rangeClosed(-middle, middle).map(x -> insideFrom(x, limit, signZ, false)).min().orElseThrow();
            if (signZ > 0) {
                south = edge;
            }
            for (int sx = 0; sx < 2; sx++) {
                int signX = sx * 2 - 1;
                List<int[]> row = new ArrayList<>();
                int outer = ends[sx][sz];
                while (outer > middle) {
                    int inner = outer - piece();
                    if (inner - middle < config.wall().piece().minInclusive()) {
                        inner = middle;
                    }
                    row.add(new int[]{inner + 1, outer, IntStream.rangeClosed(inner + 1, outer).map(x -> insideFrom(signX * x, limit, signZ, false)).min().orElseThrow()});
                    outer = inner;
                }
                int next = edge;
                for (int[] piece : Lists.reverse(row)) {
                    int far = signZ < 0 ? Math.min(piece[2], next) : piece[2];
                    piece[2] = Math.abs(far - next) >= step ? far : next <= far ? next : next - step;
                    next = piece[2];
                }
                row.forEach(piece -> walled.set(rect(signX * piece[0], 0, signX * piece[1], signZ * piece[2]), true));
                walled.set(rect(0, 0, signX * middle, signZ * edge), true);
            }
        }
    }

    private int piece() {
        return between(config.wall().piece().minInclusive(), config.wall().piece().maxInclusive());
    }

    private int insideFrom(int across, double limit, int sign, boolean alongX) {
        return IntStream.range(1, EDGE).filter(far -> (alongX ? depth(sign * far, across) : depth(across, sign * far)) >= limit).findFirst().orElse(EDGE) - 1;
    }

    private void layWall() {
        Mask inner = walled.shrunk(thickness);
        everywhere((x, z) -> {
            if (kind(x, z) == Kind.BARE) {
                draft.level(x, z, town + cavern.rim(x, z, town));
            }
            if (walled.at(x, z)) {
                draft.kind(x, z, inner.at(x, z) ? Kind.STREET : Kind.WALL);
                draft.level(x, z, town);
            }
        });
        Optional<Template> tower = template(config.wall().tower());
        if (tower.isEmpty()) {
            return;
        }
        everywhere((x, z) -> {
            if (!walled.at(x, z)) {
                return;
            }
            for (int side = 0; side < 4; side++) {
                Point one = new Point(x, z).step(side, 1);
                Point other = new Point(x, z).step(side + 1, 1);
                if (!walled.at(one.x(), one.z()) && !walled.at(other.x(), other.z())) {
                    Point middle = new Point(x, z).step(side + 2, thickness / 2).step(side + 3, thickness / 2);
                    Rect rect = standing(tower.get(), middle.x(), middle.z(), SOUTH);
                    towers.add(rect);
                    fixtures.add(new Fixture(KingdomGround.LANDMARK, config.wall().tower(), rect, SOUTH, town, false));
                }
            }
        });
        towers.forEach(rect -> each(rect, (x, z) -> {
            if (kind(x, z) != Kind.ROCK) {
                draft.kind(x, z, Kind.WALL);
                draft.level(x, z, town);
            }
        }));
    }

    private List<Integer> straight(int side) {
        int sign = side == EAST ? 1 : -1;
        int[] width = IntStream.rangeClosed(-EDGE, EDGE).map(z -> (int) IntStream.rangeClosed(0, EDGE).filter(x -> walled.at(sign * x, z)).count()).toArray();
        List<Integer> open = IntStream.rangeClosed(hall.minZ() + 2 * TERRACE, hall.maxZ() - LEAST_STEP)
                .filter(z -> IntStream.rangeClosed(z - STRAIGHT_FOR_GATE, z + STRAIGHT_FOR_GATE).allMatch(at -> width[at + EDGE] == width[z + EDGE])).boxed().toList();
        return open.isEmpty() ? List.of((int) midZ(hall)) : open;
    }

    private int outerEdge(int side, int z) {
        int sign = side == EAST ? 1 : -1;
        return IntStream.rangeClosed(0, EDGE).filter(x -> walled.at(sign * x, z)).max().orElse(0);
    }

    private List<Rect> parts(Rect lane, Rect chasm, Rect ring, int westZ, int eastZ) {
        List<Rect> parts = new ArrayList<>();
        int half = square.maxX();
        for (int s = -1; s <= 1; s += 2) {
            int z = s < 0 ? westZ : eastZ;
            parts.add(rect(s * EDGE, -EDGE, s * (ring.maxX() + 1), z - SIDE_AVENUE_HALF - 1));
            parts.add(rect(s * EDGE, z + SIDE_AVENUE_HALF + 1, s * (ring.maxX() + 1), s == jog ? EDGE : ring.maxZ()));
            if (s == jog) {
                parts.add(rect(s * chasm.maxX(), ring.maxZ() + 1, s * (half + 1), square.maxZ() - STREET));
                parts.add(rect(s * chasm.maxX(), square.maxZ() + 1, s * (AVENUE_HALF + 1), EDGE));
            } else {
                int end = square.maxZ() + between(2, 5);
                parts.add(rect(s * EDGE, ring.maxZ() + 1, s * (half + 1), end));
                parts.add(rect(s * EDGE, end + STREET + 1, s * (AVENUE_HALF + 1), EDGE));
            }
        }
        int cut = between(-NORTH_CUT, NORTH_CUT);
        parts.add(new Rect(ring.minX(), -EDGE, cut - 3, ring.minZ() - 1));
        parts.add(new Rect(cut + 3, -EDGE, ring.maxX(), ring.minZ() - 1));
        return parts.stream().filter(lane::intersects).map(part -> new Rect(Math.max(part.minX(), lane.minX()), Math.max(part.minZ(), lane.minZ()),
                Math.min(part.maxX(), lane.maxX()), Math.min(part.maxZ(), lane.maxZ()))).toList();
    }

    private void turnUntilHeroesFit(List<Rect> parts, Mask lane) {
        for (int turn = 0; turn < QUARTERS; turn++) {
            boolean fit = IntStream.range(0, QUARTERS).allMatch(quarter -> hero(quarter)
                    .map(hero -> parts.stream().anyMatch(part -> quarterOf(part) == quarter && heroSpot(part, hero, STREET, lane).isPresent())).orElse(true));
            if (fit) {
                return;
            }
            Collections.rotate(quarters, -1);
        }
    }

    private void cutBlocks(Rect part, Mask lane) {
        Mask free = lane.copy();
        for (int i = 0; i < BLOCKS_PER_PART; i++) {
            Optional<Rect> found = free.biggest(part).filter(rect -> Math.min(rect.sizeX(), rect.sizeZ()) >= LEAST_SCRAP && rect.sizeX() * rect.sizeZ() >= LEAST_SCRAP_AREA);
            if (found.isEmpty()) {
                return;
            }
            free.set(found.get().inflate(STREET), false);
            split(found.get(), STREET, lane);
        }
    }

    private void split(Rect piece, int street, Mask lane) {
        BastionConfig.Block block = config.block();
        int longer = Math.max(piece.sizeX(), piece.sizeZ());
        int shorter = Math.min(piece.sizeX(), piece.sizeZ());
        if (shorter < block.least()) {
            blocks.add(piece);
            return;
        }
        int quarter = quarterOf(piece);
        Optional<Rect> spot = heroPlots.containsKey(quarter) ? Optional.empty() : hero(quarter).flatMap(hero -> heroSpot(piece, hero, street, lane));
        if (spot.isPresent()) {
            Rect plot = widened(spot.get(), piece, street);
            heroPlots.put(quarter, plot);
            blocks.add(plot);
            Stream.of(new Rect(piece.minX(), piece.minZ(), plot.minX() - street - 1, piece.maxZ()), new Rect(plot.maxX() + street + 1, piece.minZ(), piece.maxX(), piece.maxZ()),
                            new Rect(plot.minX(), piece.minZ(), plot.maxX(), plot.minZ() - street - 1), new Rect(plot.minX(), plot.maxZ() + street + 1, plot.maxX(), piece.maxZ()))
                    .filter(rest -> rest.sizeX() >= block.least() && rest.sizeZ() >= block.least()).forEach(rest -> split(rest, STREET, lane));
            return;
        }
        boolean alongX = longer > block.longest() == piece.sizeX() >= piece.sizeZ();
        int room = (alongX ? piece.sizeX() : piece.sizeZ()) - street - 2 * block.least();
        if (longer <= block.longest() && shorter <= block.deepest() || room < 0) {
            blocks.add(piece);
            return;
        }
        int cut = (alongX ? piece.minX() : piece.minZ()) + block.least() + (int) Math.round(room * (LEAST_CUT + (MOST_CUT - LEAST_CUT) * random.nextDouble()));
        int side = alongX ? SOUTH : WEST;
        int next = street == STREET && chance(block.narrowStreetChance()) ? NARROW_STREET : STREET;
        split(part(piece, side, start(piece, side), cut - 1), next, lane);
        split(part(piece, side, cut + street, end(piece, side)), next, lane);
    }

    private Optional<Rect> heroSpot(Rect piece, House hero, int street, Mask lane) {
        Hero best = null;
        for (boolean turned : new boolean[]{false, true}) {
            int sizeX = turned ? hero.depth() : hero.width() + HERO_ROOM;
            int sizeZ = turned ? hero.width() + HERO_ROOM : hero.depth();
            int lastX = piece.maxX() - sizeX + 1;
            int lastZ = piece.maxZ() - sizeZ + 1;
            for (int x = piece.minX(); x <= lastX; x++) {
                for (int z = piece.minZ(); z <= lastZ; z++) {
                    if (x != piece.minX() && x != lastX && z != piece.minZ() && z != lastZ) {
                        continue;
                    }
                    Rect rect = new Rect(x, z, x + sizeX - 1, z + sizeZ - 1);
                    long waste = IntStream.of(x - piece.minX(), lastX - x, z - piece.minZ(), lastZ - z).filter(left -> left > 0 && left < street + config.block().least()).count();
                    double far = Math.abs(midX(rect)) + Math.abs(midZ(rect) - HEART);
                    boolean better = best == null || waste < best.waste || waste == best.waste && far < best.far;
                    if (better && lane.covers(rect) && lowestCeiling(rect) - town >= hero.size().sizeY() + CLEARANCE) {
                        best = new Hero(waste, far, rect);
                    }
                }
            }
        }
        return Optional.ofNullable(best).map(Hero::rect);
    }

    private int lowestCeiling(Rect rect) {
        return IntStream.rangeClosed(rect.minX(), rect.maxX()).flatMap(x -> IntStream.rangeClosed(rect.minZ(), rect.maxZ()).map(z -> ceiling(x, z))).min().orElseThrow();
    }

    private Rect widened(Rect plot, Rect piece, int street) {
        int least = street + config.block().least();
        return new Rect(plot.minX() - piece.minX() < least ? piece.minX() : plot.minX(), plot.minZ() - piece.minZ() < least ? piece.minZ() : plot.minZ(),
                piece.maxX() - plot.maxX() < least ? piece.maxX() : plot.maxX(), piece.maxZ() - plot.maxZ() < least ? piece.maxZ() : plot.maxZ());
    }

    private void layBridge(Bridge bridge) {
        int edge = switch (bridge.side) {
            case SOUTH -> terrace.maxZ();
            case WEST -> terrace.minX();
            default -> terrace.maxX();
        };
        for (int far = 1; far <= moat; far++) {
            Point middle = alongX(bridge.side) ? new Point(bridge.middle, edge).step(bridge.side, far) : new Point(edge, bridge.middle).step(bridge.side, far);
            Rect row = Rect.between(middle.step(bridge.side + 1, bridge.half), middle.step(bridge.side + 1, -bridge.half));
            paint(row, far <= -town ? Kind.STEPS : Kind.BRIDGE, Math.max(town, -far));
        }
    }

    private void layParapet(Rect around, List<Bridge> bridges) {
        for (int side = 0; side < 4; side++) {
            int facing = side;
            each(edge(around, side), (x, z) -> {
                boolean open = bridges.stream().anyMatch(bridge -> bridge.side == facing && Math.abs((alongX(facing) ? x : z) - bridge.middle) <= bridge.half);
                if (!open) {
                    draft.kind(x, z, Kind.PARAPET);
                }
            });
        }
    }

    private void layStairsOutOfTheChasm(Rect chasm) {
        int deep = config.moat().depth();
        for (int way : new int[]{1, -1}) {
            int from = way > 0 ? chasm.minX() + STAIR_FROM_CORNER : chasm.maxX() - STAIR_FROM_CORNER;
            Rect flight = new Rect(from, chasm.minZ(), from, chasm.minZ() + 1);
            for (int down = 1; down <= deep; down++) {
                paint(shifted(flight, EAST, way * (down - 1)), Kind.STEPS, town - down);
            }
            paint(shifted(flight, EAST, way * deep), Kind.PATH, town - deep);
            paint(shifted(flight, EAST, -way), Kind.BRIDGE, town);
            paint(new Rect(from - way, chasm.minZ() - 1, from - way, chasm.minZ() - 1), Kind.STREET, town);
            doors.add(new Point(from - way, chasm.minZ() - 2));
        }
    }

    private Rect gateAt(int x, int z, int side) {
        return standing(template(config.wall().gate()).orElse(new Template(2 * SIDE_AVENUE_HALF + 1, 0, thickness, List.of())), x, z, side);
    }

    private void layGate(Rect rect, int side, int middle, boolean lit) {
        paint(rect, Kind.WALL, town);
        paint(part(rect, side, middle - SIDE_AVENUE_HALF, middle + SIDE_AVENUE_HALF), Kind.GATE, town);
        template(config.wall().gate()).ifPresent(size -> {
            block(size, rect, side);
            keepClear(size, rect, side);
            keepClear(size, rect, side + 2);
            fixtures.add(new Fixture(KingdomGround.LANDMARK, config.wall().gate(), rect, side, town, lit));
        });
    }

    private void growRock() {
        Mask built = walled.copy();
        towers.forEach(tower -> built.set(tower, true));
        gates.forEach(gate -> built.set(gate, true));
        built.set(new Rect(-ROCK_FROM_AXIS, 0, ROCK_FROM_AXIS, EDGE), true);
        Mask.Distance distance = built.distance();
        int size = cavern.shape().rim() instanceof CavernSet.Columns columns ? columns.size() : 1;
        everywhere((x, z) -> {
            if (kind(x, z) != Kind.BARE) {
                return;
            }
            int far = distance.at(x, z) - 1;
            int rim = cavern.rim(x, z, town);
            if (far >= ROCK_FROM) {
                draft.level(x, z, town + Math.min(Math.max(rim, columnHeight(x, z, size, distance)), ceiling(x, z) - town - CEILING_OVER_ROCK));
            } else {
                draft.level(x, z, town + (far < ROCK_FROM - 1 && depth(x, z) < OUTER_RIM ? 0 : rim));
            }
        });
    }

    private int columnHeight(int x, int z, int size, Mask.Distance distance) {
        KingdomCavern.Cell column = cavern.column(new Point(x, z), size);
        int far = distance.at((int) column.x(), (int) column.z()) - 1;
        return far <= ROCK_FROM ? 0 : (int) ((far - ROCK_FROM) * ROCK_SLOPE + ROCK_ROUGH * cavern.roughness(column));
    }

    private static double farFrom(Rect block, int side, int z) {
        Point out = new Point(0, 0).step(side, 1);
        return Math.abs(midX(block) + out.x() * block.sizeX() / 2.0) + Math.abs(midZ(block) + out.z() * block.sizeZ() / 2.0 - z);
    }

    private boolean placeHeroes() {
        for (int quarter = 0; quarter < QUARTERS; quarter++) {
            Optional<House> hero = hero(quarter);
            if (hero.isEmpty()) {
                continue;
            }
            Rect plot = heroPlots.get(quarter);
            if (plot == null) {
                return false;
            }
            House house = hero.get();
            int here = quarter;
            boolean placed = IntStream.range(0, 4).boxed().sorted(Comparator.comparingDouble(side -> farFrom(plot, side, HEART)))
                    .anyMatch(side -> anchor(house, plot, side, here, start(plot, side) + (length(plot, side) - house.width()) / 2));
            if (!placed) {
                return false;
            }
        }
        return true;
    }

    private record Front(Rect block, int side) {
    }

    private List<Front> fronts(int depth, int z) {
        return blocks.stream().flatMap(block -> IntStream.range(0, 4).filter(side -> across(block, side) >= depth).mapToObj(side -> new Front(block, side)))
                .sorted(Comparator.comparingDouble(front -> farFrom(front.block, front.side, z))).toList();
    }

    private void placeCourts() {
        List<Front> fronts = court.map(house -> fronts(house.depth(), HEART)).orElse(List.of());
        for (int quarter = 0; quarter < QUARTERS; quarter++) {
            if (hero(quarter).isPresent()) {
                continue;
            }
            int here = quarter;
            List<Front> mine = fronts.stream().filter(front -> quarterOf(front.block) == here).toList();
            Stream.of(true, false).anyMatch(endsMatter -> IntStream.of(STREET, NARROW_STREET)
                    .anyMatch(street -> mine.stream().anyMatch(front -> placeCourt(front.block, front.side, here, COURTYARD, street, endsMatter))));
        }
        List<Front> forHut = fronts(city.hutPlot().depth(), square.maxZ());
        Stream.of(true, false).anyMatch(endsMatter -> forHut.stream()
                .anyMatch(front -> placeHut(front.block, front.side, quarterOf(front.block), COURTYARD, NARROW_STREET, endsMatter)));
    }

    private void placeAnchors() {
        List<Rect> biggest = blocks.stream().sorted(Comparator.comparingInt(block -> -block.sizeX() * block.sizeZ())).toList();
        for (int quarter = 0; quarter < QUARTERS; quarter++) {
            int here = quarter;
            for (House house : houses(quarters.get(quarter).anchors())) {
                biggest.stream().filter(block -> quarterOf(block) == here && lots.stream().noneMatch(lot -> lot.rect().intersects(block)))
                        .anyMatch(block -> {
                            List<Integer> sides = new ArrayList<>(IntStream.range(0, 4).filter(side -> length(block, side) >= house.width()).boxed().toList());
                            shuffle(sides);
                            return sides.stream().anyMatch(side -> {
                                int[] ends = {start(block, side), end(block, side) - house.width() + 1};
                                int first = random.nextInt(2);
                                return anchor(house, block, side, here, ends[first]) || anchor(house, block, side, here, ends[1 - first]);
                            });
                        });
            }
        }
    }

    private void fillBlock(Rect block) {
        int quarter = quarterOf(block);
        if (Math.min(block.sizeX(), block.sizeZ()) >= deep) {
            boolean flat = block.sizeX() >= block.sizeZ();
            List<Integer> longSides = nearestFirst(block, flat ? new Integer[]{SOUTH, NORTH} : new Integer[]{WEST, EAST});
            List<Integer> shortSides = nearestFirst(block, flat ? new Integer[]{WEST, EAST} : new Integer[]{SOUTH, NORTH});
            int rows = Math.min(block.sizeX(), block.sizeZ()) < 2 * deep ? 1 : 2;
            for (int i = 0; i < rows; i++) {
                boolean corner = i == 0 && chance(CORNER_HOMES);
                boolean first = random.nextBoolean();
                fillRow(block, new Row(longSides.get(i), quarter, pool(quarter), COURTYARD, FEWEST_IN_ROW, MOST_IN_ROW, LEAST_GAP, MOST_GAP, 0), corner && first, corner && !first);
            }
            shortSides.forEach(side -> fillSide(block, side, quarter));
        }
        dress(block, quarters.get(quarter).yard());
        close(block);
    }

    private static List<Integer> nearestFirst(Rect block, Integer... sides) {
        return Arrays.stream(sides).sorted(Comparator.comparingDouble(side -> farFrom(block, side, HEART))).toList();
    }

    private void dress(Rect block, Kind yard) {
        Mask inner = Mask.of((x, z) -> block.contains(x - 1, z - 1) && block.contains(x + 1, z + 1) && isCourt(new Rect(x - 1, z - 1, x + 1, z + 1)));
        inner.pieces().forEach(piece -> {
            if (yard == Kind.GRAVE) {
                plant(piece, yard, new Beds(GRAVE_WIDE, GRAVE_DEEP, GRAVE_GAP));
            } else {
                Beds along = new Beds(KingdomWear.WIDE, KingdomWear.BED_DEEP, BED_GAP);
                Beds across = new Beds(KingdomWear.BED_DEEP, KingdomWear.WIDE, BED_GAP);
                plant(piece, yard, along.whole(piece) >= across.whole(piece) ? along : across);
            }
        });
    }

    private record Beds(int sizeX, int sizeZ, int gap) {

        private int whole(Mask yard) {
            int[] count = {0};
            Rect bounds = yard.bounds();
            each(bounds, (x, z) -> {
                if (starts(x - bounds.minX(), z - bounds.minZ()) && yard.covers(bed(x, z))) {
                    count[0]++;
                }
            });
            return count[0];
        }

        private Rect bed(int x, int z) {
            return new Rect(x, z, x + sizeX - 1, z + sizeZ - 1);
        }

        private boolean starts(int x, int z) {
            return x % (sizeX + gap) == 0 && z % (sizeZ + gap) == 0;
        }

        private boolean holdsATree(int x, int z) {
            return x % (2 * (sizeX + gap)) == 0 && z % (2 * (sizeZ + gap)) == 0;
        }
    }

    private void plant(Mask yard, Kind kind, Beds beds) {
        Rect bounds = yard.bounds();
        each(bounds, (x, z) -> {
            if (!beds.starts(x - bounds.minX(), z - bounds.minZ()) || !yard.covers(new Rect(x, z, x + LEAST_BED - 1, z + LEAST_BED - 1))) {
                return;
            }
            each(beds.bed(x, z), (bedX, bedZ) -> {
                if (yard.at(bedX, bedZ)) {
                    draft.kind(bedX, bedZ, kind);
                }
            });
            int middleX = x + beds.sizeX / 2;
            int middleZ = z + beds.sizeZ / 2;
            if (kind == Kind.GARDEN && beds.holdsATree(x - bounds.minX(), z - bounds.minZ()) && yard.at(middleX, middleZ)) {
                tree(middleX, middleZ);
            }
        });
    }

    private boolean isCourt(Rect rect) {
        for (int x = rect.minX(); x <= rect.maxX(); x++) {
            for (int z = rect.minZ(); z <= rect.maxZ(); z++) {
                if (kind(x, z) != Kind.COURT) {
                    return false;
                }
            }
        }
        return true;
    }

    private void furnish() {
        Optional<Rect> fountain = template(config.market().fountain()).map(size -> standing(size, 0, Math.floorDiv(square.minZ() + square.maxZ(), 2) + 1, SOUTH));
        fountain.ifPresent(rect -> {
            occupy(rect);
            fixtures.add(new Fixture(KingdomGround.LANDMARK, config.market().fountain(), rect, SOUTH, town, false));
        });
        int side = IntStream.of(-jog, jog).filter(way -> !isKeptClear(rect(way * STALL_FROM_AXIS, square.minZ(), way * square.maxX(), square.maxZ()))).findFirst().orElse(-jog);
        int step = Math.min(STALL_STEP, (square.sizeZ() - 2 - STALL) / (STALLS - 1));
        List<Stall> stalls = IntStream.range(0, STALLS).map(i -> square.minZ() + 2 + i * step)
                .mapToObj(z -> new Stall(rect(side * STALL_FROM_AXIS, z, side * (STALL_FROM_AXIS + STALL - 1), z + STALL - 1), side > 0 ? WEST : EAST)).toList();
        stalls.forEach(stall -> occupy(stall.rect()));
        market = new Market(square, town, stalls);
        for (int x : new int[]{-STATUES_FROM_AXIS, STATUES_FROM_AXIS}) {
            statue(x, square.minZ() + 1);
            statue(x, terrace.maxZ() - 3);
        }
        for (int i = 0; i < STALLS; i++) {
            lamp(-side * LAMPS_FROM_AXIS, square.minZ() + 3 + i * AVENUE_LAMPS, side > 0 ? EAST : WEST, true);
        }
        stalls.forEach(stall -> lamp(side * (STALL_FROM_AXIS + STALL), stall.rect().maxZ() + 1, side > 0 ? WEST : EAST, true));
        fountain.map(rect -> rect.inflate(LAMPS_FROM_FOUNTAIN)).ifPresent(around -> {
            for (int x : new int[]{around.minX(), around.maxX()}) {
                raise(x, around.minZ(), x < 0 ? EAST : WEST, true);
                raise(x, around.maxZ(), x < 0 ? EAST : WEST, true);
            }
        });
        avenueLamps(hall.maxZ() + 2, terrace.maxZ(), FORECOURT_LAMPS_FROM_AXIS);
        avenueLamps(square.minZ() - 2, square.minZ(), AVENUE_HALF);
        avenueLamps(square.maxZ() + 3, gates.get(0).minZ() - 3, AVENUE_HALF);
        avenueLamps(gates.get(0).maxZ() + 3, rock - config.rise() - 1, SIDE_AVENUE_HALF);
        for (Rect gate : gates.subList(1, gates.size())) {
            int way = gate.minX() > 0 ? 1 : -1;
            int z = Math.floorDiv(gate.minZ() + gate.maxZ(), 2);
            for (int x = terrace.maxX() + moat + STREET + STREET; x < Math.min(Math.abs(gate.minX()), Math.abs(gate.maxX())) - 2; x += SIDE_LAMPS) {
                lamp(way * x, z - SIDE_AVENUE_HALF, SOUTH, true);
                lamp(way * x, z + SIDE_AVENUE_HALF, NORTH, true);
            }
        }
        for (int z = hall.minZ(); z < terrace.maxZ(); z += TERRACE_LAMPS) {
            lamp(terrace.minX() + 1, z, EAST, true);
            lamp(terrace.maxX() - 1, z, WEST, true);
        }
        buildWalls();
        lightTheWayIn();
        buildBrackets();
        placeArches();
        streetLamps(EnumSet.of(Kind.STREET));
        if (cavern.shape().crowns().isPresent()) {
            crowns.add(new Point(0, (int) midZ(square)));
            crowns.add(new Point(0, (square.maxZ() + south) / 2));
        }
    }

    private void avenueLamps(int from, int to, int half) {
        for (int z = from; z < to; z += AVENUE_LAMPS) {
            lamp(-half, z, EAST, true);
            lamp(half, z, WEST, true);
        }
    }

    private void buildWalls() {
        for (int outward = 0; outward < 4; outward++) {
            for (Rect outer : outerRows(outward)) {
                Point inner = new Point(outer.maxX(), outer.maxZ()).step(outward + 2, thickness - 1);
                walls.add(furnished(rect(outer.minX(), outer.minZ(), inner.x(), inner.z()), outward));
            }
        }
    }

    private void lightTheWayIn() {
        Set<Point> beside = IntStream.of(-1, 1).boxed().flatMap(way -> walls.stream().filter(wall -> wall.outward() == SOUTH).flatMap(wall -> wall.fires().stream())
                .filter(fire -> fire.side() == SOUTH && way * fire.at().x() > 0).map(Fire::at).min(Comparator.comparingInt(at -> Math.abs(at.x()))).stream()).collect(Collectors.toSet());
        walls.replaceAll(wall -> new Wall(wall.rect(), wall.level(), wall.height(), wall.outward(), wall.buttresses(), wall.fires().stream()
                .map(fire -> new Fire(fire.at(), fire.y(), fire.side(), fire.lit() || fire.side() == wall.outward() && beside.contains(fire.at()))).toList()));
    }

    private List<Rect> outerRows(int outward) {
        List<Rect> rows = new ArrayList<>();
        for (int line = -EDGE; line <= EDGE; line++) {
            int from = Integer.MIN_VALUE;
            for (int at = -EDGE; at <= EDGE + 1; at++) {
                Point here = alongX(outward) ? new Point(at, line) : new Point(line, at);
                Point out = here.step(outward, 1);
                boolean isOuter = walled.at(here.x(), here.z()) && !walled.at(out.x(), out.z()) && gates.stream().noneMatch(gate -> gate.contains(here.x(), here.z()));
                if (isOuter && from == Integer.MIN_VALUE) {
                    from = at;
                } else if (!isOuter && from != Integer.MIN_VALUE) {
                    rows.add(alongX(outward) ? new Rect(goesOn(from - 1, line) ? from - thickness : from, line, goesOn(at, line) ? at - 1 + thickness : at - 1, line)
                            : new Rect(line, from, line, at - 1));
                    from = Integer.MIN_VALUE;
                }
            }
        }
        return rows;
    }

    private boolean goesOn(int x, int z) {
        return walled.at(x, z) && gates.stream().noneMatch(gate -> gate.contains(x, z));
    }

    private Wall furnished(Rect wall, int outward) {
        List<Buttress> buttresses = new ArrayList<>();
        List<Fire> fires = new ArrayList<>();
        for (int side : new int[]{outward, outward + 2 & 3}) {
            int bracket = town + config.wall().height() / 2;
            each(shifted(edge(wall, side), side, 1), (x, z) -> {
                int at = alongX(side) ? x : z;
                Point here = new Point(x, z);
                Kind kind = kind(x, z);
                if (kind != Kind.BARE && kind != Kind.STREET || level(x, z) != town || Math.floorMod(at, WALL_BAY / 2) != 0
                        || at - 2 < start(wall, side) || at + 2 > end(wall, side) || towers.stream().anyMatch(tower -> tower.inflate(POST_TO_TOWER).contains(x, z))
                        || gates.stream().anyMatch(gate -> gate.inflate(POST_TO_GATE).contains(x, z))) {
                    return;
                }
                if (Math.floorMod(at, kind == Kind.BARE ? WALL_BAY : 2 * WALL_BAY) == WALL_BAY / 2) {
                    fires.add(new Fire(here, bracket, side, KingdomCavern.hash01(seed + FIRE_SALT, x, z) < BURNING));
                } else if (Math.floorMod(at, WALL_BAY) == 0 && doors.stream().allMatch(door -> reach(door, here) >= POST_TO_DOOR) && occupy(new Rect(x, z, x, z))) {
                    buttresses.add(new Buttress(here, side));
                }
            });
        }
        return new Wall(wall, town, config.wall().height(), outward, List.copyOf(buttresses), List.copyOf(fires));
    }

    private void buildBrackets() {
        for (int side = 0; side < 4; side++) {
            int facing = side;
            each(edge(terrace, side), (x, z) -> {
                Point here = new Point(x, z).step(facing, 1);
                int at = alongX(facing) ? x : z;
                if (Math.floorMod(at, CHASM_FIRES) == 0 && kind(here.x(), here.z()) == Kind.CHASM) {
                    brackets.add(new Fire(here, town - CHASM_FIRE_DROP, facing, (at & 1) == 0));
                }
            });
        }
    }

    private record Arch(ResourceLocation id, Rect rect, int turns, double order) {
    }

    private void placeArches() {
        BastionConfig.Arches arches = config.arches();
        List<Arch> found = new ArrayList<>();
        for (ResourceLocation id : List.of(arches.wide(), arches.narrow())) {
            template(id).ifPresent(size -> {
                for (int turns = 0; turns < 2; turns++) {
                    int along = turns;
                    everywhere((x, z) -> {
                        Rect rect = along == 0 ? new Rect(x, z, x + size.sizeX() - 1, z + size.sizeZ() - 1) : new Rect(x, z, x + size.sizeZ() - 1, z + size.sizeX() - 1);
                        if (spans(rect, along)) {
                            found.add(new Arch(id, rect, along, KingdomCavern.hash01(seed + ARCH_SALT, x, z)));
                        }
                    });
                }
            });
        }
        found.sort(Comparator.comparingDouble(Arch::order));
        for (Arch arch : found) {
            Point at = new Point(arch.rect.minX(), arch.rect.minZ());
            if (this.arches.stream().noneMatch(other -> walk(new Point(other.rect().minX(), other.rect().minZ()), at) < arches.apart())
                    && doors.stream().noneMatch(door -> walk(door, at) < ARCH_TO_DOOR) && isFree(arch.rect)) {
                block(template(arch.id).orElseThrow(), arch.rect, arch.turns);
                this.arches.add(new Fixture(quarter(at.x(), at.z()), arch.id, arch.rect, arch.turns, town, KingdomCavern.hash01(seed + FIRE_SALT, at.x(), at.z()) < BURNING));
            }
        }
    }

    private boolean spans(Rect rect, int along) {
        Rect before = part(rect, along, start(rect, along) - 1, start(rect, along) - 1);
        Rect after = part(rect, along, end(rect, along) + 1, end(rect, along) + 1);
        return isAll(rect, EnumSet.of(Kind.STREET)) && isAll(before, SOLID) && isAll(after, SOLID);
    }

    private boolean isAll(Rect rect, Set<Kind> kinds) {
        for (int x = rect.minX(); x <= rect.maxX(); x++) {
            for (int z = rect.minZ(); z <= rect.maxZ(); z++) {
                if (!kinds.contains(kind(x, z))) {
                    return false;
                }
            }
        }
        return true;
    }
}
