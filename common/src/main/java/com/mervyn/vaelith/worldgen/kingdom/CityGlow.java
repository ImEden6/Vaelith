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

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.stream.IntStream;
import java.util.stream.Stream;

public final class CityGlow {

    private static final Set<Kind> YARDS = EnumSet.of(Kind.GARDEN, Kind.GRAVE);
    private static final long POOL_SALT = 49;
    private static final long FILL_SALT = 50;

    private final KingdomLayout layout;
    private final KingdomGround ground;
    private final long seed;
    private final List<Glow> glows = new ArrayList<>();

    private CityGlow(KingdomLayout layout) {
        this.layout = layout;
        this.ground = layout.ground();
        this.seed = layout.cavern().seed();
    }

    public static List<Glow> plan(KingdomLayout layout, GlowSet settings) {
        CityGlow city = new CityGlow(layout);
        settings.upperWalls().forEach(city::upperWalls);
        settings.yards().forEach(city::yards);
        settings.streetFill().ifPresent(city::streetFill);
        settings.lampPools().ifPresent(city::lampPools);
        return List.copyOf(city.glows);
    }

    private void upperWalls(UpperWalls row) {
        List<Point> hung = new ArrayList<>();
        layout.lots().stream().filter(lot -> !isCourt(lot)).forEach(lot -> upperWalls(row, lot.rect(), lot.level(), hung));
        layout.walls().forEach(wall -> upperWalls(row, wall.rect(), wall.level(), hung));
    }

    private void upperWalls(UpperWalls row, Rect rect, int level, List<Point> hung) {
        for (int side = 0; side < 4; side++) {
            Rect front = CityBuilder.shifted(CityBuilder.edge(rect, side), side, row.out());
            int length = CityBuilder.length(front, side);
            int many = Math.max(1, Math.round((float) length / row.apart()));
            for (int i = 0; i < many; i++) {
                int along = CityBuilder.start(front, side) + (2 * i + 1) * length / (2 * many);
                Point at = CityBuilder.part(front, side, along, along).middle();
                if (isOpen(at) && hung.stream().noneMatch(other -> CityBuilder.reach(other, at) <= row.apart() / 2)) {
                    hung.add(at);
                    dead(at, Math.max(level, ground.level(at.x(), at.z())) + row.height(), row.height());
                }
            }
        }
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
            IntStream.range(0, 4).filter(side -> IntStream.rangeClosed(1, 2).mapToObj(far -> lamp.at().step(side, far))
                            .allMatch(at -> ground.walkable(at.x(), at.z()) && ground.level(at.x(), at.z()) == ground.level(lamp.at().x(), lamp.at().z())))
                    .mapToObj(side -> lamp.at().step(side, 1)).min(Comparator.comparingDouble(at -> KingdomCavern.hash01(seed + POOL_SALT, at.x(), at.z())))
                    .ifPresent(at -> glows.add(new Glow(new BlockPos(at.x(), ground.level(at.x(), at.z()) + 1, at.z()), pools.dead(), pools.revived(), pools.rebuilt())));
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
