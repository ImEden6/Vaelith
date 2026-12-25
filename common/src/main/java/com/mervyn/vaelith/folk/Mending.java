package com.mervyn.vaelith.folk;

import com.mervyn.vaelith.Constants;
import com.mervyn.vaelith.folk.FolkTheme.Fixture;
import com.mervyn.vaelith.folk.FolkTheme.Upkeep;
import com.mervyn.vaelith.worldgen.kingdom.KingdomBuildingPiece;
import com.mervyn.vaelith.worldgen.kingdom.KingdomBuildingPiece.Gap;
import com.mervyn.vaelith.worldgen.kingdom.Mendable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LevelEvent;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

public final class Mending {

    public static final TagKey<Block> WEATHERED = TagKey.create(Registries.BLOCK, ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "weathered"));
    static final int BATCH = 10;
    private static final int IN_PLACE = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

    record Worn(Block placeholder, Block clean) {
    }

    private final KingdomBuildingPiece building;
    private final Map<Block, Block> clean;
    private final Map<BlockPos, Worn> fresh;
    private final Map<BlockPos, Gap> gaps;
    private final List<BlockPos> spots;
    private int next;

    public Mending(KingdomBuildingPiece building, Upkeep upkeep) {
        this.building = building;
        this.clean = clean(upkeep);
        this.fresh = fresh(building, upkeep);
        this.gaps = building.gaps();
        this.spots = Stream.concat(fresh.keySet().stream(), gaps.keySet().stream()).sorted(Comparator.<BlockPos>comparingInt(Vec3i::getY).thenComparing(Comparator.naturalOrder())).toList();
    }

    private static Map<Block, Block> clean(Upkeep upkeep) {
        Map<Block, Block> clean = new HashMap<>();
        upkeep.clean().forEach((from, to) -> clean.put(BuiltInRegistries.BLOCK.get(from), BuiltInRegistries.BLOCK.get(to)));
        return clean;
    }

    static Map<BlockPos, Worn> fresh(Mendable piece, Upkeep upkeep) {
        Map<Block, Block> clean = clean(upkeep);
        Map<BlockPos, Worn> fresh = new HashMap<>();
        piece.placeholders(clean.keySet()).forEach((pos, block) -> fresh.put(pos.immutable(), new Worn(block, clean.get(block))));
        return fresh;
    }

    static boolean renew(ServerLevel level, Mendable piece, BlockPos pos, Worn worn, boolean dusty) {
        BlockState old = level.getBlockState(pos);
        if (!old.is(WEATHERED) || !piece.paintedAs(level.registryAccess(), worn.placeholder()).contains(old.getBlock())) {
            return false;
        }
        level.setBlock(pos, worn.clean().defaultBlockState(), IN_PLACE);
        if (dusty) {
            level.levelEvent(LevelEvent.PARTICLES_DESTROY_BLOCK, pos, Block.getId(old));
        }
        return true;
    }

    private BlockState whole(ServerLevel level, BlockPos pos, Gap gap) {
        BlockState whole = building.whole(level, pos, gap);
        Block mended = clean.get(gap.placeholder().getBlock());
        return whole.is(WEATHERED) && mended != null ? mended.defaultBlockState() : whole;
    }

    private static boolean isOpen(ServerLevel level, BlockPos pos, Gap gap, BlockState whole) {
        BlockState now = level.getBlockState(pos);
        return !now.is(whole.getBlock()) && (now.isAir() || now.is(gap.left().getBlock()));
    }

    private static boolean isStoodIn(ServerLevel level, BlockPos pos) {
        return !level.getEntitiesOfClass(Player.class, new AABB(pos), player -> !player.isSpectator()).isEmpty();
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

    public boolean isDone(int share, int shares) {
        return next >= spots.size() * share / shares;
    }

    public void clean(ServerLevel level, int share, int shares) {
        int until = spots.size() * share / shares;
        for (int cleaned = 0; next < until && cleaned < BATCH; next++) {
            BlockPos pos = spots.get(next);
            Gap gap = gaps.get(pos);
            if (gap == null) {
                cleaned += renew(level, building, pos, fresh.get(pos), cleaned == 0) ? 1 : 0;
                continue;
            }
            BlockState whole = whole(level, pos, gap);
            if (isOpen(level, pos, gap, whole)) {
                if (isStoodIn(level, pos)) {
                    return;
                }
                close(level, pos, whole, cleaned == 0);
                cleaned++;
            }
        }
    }

    public void hang(ServerLevel level, List<List<Fixture>> groups) {
        groups.forEach(group -> hang(level, building, group));
    }

    private static void hang(ServerLevel level, KingdomBuildingPiece building, List<Fixture> group) {
        if (!group.stream().allMatch(fixture -> level.getBlockState(building.toWorld(fixture.pos())).isAir())) {
            return;
        }
        List<BlockPos> up = new ArrayList<>();
        for (Fixture fixture : group) {
            BlockPos pos = building.toWorld(fixture.pos());
            BlockState state = NbtUtils.readBlockState(level.holderLookup(Registries.BLOCK), fixture.block()).rotate(building.getRotation());
            if (state.isAir() || !state.canSurvive(level, pos)) {
                up.reversed().forEach(placed -> level.setBlockAndUpdate(placed, Blocks.AIR.defaultBlockState()));
                return;
            }
            level.setBlockAndUpdate(pos, state);
            up.add(pos);
        }
    }
}
