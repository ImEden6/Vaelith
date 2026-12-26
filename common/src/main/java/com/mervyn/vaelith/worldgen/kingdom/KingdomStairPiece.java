package com.mervyn.vaelith.worldgen.kingdom;

import com.mervyn.vaelith.registry.VaelithStructures;
import com.mervyn.vaelith.worldgen.kingdom.StairPlanner.Stairs;
import com.mervyn.vaelith.worldgen.kingdom.WayUp.Lamps;
import com.mervyn.vaelith.worldgen.kingdom.WayUp.Passage;
import com.mervyn.vaelith.worldgen.kingdom.WayUp.Spiral;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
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

public class KingdomStairPiece extends StructurePiece implements Mendable {

    static final int NEIGHBOURS = SectionPos.SECTION_SIZE;

    private final Stairs stairs;
    private final Spiral spiral;
    private final Lamps lamps;
    private final Passage passage;
    private final String palette;

    public KingdomStairPiece(Stairs stairs, WayUp way, String palette) {
        super(VaelithStructures.KINGDOM_STAIR.get(), 5, box(stairs, way.spiral(), way.passage()));
        this.stairs = stairs;
        this.spiral = way.spiral();
        this.lamps = way.lamps();
        this.passage = way.passage();
        this.palette = palette;
    }

    public KingdomStairPiece(CompoundTag tag) {
        super(VaelithStructures.KINGDOM_STAIR.get(), tag);
        this.stairs = Stairs.CODEC.parse(NbtOps.INSTANCE, tag.get("Stairs")).getOrThrow();
        this.spiral = Spiral.CODEC.parse(NbtOps.INSTANCE, tag.get("Spiral")).getOrThrow();
        this.lamps = Lamps.CODEC.parse(NbtOps.INSTANCE, tag.get("Lamps")).getOrThrow();
        this.passage = Passage.CODEC.parse(NbtOps.INSTANCE, tag.get("Passage")).getOrThrow();
        this.palette = tag.getString("Palette");
    }

    private static BoundingBox box(Stairs stairs, Spiral spiral, Passage passage) {
        BoundingBox walked = BoundingBox.encapsulatingPositions(stairs.passage()).orElseThrow().inflatedBy(passage.width() / 2 + 1);
        BoundingBox shaft = new BoundingBox(stairs.foot()).inflatedBy(spiral.inside() / 2 + 1);
        BoundingBox all = BoundingBox.encapsulatingBoxes(List.of(walked, shaft)).orElseThrow();
        return new BoundingBox(all.minX() - NEIGHBOURS, stairs.foot().getY() - 1, all.minZ() - NEIGHBOURS, all.maxX() + NEIGHBOURS, stairs.top(), all.maxZ() + NEIGHBOURS);
    }

    public Stairs stairs() {
        return stairs;
    }

    @Override
    public String quarter() {
        return KingdomLayout.LANDMARK;
    }

    @Override
    public String palette() {
        return palette;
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
        tag.put("Stairs", Stairs.CODEC.encodeStart(NbtOps.INSTANCE, stairs).getOrThrow());
        tag.put("Spiral", Spiral.CODEC.encodeStart(NbtOps.INSTANCE, spiral).getOrThrow());
        tag.put("Lamps", Lamps.CODEC.encodeStart(NbtOps.INSTANCE, lamps).getOrThrow());
        tag.put("Passage", Passage.CODEC.encodeStart(NbtOps.INSTANCE, passage).getOrThrow());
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
