package com.mervyn.vaelith.worldgen.kingdom;

import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Point;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Portal;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Rect;
import com.mervyn.vaelith.worldgen.kingdom.WayUp.Approach;
import com.mervyn.vaelith.worldgen.kingdom.WayUp.Corner;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.IntSummaryStatistics;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.IntStream;
import java.util.stream.Stream;

public final class StairPlanner {

    public static final int START_REACH = 135;
    private static final int CLOSER_LOOKS = 3;
    private static final Comparator<Site> BEST = Comparator.comparingInt(Site::over).thenComparingInt(Site::askew).thenComparingInt(site -> Math.abs(site.shaft.shift));

    public interface Land {
        int surface(int x, int z);

        int bed(int x, int z);

        int seaLevel();
    }

    public record Stairs(BlockPos foot, int top, Corner landing, boolean clockwise, int side, List<BlockPos> passage) {
        public static final Codec<Stairs> CODEC = RecordCodecBuilder.create(i -> i.group(
                BlockPos.CODEC.fieldOf("foot").forGetter(Stairs::foot),
                Codec.INT.fieldOf("top").forGetter(Stairs::top),
                Corner.CODEC.fieldOf("landing").forGetter(Stairs::landing),
                Codec.BOOL.fieldOf("clockwise").forGetter(Stairs::clockwise),
                Codec.intRange(0, 3).fieldOf("side").forGetter(Stairs::side),
                BlockPos.CODEC.listOf().fieldOf("passage").forGetter(Stairs::passage)
        ).apply(i, Stairs::new));

        public BlockPos gate() {
            return passage.getFirst();
        }

        public int drop() {
            return top - foot.getY();
        }

        public Corner landingAfter(int flights) {
            return landing.turned(clockwise ? flights : -flights);
        }
    }

    public record Step(BlockPos at, boolean dug) {
        public static final Codec<Step> CODEC = RecordCodecBuilder.create(i -> i.group(
                BlockPos.CODEC.fieldOf("at").forGetter(Step::at),
                Codec.BOOL.fieldOf("dug").forGetter(Step::dug)
        ).apply(i, Step::new));
    }

    public record Spot(Stairs stairs, int turns, Rect ruin, List<Step> approach, List<Integer> fallen, int shift, int slope, int askew) {

        public int floor() {
            return stairs.top - 1;
        }
    }

    private record Shaft(int shift, Point middle, Rect walls, Optional<Rect> passage, List<Point> path) {
    }

    private record Start(Corner landing, boolean clockwise) {
    }

    private record Site(Shaft shaft, int turns, Rect ruin, int over, int askew, int slope, int lowest) {

        private boolean isPerfect() {
            return over == 0 && askew == 0;
        }
    }

    private record Found(Site site, Spot spot) {
    }

    private final WayUp way;
    private final Vec3i size;
    private final KingdomCavern cavern;
    private final Portal portal;
    private final BlockPos center;
    private final Land land;
    private final Map<Point, Integer> surfaces = new HashMap<>();

    private StairPlanner(WayUp way, Vec3i size, KingdomCavern cavern, Portal portal, BlockPos center, Land land) {
        this.way = way;
        this.size = size;
        this.cavern = cavern;
        this.portal = portal;
        this.center = center;
        this.land = land;
    }

    public static Optional<Spot> plan(WayUp way, Vec3i size, KingdomCavern cavern, Portal portal, BlockPos center, Land land) {
        return new StairPlanner(way, size, cavern, portal, center, land).best();
    }

    private Optional<Spot> best() {
        List<Site> rough = new ArrayList<>();
        for (Shaft shaft : (Iterable<Shaft>) shifts().mapToObj(this::shaft).filter(this::isInRock).filter(shaft -> isAboveTheSea(shaft.middle))::iterator) {
            List<Site> here = IntStream.range(0, 4).mapToObj(turn -> turn + portal.side() & 3).flatMap(turns -> site(shaft, turns, corners(ruin(shaft, turns))).stream()).toList();
            Optional<Found> perfect = here.stream().filter(Site::isPerfect).flatMap(site -> look(site).stream()).filter(found -> found.site.isPerfect()).findFirst();
            if (perfect.isPresent()) {
                return perfect.map(Found::spot);
            }
            rough.addAll(here);
        }
        return rough.stream().sorted(BEST).flatMap(site -> look(site).stream()).limit(CLOSER_LOOKS).min(Comparator.comparing(Found::site, BEST)).map(Found::spot);
    }

    private Optional<Found> look(Site site) {
        return site(site.shaft, site.turns, grid(site.ruin)).filter(this::isDry).flatMap(whole -> spot(whole).map(spot -> new Found(whole, spot)));
    }

    private IntStream shifts() {
        return IntStream.concat(IntStream.of(0), IntStream.iterate(way.shift().from(), far -> far <= way.shift().farthest(), far -> far + way.shift().step()).flatMap(far -> IntStream.of(far, -far)));
    }

    private Point at(int along, int out) {
        return portal.at().step(portal.side(), out).step(portal.side() + 1, along);
    }

    private Shaft shaft(int shift) {
        int gate = portal.tunnel() + 1;
        int inside = way.spiral().inside();
        int width = way.passage().width();
        Point middle = at(shift, gate + 1 + inside / 2);
        Rect walls = Rect.centered(middle.x(), middle.z(), inside, inside).inflate(1);
        if (shift == 0) {
            return new Shaft(shift, middle, walls, Optional.empty(), List.of(at(0, gate)));
        }
        int hand = Integer.signum(shift);
        int end = shift - hand * (inside / 2 + 1);
        int lane = gate + 1 + width / 2;
        Rect passage = Rect.between(at(-hand * (width / 2 + 1), gate), at(end, gate + width + 1));
        return new Shaft(shift, middle, walls, Optional.of(passage), List.of(at(0, gate), at(0, lane), at(end, lane)));
    }

    private boolean isInRock(Shaft shaft) {
        Rect endWall = Rect.between(at(-CityBuilder.PORTAL_HALF, portal.tunnel() + 1), at(CityBuilder.PORTAL_HALF, portal.tunnel() + 1));
        return Stream.concat(Stream.of(shaft.walls), shaft.passage.stream()).allMatch(rect -> isInReach(rect)
                && rect.cells().allMatch(at -> !cavern.inside(at.x(), at.z()) && (endWall.contains(at.x(), at.z()) || !showsInTheHall(at))));
    }

    private boolean showsInTheHall(Point at) {
        return IntStream.range(0, 4).mapToObj(side -> at.step(side, 1)).anyMatch(beside -> cavern.inside(beside.x(), beside.z()));
    }

    private static boolean isInReach(Rect rect) {
        return rect.minX() >= -START_REACH && rect.minZ() >= -START_REACH && rect.maxX() <= START_REACH && rect.maxZ() <= START_REACH;
    }

    private Point placed(Shaft shaft, int turns, int x, int z) {
        int half = way.spiral().inside() / 2;
        Point at = new Point(x - way.ruin().shaft().x() - half, z - way.ruin().shaft().z() - half).turned(turns);
        return new Point(shaft.middle.x() + at.x(), shaft.middle.z() + at.z());
    }

    private Rect placed(Shaft shaft, int turns, Rect rect) {
        return Rect.between(placed(shaft, turns, rect.minX(), rect.minZ()), placed(shaft, turns, rect.maxX(), rect.maxZ()));
    }

    private Rect ruin(Shaft shaft, int turns) {
        return placed(shaft, turns, new Rect(0, 0, size.getX() - 1, size.getZ() - 1));
    }

    private boolean isAboveTheSea(Point at) {
        return surface(at) >= land.seaLevel() + way.ground().aboveSea();
    }

    private Optional<Site> site(Shaft shaft, int turns, List<Point> samples) {
        Rect ruin = ruin(shaft, turns);
        if (!isInReach(ruin) || !samples.stream().allMatch(this::isAboveTheSea)) {
            return Optional.empty();
        }
        IntSummaryStatistics heights = samples.stream().mapToInt(this::surface).summaryStatistics();
        int slope = heights.getMax() - heights.getMin();
        if (slope > way.ground().steepest()) {
            return Optional.empty();
        }
        double[] falls = IntStream.range(0, 4).mapToDouble(side -> average(samples, CityBuilder.edge(ruin, side + 2 & 3)) - average(samples, CityBuilder.edge(ruin, side))).toArray();
        int askew = (int) Math.round(Arrays.stream(falls).max().orElseThrow() - falls[way.ruin().falls().get2DDataValue() + turns & 3]);
        return Optional.of(new Site(shaft, turns, ruin, Math.max(0, slope - way.ground().slope()), askew, slope, heights.getMin()));
    }

    private double average(List<Point> samples, Rect edge) {
        return samples.stream().filter(at -> edge.contains(at.x(), at.z())).mapToInt(this::surface).average().orElseThrow();
    }

    private int surface(Point at) {
        return surfaces.computeIfAbsent(at, point -> land.surface(center.getX() + at.x(), center.getZ() + at.z()));
    }

    private boolean isDry(Site site) {
        return grid(site.ruin).stream().allMatch(at -> land.bed(center.getX() + at.x(), center.getZ() + at.z()) == surface(at));
    }

    private static List<Point> corners(Rect rect) {
        return List.of(rect.middle(), new Point(rect.minX(), rect.minZ()), new Point(rect.maxX(), rect.minZ()), new Point(rect.minX(), rect.maxZ()), new Point(rect.maxX(), rect.maxZ()));
    }

    private List<Point> grid(Rect rect) {
        return spread(rect.minX(), rect.maxX()).boxed().flatMap(x -> spread(rect.minZ(), rect.maxZ()).mapToObj(z -> new Point(x, z))).toList();
    }

    private IntStream spread(int from, int to) {
        return IntStream.concat(IntStream.iterate(from, at -> at < to, at -> at + way.ground().sample()), IntStream.of(to));
    }

    private int median(Rect area) {
        int[] heights = grid(area).stream().mapToInt(this::surface).sorted().toArray();
        return heights[heights.length / 2];
    }

    private Optional<Spot> spot(Site site) {
        Shaft shaft = site.shaft;
        int bottom = center.getY() + portal.level();
        int rise = way.spiral().rise();
        int flights = Math.round((float) (median(placed(shaft, site.turns, way.ruin().level())) + 1 - bottom) / rise);
        int top = bottom + flights * rise;
        int floor = top - 1;
        if (flights < 1 || flights * rise > way.ground().deepest() || floor - site.lowest >= way.footings().deepest()) {
            return Optional.empty();
        }
        List<BlockPos> path = shaft.path.stream().map(at -> center.offset(at.x(), portal.level(), at.z())).toList();
        return starts(shaft.shift).map(start -> new Stairs(center.offset(shaft.middle.x(), portal.level(), shaft.middle.z()), top, start.landing, start.clockwise, portal.side(), path))
                .filter(stairs -> way.ruin().landings().stream().anyMatch(landing -> landing.turned(site.turns) == stairs.landingAfter(flights)))
                .findFirst().flatMap(stairs -> approach(site, floor).map(steps -> new Spot(stairs, site.turns, site.ruin, steps, fallen(site, floor), shaft.shift, site.slope, site.askew)));
    }

    private Optional<List<Step>> approach(Site site, int floor) {
        List<Step> steps = new ArrayList<>();
        if (way.approach().isPresent()) {
            Approach strip = way.approach().get();
            for (int x = strip.from(); x <= strip.to(); x++) {
                Optional<List<Step>> column = column(site, strip, x, floor + strip.height());
                if (column.isEmpty()) {
                    return Optional.empty();
                }
                steps.addAll(column.get());
            }
        }
        return Optional.of(steps);
    }

    private Optional<List<Step>> column(Site site, Approach strip, int x, int first) {
        List<Step> steps = new ArrayList<>();
        for (int row = 0; row < strip.rows(); row++) {
            Point at = placed(site.shaft, site.turns, x, strip.first() + row);
            int ground = surface(at) - 1;
            if (Math.abs(ground - first) <= row) {
                return Optional.of(steps);
            }
            if (!isInReach(new Rect(at.x(), at.z(), at.x(), at.z()))) {
                return Optional.empty();
            }
            boolean dug = ground > first;
            steps.add(new Step(new BlockPos(center.getX() + at.x(), dug ? first + row : first - row, center.getZ() + at.z()), dug));
        }
        return Optional.empty();
    }

    private List<Integer> fallen(Site site, int floor) {
        return way.fallen().stream().map(one -> {
            int ground = median(placed(site.shaft, site.turns, one.over())) - 1;
            return one.highest().map(highest -> Math.min(ground, floor + highest)).orElse(ground);
        }).toList();
    }

    private Stream<Start> starts(int shift) {
        Corner left = Corner.after(portal.side() + 1);
        Corner right = Corner.after(portal.side() + 2);
        int flatCorners = shift == 0 ? 2 : 3;
        return IntStream.range(0, flatCorners).boxed().flatMap(past -> Stream.of(
                new Start((shift < 0 ? left : right).turned(past), true),
                new Start((shift > 0 ? right : left).turned(-past), false)));
    }
}
