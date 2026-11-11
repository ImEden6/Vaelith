package com.mervyn.vaelith.worldgen.kingdom;

import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.District;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Lot;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Pillar;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Point;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Rect;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Road;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.RoadKind;
import net.minecraft.util.RandomSource;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.PriorityQueue;

public final class KingdomPlanner {

    public static final int MAX_EXTENT = 124;
    public static final int MIN_RADIUS = 80;
    public static final int MAX_RADIUS = 112;
    public static final int CLEARANCE = 3;
    static final int AVENUE_HALF = 2;
    static final int STREET_HALF = 1;
    static final double ROAD_LIMIT = 0.86;
    static final double BUILD_LIMIT = 0.9;

    public record Template(int id, int weight, int sizeX, int sizeY, int sizeZ) {
    }

    public record DistrictSpec(String name, int weight, List<Template> buildings, Template hero, boolean required) {

        public DistrictSpec(String name, int weight, List<Template> buildings) {
            this(name, weight, buildings, null, false);
        }
    }

    public record Input(int radius, int budget, int districtCount, Template landmark, List<DistrictSpec> districts, RoadStyle roads) {
    }

    private static final int[][] QUADRANT_SIGNS = {{1, 1}, {-1, 1}, {-1, -1}, {1, -1}};

    private final RandomSource random;
    private final Input input;
    private KingdomCavern cavern;
    private Rect plaza;
    private final List<Road> roads = new ArrayList<>();
    private final List<District> districts = new ArrayList<>();
    private final int[] owner = new int[4];
    private final List<Lot> lots = new ArrayList<>();
    private final List<Pillar> pillars = new ArrayList<>();

    private KingdomPlanner(RandomSource random, Input input) {
        this.random = random;
        this.input = input;
    }

    public static KingdomLayout plan(RandomSource random, Input input) {
        if (input.districts().isEmpty()) {
            throw new IllegalArgumentException("kingdom needs at least one district type");
        }
        return new KingdomPlanner(random, input).run();
    }

    private KingdomLayout run() {
        int radiusX = clamp(input.radius(), MIN_RADIUS, MAX_RADIUS);
        int radiusZ = Math.max(MIN_RADIUS - 8, (int) Math.round(radiusX * (0.82 + 0.18 * random.nextDouble())));
        Template hall = input.landmark();
        int dome = clamp(hall.sizeY() + 14 + random.nextInt(8), 38, 60);
        int rim = 8 + random.nextInt(4);
        cavern = new KingdomCavern(radiusX, radiusZ, dome, rim, random.nextLong());

        int turns = random.nextInt(4);
        int hallX = (turns & 1) == 0 ? hall.sizeX() : hall.sizeZ();
        int hallZ = (turns & 1) == 0 ? hall.sizeZ() : hall.sizeX();
        int half = Math.max(hallX, hallZ) / 2 + 9 + random.nextInt(4);
        plaza = new Rect(-half, -half, half, half);
        Lot landmark = new Lot(-1, hall.id(), Rect.centered(0, 0, hallX, hallZ), turns, hall.sizeY(), 0);
        roads.add(new Road(0, RoadKind.PLAZA, plaza, true, -1, List.of()));

        layAvenues(half);
        assignDistricts();
        layStreets(half);
        lightRoads();
        placeLots(landmark);
        placePillars(landmark);

        List<Point> ceilingLamps = new ArrayList<>();
        int c = half - 3;
        ceilingLamps.add(new Point(c, c));
        ceilingLamps.add(new Point(-c, c));
        ceilingLamps.add(new Point(-c, -c));
        ceilingLamps.add(new Point(c, -c));
        for (Road r : roads) {
            if (r.kind() == RoadKind.AVENUE) {
                Rect a = r.rect();
                int mx = (a.minX() + a.maxX()) / 2;
                int mz = (a.minZ() + a.maxZ()) / 2;
                ceilingLamps.add(new Point(mx, mz));
            }
        }

        return new KingdomLayout(
                cavern, plaza, landmark, List.copyOf(roads), List.copyOf(districts),
                List.copyOf(lots), List.copyOf(pillars), List.copyOf(ceilingLamps)
        );
    }

    private void layAvenues(int half) {
        int[][] dirs = {{0, -1}, {1, 0}, {0, 1}, {-1, 0}};
        for (int[] d : dirs) {
            int start = half + 1;
            int end = start;
            while (true) {
                int k = end + 1;
                int x0 = d[0] * k + d[1] * AVENUE_HALF;
                int z0 = d[1] * k + d[0] * AVENUE_HALF;
                int x1 = d[0] * k - d[1] * AVENUE_HALF;
                int z1 = d[1] * k - d[0] * AVENUE_HALF;
                if (cavern.depth(x0, z0) >= ROAD_LIMIT || cavern.depth(x1, z1) >= ROAD_LIMIT) {
                    break;
                }
                end = k;
            }
            Rect rect = d[0] == 0
                    ? new Rect(-AVENUE_HALF, d[1] > 0 ? start : -end, AVENUE_HALF, d[1] > 0 ? end : -start)
                    : new Rect(d[0] > 0 ? start : -end, -AVENUE_HALF, d[0] > 0 ? end : -start, AVENUE_HALF);
            roads.add(new Road(roads.size(), RoadKind.AVENUE, rect, d[0] != 0, -1, List.of()));
        }
    }

    private void assignDistricts() {
        int count = clamp(input.districtCount(), 2, 4);
        List<Integer> specs = pickSpecs(count);
        // bit q of a mask is quadrant q (KingdomLayout.quadrant order, going round the plaza), so walking
        // from a random start and giving out neighbours keeps every district's quadrants touching
        int start = random.nextInt(4);
        int[] masks = new int[count];
        if (count == 4) {
            for (int i = 0; i < 4; i++) {
                masks[i] = 1 << ((start + i) & 3);
            }
        } else if (count == 3) {
            masks[0] = (1 << start) | (1 << ((start + 1) & 3));
            masks[1] = 1 << ((start + 2) & 3);
            masks[2] = 1 << ((start + 3) & 3);
        } else {
            masks[0] = (1 << start) | (1 << ((start + 1) & 3));
            masks[1] = (1 << ((start + 2) & 3)) | (1 << ((start + 3) & 3));
        }
        for (int i = 0; i < count; i++) {
            DistrictSpec spec = input.districts().get(specs.get(i));
            districts.add(new District(i, spec.name(), specs.get(i), masks[i]));
            for (int q = 0; q < 4; q++) {
                if ((masks[i] & (1 << q)) != 0) {
                    owner[q] = i;
                }
            }
        }
    }

    private List<Integer> pickSpecs(int count) {
        List<Integer> pool = new ArrayList<>();
        for (int i = 0; i < input.districts().size(); i++) {
            pool.add(i);
        }
        List<Integer> picked = new ArrayList<>();
        for (int i = 0; i < input.districts().size() && picked.size() < count; i++) {
            if (input.districts().get(i).required()) {
                picked.add(i);
                pool.remove(Integer.valueOf(i));
            }
        }
        while (picked.size() < count) {
            if (pool.isEmpty()) {
                for (int i = 0; i < input.districts().size(); i++) {
                    pool.add(i);
                }
            }
            int total = 0;
            for (int i : pool) {
                total += Math.max(1, input.districts().get(i).weight());
            }
            int roll = random.nextInt(total);
            for (int j = 0; j < pool.size(); j++) {
                roll -= Math.max(1, input.districts().get(pool.get(j)).weight());
                if (roll < 0) {
                    picked.add(pool.remove(j));
                    break;
                }
            }
        }
        return picked;
    }

    private void layStreets(int half) {
        int[] spacing = new int[districts.size()];
        int[] first = new int[districts.size()];
        for (District d : districts) {
            List<Template> pool = input.districts().get(d.spec()).buildings();
            int depth = 0;
            int weight = 0;
            for (Template t : pool) {
                depth += t.sizeZ() * Math.max(1, t.weight());
                weight += Math.max(1, t.weight());
            }
            int mean = weight == 0 ? 16 : depth / weight;
            spacing[d.index()] = 2 * mean + 8 + random.nextInt(6);
            first[d.index()] = AVENUE_HALF + spacing[d.index()];
            Template hero = input.districts().get(d.spec()).hero();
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
                addStreet(d, false, signX * c, signZ, c - STREET_HALF <= plaza.maxX() ? half + 1 : AVENUE_HALF + 1);
            }
            for (int c = first[d]; c < cavern.radiusZ() * ROAD_LIMIT; c += gap) {
                addStreet(d, true, signZ * c, signX, c - STREET_HALF <= plaza.maxZ() ? half + 1 : AVENUE_HALF + 1);
            }
        }
    }

    private void addStreet(int district, boolean alongX, int across, int sign, int start) {
        int end = start - 1;
        while (true) {
            int k = end + 1;
            int a = sign * k;
            boolean ok = alongX
                    ? cavern.depth(a, across - STREET_HALF) < ROAD_LIMIT && cavern.depth(a, across + STREET_HALF) < ROAD_LIMIT
                    : cavern.depth(across - STREET_HALF, a) < ROAD_LIMIT && cavern.depth(across + STREET_HALF, a) < ROAD_LIMIT;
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
                ? new Rect(lo, across - STREET_HALF, hi, across + STREET_HALF)
                : new Rect(across - STREET_HALF, lo, across + STREET_HALF, hi);
        roads.add(new Road(roads.size(), RoadKind.STREET, rect, alongX, district, List.of()));
    }

    private void lightRoads() {
        for (int i = 0; i < roads.size(); i++) {
            Road r = roads.get(i);
            List<Point> lamps = new ArrayList<>();
            Rect rect = r.rect();
            RoadStyle style = input.roads();
            if (r.kind() == RoadKind.PLAZA) {
                int border = style.plazaBorder();
                for (int t = rect.minX() + border; t <= rect.maxX() - border; t += style.plazaLampSpacing()) {
                    addLamp(lamps, r, t, rect.minZ());
                    addLamp(lamps, r, t, rect.maxZ());
                }
                for (int t = rect.minZ() + border; t <= rect.maxZ() - border; t += style.plazaLampSpacing()) {
                    addLamp(lamps, r, rect.minX(), t);
                    addLamp(lamps, r, rect.maxX(), t);
                }
            } else {
                int step = r.kind() == RoadKind.AVENUE ? style.avenueLampSpacing() : style.streetLampSpacing();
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

    private static final class Cursor {
        final Road road;
        final boolean alongX;
        final int side;
        final int dir;
        final int end;
        final int order;
        int t;
        double priority;

        Cursor(Road road, boolean alongX, int side, int dir, int start, int end, int order) {
            this.road = road;
            this.alongX = alongX;
            this.side = side;
            this.dir = dir;
            this.t = start;
            this.end = end;
            this.order = order;
        }

        int front() {
            Rect r = road.rect();
            if (alongX) {
                return side > 0 ? r.maxZ() : r.minZ();
            }
            return side > 0 ? r.maxX() : r.minX();
        }

        boolean done() {
            return dir > 0 ? t > end : t < end;
        }

        void refresh() {
            int x = alongX ? t : front();
            int z = alongX ? front() : t;
            priority = Math.sqrt((double) x * x + (double) z * z);
        }
    }

    private void placeLots(Lot landmark) {
        List<Cursor> cursors = new ArrayList<>();
        for (Road r : roads) {
            Rect rect = r.rect();
            if (r.kind() == RoadKind.PLAZA) {
                cursors.add(new Cursor(r, true, -1, 1, rect.minX(), rect.maxX(), cursors.size()));
                cursors.add(new Cursor(r, true, 1, 1, rect.minX(), rect.maxX(), cursors.size()));
                cursors.add(new Cursor(r, false, -1, 1, rect.minZ(), rect.maxZ(), cursors.size()));
                cursors.add(new Cursor(r, false, 1, 1, rect.minZ(), rect.maxZ(), cursors.size()));
                continue;
            }
            int lo = r.alongX() ? rect.minX() : rect.minZ();
            int hi = r.alongX() ? rect.maxX() : rect.maxZ();
            boolean outward = Math.abs(lo) <= Math.abs(hi);
            int dir = outward ? 1 : -1;
            for (int side = -1; side <= 1; side += 2) {
                cursors.add(new Cursor(r, r.alongX(), side, dir, outward ? lo : hi, outward ? hi : lo, cursors.size()));
            }
        }
        PriorityQueue<Cursor> queue = new PriorityQueue<>(
                Comparator.<Cursor>comparingDouble(c -> c.priority).thenComparingInt(c -> c.order)
        );
        for (Cursor c : cursors) {
            c.refresh();
        }
        for (District d : districts) {
            Template hero = input.districts().get(d.spec()).hero();
            if (hero != null) {
                placeHero(d.index(), hero, cursors, landmark);
            }
        }
        queue.addAll(cursors);
        int budget = Math.max(0, input.budget());
        while (!queue.isEmpty() && lots.size() < budget) {
            Cursor c = queue.poll();
            int advance = tryLot(c, landmark);
            c.t += c.dir * advance;
            if (!c.done()) {
                c.refresh();
                queue.add(c);
            }
        }
    }

    private int tryLot(Cursor c, Lot landmark) {
        int probeAlong = c.t + c.dir * 2;
        int probeAcross = c.front() + c.side * 3;
        int q = c.alongX ? KingdomLayout.quadrant(probeAlong, probeAcross) : KingdomLayout.quadrant(probeAcross, probeAlong);
        int district = owner[q];
        Template t = pickTemplate(input.districts().get(districts.get(district).spec()).buildings());
        if (t == null) {
            return 3;
        }
        Rect rect = frontage(c, c.t, t, 1 + random.nextInt(2));
        if (!fits(rect, t.sizeY(), landmark)) {
            return 3;
        }
        lots.add(new Lot(district, t.id(), rect, turns(c), t.sizeY(), c.road.id()));
        return t.sizeX() + 2 + random.nextInt(3);
    }

    private void placeHero(int district, Template hero, List<Cursor> cursors, Lot landmark) {
        List<Cursor> fronts = new ArrayList<>();
        for (Cursor c : cursors) {
            if (c.road.kind() != RoadKind.STREET) {
                fronts.add(c);
            }
        }
        fronts.sort(Comparator.<Cursor>comparingDouble(c -> c.priority).thenComparingInt(c -> c.order));
        for (Cursor c : fronts) {
            for (int t = c.t; c.dir > 0 ? t <= c.end : t >= c.end; t += c.dir * 2) {
                Rect rect = frontage(c, t, hero, 1);
                int q = KingdomLayout.quadrant((rect.minX() + rect.maxX()) / 2, (rect.minZ() + rect.maxZ()) / 2);
                if (owner[q] == district && fits(rect, hero.sizeY(), landmark)) {
                    lots.add(new Lot(district, hero.id(), rect, turns(c), hero.sizeY(), c.road.id()));
                    return;
                }
            }
        }
    }

    private static Rect frontage(Cursor c, int t, Template tpl, int setback) {
        int along = tpl.sizeX();
        int depth = tpl.sizeZ();
        int alongMin = c.dir > 0 ? t : t - along + 1;
        int alongMax = alongMin + along - 1;
        int backMin = c.side > 0 ? c.front() + 1 + setback : c.front() - setback - depth;
        int backMax = backMin + depth - 1;
        return c.alongX ? new Rect(alongMin, backMin, alongMax, backMax) : new Rect(backMin, alongMin, backMax, alongMax);
    }

    // clockwise quarter turns that point a template's south face, where every front door is, back at the road
    private static int turns(Cursor c) {
        if (c.alongX) {
            return c.side > 0 ? 2 : 0;
        }
        return c.side > 0 ? 1 : 3;
    }

    private Template pickTemplate(List<Template> pool) {
        int total = 0;
        for (Template t : pool) {
            total += Math.max(1, t.weight());
        }
        if (total == 0) {
            return null;
        }
        int roll = random.nextInt(total);
        for (Template t : pool) {
            roll -= Math.max(1, t.weight());
            if (roll < 0) {
                return t;
            }
        }
        return pool.getLast();
    }

    private boolean fits(Rect rect, int sizeY, Lot landmark) {
        if (rect.intersects(landmark.rect().inflate(2))) {
            return false;
        }
        for (Road r : roads) {
            if (rect.intersects(r.rect().inflate(1))) {
                return false;
            }
        }
        for (Lot l : lots) {
            if (rect.intersects(l.rect().inflate(2))) {
                return false;
            }
        }
        for (int x = rect.minX(); x <= rect.maxX(); x++) {
            for (int z = rect.minZ(); z <= rect.maxZ(); z++) {
                if (cavern.depth(x, z) >= BUILD_LIMIT || cavern.ceiling(x, z) < sizeY + CLEARANCE) {
                    return false;
                }
            }
        }
        return true;
    }

    private void placePillars(Lot landmark) {
        int want = 3 + random.nextInt(4);
        int spanX = (int) (cavern.radiusX() * 0.75);
        int spanZ = (int) (cavern.radiusZ() * 0.75);
        for (int attempt = 0; attempt < 80 && pillars.size() < want; attempt++) {
            int x = random.nextInt(spanX * 2 + 1) - spanX;
            int z = random.nextInt(spanZ * 2 + 1) - spanZ;
            int r = 2 + random.nextInt(2);
            if (cavern.depth(x, z) >= 0.78) {
                continue;
            }
            Rect body = new Rect(x - r, z - r, x + r, z + r).inflate(5);
            boolean clear = !body.intersects(landmark.rect());
            for (Road road : roads) {
                clear &= !body.intersects(road.rect());
            }
            for (Lot l : lots) {
                clear &= !body.intersects(l.rect());
            }
            for (Pillar p : pillars) {
                clear &= Math.abs(p.x() - x) > 24 || Math.abs(p.z() - z) > 24;
            }
            if (clear) {
                pillars.add(new Pillar(x, z, r));
            }
        }
    }

    private static int clamp(int v, int lo, int hi) {
        return Math.max(lo, Math.min(hi, v));
    }
}
