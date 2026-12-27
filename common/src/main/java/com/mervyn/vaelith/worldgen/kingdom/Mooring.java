package com.mervyn.vaelith.worldgen.kingdom;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.world.entity.vehicle.Boat;

public record Mooring(BlockPos pos, Direction facing, Boat.Type wood) {

    static final Codec<Boat.Type> WOOD = ExtraCodecs.lazyInitializedCodec(() -> Boat.Type.CODEC);
    public static final Codec<Mooring> CODEC = RecordCodecBuilder.create(i -> i.group(
            BlockPos.CODEC.fieldOf("pos").forGetter(Mooring::pos),
            Direction.CODEC.fieldOf("facing").forGetter(Mooring::facing),
            WOOD.fieldOf("wood").forGetter(Mooring::wood)
    ).apply(i, Mooring::new));

    public boolean berth(ServerLevel level) {
        if (!level.getFluidState(pos).is(FluidTags.WATER)) {
            return false;
        }
        Boat boat = new Boat(level, pos.getX() + 0.5, pos.getY() + level.getFluidState(pos).getHeight(level, pos), pos.getZ() + 0.5);
        boat.setVariant(wood);
        boat.setYRot(facing.toYRot());
        return level.addFreshEntity(boat);
    }
}
