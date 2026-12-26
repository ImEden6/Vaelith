package com.mervyn.vaelith.worldgen;

import com.mervyn.vaelith.worldgen.kingdom.KingdomCavernPiece;
import com.mervyn.vaelith.worldgen.kingdom.KingdomRuinPiece;
import it.unimi.dsi.fastutil.longs.LongSet;
import it.unimi.dsi.fastutil.longs.LongSets;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.placement.ConcentricRingsStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacement;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class StructureSearch {

    private static final int MAX_RINGS = 64;
    private static final int REACH_CHUNKS = 2048;
    private static final ExecutorService THREADS = Executors.newCachedThreadPool(task -> {
        Thread thread = new Thread(task, "Vaelith structure search");
        thread.setDaemon(true);
        return thread;
    });

    public record Candidate(ChunkPos chunk, StructurePlacement placement, List<Holder<Structure>> structures) {

        double distance(BlockPos from) {
            BlockPos pos = placement.getLocatePos(chunk);
            return from.distToLowCornerSqr(pos.getX(), from.getY(), pos.getZ());
        }
    }

    public static CompletableFuture<BlockPos> nearest(ServerLevel level, TagKey<Structure> tag, BlockPos from) {
        return nearest(level, tag, from, LongSets.EMPTY_SET);
    }

    public static CompletableFuture<BlockPos> nearest(ServerLevel level, TagKey<Structure> tag, BlockPos from, LongSet skippedChunks) {
        if (!level.getServer().getWorldData().worldGenOptions().generateStructures()) {
            return CompletableFuture.completedFuture(null);
        }
        return CompletableFuture.supplyAsync(() -> candidates(level, tag, from, skippedChunks).iterator(), THREADS)
                .thenCompose(candidates -> next(level, candidates));
    }

    private static CompletableFuture<BlockPos> next(ServerLevel level, Iterator<Candidate> candidates) {
        return CompletableFuture.supplyAsync(() -> scan(level, candidates), THREADS).thenComposeAsync(candidate -> {
            BlockPos found = candidate == null ? null : confirm(level, candidate);
            return candidate == null || found != null ? CompletableFuture.completedFuture(found) : next(level, candidates);
        }, level.getServer()::executeIfPossible);
    }

    public static List<Candidate> candidates(ServerLevel level, TagKey<Structure> tag, BlockPos from) {
        return candidates(level, tag, from, LongSets.EMPTY_SET);
    }

    public static List<Candidate> candidates(ServerLevel level, TagKey<Structure> tag, BlockPos from, LongSet skippedChunks) {
        ChunkGeneratorStructureState state = level.getChunkSource().getGeneratorState();
        Map<StructurePlacement, List<Holder<Structure>>> placements = new HashMap<>();
        for (Holder<Structure> holder : level.registryAccess().registryOrThrow(Registries.STRUCTURE).getTagOrEmpty(tag)) {
            for (StructurePlacement placement : state.getPlacementsForStructure(holder)) {
                placements.computeIfAbsent(placement, p -> new ArrayList<>()).add(holder);
            }
        }
        int chunkX = SectionPos.blockToSectionCoord(from.getX());
        int chunkZ = SectionPos.blockToSectionCoord(from.getZ());
        List<Candidate> candidates = new ArrayList<>();
        placements.forEach((placement, structures) -> {
            if (placement instanceof RandomSpreadStructurePlacement spread) {
                int rings = Math.min(MAX_RINGS, REACH_CHUNKS / spread.spacing());
                for (int x = -rings; x <= rings; x++) {
                    for (int z = -rings; z <= rings; z++) {
                        ChunkPos chunk = spread.getPotentialStructureChunk(state.getLevelSeed(), chunkX + x * spread.spacing(), chunkZ + z * spread.spacing());
                        candidates.add(new Candidate(chunk, placement, structures));
                    }
                }
            } else if (placement instanceof ConcentricRingsStructurePlacement rings) {
                List<ChunkPos> chunks = state.getRingPositionsFor(rings);
                if (chunks != null) {
                    chunks.forEach(chunk -> candidates.add(new Candidate(chunk, placement, structures)));
                }
            }
        });
        candidates.removeIf(c -> skippedChunks.contains(c.chunk().toLong()));
        candidates.sort(Comparator.comparingDouble(c -> c.distance(from)));
        return candidates;
    }

    @Nullable
    public static Candidate scan(ServerLevel level, Iterator<Candidate> candidates) {
        while (candidates.hasNext() && level.getServer().isRunning()) {
            Candidate candidate = candidates.next();
            if (canGenerate(level, candidate)) {
                return candidate;
            }
        }
        return null;
    }

    private static boolean canGenerate(ServerLevel level, Candidate candidate) {
        ChunkGeneratorStructureState state = level.getChunkSource().getGeneratorState();
        if (!candidate.placement().isStructureChunk(state, candidate.chunk().x, candidate.chunk().z)) {
            return false;
        }
        ChunkGenerator generator = level.getChunkSource().getGenerator();
        for (Holder<Structure> holder : candidate.structures()) {
            Structure structure = holder.value();
            Structure.GenerationContext context = new Structure.GenerationContext(level.registryAccess(), generator, generator.getBiomeSource(),
                    state.randomState(), level.getServer().getStructureManager(), state.getLevelSeed(), candidate.chunk(), level, structure.biomes()::contains);
            if (structure.findValidGenerationPoint(context).isPresent()) {
                return true;
            }
        }
        return false;
    }

    // the scan only says what the seed allows, a chunk made before the structure's mod was added doesn't have it
    @Nullable
    private static BlockPos confirm(ServerLevel level, Candidate candidate) {
        ChunkAccess chunk = level.getChunk(candidate.chunk().x, candidate.chunk().z, ChunkStatus.STRUCTURE_STARTS);
        for (Holder<Structure> holder : candidate.structures()) {
            StructureStart start = level.structureManager().getStartForStructure(SectionPos.bottomOf(chunk), holder.value(), chunk);
            if (start != null && start.isValid()) {
                return wayIn(start, candidate.placement().getLocatePos(candidate.chunk()));
            }
        }
        return null;
    }

    public static BlockPos wayIn(StructureStart start, BlockPos located) {
        return start.getPieces().stream().filter(KingdomRuinPiece.class::isInstance).map(ruin -> ((KingdomRuinPiece) ruin).entrance()).findFirst()
                .orElseGet(() -> start.getPieces().getFirst() instanceof KingdomCavernPiece cavern ? cavern.portalPos() : located);
    }
}
