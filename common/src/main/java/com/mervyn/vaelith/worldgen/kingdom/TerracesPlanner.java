package com.mervyn.vaelith.worldgen.kingdom;

import com.mervyn.vaelith.worldgen.kingdom.KingdomGround.Kind;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Fixture;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Market;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Point;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Rect;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Stall;
import com.mervyn.vaelith.worldgen.kingdom.KingdomPlanner.Template;
import com.google.common.collect.Iterables;
import com.google.common.collect.Lists;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.IntStream;
import java.util.stream.Stream;

final class TerracesPlanner extends CityBuilder {

    private static final int QUARTERS = 3;
    private static final int LOWER_TOWN = 2;
    private static final int[] SIDES = {-1, 1};
    private static final Set<Kind> GARDEN = EnumSet.of(Kind.GARDEN);

    private static final double PORTAL_DEPTH = 0.955;
    private static final int PORTAL_RISE = 6;
    private static final int PORTAL_LANDING = 11;
    private static final int LANDING_HALF = 8;
    private static final double SHORE_SWAY = 0.025;
    private static final int SHORE_CELL = 17;
    private static final long SHORE_SALT = 60;
    private static final int WATER_DEPTH = 3;
    private static final int QUAY = 3;
    private static final double QUAY_LIMIT = 0.93;

    private static final int NORTHMOST_HALL = -69;
    private static final int TERRACE_SIDE = 7;
    private static final int TERRACE_BACK = 4;
    private static final int TERRACE_FRONT = 5;
    private static final int TERRACE_TO_FORUM = 12;
    private static final int CITADEL_STAIR_HALF = 11;
    private static final int STAIR_LAMPS_FROM_AXIS = 6;
    private static final int GARDEN_BEHIND = 6;
    private static final int CUT_CORNERS = 104;
    private static final double TOWN_LIMIT = 0.9;

    private static final int FORUM_HALF = 20;
    private static final int COLUMN_ROW = 17;
    private static final int GARDEN_WALK = 6;
    private static final int[] WINGS_START = {2, 8, 14, 20};
    private static final int[] WINGS_END = {-12, -6, 0, 6};
    private static final double PAD_LIMIT = 0.88;
    private static final int PAD_TRIES = 3;

    private static final int LOW_STREET = 6;
    private static final double LOW_LIMIT = 0.86;
    private static final int SHORTEST_LOW_SIDE = 28;
    private static final List<Integer> LOW_SIDES = List.of(34, 44, 54);
    private static final int AVENUE_HALF = 4;
    private static final int NEAREST_BIG = 29;
    private static final int COURT_STREET = 3;

    private static final int FEWEST_IN_ROW = 2;
    private static final int MOST_IN_ROW = 3;
    private static final int LEAST_GAP = 4;
    private static final int MOST_GAP = 6;
    private static final int SHORTEST_PIECE = 9;
    private static final double CORNER_HOMES = 0.4;

    private static final double ROUND_POOL = 7.4;
    private static final int POOL_HALF = 4;
    private static final int LAMPS = 8;
    private static final int STALLS = 3;
    private static final int STALL = 5;
    private static final int STALL_STEP = 8;
    private static final int FORUM_TREES = 12;
    private static final int WALK_LAMPS = 11;
    private static final int CITADEL_LAMPS = 13;
    private static final double BURNING_BAY = 0.35;
    private static final long FIRE_SALT = 15;
    private static final int LAWN_X = 6;
    private static final int LAWN_Z = 7;
    private static final double LAWN_TREE = 0.6;
    private static final long LAWN_SALT = 61;

    private final TerracesConfig config;
    private final int town;
    private final int main;
    private final int parapet;
    private final int padSize;
    private final List<List<House>> big;
    private final Map<Integer, Wing> wings = new HashMap<>();
    private final Map<Integer, Rect> lowSides = new HashMap<>();
    private final Map<Integer, Integer> reach = new HashMap<>();
    private final List<Pad> pads = new ArrayList<>();
    private Rect hall;
    private Rect top;
    private Rect forum;
    private int foot;
    private int street;
    private int southEdge;
    private int rock;
    private int southPad;

    private enum PoolShape {
        LONG, PAIR, ROUND
    }

    private record Wing(int from, int to) {
    }

    private record Pad(int side, boolean north, Rect rect) {
    }

    TerracesPlanner(CitySettings city, TerracesConfig config, Map<ResourceLocation, Template> templates, RandomSource random) {
        super(city, templates, random, QUARTERS);
        this.config = config;
        this.town = config.townLevel();
        this.main = FORUM_HALF + deep + 1;
        this.padSize = config.bastion().size();
        this.parapet = main + GARDEN_WALK + deep + STREET;
        this.big = quarters.stream().map(quarter -> {
            List<House> anchors = new ArrayList<>(houses(quarter.anchors()));
            shuffle(anchors);
            return anchors;
        }).toList();
    }

    @Override
    int quarter(int x, int z) {
        boolean shared = switch (kind(x, z)) {
            case STREET, PATH, QUAY, GARDEN, PARAPET -> z < forum.minZ() - STREET && Math.abs(x) <= main;
            default -> true;
        };
        return shared ? KingdomGround.LANDMARK : z > foot && level(x, z) == low ? LOWER_TOWN : sector(x);
    }

    private static int sector(int side) {
        return side >= 0 ? 0 : 1;
    }

    @Override
    Optional<Integer> waterLevel() {
        return Optional.of(low - 1);
    }

    @Override
    boolean build() {
        rock = firstAt(SOUTH, PORTAL_DEPTH);
        if (!leavesRoomForPortal(rock)) {
            return false;
        }
        int hallX = -landmark.width() / 2;
        hall = new Rect(hallX, NORTHMOST_HALL, hallX + landmark.width() - 1, NORTHMOST_HALL + landmark.depth() - 1);
        top = new Rect(hall.minX() - TERRACE_SIDE, hall.minZ() - TERRACE_BACK, hall.maxX() + TERRACE_SIDE, hall.maxZ() + TERRACE_FRONT);
        forum = new Rect(-FORUM_HALF, top.maxZ() + TERRACE_TO_FORUM, FORUM_HALF, top.maxZ() + TERRACE_TO_FORUM + pick(config.forum().lengths()) - 1);
        foot = forum.maxZ() + STREET + 1;
        street = foot + GARDEN_WALK + 1 + deep;
        southEdge = street + STREET - 1 + deep;
        southPad = SIDES[random.nextInt(2)];
        layTerraces();
        layStreets();
        openLake();
        fillPads();
        fillWings();
        fillLowerTown();
        furnish();
        return true;
    }

    private void layTerraces() {
        Mask upper = Mask.of((x, z) -> Math.abs(x) <= main && z >= top.minZ() - GARDEN_BEHIND && z <= foot && (z > 0 || Math.abs(x) - z < CUT_CORNERS));
        for (int side : SIDES) {
            layWing(side, upper);
        }
        Mask high = upper.and((x, z) -> depth(x, z) < TOWN_LIMIT);

        List<Integer> reaches = config.lowerReach().stream().sorted().toList();
        Mask lower = new Mask();
        List<Integer> lows = new ArrayList<>();
        for (int side : SIDES) {
            reach.put(side, pick(side == southPad || reaches.size() == 1 ? reaches : reaches.subList(1, reaches.size())));
            lower.set(rect(0, foot + 1, side * reach.get(side), southEdge), true);
            if (chance(config.sideQuarterChance())) {
                lows.add(side);
            }
        }
        for (int side : lows.isEmpty() ? List.of(southPad) : lows) {
            layLowSide(side, lower);
        }
        Mask low = lower.and((x, z) -> !high.at(x, z) && depth(x, z) < config.shore() + SHORE_SWAY * KingdomCavern.noise(seed + SHORE_SALT, x, z, SHORE_CELL));
        Mask.Distance fromLow = low.distance();
        Mask inner = high.shrunk(1);
        everywhere((x, z) -> {
            if (kind(x, z) == Kind.ROCK) {
                return;
            }
            int rim = cavern.rim(x, z, this.low - 1);
            if (high.at(x, z)) {
                paint(new Rect(x, z, x, z), inner.at(x, z) ? Kind.GARDEN : Kind.PARAPET, town);
            } else if (low.at(x, z)) {
                paint(new Rect(x, z, x, z), Kind.GARDEN, this.low);
            } else if (fromLow.at(x, z) <= QUAY && depth(x, z) < QUAY_LIMIT) {
                paint(new Rect(x, z, x, z), Kind.QUAY, this.low);
            } else if (rim > 0) {
                paint(new Rect(x, z, x, z), Kind.BARE, this.low - 1 + rim);
            } else {
                paint(new Rect(x, z, x, z), Kind.WATER, this.low - 1 - WATER_DEPTH);
            }
        });
    }

    private void layWing(int side, Mask upper) {
        int from = forum.minZ() - STREET - pick(WINGS_START);
        int to = foot + pick(WINGS_END);
        boolean north = chance(config.bastion().northChance());
        boolean south = side == southPad && chance(config.bastion().southChance());
        List<Pad> built = new ArrayList<>();
        if (north || !south) {
            built.add(new Pad(side, true, padAt(side, from - padSize)));
        }
        if (south) {
            built.add(new Pad(side, false, padAt(side, to + 1)));
        }
        built.removeIf(pad -> !standsClear(pad.rect));
        while (built.isEmpty()) {
            from++;
            Pad pad = new Pad(side, true, padAt(side, from - padSize));
            if (standsClear(pad.rect)) {
                built.add(pad);
            }
        }
        wings.put(side, new Wing(from, to));
        upper.set(rect(side * (main + 1), from, side * parapet, to), true);
        built.forEach(pad -> upper.set(pad.rect, true));
        pads.addAll(built);
    }

    private Rect padAt(int side, int z) {
        return rect(side * (main + 1), z, side * (main + padSize), z + padSize - 1);
    }

    private boolean standsClear(Rect rect) {
        return Stream.of(rect.minX(), rect.maxX()).allMatch(x -> IntStream.of(rect.minZ(), rect.maxZ()).allMatch(z -> depth(x, z) < PAD_LIMIT));
    }

    private void layLowSide(int side, Mask lower) {
        Wing wing = wings.get(side);
        int quay = parapet + STREET + deep + LOW_STREET - 1;
        int[] band = IntStream.range(wing.from + 1, wing.to).filter(z -> depth(side * (quay - QUAY), z) < LOW_LIMIT).toArray();
        if (band.length < SHORTEST_LOW_SIDE) {
            return;
        }
        int length = Math.min(band.length, pick(LOW_SIDES));
        int from = band[0] + random.nextInt(band.length - length + 1);
        Rect rect = rect(side * (parapet + 1), from, side * quay, from + length - 1);
        lowSides.put(side, rect);
        lower.set(rect, true);
        claim(rect, sector(side));
    }

    private void layStreets() {
        paint(top, Kind.PARAPET, 0);
        paint(top.inflate(-1), Kind.PLAZA, 0);
        placeLandmark(hall, 0);
        paint(new Rect(-FORUM_HALF, top.maxZ() + 1, FORUM_HALF, forum.maxZ()), Kind.PLAZA, town);
        layFlight(new Rect(-CITADEL_STAIR_HALF, top.maxZ(), CITADEL_STAIR_HALF, top.maxZ()), SOUTH, 0, town, Kind.PLAZA);
        Set<Kind> open = EnumSet.of(Kind.GARDEN, Kind.PLAZA);
        for (int side : SIDES) {
            paint(rect(side * COLUMN_ROW, forum.minZ(), side * FORUM_HALF, forum.maxZ()), Kind.ARCADE, town);
            Wing wing = wings.get(side);
            for (int z : crossStreets()) {
                boolean reachesOut = wing.from <= z && z + STREET - 1 <= wing.to;
                paint(rect(0, z, side * (reachesOut ? parapet - 1 : main - 1), z + STREET - 1), Kind.STREET, town, open);
            }
            paint(rect(side * (parapet - STREET), wing.from + 1, side * (parapet - 1), wing.to - 1), Kind.STREET, town, GARDEN);
        }
        layFlight(new Rect(-AVENUE_HALF, foot, AVENUE_HALF, foot), SOUTH, town, low, Kind.PLAZA);
        paint(new Rect(-AVENUE_HALF, foot + town - low + 1, AVENUE_HALF, southEdge), Kind.AVENUE, low);
        lowSides.forEach((side, rect) -> paint(rect(side * (parapet + STREET + deep), rect.minZ(), side * (parapet + STREET + deep + LOW_STREET - 1), rect.maxZ()), Kind.STREET, low, GARDEN));
        for (int side : SIDES) {
            paint(rect(0, street, side * reach.get(side), street + STREET - 1), Kind.STREET, low, GARDEN);
        }
    }

    private int[] crossStreets() {
        return new int[]{forum.minZ() - STREET, forum.maxZ() + 1};
    }

    private void layFlight(Rect edge, int side, int from, int to, Kind landing) {
        paint(edge, landing, from);
        for (int down = 1; down <= from - to; down++) {
            Rect step = shifted(edge, side, down);
            paint(step, Kind.STEPS, from - down);
            paint(shifted(edge(step, side + 1 & 3), side + 1, 1), Kind.PARAPET, from - down);
            paint(shifted(edge(step, side + 3 & 3), side + 3, 1), Kind.PARAPET, from - down);
        }
    }

    private void openLake() {
        Set<Kind> lake = EnumSet.of(Kind.WATER, Kind.BARE);
        paint(new Rect(-AVENUE_HALF, southEdge + 1, AVENUE_HALF, rock - PORTAL_RISE - 1), Kind.BRIDGE, low, lake);
        paint(new Rect(-LANDING_HALF, rock - PORTAL_LANDING, LANDING_HALF, rock - 1), Kind.QUAY, low, EnumSet.of(Kind.WATER, Kind.BARE, Kind.BRIDGE));
        for (int down = 1; down <= PORTAL_RISE; down++) {
            for (int side : SIDES) {
                paint(new Rect(side * (PORTAL_HALF + 1), rock - down, side * (PORTAL_HALF + 1), rock - down), Kind.PARAPET, low + PORTAL_RISE - down);
            }
        }
        openPortal(config.portal(), rock, low, PORTAL_RISE);
    }

    private Optional<House> nextBig(int quarter) {
        Collections.rotate(big.get(quarter), -1);
        return big.get(quarter).isEmpty() ? Optional.empty() : Optional.of(Iterables.getLast(big.get(quarter)));
    }

    private void fillPads() {
        Set<Kind> free = EnumSet.of(Kind.PATH, Kind.PARAPET, Kind.GARDEN);
        for (Pad pad : pads) {
            paint(pad.rect.inflate(-1), Kind.PATH, town, EnumSet.of(Kind.GARDEN, Kind.STREET, Kind.PARAPET));
            int side = pad.north ? SOUTH : NORTH;
            int front = pad.north ? pad.rect.maxZ() : pad.rect.minZ();
            for (int i = 0; i < PAD_TRIES; i++) {
                Optional<House> next = nextBig(sector(pad.side));
                if (next.isEmpty()) {
                    break;
                }
                House house = next.get();
                Rect flush = front(house, pad.rect, side, Math.floorDiv(pad.rect.minX() + pad.rect.maxX(), 2) - house.width() / 2);
                Rect rect = house.depth() >= padSize - 2 ? flush : shifted(flush, side + 2, 1);
                if (fits(house, rect, free)) {
                    paint(rect(pad.side * (main + 2), front, pad.side * (main + padSize - 2), front), Kind.PATH, town);
                    place(house, rect, side, sector(pad.side));
                    break;
                }
            }
            Rect seam = rect(pad.side * (main + 1), front, pad.side * (main + padSize - 2), front);
            for (int far = 1; far <= 3; far++) {
                paint(shifted(seam, side, far), Kind.PATH, town, EnumSet.of(Kind.PARAPET, Kind.GARDEN));
            }
        }
    }

    private Row row(int side, int quarter, List<House> pool, int setback) {
        return new Row(side, quarter, pool, GARDEN, FEWEST_IN_ROW, MOST_IN_ROW, LEAST_GAP, MOST_GAP, setback);
    }

    private void fillWings() {
        int inner = main + GARDEN_WALK;
        for (int side : SIDES) {
            int here = sector(side);
            int out = side > 0 ? EAST : WEST;
            int in = side > 0 ? WEST : EAST;
            Wing wing = wings.get(side);
            Rect atForum = rect(side * (FORUM_HALF + 1), forum.minZ(), side * (main - 1), forum.maxZ());
            List<Rect> rows = alongTheWing(wing).stream().map(piece -> rect(side * inner, piece.from, side * (inner + deep - 1), piece.to)).toList();
            if (rows.stream().sorted(Comparator.comparingInt(row -> -row.sizeZ())).noneMatch(row -> placeCourt(row, out, here, GARDEN, STREET, true))) {
                placeCourt(atForum, in, here, GARDEN, STREET, true);
            }
            fillRow(atForum, row(in, here, homes, config.setback().forum()), false, false);
            rows.forEach(row -> fillRow(row, row(out, here, pool(here), config.setback().elsewhere()), chance(CORNER_HOMES), false));
            if (lowSides.containsKey(side)) {
                fillLowSide(side, lowSides.get(side), out);
            }
        }
    }

    private List<Wing> alongTheWing(Wing wing) {
        List<Wing> pieces = new ArrayList<>();
        int from = wing.from + 2;
        int to = wing.to - 2;
        for (int z : crossStreets()) {
            int before = z - 1;
            int after = z + STREET;
            if (after < from || before > to) {
                continue;
            }
            if (before - from >= SHORTEST_PIECE) {
                pieces.add(new Wing(from, before - 1));
            }
            from = after + 1;
        }
        if (to - from + 1 >= SHORTEST_PIECE) {
            pieces.add(new Wing(from, to));
        }
        return pieces;
    }

    private void fillLowSide(int side, Rect rect, int out) {
        int middle = Math.floorDiv(rect.minZ() + rect.maxZ(), 2);
        Optional<Integer> stair = IntStream.range(rect.minZ() + 3, rect.maxZ() - 2).boxed().filter(z -> EnumSet.of(Kind.STREET, Kind.PATH).contains(kind(side * (parapet - 1), z)))
                .min(Comparator.comparingInt(z -> Math.abs(z - middle)));
        if (stair.isEmpty()) {
            return;
        }
        int z = stair.get();
        layFlight(rect(side * parapet, z - 1, side * parapet, z + 1), out, town, low, Kind.STREET);
        int near = parapet + STREET;
        paint(rect(side * (near + 1), z - 1, side * (near + deep - 1), z + 1), Kind.PATH, low);
        for (Wing piece : List.of(new Wing(rect.minZ(), z - 3), new Wing(z + 3, rect.maxZ()))) {
            fillRow(rect(side * near, piece.from, side * (near + deep - 1), piece.to), row(out, sector(side), pool(sector(side)), config.setback().elsewhere()), false, false);
        }
    }

    private void fillLowerTown() {
        Map<Integer, Integer> ends = new HashMap<>(Map.of(southPad, reach.get(southPad), -southPad, reach.get(-southPad)));
        for (int side : List.of(-southPad, southPad)) {
            Optional<Integer> end = placeAcrossTheStreet(side);
            if (end.isPresent()) {
                ends.put(side, end.get());
                break;
            }
        }
        Map<Integer, Rect> southRows = new HashMap<>();
        ends.forEach((side, end) -> southRows.put(side, rect(side * (AVENUE_HALF + 3), street + STREET, side * end, southEdge)));
        List<Integer> widest = southRows.keySet().stream().sorted(Comparator.<Integer>comparingInt(side -> -southRows.get(side).sizeX()).thenComparing(Comparator.naturalOrder())).toList();
        Stream.of(true, false).anyMatch(endsMatter -> widest.stream().anyMatch(side -> placeCourt(southRows.get(side), NORTH, LOWER_TOWN, GARDEN, COURT_STREET, endsMatter)));
        Stream.of(true, false).anyMatch(endsMatter -> Lists.reverse(widest).stream().anyMatch(side -> placeHut(southRows.get(side), NORTH, LOWER_TOWN, GARDEN, COURT_STREET, endsMatter)));
        for (int side : List.of(-southPad, southPad)) {
            Rect northRow = rect(side * (AVENUE_HALF + 3), street - deep, side * ends.get(side), street - 1);
            fillRow(northRow, row(SOUTH, LOWER_TOWN, pool(LOWER_TOWN), config.setback().elsewhere()), false, false);
            fillRow(southRows.get(side), row(NORTH, LOWER_TOWN, homes, config.setback().elsewhere()), false, false);
        }
    }

    private Optional<Integer> placeAcrossTheStreet(int side) {
        for (int x = reach.get(side) - 1; x >= NEAREST_BIG; x--) {
            for (House house : big.get(LOWER_TOWN)) {
                int from = street + STREET / 2 - house.width() / 2;
                int near = x - house.depth() + 1;
                Rect rect = rect(side * near, from, side * x, from + house.width() - 1);
                if (fits(house, rect, EnumSet.of(Kind.GARDEN, Kind.STREET))) {
                    place(house, rect, side > 0 ? WEST : EAST, LOWER_TOWN);
                    paint(rect(side * (near - 3), rect.minZ(), side * (near - 1), rect.maxZ()), Kind.PATH, low, GARDEN);
                    return Optional.of(near - 4);
                }
            }
        }
        return Optional.empty();
    }

    private void furnish() {
        int middle = Math.floorDiv(forum.minZ() + forum.maxZ(), 2);
        layPool(middle);
        for (int side : SIDES) {
            buildArcade(side);
        }
        int first = pick(SIDES);
        int marketSide = IntStream.of(first, -first).filter(side -> !isKeptClear(rect(side * (COLUMN_ROW - STALL), forum.minZ(), side * FORUM_HALF, forum.maxZ()))).findFirst().orElse(first);
        List<Stall> stalls = stalls(marketSide);
        stalls.forEach(stall -> occupy(stall.rect()));
        market = new Market(new Rect(1 - COLUMN_ROW, forum.minZ(), COLUMN_ROW - 1, forum.maxZ()), town, stalls);
        for (int side : SIDES) {
            for (int z = forum.minZ() + 4; z < forum.maxZ() - 2; z += LAMPS) {
                lamp(side * LAMPS, z, side > 0 ? WEST : EAST, true);
            }
            for (int z = forum.minZ() + LAMPS; side != marketSide && z < forum.maxZ() - 9; z += FORUM_TREES) {
                tree(side * FORUM_TREES, z);
            }
            statue(side * (COLUMN_ROW - 3), forum.minZ() + 2);
            lamp(side * STAIR_LAMPS_FROM_AXIS, top.maxZ(), side > 0 ? WEST : EAST, true);
            lamp(side * STAIR_LAMPS_FROM_AXIS, top.maxZ() - town + 1, side > 0 ? WEST : EAST, true);
            statue(side * (AVENUE_HALF + 3), foot - 2);
            IntStream.concat(IntStream.iterate(foot + LAMPS, z -> z < southEdge + 2, z -> z + LAMPS), IntStream.iterate(southEdge + 6, z -> z < rock - PORTAL_LANDING - 1, z -> z + LAMPS))
                    .forEach(z -> lamp(side * AVENUE_HALF, z, side > 0 ? WEST : EAST, true));
            paint(rect(side * (main + 2), forum.minZ(), side * (main + 3), forum.maxZ()), Kind.PATH, town, GARDEN);
            for (int z = forum.minZ() + STREET; z < forum.maxZ() - 2; z += WALK_LAMPS) {
                lamp(side * (main + 1), z, side > 0 ? EAST : WEST, (z - forum.minZ()) % 2 == 1);
            }
            int behind = top.minZ() - TERRACE_BACK;
            int beside = top.maxX() + TERRACE_BACK;
            paint(rect(side * beside, behind, side * (beside + 1), forum.minZ() - STREET - 1), Kind.PATH, town, GARDEN);
            paint(rect(0, behind, side * (beside + 1), behind + 1), Kind.PATH, town, GARDEN);
            for (int i = 0; NORTHMOST_HALL + 1 + i * CITADEL_LAMPS < forum.minZ() - LAMPS; i++) {
                lamp(side * (beside - 1), NORTHMOST_HALL + 1 + i * CITADEL_LAMPS, side > 0 ? EAST : WEST, i % 2 == 0);
            }
        }
        plantLawns();
        streetLamps(EnumSet.of(Kind.STREET, Kind.QUAY, Kind.PATH));
        railCauseway();
    }

    private List<Stall> stalls(int side) {
        int length = (STALLS - 1) * STALL_STEP + STALL;
        return IntStream.rangeClosed(forum.minZ(), forum.maxZ() - length + 1)
                .mapToObj(from -> IntStream.range(0, STALLS).map(i -> from + i * STALL_STEP)
                        .mapToObj(z -> new Stall(rect(side * (COLUMN_ROW - STALL), z, side * (COLUMN_ROW - 1), z + STALL - 1), side > 0 ? WEST : EAST)).toList())
                .filter(row -> row.stream().allMatch(stall -> IntStream.of(stall.rect().minZ(), stall.rect().maxZ()).allMatch(z -> ground.blocked(side * COLUMN_ROW, z))))
                .min(Comparator.comparingInt(row -> Math.abs(row.get(0).rect().minZ() - forum.minZ() - forum.maxZ() + Iterables.getLast(row).rect().maxZ()))).orElse(List.of());
    }

    private void layPool(int middle) {
        PoolShape shape = pick(List.of(PoolShape.values()));
        switch (shape) {
            case LONG -> paint(new Rect(-POOL_HALF, forum.minZ() + 5, POOL_HALF, forum.maxZ() - 6), Kind.POOL, town);
            case PAIR -> {
                paint(new Rect(-POOL_HALF, forum.minZ() + 4, POOL_HALF, middle - 4), Kind.POOL, town);
                paint(new Rect(-POOL_HALF, middle + 4, POOL_HALF, forum.maxZ() - 5), Kind.POOL, town);
                statue(0, middle);
            }
            case ROUND -> each(forum, (x, z) -> {
                if (Math.hypot(x, z - middle) < ROUND_POOL) {
                    draft.kind(x, z, Kind.POOL);
                }
            });
        }
    }

    private void buildArcade(int side) {
        template(config.forum().arcade()).ifPresent(size -> {
            int turns = side > 0 ? WEST : EAST;
            for (int i = 0; forum.minZ() + (i + 1) * size.sizeX() - 1 <= forum.maxZ(); i++) {
                int z = forum.minZ() + i * size.sizeX();
                Rect bay = rect(side * COLUMN_ROW, z, side * (COLUMN_ROW + size.sizeZ() - 1), z + size.sizeX() - 1);
                block(size, bay, turns);
                fixtures.add(new Fixture(sector(side), config.forum().arcade(), bay, turns, town, i % 2 == 0 && KingdomCavern.hash01(seed + FIRE_SALT, side, z) < BURNING_BAY));
            }
        });
    }

    private void plantLawns() {
        List<Point> found = new ArrayList<>();
        everywhere((x, z) -> {
            if (Math.floorMod(x, LAWN_X) == 2 && Math.floorMod(z, LAWN_Z) == 3 && KingdomCavern.hash01(seed + LAWN_SALT, x, z) < LAWN_TREE && isLawn(x, z)) {
                found.add(new Point(x, z));
            }
        });
        found.forEach(at -> tree(at.x(), at.z()));
    }

    private boolean isLawn(int x, int z) {
        boolean[] lawn = {true};
        each(new Rect(x - 1, z - 1, x + 1, z + 1), (nearX, nearZ) -> lawn[0] &= kind(nearX, nearZ) == Kind.GARDEN);
        return lawn[0];
    }

    private void railCauseway() {
        for (int side : SIDES) {
            for (int z = southEdge + 1; z < rock; z++) {
                int x = side * AVENUE_HALF;
                if (kind(x, z) == Kind.BRIDGE) {
                    draft.block(x, z);
                }
            }
        }
    }
}
