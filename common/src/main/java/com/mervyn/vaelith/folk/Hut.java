package com.mervyn.vaelith.folk;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.function.Predicate;

public record Hut(BoundingBox box, Rotation rotation) {

    private static final int LOTS = 5;
    private static final int KERB = 2;

    private record Lot(Hut hut, BlockPos door) {
    }

    public static List<Hut> plan(BoundingBox square, List<BoundingBox> roads, List<BoundingBox> buildings, Streets streets, Predicate<BlockPos> ground, BlockPos near, Vec3i size, BlockPos door) {
        List<Lot> lots = new ArrayList<>();
        for (BoundingBox road : roads) {
            for (Direction side : Direction.Plane.HORIZONTAL) {
                boolean alongX = side.getAxis() == Direction.Axis.Z;
                if (!road.equals(square) && alongX != road.getXSpan() > road.getZSpan()) {
                    continue;
                }
                Rotation rotation = Arrays.stream(Rotation.values()).filter(r -> r.rotate(Direction.SOUTH) == side.getOpposite()).findFirst().orElseThrow();
                int from = alongX ? road.minX() : road.minZ();
                int to = (alongX ? road.maxX() : road.maxZ()) - size.getX() + 1;
                for (int at = from; at <= to; at++) {
                    int back = switch (side) {
                        case NORTH -> road.minZ() - 1 - size.getZ();
                        case WEST -> road.minX() - 1 - size.getZ();
                        case SOUTH -> road.maxZ() + KERB;
                        default -> road.maxX() + KERB;
                    };
                    BlockPos corner = new BlockPos(alongX ? at : back, square.minY() + 1, alongX ? back : at);
                    Vec3i turned = alongX ? size : new Vec3i(size.getZ(), size.getY(), size.getX());
                    Hut hut = new Hut(BoundingBox.fromCorners(corner, corner.offset(turned).offset(-1, -1, -1)), rotation);
                    BlockPos kerb = hut.toWorld(door).relative(side.getOpposite(), KERB);
                    if (hut.isClear(roads, 1) && hut.isClear(buildings, 2) && streets.allOpen(new BoundingBox(kerb).inflatedBy(1).moved(-side.getStepX(), 0, -side.getStepZ()))
                            && BlockPos.betweenClosedStream(hut.box.inflatedBy(1)).filter(pos -> pos.getY() == corner.getY()).allMatch(ground)) {
                        lots.add(new Lot(hut, hut.toWorld(door)));
                    }
                }
            }
        }
        lots.sort(Comparator.comparingInt((Lot lot) -> beyond(square, lot.door())).thenComparingDouble(lot -> lot.door().distSqr(near)));
        List<Hut> apart = new ArrayList<>();
        for (Lot lot : lots) {
            if (apart.size() < LOTS && lot.hut().isClear(apart.stream().map(Hut::box).toList(), 2)) {
                apart.add(lot.hut());
            }
        }
        return apart;
    }

    private boolean isClear(List<BoundingBox> others, int gap) {
        return others.stream().noneMatch(o -> box.intersects(o.minX() - gap, o.minZ() - gap, o.maxX() + gap, o.maxZ() + gap));
    }

    private static int beyond(BoundingBox square, BlockPos pos) {
        int dx = Math.max(0, Math.max(square.minX() - pos.getX(), pos.getX() - square.maxX()));
        int dz = Math.max(0, Math.max(square.minZ() - pos.getZ(), pos.getZ() - square.maxZ()));
        return dx + dz;
    }

    public BlockPos toWorld(BlockPos inTemplate) {
        boolean turned = rotation == Rotation.CLOCKWISE_90 || rotation == Rotation.COUNTERCLOCKWISE_90;
        BlockPos far = new BlockPos((turned ? box.getZSpan() : box.getXSpan()) - 1, 0, (turned ? box.getXSpan() : box.getZSpan()) - 1).rotate(rotation);
        return inTemplate.rotate(rotation).offset(box.minX() - Math.min(0, far.getX()), box.minY(), box.minZ() - Math.min(0, far.getZ()));
    }
}
