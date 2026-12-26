package com.mervyn.vaelith.worldgen.kingdom;

import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Lamp;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Point;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

final class StreetLamps {

    private static final int SAME_SIDE = 3;
    private static final long LAMP_SALT = 44;

    private final CitySettings.Spaced spacing;
    private final long seed;
    private final StreetSteps steps;
    private final Set<Lamp> burning = new HashSet<>();

    private StreetLamps(KingdomGround ground, List<Point> lights, CitySettings.Spaced spacing, long seed) {
        this.spacing = spacing;
        this.seed = seed;
        this.steps = new StreetSteps(ground);
        lights.forEach(steps::startAt);
    }

    static List<Lamp> thinned(KingdomGround ground, List<Lamp> lamps, List<Point> lights, CitySettings.Spaced spacing, long seed) {
        return new StreetLamps(ground, lights, spacing, seed).thinned(lamps);
    }

    private List<Lamp> thinned(List<Lamp> lamps) {
        List<Lamp> avenue = lamps.stream().filter(lamp -> Math.abs(lamp.at().x()) <= spacing.avenueReach()).toList();
        List<Integer> rows = avenue.stream().map(lamp -> lamp.at().z()).distinct().sorted().toList();
        avenue.stream().filter(lamp -> lamp.at().x() > 0 == (rows.indexOf(lamp.at().z()) % 2 == 0)).sorted(Comparator.comparingInt(lamp -> lamp.at().z()))
                .filter(this::isFarEnough).forEach(this::burn);
        List<Lamp> left = new ArrayList<>(lamps);
        left.removeAll(avenue);
        for (Optional<Lamp> next = next(left); next.isPresent(); next = next(left)) {
            burn(next.get());
        }
        return lamps.stream().map(lamp -> new Lamp(lamp.at(), lamp.turns(), burning.contains(lamp))).toList();
    }

    private Optional<Lamp> next(List<Lamp> left) {
        left.removeIf(lamp -> !isFarEnough(lamp));
        return left.stream().min(Comparator.comparingInt(this::offTheMark).thenComparingDouble(lamp -> KingdomCavern.hash01(seed + LAMP_SALT, lamp.at().x(), lamp.at().z())));
    }

    private boolean isFarEnough(Lamp lamp) {
        return steps.beside(lamp.at()) >= spacing.least();
    }

    private int offTheMark(Lamp lamp) {
        boolean sameSide = burning.stream().min(Comparator.comparingInt(other -> CityBuilder.walk(other.at(), lamp.at()))).filter(other -> other.turns() == lamp.turns()).isPresent();
        return Math.abs(steps.beside(lamp.at()) - spacing.apart()) + (sameSide ? SAME_SIDE : 0);
    }

    private void burn(Lamp lamp) {
        burning.add(lamp);
        steps.startAt(lamp.at());
    }
}
