package com.mervyn.vaelith.worldgen.kingdom;

import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.District;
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

    private KingdomRoads(RandomSource random, KingdomPlanner.Input input, KingdomCavern cavern, int half) {
        this.random = random;
        this.input = input;
        this.cavern = cavern;
        this.plaza = new Rect(-half, -half, half, half);
        this.half = half;
        this.avenueHalf = input.roads().avenue().half();
        this.streetHalf = input.roads().street().half();
    }

    static List<Road> lay(RandomSource random, KingdomPlanner.Input input, KingdomCavern cavern, int half, List<District> districts, int[] owner) {
        KingdomRoads network = new KingdomRoads(random, input, cavern, half);
        network.roads.add(new Road(0, RoadKind.PLAZA, network.plaza, true, -1, List.of()));
        network.layAvenues();
        network.layStreets(districts, owner);
        network.lightRoads();
        return network.roads;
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

    private void layStreets(List<District> districts, int[] owner) {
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
            KingdomPlanner.Template hero = input.districts().get(d.spec()).hero();
            if (hero != null) {
                first[d.index()] = Math.max(first[d.index()], half + Math.max(hero.sizeX(), hero.sizeZ()) + 6);
            }
        }
        for (int q = 0; q < 4; q++) {
            int d = owner[q];
            int signX = QUADRANT_SIGNS[q][0];
            int signZ = QUADRANT_SIGNS[q][1];
            int gap = spacing[d];
            for (int c = first[d]; c < cavern.radiusX() * ROAD_LIMIT; c += gap) {
                addStreet(d, false, signX * c, signZ, c - streetHalf <= plaza.maxX() ? half + 1 : avenueHalf + 1);
            }
            for (int c = first[d]; c < cavern.radiusZ() * ROAD_LIMIT; c += gap) {
                addStreet(d, true, signZ * c, signX, c - streetHalf <= plaza.maxZ() ? half + 1 : avenueHalf + 1);
            }
        }
    }

    private void addStreet(int district, boolean alongX, int across, int sign, int start) {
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
        for (Road o : roads) {
            if (o != self && o.rect().inflate(1).contains(x, z)) {
                return;
            }
        }
        lamps.add(new Point(x, z));
    }
}
