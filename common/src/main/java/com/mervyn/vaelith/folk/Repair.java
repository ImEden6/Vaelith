package com.mervyn.vaelith.folk;

import com.mervyn.vaelith.folk.FolkTheme.Upkeep;
import com.mervyn.vaelith.worldgen.kingdom.Mendable;
import com.mervyn.vaelith.worldgen.kingdom.Mendable.Gap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LevelEvent;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

final class Repair {

    enum Outcome { MENDED, NOTHING_TO_DO, IN_THE_WAY }

    private static final int IN_PLACE = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

    private final Mendable piece;
    private final Map<Block, Block> clean = new HashMap<>();
    private final Map<Block, Block> worn = new HashMap<>();
    private final Map<BlockPos, Block> fresh;
    private final Map<BlockPos, Gap> gaps;

    Repair(Mendable piece, Upkeep upkeep) {
        this.piece = piece;
        upkeep.clean().forEach((from, to) -> clean.put(BuiltInRegistries.BLOCK.get(from), BuiltInRegistries.BLOCK.get(to)));
        upkeep.worn().forEach((from, to) -> worn.put(BuiltInRegistries.BLOCK.get(from), BuiltInRegistries.BLOCK.get(to)));
        this.fresh = piece.placeholders(clean.keySet());
        this.gaps = piece.gaps();
    }

    List<BlockPos> spots() {
        return Stream.concat(fresh.keySet().stream(), gaps.keySet().stream()).map(BlockPos::immutable).distinct()
                .sorted(Comparator.<BlockPos>comparingInt(Vec3i::getY).thenComparing(Comparator.naturalOrder())).toList();
    }

    boolean isReachable(ServerLevel level, BlockPos pos) {
        return !gaps.containsKey(pos) || level.hasChunksAt(pos.offset(-1, 0, -1), pos.offset(1, 0, 1));
    }

    Outcome mend(ServerLevel level, BlockPos pos, boolean dusty) {
        Gap gap = gaps.get(pos);
        if (gap == null) {
            return renew(level, pos, fresh.get(pos), dusty) ? Outcome.MENDED : Outcome.NOTHING_TO_DO;
        }
        BlockState whole = whole(level, pos, gap);
        if (!isOpen(level, pos, gap, whole)) {
            return Outcome.NOTHING_TO_DO;
        }
        if (!level.getEntitiesOfClass(Player.class, new AABB(pos), player -> !player.isSpectator()).isEmpty()) {
            return Outcome.IN_THE_WAY;
        }
        close(level, pos, whole, dusty);
        return Outcome.MENDED;
    }

    private boolean renew(ServerLevel level, BlockPos pos, Block placeholder, boolean dusty) {
        BlockState old = level.getBlockState(pos);
        if (!old.is(Mending.WEATHERED) || !piece.paintedAs(level.registryAccess(), placeholder).contains(old.getBlock())) {
            return false;
        }
        level.setBlock(pos, piece.fresh(level, pos, worn.getOrDefault(old.getBlock(), clean.get(placeholder))), IN_PLACE);
        if (dusty) {
            level.levelEvent(LevelEvent.PARTICLES_DESTROY_BLOCK, pos, Block.getId(old));
        }
        return true;
    }

    private BlockState whole(ServerLevel level, BlockPos pos, Gap gap) {
        BlockState whole = piece.whole(level, pos, gap);
        Block mended = clean.get(gap.placeholder().getBlock());
        return whole.is(Mending.WEATHERED) && mended != null ? piece.fresh(level, pos, worn.getOrDefault(whole.getBlock(), mended)) : whole;
    }

    private static boolean isOpen(ServerLevel level, BlockPos pos, Gap gap, BlockState whole) {
        BlockState now = level.getBlockState(pos);
        if (now.is(whole.getBlock())) {
            return now == gap.left() && now != whole && !now.hasProperty(BlockStateProperties.LIT);
        }
        return now.isAir() || now.is(Blocks.LIGHT) || now.is(gap.left().getBlock());
    }

    private static void close(ServerLevel level, BlockPos pos, BlockState whole, boolean dusty) {
        level.setBlock(pos, whole, IN_PLACE);
        settle(level, pos);
        Direction.stream().map(pos::relative).forEach(beside -> settle(level, beside));
        if (dusty) {
            level.levelEvent(LevelEvent.PARTICLES_DESTROY_BLOCK, pos, Block.getId(whole));
        }
    }

    private static void settle(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        BlockState joined = Block.updateFromNeighbourShapes(state, level, pos);
        if (joined != state && joined.is(state.getBlock())) {
            level.setBlock(pos, joined, IN_PLACE);
        }
    }
}
