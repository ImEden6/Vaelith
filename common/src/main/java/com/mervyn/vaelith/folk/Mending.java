package com.mervyn.vaelith.folk;

import com.mervyn.vaelith.Constants;
import com.mervyn.vaelith.folk.FolkTheme.Fixture;
import com.mervyn.vaelith.folk.FolkTheme.Upkeep;
import com.mervyn.vaelith.worldgen.kingdom.KingdomBuildingPiece;
import com.google.common.collect.Lists;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.List;

public final class Mending {

    public static final TagKey<Block> WEATHERED = TagKey.create(Registries.BLOCK, new ResourceLocation(Constants.MOD_ID, "weathered"));
    static final int BATCH = 10;

    private final KingdomBuildingPiece building;
    private final Repair repair;
    private final List<BlockPos> spots;
    private int next;

    public Mending(KingdomBuildingPiece building, Upkeep upkeep) {
        this.building = building;
        this.repair = new Repair(building, upkeep);
        this.spots = repair.spots();
    }

    public boolean isDone(int share, int shares) {
        return next >= spots.size() * share / shares;
    }

    public void clean(ServerLevel level, int share, int shares) {
        int until = spots.size() * share / shares;
        for (int cleaned = 0; next < until && cleaned < BATCH; next++) {
            Repair.Outcome outcome = repair.mend(level, spots.get(next), cleaned == 0);
            if (outcome == Repair.Outcome.IN_THE_WAY) {
                return;
            }
            cleaned += outcome == Repair.Outcome.MENDED ? 1 : 0;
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
            BlockState state = building.painted(fixture.pos(), NbtUtils.readBlockState(level.holderLookup(Registries.BLOCK), fixture.block())).rotate(building.getRotation());
            if (state.isAir() || !state.canSurvive(level, pos)) {
                Lists.reverse(up).forEach(placed -> level.setBlockAndUpdate(placed, Blocks.AIR.defaultBlockState()));
                return;
            }
            level.setBlockAndUpdate(pos, state);
            up.add(pos);
        }
    }
}
