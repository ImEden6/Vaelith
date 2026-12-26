package com.mervyn.vaelith.worldgen.kingdom;

import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Lot;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Rect;
import net.minecraft.resources.ResourceLocation;

import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.IntStream;

final class HouseStyles {

    private static final int TOUCH_GAP = 2;
    private static final int CORNER_GAP = 8;
    private static final int STREET_GAP = 14;
    private static final int TOUCHING = 100;
    private static final int FACING = 30;
    private static final int CORNER = 5;
    private static final int NEAR = 1;
    private static final int PASSES = 4;
    private static final int UNDECIDED = -1;

    private final List<Rect> houses;
    private final int styles;
    private final int[][] closeness;
    private final int[] chosen;
    private final int[] used;

    private HouseStyles(List<Rect> houses, int styles) {
        this.houses = houses;
        this.styles = styles;
        this.closeness = houses.stream().map(a -> houses.stream().mapToInt(b -> a == b ? 0 : closeness(a, b)).toArray()).toArray(int[][]::new);
        this.chosen = new int[houses.size()];
        this.used = new int[styles];
        Arrays.fill(chosen, UNDECIDED);
    }

    static List<Lot> paint(List<Lot> lots, CitySettings city) {
        List<ResourceLocation> styles = city.houseStyles();
        if (styles.isEmpty()) {
            return lots;
        }
        Set<ResourceLocation> homes = city.houses();
        List<Lot> houses = lots.stream().filter(lot -> lot.palette().isEmpty() && homes.contains(lot.template()))
                .sorted(Comparator.comparingInt((Lot lot) -> lot.rect().minX()).thenComparingInt(Lot::level).thenComparingInt(lot -> lot.rect().minZ())).toList();
        int[] chosen = new HouseStyles(houses.stream().map(Lot::rect).toList(), styles.size()).choose();
        Map<Lot, Lot> painted = new HashMap<>();
        for (int i = 0; i < chosen.length; i++) {
            painted.put(houses.get(i), houses.get(i).painted(styles.get(chosen[i])));
        }
        return lots.stream().map(lot -> painted.getOrDefault(lot, lot)).toList();
    }

    static int closeness(Rect a, Rect b) {
        int alongX = Math.max(0, Math.max(a.minX() - b.maxX(), b.minX() - a.maxX()));
        int alongZ = Math.max(0, Math.max(a.minZ() - b.maxZ(), b.minZ() - a.maxZ()));
        int far = Math.max(alongX, alongZ);
        if (far <= TOUCH_GAP) {
            return TOUCHING;
        }
        if (far > STREET_GAP) {
            return 0;
        }
        if (Math.min(alongX, alongZ) == 0) {
            return FACING;
        }
        return far <= CORNER_GAP ? CORNER : NEAR;
    }

    private int[] choose() {
        for (int left = houses.size(); left > 0; left--) {
            take(IntStream.range(0, houses.size()).filter(house -> chosen[house] == UNDECIDED).boxed().max(Comparator.comparingLong(this::stylesAround)
                    .thenComparingInt(house -> Arrays.stream(closeness[house]).sum()).thenComparing(Comparator.reverseOrder())).orElseThrow());
        }
        for (int pass = 0; pass < PASSES; pass++) {
            for (int house = 0; house < houses.size(); house++) {
                used[chosen[house]]--;
                take(house);
            }
        }
        return chosen;
    }

    private long stylesAround(int house) {
        return IntStream.range(0, houses.size()).filter(other -> chosen[other] != UNDECIDED && closeness[house][other] >= FACING).map(other -> chosen[other]).distinct().count();
    }

    private void take(int house) {
        Rect rect = houses.get(house);
        chosen[house] = IntStream.range(0, styles).boxed().min(Comparator.comparingInt((Integer style) -> alike(house, style)).thenComparingInt(style -> used[style])
                .thenComparingInt(style -> Math.floorMod(style + rect.minX() + rect.minZ(), styles))).orElseThrow();
        used[chosen[house]]++;
    }

    private int alike(int house, int style) {
        return IntStream.range(0, houses.size()).filter(other -> chosen[other] == style).map(other -> closeness[house][other]).sum();
    }
}
