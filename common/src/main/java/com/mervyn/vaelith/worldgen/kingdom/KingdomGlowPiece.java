package com.mervyn.vaelith.worldgen.kingdom;

import com.mervyn.vaelith.Constants;
import com.mervyn.vaelith.registry.VaelithStructures;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LightBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;

import java.util.List;
import java.util.Map;
import java.util.Set;

public class KingdomGlowPiece extends StructurePiece implements Mendable {

    private final String quarter;
    private final List<Glow> glows;

    public KingdomGlowPiece(String quarter, List<Glow> glows) {
        super(VaelithStructures.KINGDOM_GLOW.get(), 4, BoundingBox.encapsulatingPositions(glows.stream().map(Glow::pos).toList()).orElseThrow());
        this.quarter = quarter;
        this.glows = glows;
    }

    public KingdomGlowPiece(CompoundTag tag) {
        super(VaelithStructures.KINGDOM_GLOW.get(), tag);
        this.quarter = tag.getString("Quarter");
        this.glows = Glow.CODEC.listOf().parse(NbtOps.INSTANCE, tag.get("Glows")).getOrThrow(false, Constants.LOG::error);
    }

    @Override
    public String quarter() {
        return quarter;
    }

    @Override
    public List<Glow> glows() {
        return glows;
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
        tag.putString("Quarter", quarter);
        tag.put("Glows", Glow.CODEC.listOf().encodeStart(NbtOps.INSTANCE, glows).getOrThrow(false, Constants.LOG::error));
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
        glows.stream().filter(glow -> glow.dead() > 0 && box.isInside(glow.pos()) && isFree(level.getBlockState(glow.pos()), glow))
                .forEach(glow -> level.setBlock(glow.pos(), light(glow, glow.dead()), Block.UPDATE_CLIENTS));
    }

    public static void turn(ServerLevel level, Glow glow, int stage) {
        BlockState now = level.getBlockState(glow.pos());
        BlockState wanted = glow.at(stage) > 0 ? light(glow, glow.at(stage)) : (glow.wet() ? Blocks.WATER : Blocks.AIR).defaultBlockState();
        if (now != wanted && (now.is(Blocks.LIGHT) || isFree(now, glow) && glow.at(stage) > 0)) {
            level.setBlock(glow.pos(), wanted, Block.UPDATE_CLIENTS);
        }
    }

    private static boolean isFree(BlockState now, Glow glow) {
        return glow.wet() ? now.is(Blocks.WATER) && now.getFluidState().isSource() : now.isAir();
    }

    private static BlockState light(Glow glow, int level) {
        return Blocks.LIGHT.defaultBlockState().setValue(LightBlock.LEVEL, level).setValue(LightBlock.WATERLOGGED, glow.wet());
    }
}
