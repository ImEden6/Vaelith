package com.mervyn.vaelith.worldgen.kingdom;

import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Junction;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Lot;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Pillar;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Point;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Rect;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Road;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.RoadKind;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

public record KingdomWear(List<RoadWear> roads, List<Site> sites) {

    public enum Kind { ROADSIDE, FALLEN_LAMP, LITTER }

    public record RoadWear(List<Point> lamps, List<Point> dead, List<Point> fallen, int fray) {
    }

    public record Site(Kind kind, int pick, Point at, int turns, Rect rect, int district) {
    }

    static final int WIDE = 5;
    static final int DEEP = 3;
    static final int LITTER_LONG = 4;
    static final int FALLEN_LONG = 4;
    static final int FRAY = 6;
    private static final int SHORTEST_FRAY = 3;
    private static final int DOORSTEP = 2;
    private static final int VERGE = 1;
    private static final int ROADSIDES_APART = 14;
    private static final int LITTER_APART = 18;
    private static final int LAMP_REACH = 6;
    private static final int NEIGHBOUR = 12;
    private static final int PILLAR_FOOT = 5;
    private static final long DEAD_SALT = 21;
    private static final long ROADSIDE_SALT = 22;
    private static final long LITTER_SALT = 23;

    public static KingdomWear none(KingdomLayout layout) {
        return new KingdomWear(layout.roads().stream().map(road -> new RoadWear(road.lamps(), List.of(), List.of(), 0)).toList(), List.of());
    }

    public static KingdomWear plan(KingdomLayout layout, int roadsides, int litter) {
        List<RoadWear> roads = new ArrayList<>();
        List<Site> sites = new ArrayList<>();
        List<Point> allDead = new ArrayList<>();
        for (Road road : layout.roads()) {
            RoadWear wear = road.kind() == RoadKind.STREET ? wear(layout, road, allDead) : new RoadWear(road.lamps(), List.of(), List.of(), 0);
            roads.add(wear);
            allDead.addAll(wear.dead);
            wear.fallen.forEach(foot -> sites.add(new Site(Kind.FALLEN_LAMP, 0, foot, alongEdge(road, foot), lying(road, foot), road.district())));
        }
        List<Site> verges = new ArrayList<>();
        layout.roads().forEach(road -> verges(layout, road, verges));
        pick(layout, sites, verges, ROADSIDE_SALT, ROADSIDES_APART, roadsides);
        List<Site> streets = new ArrayList<>();
        layout.roads().stream().filter(road -> road.kind() == RoadKind.STREET).forEach(road -> streets(layout, road, roads.get(road.id()), streets));
        pick(layout, sites, streets, LITTER_SALT, LITTER_APART, litter);
        return new KingdomWear(List.copyOf(roads), List.copyOf(sites));
    }

    private static void pick(KingdomLayout layout, List<Site> sites, List<Site> open, long salt, int apart, int props) {
        long seed = layout.cavern().seed() + salt;
        open.sort(Comparator.comparingDouble(site -> KingdomCavern.hash01(seed, site.at.x(), site.at.z())));
        List<Site> picked = new ArrayList<>();
        for (Site site : open) {
            if (picked.stream().noneMatch(other -> other.rect.inflate(apart).intersects(site.rect))) {
                picked.add(new Site(site.kind, picked.size() % props, site.at, site.turns, site.rect, site.district));
            }
        }
        sites.addAll(picked);
    }

    private static RoadWear wear(KingdomLayout layout, Road road, List<Point> allDead) {
        int fray = fray(layout, road);
        List<Point> lamps = road.lamps().stream().filter(lamp -> fray == 0 || fromEnd(road, lamp) > fray).toList();
        List<Point> dead = new ArrayList<>();
        List<Point> fallen = new ArrayList<>();
        int first = KingdomCavern.hash01(layout.cavern().seed() + DEAD_SALT, road.rect().minX(), road.rect().minZ()) < 0.5 ? 0 : 1;
        for (int i = first; i < lamps.size(); i += 2) {
            Point lamp = lamps.get(i);
            if (allDead.stream().anyMatch(other -> Math.max(Math.abs(other.x() - lamp.x()), Math.abs(other.z() - lamp.z())) < NEIGHBOUR)) {
                continue;
            }
            Rect lying = lying(road, lamp);
            if ((dead.isEmpty() || !fallen.contains(dead.getLast())) && within(road.rect(), lying)
                    && crossings(layout, road).noneMatch(rect -> rect.inflate(1).intersects(lying))
                    && (fray == 0 || Math.min(fromEnd(road, new Point(lying.minX(), lying.minZ())), fromEnd(road, new Point(lying.maxX(), lying.maxZ()))) > fray)) {
                fallen.add(lamp);
            }
            dead.add(lamp);
        }
        return new RoadWear(lamps, dead, fallen, fray);
    }

    private static boolean within(Rect outer, Rect inner) {
        return outer.contains(inner.minX(), inner.minZ()) && outer.contains(inner.maxX(), inner.maxZ());
    }

    private static int alongEdge(Road road, Point foot) {
        return road.alongX() ? (foot.z() == road.rect().minZ() ? 0 : 2) : foot.x() == road.rect().minX() ? 3 : 1;
    }

    private static Rect lying(Road road, Point foot) {
        return switch (alongEdge(road, foot)) {
            case 0 -> new Rect(foot.x(), foot.z(), foot.x() + FALLEN_LONG, foot.z() + 1);
            case 1 -> new Rect(foot.x() - 1, foot.z(), foot.x(), foot.z() + FALLEN_LONG);
            case 2 -> new Rect(foot.x() - FALLEN_LONG, foot.z() - 1, foot.x(), foot.z());
            default -> new Rect(foot.x(), foot.z() - FALLEN_LONG, foot.x() + 1, foot.z());
        };
    }

    private static Stream<Rect> crossings(KingdomLayout layout, Road road) {
        return layout.junctions().stream().filter(j -> j.through() == road.id() || j.branch() == road.id()).map(Junction::rect);
    }

    private static void verges(KingdomLayout layout, Road road, List<Site> open) {
        Rect r = road.rect();
        for (int side = 0; side < 4; side++) {
            boolean alongX = (side & 1) == 0;
            if (road.kind() != RoadKind.PLAZA && alongX != road.alongX()) {
                continue;
            }
            int to = (alongX ? r.maxX() : r.maxZ()) - WIDE + 1;
            for (int at = alongX ? r.minX() : r.minZ(); at <= to; at++) {
                Rect rect = switch (side) {
                    case 0 -> new Rect(at, r.minZ() - VERGE - DEEP, at + WIDE - 1, r.minZ() - VERGE - 1);
                    case 1 -> new Rect(r.maxX() + VERGE + 1, at, r.maxX() + VERGE + DEEP, at + WIDE - 1);
                    case 2 -> new Rect(at, r.maxZ() + VERGE + 1, at + WIDE - 1, r.maxZ() + VERGE + DEEP);
                    default -> new Rect(r.minX() - VERGE - DEEP, at, r.minX() - VERGE - 1, at + WIDE - 1);
                };
                if (isClear(layout, rect)) {
                    open.add(new Site(Kind.ROADSIDE, 0, corner(rect, side), side, rect, district(layout, rect)));
                }
            }
        }
    }

    private static Point corner(Rect rect, int turns) {
        return new Point(turns == 0 || turns == 3 ? rect.minX() : rect.maxX(), turns < 2 ? rect.minZ() : rect.maxZ());
    }

    private static boolean isClear(KingdomLayout layout, Rect rect) {
        for (int x = rect.minX() - 1; x <= rect.maxX() + 1; x++) {
            for (int z = rect.minZ() - 1; z <= rect.maxZ() + 1; z++) {
                if (layout.cavern().floor(x, z) != 0) {
                    return false;
                }
            }
        }
        return Stream.concat(Stream.of(layout.landmark()), layout.lots().stream()).map(Lot::rect).noneMatch(rect.inflate(2)::intersects)
                && layout.roads().stream().map(Road::rect).noneMatch(rect.inflate(VERGE)::intersects)
                && layout.pillars().stream().map(KingdomWear::foot).noneMatch(rect::intersects);
    }

    private static Rect foot(Pillar pillar) {
        return new Rect(pillar.x(), pillar.z(), pillar.x(), pillar.z()).inflate(pillar.radius() + PILLAR_FOOT);
    }

    private static int district(KingdomLayout layout, Rect rect) {
        int quadrant = KingdomLayout.quadrant((rect.minX() + rect.maxX()) / 2, (rect.minZ() + rect.maxZ()) / 2);
        return layout.districts().stream().filter(d -> (d.quadrants() & 1 << quadrant) != 0).findFirst().orElseThrow().index();
    }

    private static void streets(KingdomLayout layout, Road road, RoadWear wear, List<Site> open) {
        Rect r = road.rect();
        int turns = road.alongX() ? 0 : 3;
        int to = (road.alongX() ? r.maxX() : r.maxZ()) - LITTER_LONG + 1;
        for (int at = road.alongX() ? r.minX() : r.minZ(); at <= to; at++) {
            Rect rect = road.alongX() ? new Rect(at, r.minZ(), at + LITTER_LONG - 1, r.maxZ()) : new Rect(r.minX(), at, r.maxX(), at + LITTER_LONG - 1);
            Rect near = rect.inflate(LAMP_REACH);
            boolean lit = wear.lamps.stream().anyMatch(lamp -> !wear.dead.contains(lamp) && near.contains(lamp.x(), lamp.z()));
            if (lit && wear.lamps.stream().noneMatch(lamp -> rect.contains(lamp.x(), lamp.z())) && wear.fallen.stream().map(foot -> lying(road, foot)).noneMatch(rect::intersects)
                    && crossings(layout, road).noneMatch(rect.inflate(1)::intersects)
                    && (wear.fray == 0 || Math.min(fromEnd(road, new Point(rect.minX(), rect.minZ())), fromEnd(road, new Point(rect.maxX(), rect.maxZ()))) > wear.fray)) {
                open.add(new Site(Kind.LITTER, 0, corner(rect, turns), turns, rect, road.district()));
            }
        }
    }

    static boolean endsHigh(Road road) {
        return road.alongX() ? road.rect().maxX() > 0 : road.rect().maxZ() > 0;
    }

    static int fromEnd(Road road, Point p) {
        Rect r = road.rect();
        if (road.alongX()) {
            return endsHigh(road) ? r.maxX() - p.x() : p.x() - r.minX();
        }
        return endsHigh(road) ? r.maxZ() - p.z() : p.z() - r.minZ();
    }

    private static int fray(KingdomLayout layout, Road road) {
        int crossing = crossings(layout, road).mapToInt(r -> Math.min(fromEnd(road, new Point(r.minX(), r.minZ())), fromEnd(road, new Point(r.maxX(), r.maxZ()))) - 1).min().orElse(FRAY);
        int door = layout.lots().stream().filter(lot -> lot.road() == road.id()).map(Lot::rect)
                .mapToInt(r -> fromEnd(road, new Point((r.minX() + r.maxX()) / 2, (r.minZ() + r.maxZ()) / 2)) - DOORSTEP).min().orElse(FRAY);
        int room = Math.min(FRAY, Math.min(crossing, door));
        return room < SHORTEST_FRAY ? 0 : room;
    }
}
