package com.mervyn.vaelith.item;

import com.mervyn.vaelith.worldgen.kingdom.KingdomCavernPiece;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import it.unimi.dsi.fastutil.longs.LongSets;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public class VisitedSites extends SavedData {

    private static final String DATA_NAME = "vaelith_visited_sites";

    private final Map<UUID, LongSet> visited = new HashMap<>();

    public static VisitedSites get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(new Factory<>(VisitedSites::new, VisitedSites::load, null), DATA_NAME);
    }

    public static void onLevelTick(ServerLevel level) {
        if (level.getGameTime() % 20 == 0) {
            level.players().forEach(player -> get(level).visit(level, player));
        }
    }

    public void visit(ServerLevel level, ServerPlayer player) {
        StructureStart site = level.structureManager().getStructureWithPieceAt(player.blockPosition(), DepthAstrolabeItem.MAJOR_SITES);
        if (site.isValid() && isInside(site, player.blockPosition()) && visited.computeIfAbsent(player.getUUID(), id -> new LongOpenHashSet()).add(site.getChunkPos().toLong())) {
            setDirty();
        }
    }

    private static boolean isInside(StructureStart site, BlockPos pos) {
        return !(site.getPieces().getFirst() instanceof KingdomCavernPiece cavern)
                || cavern.getBoundingBox().isInside(pos) && cavern.cavern().inside(pos.getX() - cavern.centerX(), pos.getZ() - cavern.centerZ());
    }

    public LongSet of(ServerPlayer player) {
        return new LongOpenHashSet(visited.getOrDefault(player.getUUID(), LongSets.EMPTY_SET));
    }

    public static VisitedSites load(CompoundTag tag, HolderLookup.Provider registries) {
        VisitedSites data = new VisitedSites();
        CompoundTag players = tag.getCompound("Players");
        for (String id : players.getAllKeys()) {
            data.visited.put(UUID.fromString(id), new LongOpenHashSet(players.getLongArray(id)));
        }
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        CompoundTag players = new CompoundTag();
        visited.forEach((id, chunks) -> players.putLongArray(id.toString(), chunks.toLongArray()));
        tag.put("Players", players);
        return tag;
    }
}
