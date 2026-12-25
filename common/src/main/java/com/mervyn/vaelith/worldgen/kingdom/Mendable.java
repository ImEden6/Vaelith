package com.mervyn.vaelith.worldgen.kingdom;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;

import java.util.List;
import java.util.Map;
import java.util.Set;

public interface Mendable {

    String quarter();

    Map<BlockPos, Block> placeholders(Set<Block> wanted);

    List<BlockPos> deadLights();

    default List<BlockPos> dryBasins() {
        return List.of();
    }
}
