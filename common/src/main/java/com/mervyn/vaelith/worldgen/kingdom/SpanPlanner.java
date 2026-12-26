package com.mervyn.vaelith.worldgen.kingdom;

import com.mervyn.vaelith.worldgen.kingdom.KingdomGround.Kind;
import com.mervyn.vaelith.worldgen.kingdom.KingdomGround.Trait;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Lamp;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Lot;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Point;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Rect;
import com.mervyn.vaelith.worldgen.kingdom.KingdomPlanner.Template;
import com.mervyn.vaelith.worldgen.kingdom.WearSet.Part;
import com.mervyn.vaelith.worldgen.kingdom.WearSet.Placed;
import com.mervyn.vaelith.worldgen.kingdom.WearSet.Prop;
import com.mervyn.vaelith.worldgen.kingdom.WearSet.Span;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Mirror;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.ToDoubleFunction;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;

public final class SpanPlanner {

    private static final int[] DIRECTIONS = {CityBuilder.SOUTH, CityBuilder.EAST};
    private static final int UNDER_A_CROWN = 2;
    private static final int LEFT_BESIDE_FALLEN = 2;
    private static final long SPAN_SALT = 68;
    private static final long SHARE_SALT = 69;
    private static final long BREAK_SALT = 70;

    private record Gap(Point at, int turns, int wide, int far, int level) {

        private Rect rect() {
            return Rect.between(at, at.step(turns + 3, wide - 1).step(turns, far - 1));
        }
    }

    private final KingdomLayout layout;
    private final Set<Point> taken;
    private final List<Rect> closed;
    private final List<Rect> made = new ArrayList<>();
    private final List<Placed> placed = new ArrayList<>();

    private SpanPlanner(KingdomLayout layout, Set<Point> taken) {
        this.layout = layout;
        this.taken = taken;
        this.closed = Stream.concat(layout.fixtures().stream().map(KingdomLayout.Fixture::rect), layout.lamps().stream().map(Lamp::at).map(at -> new Rect(at.x(), at.z(), at.x(), at.z())))
                .map(rect -> rect.inflate(1)).toList();
    }

    public static List<Placed> plan(KingdomLayout layout, Map<ResourceLocation, Template> templates, List<Span> spans, Set<Point> taken) {
        SpanPlanner planner = new SpanPlanner(layout, taken);
        for (int i = 0; i < spans.size(); i++) {
            planner.add(spans.get(i), planner.sides(templates, spans.get(i).height()), i);
        }
        return planner.placed;
    }

    private Map<Point, Lot> sides(Map<ResourceLocation, Template> templates, int height) {
        Map<Point, Lot> sides = new HashMap<>();
        layout.lots().forEach(lot -> templates.get(lot.template()).solid().getOrDefault(height, Set.of()).forEach(at -> sides.put(lot.inWorld(at.x(), at.z()), lot)));
        return sides;
    }

    private void add(Span span, Map<Point, Lot> sides, int entry) {
        List<Gap> gaps = new ArrayList<>();
        Set<Point> rests = layout.lots().stream().flatMap(lot -> span.rests().getOrDefault(lot.template(), List.of()).stream().map(at -> lot.inWorld(at.x(), at.z()))).collect(Collectors.toSet());
        sides.forEach((side, lot) -> IntStream.of(DIRECTIONS).forEach(turns -> gap(span, sides, rests, side, lot, turns).ifPresent(gaps::add)));
        gaps.sort(Comparator.<Gap>comparingDouble(gap -> roll(SPAN_SALT + entry, gap.at, gap.turns)).thenComparingInt(gap -> gap.at.x()).thenComparingInt(gap -> gap.at.z()));
        for (Gap gap : gaps) {
            if (roll(SHARE_SALT + entry, gap.at, gap.turns) < span.share() && made.stream().noneMatch(gap.rect().inflate(span.apart())::intersects)) {
                made.add(gap.rect());
                placed.add(new Placed(new BlockPos(gap.at.x(), gap.level, gap.at.z()), gap.turns, layout.ground().quarter(gap.at.x(), gap.at.z()), cleared(gap, build(span, gap.far,
                        pos -> KingdomCavern.hash01(layout.cavern().seed() + BREAK_SALT + pos.getY(), gap.at.x() + pos.getX(), gap.at.z() + pos.getZ())))));
            }
        }
    }

    private Optional<Gap> gap(Span span, Map<Point, Lot> sides, Set<Point> rests, Point side, Lot lot, int turns) {
        Point first = side.step(turns, 1);
        int free = (int) IntStream.rangeClosed(0, span.to()).mapToObj(far -> first.step(turns, far)).takeWhile(at -> !sides.containsKey(at)).count();
        Lot other = sides.get(first.step(turns, free));
        if (taken.contains(first) || free < span.from() || free > span.to() || other == lot || other == null || other.level() != lot.level()) {
            return Optional.empty();
        }
        Gap gap = new Gap(first, turns, span.wide(), free, lot.level());
        boolean fits = IntStream.range(0, span.wide()).mapToObj(along -> first.step(turns + 3, along))
                .allMatch(at -> sides.get(at.step(turns, -1)) == lot && sides.get(at.step(turns, free)) == other && IntStream.range(0, free).mapToObj(far -> at.step(turns, far)).allMatch(under -> isOpen(span, under, sides)))
                && (span.rests().isEmpty() || rests.contains(side.step(turns + 3, span.wide() / 2)) && rests.contains(side.step(turns + 3, span.wide() / 2).step(turns, free + 1)))
                && (!span.overGardens() || layout.trees().stream().noneMatch(tree -> gap.rect().inflate(UNDER_A_CROWN).contains(tree.x(), tree.z())))
                && closed.stream().noneMatch(gap.rect()::intersects);
        return fits ? Optional.of(gap) : Optional.empty();
    }

    private boolean isOpen(Span span, Point at, Map<Point, Lot> sides) {
        Kind kind = layout.ground().kind(at.x(), at.z());
        return !sides.containsKey(at) && (kind.is(Trait.WALKABLE) || kind == Kind.BUILDING || span.overGardens() && kind == Kind.GARDEN) && kind != Kind.ALTAR;
    }

    public static Prop build(Span span, int free, ToDoubleFunction<BlockPos> roll) {
        int last = free - 1;
        Map<BlockPos, Part> whole = new LinkedHashMap<>();
        Map<BlockPos, Part> broken = new LinkedHashMap<>();
        for (int far = 0; far <= last; far++) {
            int fromEnd = Math.min(far, last - far);
            for (Part part : span.middle().get(far % span.middle().size())) {
                Part here = new Part(part.pos().offset(0, span.height(), far), part.block());
                whole.put(here.pos(), here);
                if (fromEnd < span.deadEnds() - 1 || fromEnd == span.deadEnds() - 1 && roll.applyAsDouble(here.pos()) >= span.ragged()) {
                    broken.put(here.pos(), here);
                }
            }
        }
        Stream.concat(raised(span.end(), span), mirrored(span.end(), span, last)).forEach(part -> {
            whole.put(part.pos(), part);
            broken.put(part.pos(), part);
        });
        raised(span.centre(), span).map(part -> new Part(part.pos().south(free / 2), part.block())).forEach(part -> whole.put(part.pos(), part));
        span.stubs().ifPresent(stubs -> {
            broken.clear();
            Stream.concat(raised(stubs.near(), span), mirrored(stubs.far(), span, last)).forEach(part -> broken.put(part.pos(), part));
        });
        List<Part> dead = new ArrayList<>(broken.values());
        dead.addAll(span.fallen());
        return new Prop(dead, List.copyOf(broken.values()), List.copyOf(whole.values()), Optional.empty());
    }

    private static Stream<Part> raised(List<Part> parts, Span span) {
        return parts.stream().map(part -> new Part(part.pos().above(span.height()), part.block()));
    }

    private static Stream<Part> mirrored(List<Part> parts, Span span, int last) {
        return raised(parts, span).map(part -> new Part(new BlockPos(part.pos().getX(), part.pos().getY(), last - part.pos().getZ()), part.block().mirror(Mirror.LEFT_RIGHT)));
    }

    private Prop cleared(Gap gap, Prop prop) {
        List<Part> dead = prop.dead().stream().filter(part -> part.pos().getY() > 1 || leavesAWay(gap.at.step(gap.turns + 3, part.pos().getX()).step(gap.turns, part.pos().getZ()), gap.turns)).toList();
        return new Prop(dead, prop.revived(), prop.rebuilt(), Optional.empty());
    }

    private boolean leavesAWay(Point fallen, int turns) {
        return IntStream.rangeClosed(-1, 1).mapToObj(along -> fallen.step(turns + 3, along)).flatMap(at -> IntStream.rangeClosed(0, LEFT_BESIDE_FALLEN).mapToObj(far -> at.step(turns, far)))
                .allMatch(at -> layout.ground().walkable(at.x(), at.z()) && !taken.contains(at));
    }

    private double roll(long salt, Point at, int turns) {
        return KingdomCavern.hash01(layout.cavern().seed() + salt + turns, at.x(), at.z());
    }
}
