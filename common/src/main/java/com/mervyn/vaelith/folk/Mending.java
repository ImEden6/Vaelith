package com.mervyn.vaelith.folk;

import com.mervyn.vaelith.Constants;
import com.mervyn.vaelith.folk.FolkTheme.Fixture;
import com.mervyn.vaelith.folk.FolkTheme.Upkeep;
import com.mervyn.vaelith.worldgen.kingdom.KingdomBuildingPiece;
import com.mervyn.vaelith.worldgen.kingdom.KingdomJunctionPiece;
import com.mervyn.vaelith.worldgen.kingdom.KingdomRoadPiece;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LevelEvent;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.StructurePiece;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class Mending {

    public static final TagKey<Block> WEATHERED = TagKey.create(Registries.BLOCK, ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "weathered"));
    private static final int BATCH = 10;

    private final StructurePiece piece;
    private final Map<BlockPos, Block> fresh = new HashMap<>();
    private final List<BlockPos> spots;
    private int next;

    public Mending(StructurePiece piece, Upkeep upkeep) {
        this.piece = piece;
        Map<Block, Block> clean = new HashMap<>();
        upkeep.clean().forEach((from, to) -> clean.put(BuiltInRegistries.BLOCK.get(from), BuiltInRegistries.BLOCK.get(to)));
        placeholders(piece, clean.keySet()).forEach((pos, block) -> fresh.put(pos.immutable(), clean.get(block)));
        this.spots = fresh.keySet().stream().sorted(Comparator.<BlockPos>comparingInt(Vec3i::getY).thenComparing(Comparator.naturalOrder())).toList();
    }

    private static Map<BlockPos, Block> placeholders(StructurePiece piece, Set<Block> wanted) {
        if (piece instanceof KingdomRoadPiece road) {
            return road.placeholders(wanted);
        }
        return piece instanceof KingdomJunctionPiece junction ? junction.placeholders(wanted) : ((KingdomBuildingPiece) piece).placeholders(wanted);
    }

    public boolean isDone(int share, int shares) {
        return next >= spots.size() * share / shares;
    }

    public void clean(ServerLevel level, int share, int shares) {
        int until = spots.size() * share / shares;
        for (int cleaned = 0; next < until && cleaned < BATCH; next++) {
            BlockPos pos = spots.get(next);
            BlockState old = level.getBlockState(pos);
            if (!old.is(WEATHERED)) {
                continue;
            }
            level.setBlock(pos, fresh.get(pos).defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            if (cleaned++ == 0) {
                level.levelEvent(LevelEvent.PARTICLES_DESTROY_BLOCK, pos, Block.getId(old));
            }
        }
    }

    public void hang(ServerLevel level, List<List<Fixture>> groups) {
        if (piece instanceof KingdomBuildingPiece building) {
            groups.forEach(group -> hang(level, building, group));
        }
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
