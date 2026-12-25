package com.mervyn.vaelith.folk;

import com.mervyn.vaelith.worldgen.kingdom.KingdomGroundPiece.Place;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

public record Hut(BoundingBox box, Rotation rotation) {

    public static Hut on(Place plot, Vec3i size) {
        Hut whole = new Hut(plot.box(), plot.rotation());
        BlockPos far = new BlockPos(size).offset(-1, -1, -1);
        return new Hut(BoundingBox.fromCorners(whole.toWorld(BlockPos.ZERO), whole.toWorld(far)), plot.rotation());
    }

    public BlockPos toWorld(BlockPos inTemplate) {
        boolean turned = rotation == Rotation.CLOCKWISE_90 || rotation == Rotation.COUNTERCLOCKWISE_90;
        BlockPos far = new BlockPos((turned ? box.getZSpan() : box.getXSpan()) - 1, 0, (turned ? box.getXSpan() : box.getZSpan()) - 1).rotate(rotation);
        return inTemplate.rotate(rotation).offset(box.minX() - Math.min(0, far.getX()), box.minY(), box.minZ() - Math.min(0, far.getZ()));
    }
}
