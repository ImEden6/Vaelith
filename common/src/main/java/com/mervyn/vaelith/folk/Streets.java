package com.mervyn.vaelith.folk;

import com.mervyn.vaelith.worldgen.kingdom.KingdomGround;
import com.google.common.collect.Iterables;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.PriorityQueue;

public final class Streets {

    private static final int STRAIGHT = 10;
    private static final int DIAGONAL = 14;
    private static final int BY_THE_EDGE = 6;
    private static final int DOORSTEP = 1;

    public record Stop(BlockPos spot, @Nullable BlockPos door, @Nullable Direction facing) {
        public Stop(BlockPos spot, @Nullable BlockPos door) {
            this(spot, door, null);
        }
    }

    private record Step(int cell, int cost, int guess) {
    }

    private final int minX;
    private final int minZ;
    private final int sizeX;
    private final int sizeZ;
    private final int[] floor;
    private final boolean[] open;

    public Streets(KingdomGround ground, BlockPos origin) {
        this.minX = origin.getX() + ground.area().minX() - 1;
        this.minZ = origin.getZ() + ground.area().minZ() - 1;
        this.sizeX = ground.area().sizeX() + 2;
        this.sizeZ = ground.area().sizeZ() + 2;
        this.floor = new int[sizeX * sizeZ];
        this.open = new boolean[sizeX * sizeZ];
        for (int cell = 0; cell < open.length; cell++) {
            int x = minX + cell % sizeX - origin.getX();
            int z = minZ + cell / sizeX - origin.getZ();
            floor[cell] = origin.getY() + ground.level(x, z);
            open[cell] = ground.walkable(x, z);
        }
        closePockets();
    }

    private void closePockets() {
        int[] patch = new int[open.length];
        int[] found = new int[open.length];
        int patches = 0;
        int biggest = 0;
        int most = 0;
        for (int cell = 0; cell < open.length; cell++) {
            if (open[cell] && patch[cell] == 0) {
                int size = fill(patch, found, cell, ++patches);
                if (size > most) {
                    most = size;
                    biggest = patches;
                }
            }
        }
        for (int cell = 0; cell < open.length; cell++) {
            open[cell] = open[cell] && patch[cell] == biggest;
        }
    }

    private int fill(int[] patch, int[] found, int start, int number) {
        found[0] = start;
        patch[start] = number;
        int size = 1;
        for (int i = 0; i < size; i++) {
            for (Direction side : Direction.Plane.HORIZONTAL) {
                int next = found[i] + side.getStepX() + side.getStepZ() * sizeX;
                if (patch[next] == 0 && canStep(found[i], side.getStepX(), side.getStepZ())) {
                    patch[next] = number;
                    found[size++] = next;
                }
            }
        }
        return size;
    }

    public void close(List<BoundingBox> boxes) {
        for (BoundingBox box : boxes) {
            for (int x = box.minX(); x <= box.maxX(); x++) {
                for (int z = box.minZ(); z <= box.maxZ(); z++) {
                    open[cell(x, z)] = false;
                }
            }
        }
        closePockets();
    }

    public boolean isOpen(int x, int z) {
        return x >= minX && z >= minZ && x < minX + sizeX && z < minZ + sizeZ && open[cell(x, z)];
    }

    public boolean isOpen(BlockPos pos) {
        return isOpen(pos.getX(), pos.getZ()) && floor[cell(pos.getX(), pos.getZ())] == pos.getY();
    }

    @Nullable
    public BlockPos nearestOpen(BlockPos pos) {
        int cell = nearest(pos);
        return cell < 0 ? null : at(cell);
    }

    @Nullable
    public Trip trip(Stop from, Stop to) {
        if (from.door() != null && from.door().equals(to.door())) {
            return new Trip(List.of(from.spot(), to.spot()));
        }
        List<BlockPos> points = new ArrayList<>();
        points.add(from.spot());
        if (from.door() != null) {
            points.add(from.door());
        }
        List<BlockPos> route = route(Iterables.getLast(points), to.door() != null ? to.door() : to.spot());
        if (route.isEmpty()) {
            return null;
        }
        points.addAll(route);
        if (to.door() != null) {
            points.add(to.door());
        }
        points.add(to.spot());
        return new Trip(points);
    }

    public List<BlockPos> route(BlockPos from, BlockPos to) {
        int start = nearest(from);
        int goal = nearest(to);
        if (start < 0 || goal < 0) {
            return List.of();
        }
        int[] cost = new int[open.length];
        int[] cameFrom = new int[open.length];
        Arrays.fill(cost, Integer.MAX_VALUE);
        PriorityQueue<Step> queue = new PriorityQueue<>((a, b) -> Integer.compare(a.guess, b.guess));
        cost[start] = 0;
        cameFrom[start] = -1;
        queue.add(new Step(start, 0, atLeast(start, goal)));
        while (!queue.isEmpty()) {
            Step step = queue.poll();
            if (step.cell == goal) {
                break;
            }
            if (step.cost > cost[step.cell]) {
                continue;
            }
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    int next = step.cell + dx + dz * sizeX;
                    if (next == step.cell || !canStep(step.cell, dx, dz)) {
                        continue;
                    }
                    int total = step.cost + (dx != 0 && dz != 0 ? DIAGONAL : STRAIGHT) + (byTheEdge(next) ? BY_THE_EDGE : 0);
                    if (total < cost[next]) {
                        cost[next] = total;
                        cameFrom[next] = step.cell;
                        queue.add(new Step(next, total, total + atLeast(next, goal)));
                    }
                }
            }
        }
        if (cost[goal] == Integer.MAX_VALUE) {
            return List.of();
        }
        List<BlockPos> route = new ArrayList<>();
        for (int c = goal; c >= 0; c = cameFrom[c]) {
            route.add(at(c));
        }
        Collections.reverse(route);
        return route;
    }

    private boolean canStep(int from, int dx, int dz) {
        int next = from + dx + dz * sizeX;
        if (dx == 0 || dz == 0) {
            return open[next] && Math.abs(floor[next] - floor[from]) <= 1;
        }
        int[] square = {next, from + dx, from + dz * sizeX};
        return Arrays.stream(square).allMatch(cell -> open[cell] && floor[cell] == floor[from]);
    }

    private int atLeast(int from, int to) {
        int dx = Math.abs(from % sizeX - to % sizeX);
        int dz = Math.abs(from / sizeX - to / sizeX);
        return STRAIGHT * Math.max(dx, dz) + (DIAGONAL - STRAIGHT) * Math.min(dx, dz);
    }

    private boolean byTheEdge(int cell) {
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (!open[cell + dx + dz * sizeX]) {
                    return true;
                }
            }
        }
        return false;
    }

    private int nearest(BlockPos pos) {
        int best = -1;
        double bestDist = Double.MAX_VALUE;
        double farthest = sizeX * sizeX + sizeZ * sizeZ;
        for (int c = 0; c < open.length; c++) {
            if (open[c]) {
                double dx = minX + c % sizeX - pos.getX();
                double dz = minZ + c / sizeX - pos.getZ();
                double dist = dx * dx + dz * dz + (Math.abs(floor[c] - pos.getY()) > DOORSTEP ? farthest : 0);
                if (dist < bestDist) {
                    bestDist = dist;
                    best = c;
                }
            }
        }
        return best;
    }

    private BlockPos at(int cell) {
        return new BlockPos(minX + cell % sizeX, floor[cell], minZ + cell / sizeX);
    }

    private int cell(int x, int z) {
        return x - minX + (z - minZ) * sizeX;
    }
}
