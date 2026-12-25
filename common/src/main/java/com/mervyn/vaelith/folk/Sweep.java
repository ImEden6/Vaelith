package com.mervyn.vaelith.folk;

import com.mervyn.vaelith.folk.FolkTheme.Upkeep;
import com.mervyn.vaelith.folk.Mending.Worn;
import com.mervyn.vaelith.worldgen.kingdom.Mendable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;

import java.util.ArrayDeque;
import java.util.Comparator;
import java.util.Deque;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;

public final class Sweep {

    private final Mendable part;
    private final Map<BlockPos, Worn> fresh;
    private final Map<ChunkPos, Deque<BlockPos>> left = new LinkedHashMap<>();

    public Sweep(Mendable part, Upkeep upkeep) {
        this.part = part;
        this.fresh = Mending.fresh(part, upkeep);
        fresh.keySet().stream().sorted(Comparator.<BlockPos>comparingInt(Vec3i::getY).thenComparing(Comparator.naturalOrder()))
                .forEach(pos -> left.computeIfAbsent(new ChunkPos(pos), chunk -> new ArrayDeque<>()).add(pos));
    }

    public boolean isDone() {
        return left.isEmpty();
    }

    public boolean clean(ServerLevel level) {
        for (Iterator<Map.Entry<ChunkPos, Deque<BlockPos>>> chunks = left.entrySet().iterator(); chunks.hasNext(); ) {
            Map.Entry<ChunkPos, Deque<BlockPos>> chunk = chunks.next();
            if (!level.hasChunk(chunk.getKey().x, chunk.getKey().z)) {
                continue;
            }
            int cleaned = 0;
            while (cleaned < Mending.BATCH && !chunk.getValue().isEmpty()) {
                BlockPos pos = chunk.getValue().poll();
                cleaned += Mending.renew(level, part, pos, fresh.get(pos), cleaned == 0) ? 1 : 0;
            }
            if (chunk.getValue().isEmpty()) {
                chunks.remove();
            }
            if (cleaned > 0) {
                return true;
            }
        }
        return false;
    }
}
