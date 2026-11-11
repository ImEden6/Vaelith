package com.mervyn.vaelith.worldgen;

import com.mervyn.vaelith.registry.VaelithStructures;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.Vec3i;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadType;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacementType;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class UniquePlacement extends RandomSpreadStructurePlacement {

    private static final int CELL = 32;

    public static final MapCodec<UniquePlacement> CODEC = RecordCodecBuilder.<UniquePlacement>mapCodec(i -> i.group(
            Codec.INT.fieldOf("salt").forGetter(p -> p.salt()),
            Codec.intRange(0, 4096).fieldOf("min_distance").forGetter(p -> p.minDistance),
            Codec.intRange(0, 4096).fieldOf("max_distance").forGetter(p -> p.maxDistance),
            Codec.intRange(1, 32).optionalFieldOf("candidates", 8).forGetter(p -> p.candidates)
    ).apply(i, UniquePlacement::new)).validate(p -> p.maxDistance >= p.minDistance
            ? DataResult.success(p)
            : DataResult.error(() -> "max_distance is below min_distance"));

    private final int minDistance;
    private final int maxDistance;
    private final int candidates;

    public UniquePlacement(int salt, int minDistance, int maxDistance, int candidates) {
        super(Vec3i.ZERO, FrequencyReductionMethod.DEFAULT, 1.0F, salt, Optional.empty(), CELL, 0, RandomSpreadType.LINEAR);
        this.minDistance = minDistance;
        this.maxDistance = maxDistance;
        this.candidates = candidates;
    }

    public List<ChunkPos> chunks(long seed) {
        WorldgenRandom random = new WorldgenRandom(new LegacyRandomSource(0L));
        random.setLargeFeatureWithSalt(seed, 0, 0, salt());
        double start = random.nextDouble() * Math.PI * 2.0;
        List<ChunkPos> chunks = new ArrayList<>(candidates);
        for (int i = 0; i < candidates; i++) {
            double angle = start + i * Math.PI * 2.0 / candidates;
            int distance = minDistance + random.nextInt(maxDistance - minDistance + 1);
            chunks.add(new ChunkPos((int) Math.round(Math.cos(angle) * distance), (int) Math.round(Math.sin(angle) * distance)));
        }
        return chunks;
    }

    // locate walks the cell grid and stops at the first ring with a hit, so every other cell has to offer a chunk that gets turned down
    @Override
    public ChunkPos getPotentialStructureChunk(long seed, int regionX, int regionZ) {
        int cellX = Math.floorDiv(regionX, CELL);
        int cellZ = Math.floorDiv(regionZ, CELL);
        for (ChunkPos c : chunks(seed)) {
            if (cellX == Math.floorDiv(c.x, CELL) && cellZ == Math.floorDiv(c.z, CELL)) {
                return c;
            }
        }
        return new ChunkPos(cellX * CELL, cellZ * CELL);
    }

    @Override
    public boolean isStructureChunk(ChunkGeneratorStructureState structureState, int x, int z) {
        return applyAdditionalChunkRestrictions(x, z, structureState.getLevelSeed());
    }

    @Override
    public boolean applyAdditionalChunkRestrictions(int regionX, int regionZ, long levelSeed) {
        for (ChunkPos c : chunks(levelSeed)) {
            if (c.x == regionX && c.z == regionZ) {
                return true;
            }
        }
        return false;
    }

    @Override
    public StructurePlacementType<?> type() {
        return VaelithStructures.UNIQUE_PLACEMENT.get();
    }
}
