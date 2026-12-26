package com.mervyn.vaelith.worldgen.kingdom;

import com.mervyn.vaelith.worldgen.kingdom.GlowSet.LampPools;
import com.mervyn.vaelith.worldgen.kingdom.GlowSet.StreetFill;
import com.mervyn.vaelith.worldgen.kingdom.GlowSet.UpperWalls;
import com.mervyn.vaelith.worldgen.kingdom.GlowSet.Yard;
import com.mervyn.vaelith.worldgen.kingdom.KingdomGround.Kind;
import com.mervyn.vaelith.worldgen.kingdom.KingdomGround.Trait;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Fixture;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Lamp;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Lot;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Point;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Rect;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.LightBlock;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.function.ToIntFunction;
import java.util.stream.IntStream;
import java.util.stream.Stream;

public final class CityGlow {

    private static final Set<Kind> YARDS = EnumSet.of(Kind.GARDEN, Kind.GRAVE);
    private static final int FAINTEST = 3;
    private static final long POOL_SALT = 49;
    private static final long FILL_SALT = 50;

    private final KingdomLayout layout;
    private final KingdomGround ground;
    private final GlowSet settings;
    private final ToIntFunction<ResourceLocation> heights;
    private final List<Point> burning;
    private final long seed;
    private final List<Glow> glows = new ArrayList<>();

    private CityGlow(KingdomLayout layout, GlowSet settings, ToIntFunction<ResourceLocation> heights) {
        this.layout = layout;
        this.ground = layout.ground();
        this.settings = settings;
        this.heights = heights;
        this.burning = layout.lamps().stream().filter(Lamp::lit).map(Lamp::at).toList();
        this.seed = layout.cavern().seed();
    }

    public static List<Glow> plan(KingdomLayout layout, GlowSet settings, ToIntFunction<ResourceLocation> heights) {
        CityGlow city = new CityGlow(layout, settings, heights);
        settings.upperWalls().forEach(city::upperWalls);
        settings.yards().forEach(city::yards);
        settings.streetFill().ifPresent(city::streetFill);
        settings.lampPools().ifPresent(city::lampPools);
        return List.copyOf(city.glows);
    }

    private void upperWalls(UpperWalls row) {
        List<Point> hung = new ArrayList<>();
        layout.lots().stream().filter(lot -> !isCourt(lot)).forEach(lot -> upperWalls(row, lot.rect(), lot.level(), heights.applyAsInt(lot.template()), hung));
        layout.walls().forEach(wall -> upperWalls(row, wall.rect(), wall.level(), wall.height(), hung));
    }

    private void upperWalls(UpperWalls row, Rect rect, int level, int high, List<Point> hung) {
        if (row.level().isPresent() && row.height() >= high) {
            return;
        }
        for (int side = 0; side < 4; side++) {
            Rect front = CityBuilder.shifted(CityBuilder.edge(rect, side), side, row.out());
            int length = CityBuilder.length(front, side);
            int many = Math.max(1, Math.round((float) length / row.apart()));
            for (int i = 0; i < many; i++) {
                int along = CityBuilder.start(front, side) + (2 * i + 1) * length / (2 * many);
                Point at = CityBuilder.part(front, side, along, along).middle();
                if (isOpen(at) && hung.stream().noneMatch(other -> CityBuilder.reach(other, at) <= row.apart() / 2)) {
                    hung.add(at);
                    int y = Math.max(level, ground.level(at.x(), at.z())) + row.height();
                    int most = row.level().map(bright -> toTheGround(at, y, bright)).orElse(Math.min(row.height(), LightBlock.MAX_LEVEL));
                    int bright = Math.min(most, row.level().orElse(most) - faded(at));
                    if (bright >= FAINTEST) {
                        dead(at, y, bright);
                    }
                }
            }
        }
    }

    private int faded(Point at) {
        return settings.fade().map(fade -> fade.at(burning.stream().mapToInt(lamp -> CityBuilder.walk(lamp, at)).min().orElse(Integer.MAX_VALUE))).orElse(0);
    }

    private int toTheGround(Point at, int y, int most) {
        return toTheGround(ground, at, y, most);
    }

    static int toTheGround(KingdomGround ground, Point at, int y, int most) {
        return around(at, most).filter(near -> ground.walkable(near.x(), near.z()) || YARDS.contains(ground.kind(near.x(), near.z())))
                .mapToInt(near -> CityBuilder.walk(near, at) + Math.abs(ground.level(near.x(), near.z()) - y)).min().orElse(most);
    }

    static Stream<Point> beside(Point at) {
        return IntStream.range(0, 4).mapToObj(side -> at.step(side, 1));
    }

    static Stream<Point> around(Point at, int reach) {
        return Rect.between(at, at).inflate(reach).cells();
    }

    private void yards(Yard yard) {
        CityBuilder.each(ground.area(), (x, z) -> {
            if (YARDS.contains(ground.kind(x, z)) && Math.floorMod(x, yard.apart()) == 0 && Math.floorMod(z, yard.apart()) == 0) {
                dead(new Point(x, z), ground.level(x, z) + yard.height(), yard.height());
            }
        });
    }

    private void streetFill(StreetFill fill) {
        StreetSteps steps = new StreetSteps(ground);
        Stream.of(layout.lamps().stream().filter(Lamp::lit).map(Lamp::at), layout.fixtures().stream().filter(Fixture::lit).map(Fixture::rect).map(Rect::middle),
                layout.lots().stream().filter(this::isCourt).map(Lot::rect).map(Rect::middle)).flatMap(lights -> lights).forEach(steps::startAt);
        List<Point> spots = new ArrayList<>();
        CityBuilder.each(ground.area(), (x, z) -> {
            if (steps.at(x, z) == fill.steps()) {
                spots.add(new Point(x, z));
            }
        });
        spots.sort(Comparator.comparingDouble(at -> KingdomCavern.hash01(seed + FILL_SALT, at.x(), at.z())));
        List<Point> hung = new ArrayList<>();
        spots.stream().filter(at -> hung.stream().noneMatch(other -> CityBuilder.walk(other, at) < fill.apart())).forEach(at -> {
            hung.add(at);
            dead(at, ground.level(at.x(), at.z()) + fill.height(), fill.level());
        });
    }

    private void lampPools(LampPools pools) {
        for (Lamp lamp : layout.lamps()) {
            List<Point> sides = IntStream.range(0, 4).filter(side -> IntStream.rangeClosed(1, 2).mapToObj(far -> lamp.at().step(side, far))
                            .allMatch(at -> ground.walkable(at.x(), at.z()) && ground.level(at.x(), at.z()) == ground.level(lamp.at().x(), lamp.at().z())))
                    .mapToObj(side -> lamp.at().step(side, 1)).sorted(Comparator.comparingDouble(at -> KingdomCavern.hash01(seed + POOL_SALT, at.x(), at.z()))).toList();
            for (int i = 0; i < sides.size(); i++) {
                Point at = sides.get(i);
                boolean mended = i < pools.sides();
                Glow glow = new Glow(new BlockPos(at.x(), ground.level(at.x(), at.z()) + 1, at.z()), lamp.lit() && i < pools.deadSides() ? pools.dead() : 0, mended ? pools.revived() : 0, mended ? pools.rebuilt() : 0);
                if (glow.dead() + glow.revived() + glow.rebuilt() > 0) {
                    glows.add(glow);
                }
            }
        }
    }

    private void dead(Point at, int y, int level) {
        glows.add(new Glow(new BlockPos(at.x(), y, at.z()), level, 0, 0));
    }

    private boolean isCourt(Lot lot) {
        return ground.kind(lot.rect().minX(), lot.rect().minZ()) == Kind.ALTAR;
    }

    private boolean isOpen(Point at) {
        Kind kind = ground.kind(at.x(), at.z());
        return kind != Kind.ROCK && !kind.is(Trait.SOLID);
    }
}
