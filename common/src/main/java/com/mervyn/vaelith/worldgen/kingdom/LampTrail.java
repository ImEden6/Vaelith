package com.mervyn.vaelith.worldgen.kingdom;

import com.mervyn.vaelith.worldgen.kingdom.CitySettings.LampPlace;
import com.mervyn.vaelith.worldgen.kingdom.KingdomGround.Kind;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Lamp;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Lot;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Point;

import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.IntStream;

final class LampTrail {

    private static final long LAMP_SALT = 73;

    private final KingdomGround ground;
    private final List<Lot> homes;
    private final long seed;
    private final Set<Point> burning = new HashSet<>();

    private LampTrail(KingdomGround ground, List<Lot> homes, long seed) {
        this.ground = ground;
        this.homes = homes;
        this.seed = seed;
    }

    static List<Lamp> lit(KingdomGround ground, List<Lamp> lamps, List<Lot> homes, List<LampPlace> places, long seed) {
        LampTrail trail = new LampTrail(ground, homes, seed);
        places.forEach(place -> trail.light(lamps.stream().map(Lamp::at).filter(at -> trail.isNear(at, place)).toList(), place.apart()));
        return lamps.stream().map(lamp -> new Lamp(lamp.at(), lamp.turns(), trail.burning.contains(lamp.at()))).toList();
    }

    private boolean isNear(Point at, LampPlace place) {
        return switch (place.near()) {
            case WATER -> CityGlow.around(at, place.reach()).anyMatch(near -> ground.kind(near.x(), near.z()) == Kind.WATER);
            case HOMES -> homes.stream().anyMatch(home -> IntStream.rangeClosed(0, place.reach()).anyMatch(far -> CityBuilder.shifted(home.rect(), home.turns(), far).contains(at.x(), at.z())));
            case AXIS -> Math.abs(at.x()) <= place.reach();
            case ANYWHERE -> true;
        };
    }

    private void light(List<Point> lamps, int apart) {
        for (Optional<Point> next = next(lamps, apart); next.isPresent(); next = next(lamps, apart)) {
            burning.add(next.get());
        }
    }

    private Optional<Point> next(List<Point> lamps, int apart) {
        return lamps.stream().filter(lamp -> toTheNext(lamp, apart) >= apart)
                .min(Comparator.<Point>comparingInt(lamp -> toTheNext(lamp, apart)).thenComparingDouble(lamp -> KingdomCavern.hash01(seed + LAMP_SALT, lamp.x(), lamp.z())));
    }

    private int toTheNext(Point lamp, int none) {
        return burning.stream().mapToInt(other -> CityBuilder.walk(other, lamp)).min().orElse(none);
    }
}
