package com.mervyn.vaelith.worldgen.kingdom;

import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Point;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Portal;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Rect;
import com.mervyn.vaelith.worldgen.kingdom.WayUp.Approach;
import com.mervyn.vaelith.worldgen.kingdom.WayUp.Corner;
import com.mervyn.vaelith.worldgen.kingdom.WayUp.Fallen;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.util.Mth;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.IntSummaryStatistics;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.IntPredicate;
import java.util.function.IntUnaryOperator;
import java.util.function.ToIntFunction;
import java.util.stream.Collectors;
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
            return passage.get(0);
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

    public record Spot(Stairs stairs, int turns, Rect ruin, List<Step> approach, List<Integer> fallen, Optional<Integer> surface, int shift, int slope, int askew) {

        public int floor() {
            return stairs.top - 1;
        }
    }

    private record Shaft(int shift, Point middle, Rect walls, Optional<Rect> passage, List<Point> path) {
    }

    private record Start(Corner landing, boolean clockwise) {
    }

    private record Site(Shaft shaft, int turns, Rect ruin, int over, int askew, int slope) {

        private boolean isPerfect() {
            return over == 0 && askew == 0;
        }
    }

    private record Found(Site site, Stairs stairs, List<Step> approach, Optional<Integer> surface) {
    }

    private final WayUp way;
    private final Vec3i size;
    private final KingdomCavern cavern;
    private final Portal portal;
    private final BlockPos center;
    private final Land land;
    private final Map<Point, Integer> surfaces = new HashMap<>();
    private final Map<Point, Integer> beds = new HashMap<>();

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
        int near = way.shift().near().orElse(way.shift().farthest());
        return nearby(shafts(shift -> Math.abs(shift) <= near).toList())
                .or(() -> shafts(shift -> Math.abs(shift) > near).flatMap(shaft -> best(List.of(shaft)).stream()).findFirst()).map(this::spot);
    }

    private Stream<Shaft> shafts(IntPredicate wanted) {
        return shifts().filter(wanted).mapToObj(this::shaft).filter(this::isInRock);
    }

    private Optional<Found> nearby(List<Shaft> shafts) {
        Map<Boolean, List<Shaft>> onLand = shafts.stream().collect(Collectors.partitioningBy(shaft -> surface(shaft.middle) > land.seaLevel()));
        Optional<Found> dry = best(onLand.get(true));
        if (dry.filter(found -> found.site.over == 0).isPresent()) {
            return dry;
        }
        return Stream.concat(dry.stream(), best(onLand.get(false)).stream()).min(Comparator.comparing(Found::site, BEST));
    }

    private Optional<Found> best(List<Shaft> shafts) {
        List<Site> rough = new ArrayList<>();
        for (Shaft shaft : shafts) {
            List<Site> here = IntStream.range(0, 4).mapToObj(turn -> turn + portal.side() & 3).flatMap(turns -> site(shaft, turns, corners(around(ruin(shaft, turns)))).stream()).toList();
            Optional<Found> perfect = here.stream().filter(Site::isPerfect).flatMap(site -> look(site).stream()).filter(found -> found.site.isPerfect()).findFirst();
            if (perfect.isPresent()) {
                return perfect;
            }
            rough.addAll(here);
        }
        return rough.stream().sorted(BEST).flatMap(site -> look(site).stream()).limit(CLOSER_LOOKS).min(Comparator.comparing(Found::site, BEST));
    }

    private Optional<Found> look(Site site) {
        if (corners(around(site.ruin)).stream().anyMatch(at -> isPond(at) || isTooDeep(at))) {
            return Optional.empty();
        }
        return site(site.shaft, site.turns, grid(site.ruin)).flatMap(this::found);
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

    private Optional<Site> site(Shaft shaft, int turns, List<Point> samples) {
        Rect ruin = ruin(shaft, turns);
        if (!isInReach(ruin)) {
            return Optional.empty();
        }
        IntSummaryStatistics heights = samples.stream().mapToInt(this::surface).summaryStatistics();
        Rect sampled = around(ruin);
        int slope = heights.getMax() - heights.getMin();
        if (slope > way.ground().steepest()) {
            return Optional.empty();
        }
        double[] falls = IntStream.range(0, 4).mapToDouble(side -> average(samples, CityBuilder.edge(sampled, side + 2 & 3)) - average(samples, CityBuilder.edge(sampled, side))).toArray();
        int askew = (int) Math.round(Arrays.stream(falls).max().orElseThrow() - falls[way.ruin().falls().get2DDataValue() + turns & 3]);
        return Optional.of(new Site(shaft, turns, ruin, Math.max(0, slope - way.ground().slope()), askew, slope));
    }

    private double average(List<Point> samples, Rect edge) {
        return samples.stream().filter(at -> edge.contains(at.x(), at.z())).mapToInt(this::surface).average().orElseThrow();
    }

    private int surface(Point at) {
        return surfaces.computeIfAbsent(at, point -> land.surface(center.getX() + at.x(), center.getZ() + at.z()));
    }

    private int bed(Point at) {
        return beds.computeIfAbsent(at, point -> land.bed(center.getX() + at.x(), center.getZ() + at.z()));
    }

    private int depth(Point at) {
        return surface(at) > land.seaLevel() ? 0 : surface(at) - bed(at);
    }

    private int ground(Point at) {
        return surface(at) - depth(at) - 1;
    }

    private boolean isTooDeep(Point at) {
        return depth(at) > way.footings().deepestInWater();
    }

    private boolean isPond(Point at) {
        return surface(at) > land.seaLevel() && surface(at) > bed(at);
    }

    private static List<Point> corners(Rect rect) {
        return List.of(rect.middle(), new Point(rect.minX(), rect.minZ()), new Point(rect.maxX(), rect.minZ()), new Point(rect.minX(), rect.maxZ()), new Point(rect.maxX(), rect.maxZ()));
    }

    private Rect around(Rect rect) {
        int apart = way.ground().sample();
        IntUnaryOperator nearest = at -> Math.round((float) at / apart) * apart;
        return new Rect(nearest.applyAsInt(rect.minX()), nearest.applyAsInt(rect.minZ()), nearest.applyAsInt(rect.maxX()), nearest.applyAsInt(rect.maxZ()));
    }

    private List<Point> grid(Rect rect) {
        int apart = way.ground().sample();
        if (Math.min(rect.sizeX(), rect.sizeZ()) < apart) {
            return rect.cells().toList();
        }
        return around(rect).cells().filter(at -> at.x() % apart == 0 && at.z() % apart == 0).toList();
    }

    private int median(Rect area, ToIntFunction<Point> height) {
        int[] heights = grid(area).stream().mapToInt(height).sorted().toArray();
        return heights[heights.length / 2];
    }

    private Optional<Found> found(Site site) {
        Shaft shaft = site.shaft;
        List<Point> samples = grid(site.ruin);
        Optional<Integer> surface = waterOver(samples.stream());
        int bottom = center.getY() + portal.level();
        int rise = way.spiral().rise();
        int stepUp = median(placed(shaft, site.turns, way.ruin().level()), this::surface) + 1 - bottom;
        int flights = surface.map(water -> Mth.positiveCeilDiv(Math.max(stepUp, water + 2 - bottom), rise))
                .orElseGet(() -> Math.max(Math.round((float) stepUp / rise), Mth.positiveCeilDiv(land.seaLevel() + way.ground().aboveSea() - bottom, rise)));
        int top = bottom + flights * rise;
        int floor = top - 1;
        if (flights < 1 || top - bottom > way.ground().deepest() || samples.stream().anyMatch(surface.isPresent() ? this::isTooDeep : at -> floor - ground(at) > way.footings().deepest())) {
            return Optional.empty();
        }
        List<BlockPos> path = shaft.path.stream().map(at -> center.offset(at.x(), portal.level(), at.z())).toList();
        return starts(shaft.shift).map(start -> new Stairs(center.offset(shaft.middle.x(), portal.level(), shaft.middle.z()), top, start.landing, start.clockwise, portal.side(), path))
                .filter(stairs -> way.ruin().landings().stream().anyMatch(landing -> landing.turned(site.turns) == stairs.landingAfter(flights)))
                .findFirst().flatMap(stairs -> approach(site, floor).map(steps -> new Found(site, stairs, steps, waterOver(Stream.concat(samples.stream(), steps.stream().map(step -> new Point(step.at.getX() - center.getX(), step.at.getZ() - center.getZ())))))));
    }

    private Spot spot(Found found) {
        Site site = found.site;
        List<Integer> fallen = way.fallen().stream().map(one -> lies(found, one)).toList();
        return new Spot(found.stairs, site.turns, site.ruin, found.approach, fallen, found.surface, site.shaft.shift, site.slope, site.askew);
    }

    private Optional<Integer> waterOver(Stream<Point> samples) {
        return samples.filter(at -> depth(at) > 0).map(at -> surface(at) - 1).max(Comparator.naturalOrder());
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
            int ground = ground(at);
            if (Math.abs(ground - first) <= row || depth(at) > 0 && first - row < surface(at) - 1 - strip.underWater()) {
                return Optional.of(steps);
            }
            if (isTooDeep(at) || !isInReach(new Rect(at.x(), at.z(), at.x(), at.z()))) {
                return Optional.empty();
            }
            boolean dug = ground > first;
            steps.add(new Step(new BlockPos(center.getX() + at.x(), dug ? first + row : first - row, center.getZ() + at.z()), dug));
        }
        return Optional.empty();
    }

    private int lies(Found found, Fallen one) {
        Rect over = placed(found.site.shaft, found.site.turns, one.over());
        int bed = median(over, this::ground);
        int ground = found.surface.filter(water -> over.sizeX() * over.sizeZ() == 1).flatMap(water -> way.footings().inWater().stream()
                .filter(piers -> piers.at().contains(new Point(one.over().minX(), one.over().minZ())) && bed <= water + piers.top()).findFirst().map(piers -> water + piers.top() + 1)).orElse(bed);
        return one.highest().map(highest -> Math.min(ground, found.stairs.top - 1 + highest)).orElse(ground);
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
