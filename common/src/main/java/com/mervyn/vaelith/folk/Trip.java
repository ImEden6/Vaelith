package com.mervyn.vaelith.folk;

import net.minecraft.core.BlockPos;

import java.util.List;

public final class Trip {

    public static final double BLOCKS_PER_TICK = 0.14;

    private final List<BlockPos> points;
    private final double[] marks;

    public Trip(List<BlockPos> points) {
        this.points = List.copyOf(points);
        this.marks = new double[points.size()];
        for (int i = 1; i < marks.length; i++) {
            marks[i] = marks[i - 1] + Math.sqrt(points.get(i).distSqr(points.get(i - 1)));
        }
    }

    public List<BlockPos> points() {
        return points;
    }

    public Trip from(int index) {
        return new Trip(points.subList(index, points.size()));
    }

    public double length() {
        return marks[marks.length - 1];
    }

    public int ticks() {
        return (int) Math.ceil(length() / BLOCKS_PER_TICK);
    }

    public int reachedAfter(long ticks) {
        return lastWithin(0, ticks * BLOCKS_PER_TICK);
    }

    public int ahead(int from, double blocks) {
        return Math.max(from, lastWithin(from, marks[from] + blocks));
    }

    private int lastWithin(int from, double mark) {
        int i = from;
        while (i + 1 < marks.length && marks[i + 1] <= mark) {
            i++;
        }
        return i;
    }
}
