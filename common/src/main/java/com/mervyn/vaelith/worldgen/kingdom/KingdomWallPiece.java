package com.mervyn.vaelith.worldgen.kingdom;

import com.mervyn.vaelith.registry.VaelithStructures;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Rect;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Wall;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;

import java.util.List;
import java.util.Map;
import java.util.Set;

public class KingdomWallPiece extends StructurePiece implements Mendable {

    private static final int BATTLEMENTS = 3;

    private final BlockPos origin;
    private final Wall wall;
    private final String palette;

    public KingdomWallPiece(BlockPos origin, Wall wall, String palette) {
        super(VaelithStructures.KINGDOM_WALL.get(), 2, box(origin, wall));
        this.origin = origin;
        this.wall = wall;
        this.palette = palette;
    }

    public KingdomWallPiece(CompoundTag tag) {
        super(VaelithStructures.KINGDOM_WALL.get(), tag);
        this.origin = BlockPos.of(tag.getLong("Origin"));
        this.wall = Wall.CODEC.parse(NbtOps.INSTANCE, tag.get("Wall")).getOrThrow();
        this.palette = tag.getString("Palette");
    }

    private static BoundingBox box(BlockPos origin, Wall wall) {
        Rect rect = wall.rect().inflate(1);
        return BoundingBox.fromCorners(
                origin.offset(rect.minX(), wall.level() - KingdomCavern.FOUNDATION, rect.minZ()),
                origin.offset(rect.maxX(), wall.level() + wall.height() + BATTLEMENTS, rect.maxZ())
        );
    }

    public Wall wall() {
        return wall;
    }

    @Override
    public String quarter() {
        return KingdomLayout.LANDMARK;
    }

    @Override
    public Map<BlockPos, Block> placeholders(Set<Block> wanted) {
        return Map.of();
    }

    @Override
    public List<BlockPos> deadLights() {
        return List.of();
    }

    @Override
    protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
        tag.putLong("Origin", origin.asLong());
        tag.put("Wall", Wall.CODEC.encodeStart(NbtOps.INSTANCE, wall).getOrThrow());
        tag.putString("Palette", palette);
    }

    @Override
    public void postProcess(
            WorldGenLevel level,
            StructureManager structureManager,
            ChunkGenerator generator,
            RandomSource random,
            BoundingBox box,
            ChunkPos chunkPos,
            BlockPos pivot
    ) {
    }
}
