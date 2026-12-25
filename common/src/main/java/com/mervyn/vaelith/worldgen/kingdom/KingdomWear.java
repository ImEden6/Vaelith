package com.mervyn.vaelith.worldgen.kingdom;

import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Point;

import java.util.List;
import java.util.Map;

public record KingdomWear(List<Site> sites) {

    public enum Kind { ROADSIDE, FALLEN_LAMP, LITTER, BED, TREE }

    public record Site(Kind kind, int pick, Point at, int turns, int level, int district) {
    }

    static final int WIDE = 5;
    static final int DEEP = 3;

    public static KingdomWear plan(KingdomLayout layout, Map<Kind, Integer> choices) {
        return new KingdomWear(List.of());
    }
}
