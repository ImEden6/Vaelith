package com.mervyn.vaelith.worldgen.kingdom;

import com.mervyn.vaelith.worldgen.kingdom.Dressing.Look;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Lot;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Point;
import com.mervyn.vaelith.worldgen.kingdom.WearSet.Part;
import com.mervyn.vaelith.worldgen.kingdom.WearSet.Placed;
import com.mervyn.vaelith.worldgen.kingdom.WearSet.Prop;
import com.google.common.collect.Sets;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.XoroshiroRandomSource;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;

public final class KingdomPlanner {

    public static final int MAX_EXTENT = 124;
    private static final int DRAWN_PLANS = 8;
    private static final int KNEE = 1;
    private static final int LEFT_BESIDE_RUBBLE = 2;
    private static final long RUBBLE_SALT = 62;
    private static final Set<String> EMPTY = Set.of("minecraft:air", "minecraft:cave_air", "minecraft:structure_void");

    public record Template(int sizeX, int sizeY, int sizeZ, List<Point> blocked, Map<Integer, Set<Point>> solid) {

        public Template(int sizeX, int sizeY, int sizeZ, List<Point> blocked) {
            this(sizeX, sizeY, sizeZ, blocked, Map.of());
        }

        public static Template of(Vec3i size) {
            return new Template(size.getX(), size.getY(), size.getZ(), List.of());
        }

        public static Template of(CompoundTag saved) {
            return of(saved, Set.of());
        }

        public static Template of(CompoundTag saved, Set<Integer> heights) {
            ListTag size = saved.getList("size", Tag.TAG_INT);
            ListTag states = saved.getList("palette", Tag.TAG_COMPOUND);
            List<Point> blocked = new ArrayList<>();
            Map<Integer, Set<Point>> solid = new HashMap<>();
            for (Tag entry : saved.getList("blocks", Tag.TAG_COMPOUND)) {
                CompoundTag block = (CompoundTag) entry;
                ListTag at = block.getList("pos", Tag.TAG_INT);
                if (EMPTY.contains(states.getCompound(block.getInt("state")).getString("Name"))) {
                    continue;
                }
                if (at.getInt(1) == KNEE) {
                    blocked.add(new Point(at.getInt(0), at.getInt(2)));
                }
                if (heights.contains(at.getInt(1))) {
                    solid.computeIfAbsent(at.getInt(1), height -> new HashSet<>()).add(new Point(at.getInt(0), at.getInt(2)));
                }
            }
            return new Template(size.getInt(0), size.getInt(1), size.getInt(2), List.copyOf(blocked), solid);
        }
    }

    private KingdomPlanner() {
    }

    public static Optional<KingdomLayout> plan(CitySettings city, Map<ResourceLocation, Template> templates, long seed) {
        RandomSource random = new XoroshiroRandomSource(seed);
        for (int i = 0; i < DRAWN_PLANS; i++) {
            CityBuilder builder = switch (city.layout()) {
                case BastionConfig bastion -> new BastionPlanner(city, bastion, templates, random);
                case TerracesConfig terraces -> new TerracesPlanner(city, terraces, templates, random);
            };
            Optional<KingdomLayout> layout = builder.layout();
            if (layout.isPresent()) {
                return layout.map(plan -> plan.turned(random.nextInt(4))).map(plan -> plan.withLots(HouseStyles.paint(plan.lots(), city)));
            }
        }
        return Optional.empty();
    }

    public static List<Placed> furnish(KingdomLayout layout, Map<ResourceLocation, Template> templates, WearSet wear, List<Map<Lot, Look>> looks) {
        Set<Point> doors = wear.rubble().isEmpty() && wear.sites().isEmpty() ? Set.of() : SpotPlanner.beforeDoors(layout);
        List<Placed> placed = new ArrayList<>(rubble(layout, doors, wear, looks));
        Set<Point> kept = Stream.concat(doors.stream(), placed.stream().flatMap(heap -> heap.ground().stream().flatMap(at -> past(at, heap.turns())))
                .filter(at -> layout.lots().stream().noneMatch(lot -> lot.rect().contains(at.x(), at.z())))).collect(Collectors.toSet());
        placed.addAll(SpanPlanner.plan(layout, templates, wear.spans(), Sets.union(kept, ground(placed))));
        wear.yards().ifPresent(yards -> placed.addAll(YardPlanner.plan(layout, yards, wear.trees(), Sets.union(kept, ground(placed)))));
        KingdomWear.plan(layout, wear.choices(), Sets.union(kept, ground(placed))).sites()
                .forEach(site -> placed.add(new Placed(new BlockPos(site.at().x(), site.level(), site.at().z()), site.turns(), site.district(), wear.prop(site))));
        placed.addAll(SpotPlanner.plan(layout, templates, wear.sites(), kept, placed));
        return placed;
    }

    private static Set<Point> ground(List<Placed> placed) {
        return placed.stream().flatMap(one -> one.ground().stream()).collect(Collectors.toSet());
    }

    private static List<Placed> rubble(KingdomLayout layout, Set<Point> doors, WearSet wear, List<Map<Lot, Look>> looks) {
        List<Placed> placed = new ArrayList<>();
        Set<Point> under = new HashSet<>();
        Stream.concat(Stream.of(layout.landmark()), layout.lots().stream()).forEach(lot -> looks.stream().filter(chosen -> chosen.containsKey(lot))
                .flatMap(chosen -> chosen.get(lot).rubble().stream()).forEach(heap -> {
                    Point at = lot.inWorld(heap.at().x(), heap.at().z());
                    List<Prop> heaps = wear.rubble().get(heap.prop());
                    Prop prop = heaps.get((int) (KingdomCavern.hash01(layout.cavern().seed() + RUBBLE_SALT, at.x(), at.z()) * heaps.size()));
                    clipped(layout.ground(), doors, under, lot, new Placed(new BlockPos(at.x(), lot.level(), at.z()), lot.turns(), lot.district(), prop)).ifPresent(one -> {
                        placed.add(one);
                        under.addAll(one.ground());
                    });
                }));
        return placed;
    }

    private static Optional<Placed> clipped(KingdomGround ground, Set<Point> doors, Set<Point> under, Lot lot, Placed heap) {
        if (under.contains(new Point(heap.at().getX(), heap.at().getZ()))) {
            return Optional.empty();
        }
        Prop prop = heap.prop();
        Predicate<Part> stays = part -> {
            BlockPos at = heap.at().offset(part.pos().rotate(KingdomStructure.rotation(heap.turns())));
            Point here = new Point(at.getX(), at.getZ());
            List<Point> around = Stream.concat(Stream.of(here), past(here, heap.turns())).toList();
            return !doors.contains(here) && around.stream().noneMatch(under::contains) && (lot.rect().contains(here.x(), here.z())
                    || isBefore(lot, here) && !KingdomWear.KEPT_CLEAR.contains(ground.kind(here.x(), here.z())) && around.stream().allMatch(next -> ground.walkable(next.x(), next.z()) && ground.level(next.x(), next.z()) == lot.level()));
        };
        List<Part> dead = sunk(prop.dead(), stays);
        return dead.isEmpty() ? Optional.empty() : Optional.of(new Placed(heap.at(), heap.turns(), heap.district(),
                new Prop(dead, sunk(prop.revived(), stays), prop.rebuilt(), prop.paving(), prop.glows(), prop.joins())));
    }

    private static boolean isBefore(Lot lot, Point at) {
        return (lot.turns() & 1) == 0 ? at.x() >= lot.rect().minX() && at.x() <= lot.rect().maxX() : at.z() >= lot.rect().minZ() && at.z() <= lot.rect().maxZ();
    }

    private static Stream<Point> past(Point rubble, int turns) {
        return IntStream.rangeClosed(1, LEFT_BESIDE_RUBBLE).boxed().flatMap(far -> IntStream.rangeClosed(-LEFT_BESIDE_RUBBLE, LEFT_BESIDE_RUBBLE).mapToObj(along -> rubble.step(turns, far).step(turns + 1, along)));
    }

    private static List<Part> sunk(List<Part> heap, Predicate<Part> stays) {
        Set<Point> cut = heap.stream().filter(stays.negate()).map(KingdomPlanner::column).collect(Collectors.toSet());
        Map<Point, Integer> heights = heap.stream().collect(Collectors.toMap(KingdomPlanner::column, part -> part.pos().getY() + 1, Math::max));
        Map<Point, Integer> down = new HashMap<>();
        heights.forEach((at, height) -> down.put(at, Math.max(0, height - cut.stream().mapToInt(edge -> CityBuilder.walk(at, edge)).min().orElse(height))));
        Set<Point> lying = heap.stream().filter(part -> part.block().blocksMotion()).map(KingdomPlanner::column).filter(at -> !cut.contains(at)).collect(Collectors.toSet());
        Set<Point> joined = lying.stream().filter(at -> at.z() == 0).collect(Collectors.toSet());
        for (List<Point> next = List.copyOf(joined); !next.isEmpty(); ) {
            next = next.stream().flatMap(at -> IntStream.range(0, 4).mapToObj(side -> at.step(side, 1))).filter(at -> lying.contains(at) && joined.add(at)).toList();
        }
        return heap.stream().filter(part -> !cut.contains(column(part)) && part.pos().getY() >= down.get(column(part)) && (joined.contains(column(part)) || !lying.contains(column(part))))
                .map(part -> new Part(part.pos().below(down.get(column(part))), part.block())).toList();
    }

    private static Point column(Part part) {
        return new Point(part.pos().getX(), part.pos().getZ());
    }
}
