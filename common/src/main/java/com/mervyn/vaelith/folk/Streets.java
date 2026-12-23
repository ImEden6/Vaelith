package com.mervyn.vaelith.folk;

import com.mervyn.vaelith.worldgen.kingdom.KingdomBuildingPiece;
import com.mervyn.vaelith.worldgen.kingdom.KingdomRoadPiece;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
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
    private final int y;
    private final boolean[] open;

    public Streets(BoundingBox area, int y) {
        this.minX = area.minX() - 1;
        this.minZ = area.minZ() - 1;
        this.sizeX = area.getXSpan() + 2;
        this.sizeZ = area.getZSpan() + 2;
        this.y = y;
        this.open = new boolean[sizeX * sizeZ];
    }

    public static Streets of(List<StructurePiece> pieces, BoundingBox area, int y) {
        Streets streets = new Streets(area, y);
        for (StructurePiece piece : pieces) {
            if (piece instanceof KingdomRoadPiece road) {
                streets.set(road.getBoundingBox(), true);
            }
        }
        for (StructurePiece piece : pieces) {
            if (piece instanceof KingdomRoadPiece road) {
                road.obstacles().forEach(pos -> streets.set(new BoundingBox(pos), false));
            } else if (piece instanceof KingdomBuildingPiece building) {
                streets.set(building.getBoundingBox(), false);
            }
        }
        return streets;
    }

    public void set(BoundingBox box, boolean walkable) {
        for (int x = box.minX(); x <= box.maxX(); x++) {
            for (int z = box.minZ(); z <= box.maxZ(); z++) {
                open[cell(x, z)] = walkable;
            }
        }
    }

    public boolean isOpen(int x, int z) {
        return x >= minX && z >= minZ && x < minX + sizeX && z < minZ + sizeZ && open[cell(x, z)];
    }

    public boolean allOpen(BoundingBox box) {
        for (int x = box.minX(); x <= box.maxX(); x++) {
            for (int z = box.minZ(); z <= box.maxZ(); z++) {
                if (!isOpen(x, z)) {
                    return false;
                }
            }
        }
        return true;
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
        List<BlockPos> route = route(points.getLast(), to.door() != null ? to.door() : to.spot());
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
                    if (next == step.cell || !open[next] || !open[step.cell + dx] || !open[step.cell + dz * sizeX]) {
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
        for (int c = 0; c < open.length; c++) {
            if (open[c]) {
                double dx = minX + c % sizeX - pos.getX();
                double dz = minZ + c / sizeX - pos.getZ();
                double dist = dx * dx + dz * dz;
                if (dist < bestDist) {
                    bestDist = dist;
                    best = c;
                }
            }
        }
        return best;
    }

    private BlockPos at(int cell) {
        return new BlockPos(minX + cell % sizeX, y, minZ + cell / sizeX);
    }

    private int cell(int x, int z) {
        return x - minX + (z - minZ) * sizeX;
    }
}
