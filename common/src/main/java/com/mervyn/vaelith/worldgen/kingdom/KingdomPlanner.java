package com.mervyn.vaelith.worldgen.kingdom;

import com.mervyn.vaelith.worldgen.kingdom.Dressing.Look;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Lot;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Point;
import com.mervyn.vaelith.worldgen.kingdom.WearSet.Part;
import com.mervyn.vaelith.worldgen.kingdom.WearSet.Placed;
import com.mervyn.vaelith.worldgen.kingdom.WearSet.Prop;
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
import java.util.stream.Collectors;
import java.util.stream.Stream;

public final class KingdomPlanner {

    public static final int MAX_EXTENT = 124;
    private static final int DRAWN_PLANS = 8;
    private static final int KNEE = 1;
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
                return layout.map(plan -> plan.turned(random.nextInt(4)));
            }
        }
        return Optional.empty();
    }

    public static List<Placed> furnish(KingdomLayout layout, Map<ResourceLocation, Template> templates, WearSet wear, List<Map<Lot, Look>> looks) {
        List<Placed> placed = new ArrayList<>(rubble(layout, wear, looks));
        placed.addAll(SpanPlanner.plan(layout, templates, wear.spans()));
        wear.yards().ifPresent(yards -> placed.addAll(YardPlanner.plan(layout, yards, ground(placed))));
        KingdomWear.plan(layout, wear.choices(), ground(placed)).sites()
                .forEach(site -> placed.add(new Placed(new BlockPos(site.at().x(), site.level(), site.at().z()), site.turns(), site.district(), wear.prop(site))));
        placed.addAll(KingdomWear.planSpots(layout, wear.sites(), ground(placed)));
        return placed;
    }

    private static Set<Point> ground(List<Placed> placed) {
        return placed.stream().flatMap(one -> one.ground().stream()).collect(Collectors.toSet());
    }

    private static List<Placed> rubble(KingdomLayout layout, WearSet wear, List<Map<Lot, Look>> looks) {
        List<Placed> placed = new ArrayList<>();
        Stream.concat(Stream.of(layout.landmark()), layout.lots().stream()).forEach(lot -> looks.stream().filter(chosen -> chosen.containsKey(lot))
                .flatMap(chosen -> chosen.get(lot).rubble().stream()).forEach(heap -> {
                    Point at = lot.inWorld(heap.at().x(), heap.at().z());
                    clipped(layout.ground(), lot, new Placed(new BlockPos(at.x(), lot.level(), at.z()), lot.turns(), lot.district(), wear.rubble().get(heap.prop()))).ifPresent(placed::add);
                }));
        return placed;
    }

    private static Optional<Placed> clipped(KingdomGround ground, Lot lot, Placed heap) {
        Prop prop = heap.prop();
        List<Part> dead = prop.dead().stream().filter(part -> {
            BlockPos at = heap.at().offset(part.pos().rotate(KingdomStructure.rotation(heap.turns())));
            return lot.rect().contains(at.getX(), at.getZ()) || ground.walkable(at.getX(), at.getZ()) && ground.level(at.getX(), at.getZ()) == lot.level();
        }).toList();
        return dead.isEmpty() ? Optional.empty() : Optional.of(new Placed(heap.at(), heap.turns(), heap.district(), new Prop(dead, prop.revived(), prop.rebuilt(), prop.paving(), prop.glows(), prop.joins())));
    }
}
