package com.mervyn.vaelith.worldgen.kingdom;

import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.District;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Junction;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.JunctionType;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Point;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Rect;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Road;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.RoadKind;
import net.minecraft.util.RandomSource;

import java.util.ArrayList;
import java.util.List;

final class KingdomRoads {

    static final double ROAD_LIMIT = 0.86;

    private static final int[][] QUADRANT_SIGNS = {{1, 1}, {-1, 1}, {-1, -1}, {1, -1}};

    private final RandomSource random;
    private final KingdomPlanner.Input input;
    private final KingdomCavern cavern;
    private final Rect plaza;
    private final int half;
    private final int avenueHalf;
    private final int streetHalf;
    private final List<Road> roads = new ArrayList<>();
    private final List<Junction> junctions = new ArrayList<>();

    private KingdomRoads(RandomSource random, KingdomPlanner.Input input, KingdomCavern cavern, int half) {
        this.random = random;
        this.input = input;
        this.cavern = cavern;
        this.plaza = new Rect(-half, -half, half, half);
        this.half = half;
        this.avenueHalf = input.roads().avenue().half();
        this.streetHalf = input.roads().street().half();
    }

    List<Road> roads() {
        return roads;
    }

    List<Junction> junctions() {
        return junctions;
    }

    static KingdomRoads layCore(RandomSource random, KingdomPlanner.Input input, KingdomCavern cavern, int half) {
        KingdomRoads network = new KingdomRoads(random, input, cavern, half);
        network.roads.add(new Road(0, RoadKind.PLAZA, network.plaza, true, -1, List.of()));
        network.layAvenues();
        return network;
    }

    void finish(List<District> districts, int[] owner, List<KingdomLayout.Lot> heroes) {
        layStreets(districts, owner, heroes);
        joinRoads();
        lightRoads();
    }

    private void layAvenues() {
        int[][] dirs = {{0, -1}, {1, 0}, {0, 1}, {-1, 0}};
        for (int[] d : dirs) {
            int start = half + 1;
            int end = start;
            while (true) {
                int k = end + 1;
                int x0 = d[0] * k + d[1] * avenueHalf;
                int z0 = d[1] * k + d[0] * avenueHalf;
                int x1 = d[0] * k - d[1] * avenueHalf;
                int z1 = d[1] * k - d[0] * avenueHalf;
                if (cavern.depth(x0, z0) >= ROAD_LIMIT || cavern.depth(x1, z1) >= ROAD_LIMIT) {
                    break;
                }
                end = k;
            }
            Rect rect = d[0] == 0
                    ? new Rect(-avenueHalf, d[1] > 0 ? start : -end, avenueHalf, d[1] > 0 ? end : -start)
                    : new Rect(d[0] > 0 ? start : -end, -avenueHalf, d[0] > 0 ? end : -start, avenueHalf);
            roads.add(new Road(roads.size(), RoadKind.AVENUE, rect, d[0] != 0, -1, List.of()));
        }
    }

    private void layStreets(List<District> districts, int[] owner, List<KingdomLayout.Lot> heroes) {
        int[] spacing = new int[districts.size()];
        int[] first = new int[districts.size()];
        for (District d : districts) {
            List<KingdomPlanner.Template> pool = input.districts().get(d.spec()).buildings();
            int depth = 0;
            int weight = 0;
            for (KingdomPlanner.Template t : pool) {
                depth += t.sizeZ() * Math.max(1, t.weight());
                weight += Math.max(1, t.weight());
            }
            int mean = weight == 0 ? 16 : depth / weight;
            spacing[d.index()] = 2 * mean + 8 + random.nextInt(6);
            first[d.index()] = avenueHalf + spacing[d.index()];
        }
        for (int q = 0; q < 4; q++) {
            int d = owner[q];
            int signX = QUADRANT_SIGNS[q][0];
            int signZ = QUADRANT_SIGNS[q][1];
            int gap = spacing[d];
            for (int c = first[d]; c < cavern.radiusX() * ROAD_LIMIT; c += gap) {
                addStreet(d, false, signX * c, signZ, c - streetHalf <= plaza.maxX() ? half + 1 : avenueHalf + 1, heroes);
            }
            for (int c = first[d]; c < cavern.radiusZ() * ROAD_LIMIT; c += gap) {
                addStreet(d, true, signZ * c, signX, c - streetHalf <= plaza.maxZ() ? half + 1 : avenueHalf + 1, heroes);
            }
        }
    }

    private void addStreet(int district, boolean alongX, int across, int sign, int start, List<KingdomLayout.Lot> heroes) {
        int end = start - 1;
        while (true) {
            int k = end + 1;
            int a = sign * k;
            boolean ok = alongX
                    ? cavern.depth(a, across - streetHalf) < ROAD_LIMIT && cavern.depth(a, across + streetHalf) < ROAD_LIMIT
                    : cavern.depth(across - streetHalf, a) < ROAD_LIMIT && cavern.depth(across + streetHalf, a) < ROAD_LIMIT;
            if (!ok) {
                break;
            }
            Rect slice = alongX
                    ? new Rect(a, across - streetHalf, a, across + streetHalf)
                    : new Rect(across - streetHalf, a, across + streetHalf, a);
            boolean hitsHero = false;
            for (KingdomLayout.Lot hero : heroes) {
                if (slice.intersects(hero.rect().inflate(1))) {
                    hitsHero = true;
                    break;
                }
            }
            if (hitsHero) {
                break;
            }
            end = k;
        }
        if (end - start < 12) {
            return;
        }
        int lo = sign > 0 ? start : -end;
        int hi = sign > 0 ? end : -start;
        Rect rect = alongX
                ? new Rect(lo, across - streetHalf, hi, across + streetHalf)
                : new Rect(across - streetHalf, lo, across + streetHalf, hi);
        roads.add(new Road(roads.size(), RoadKind.STREET, rect, alongX, district, List.of()));
    }

    private void joinRoads() {
        for (int i = 0; i < roads.size(); i++) {
            for (int j = i + 1; j < roads.size(); j++) {
                Road a = roads.get(i);
                Road b = roads.get(j);
                if (a.rect().intersects(b.rect())) {
                    overlap(a, b);
                } else {
                    runInto(a, b);
                    runInto(b, a);
                }
            }
        }
    }

    private void overlap(Road a, Road b) {
        Rect r = new Rect(
                Math.max(a.rect().minX(), b.rect().minX()), Math.max(a.rect().minZ(), b.rect().minZ()),
                Math.min(a.rect().maxX(), b.rect().maxX()), Math.min(a.rect().maxZ(), b.rect().maxZ()));
        boolean aRuns = runsPast(a, r);
        boolean bRuns = runsPast(b, r);
        if (aRuns && bRuns) {
            junctions.add(new Junction(r, JunctionType.STREET_CROSS, a.alongX() ? 0 : 1, a.id(), b.id()));
            return;
        }
        Road through = bRuns ? b : a;
        Road branch = bRuns ? a : b;
        int turns = branch.alongX()
                ? (branch.rect().maxX() > r.maxX() ? 3 : 1)
                : (branch.rect().maxZ() > r.maxZ() ? 0 : 2);
        junctions.add(new Junction(r, JunctionType.STREET_TEE, turns, through.id(), branch.id()));
    }

    private static boolean runsPast(Road road, Rect r) {
        return road.alongX()
                ? road.rect().minX() < r.minX() && road.rect().maxX() > r.maxX()
                : road.rect().minZ() < r.minZ() && road.rect().maxZ() > r.maxZ();
    }

    private void runInto(Road through, Road branch) {
        boolean plazaThrough = through.kind() == RoadKind.PLAZA;
        if (branch.kind() == RoadKind.PLAZA || !plazaThrough && through.alongX() == branch.alongX()) {
            return;
        }
        Rect t = through.rect();
        Rect b = branch.rect();
        boolean alongX = branch.alongX();
        boolean after = alongX ? b.minX() == t.maxX() + 1 : b.minZ() == t.maxZ() + 1;
        boolean before = alongX ? b.maxX() == t.minX() - 1 : b.maxZ() == t.minZ() - 1;
        int lo = alongX ? Math.max(t.minZ(), b.minZ()) : Math.max(t.minX(), b.minX());
        int hi = alongX ? Math.min(t.maxZ(), b.maxZ()) : Math.min(t.maxX(), b.maxX());
        if (!after && !before || lo > hi) {
            return;
        }
        int depth = plazaThrough ? input.roads().plaza().borderWidth() : 1;
        int near = alongX
                ? (after ? t.maxX() - depth + 1 : t.minX())
                : (after ? t.maxZ() - depth + 1 : t.minZ());
        int far = near + depth - 1;
        Rect rect = alongX ? new Rect(near, lo, far, hi) : new Rect(lo, near, hi, far);
        int turns = alongX ? (after ? 3 : 1) : (after ? 0 : 2);
        JunctionType type = switch (through.kind()) {
            case PLAZA -> JunctionType.PLAZA_MOUTH;
            case AVENUE -> JunctionType.AVENUE_TEE;
            case STREET -> JunctionType.STREET_TEE;
        };
        junctions.add(new Junction(rect, type, turns, through.id(), branch.id()));
    }

    private void lightRoads() {
        for (int i = 0; i < roads.size(); i++) {
            Road r = roads.get(i);
            List<Point> lamps = new ArrayList<>();
            Rect rect = r.rect();
            RoadSet style = input.roads();
            if (r.kind() == RoadKind.PLAZA) {
                int border = style.plaza().borderWidth();
                for (int t = rect.minX() + border; t <= rect.maxX() - border; t += style.plaza().lampSpacing()) {
                    addLamp(lamps, r, t, rect.minZ());
                    addLamp(lamps, r, t, rect.maxZ());
                }
                for (int t = rect.minZ() + border; t <= rect.maxZ() - border; t += style.plaza().lampSpacing()) {
                    addLamp(lamps, r, rect.minX(), t);
                    addLamp(lamps, r, rect.maxX(), t);
                }
            } else {
                int step = (r.kind() == RoadKind.AVENUE ? style.avenue() : style.street()).lampSpacing();
                int lo = r.alongX() ? rect.minX() : rect.minZ();
                int hi = r.alongX() ? rect.maxX() : rect.maxZ();
                boolean flip = false;
                for (int t = lo + 4; t <= hi - 2; t += step) {
                    int nearEdge = r.alongX() ? rect.minZ() : rect.minX();
                    int farEdge = r.alongX() ? rect.maxZ() : rect.maxX();
                    if (r.kind() == RoadKind.AVENUE || !flip) {
                        addLamp(lamps, r, r.alongX() ? t : nearEdge, r.alongX() ? nearEdge : t);
                    }
                    if (r.kind() == RoadKind.AVENUE || flip) {
                        addLamp(lamps, r, r.alongX() ? t : farEdge, r.alongX() ? farEdge : t);
                    }
                    flip = !flip;
                }
            }
            roads.set(i, new Road(r.id(), r.kind(), rect, r.alongX(), r.district(), List.copyOf(lamps)));
        }
    }

    private void addLamp(List<Point> lamps, Road self, int x, int z) {
        if (self.kind() == RoadKind.PLAZA && input.roads().plaza().statues()) {
            int border = input.roads().plaza().borderWidth();
            int min = -half + border;
            int max = half - border;
            int mouth = avenueHalf + 2;
            int[][] statues = {
                    {min, min}, {max, min}, {min, max}, {max, max},
                    {-mouth, min}, {mouth, min}, {-mouth, max}, {mouth, max},
                    {min, -mouth}, {min, mouth}, {max, -mouth}, {max, mouth}
            };
            for (int[] s : statues) {
                if (Math.abs(x - s[0]) <= 1 && Math.abs(z - s[1]) <= 1) {
                    return;
                }
            }
        }
        for (Road o : roads) {
            if (o != self && o.rect().inflate(1).contains(x, z)) {
                return;
            }
        }
        for (Junction j : junctions) {
            if (j.rect().inflate(1).contains(x, z)) {
                return;
            }
        }
        lamps.add(new Point(x, z));
    }
}
