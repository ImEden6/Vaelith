package com.mervyn.vaelith.worldgen.kingdom;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CrossCollisionBlock;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

@FunctionalInterface
interface Brush {

    int IN_PLACE = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

    void put(int x, int y, int z, BlockState state);

    default void putLoose(int x, int y, int z, BlockState state) {
        put(x, y, z, state);
    }

    record Onto(WorldGenLevel level, BlockPos origin, BoundingBox box, KingdomPalette colours) implements Brush {

        @Override
        public void put(int x, int y, int z, BlockState state) {
            putLoose(x, y, z, state);
            BlockPos pos = origin.offset(x, y, z);
            if (box.isInside(pos)) {
                join(level, pos);
            }
        }

        @Override
        public void putLoose(int x, int y, int z, BlockState state) {
            BlockPos pos = origin.offset(x, y, z);
            if (box.isInside(pos)) {
                colours.place(level, pos, state, IN_PLACE);
            }
        }
    }

    static Brush onto(WorldGenLevel level, BlockPos origin, BoundingBox box, String... palettes) {
        return new Onto(level, origin, box, KingdomPalette.resolve(level.registryAccess(), palettes));
    }

    static void join(WorldGenLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof WallBlock || state.getBlock() instanceof CrossCollisionBlock)) {
            return;
        }
        ChunkAccess chunk = level.getChunk(pos);
        if (!(chunk instanceof LevelChunk)) {
            chunk.markPosForPostprocessing(pos);
        } else {
            level.setBlock(pos, Block.updateFromNeighbourShapes(state, level, pos), Block.UPDATE_CLIENTS);
        }
    }

    static void join(WorldGenLevel level, BoundingBox piece, BoundingBox chunk) {
        BlockPos.betweenClosedStream(Math.max(piece.minX(), chunk.minX()), Math.max(piece.minY(), chunk.minY()), Math.max(piece.minZ(), chunk.minZ()),
                Math.min(piece.maxX(), chunk.maxX()), Math.min(piece.maxY(), chunk.maxY()), Math.min(piece.maxZ(), chunk.maxZ())).forEach(pos -> join(level, pos));
    }

    static Map<BlockPos, Block> placeholders(BlockPos origin, Set<Block> wanted, Consumer<Brush> drawing) {
        Map<BlockPos, Block> found = new HashMap<>();
        record(origin, drawing).forEach((pos, state) -> {
            if (wanted.contains(state.getBlock())) {
                found.put(pos, state.getBlock());
            }
        });
        return found;
    }

    static List<BlockPos> deadLights(BlockPos origin, Consumer<Brush> drawing) {
        return record(origin, drawing).entrySet().stream()
                .filter(drawn -> drawn.getValue().hasProperty(BlockStateProperties.LIT) && !drawn.getValue().getValue(BlockStateProperties.LIT))
                .map(Map.Entry::getKey).sorted().toList();
    }

    static Map<BlockPos, BlockState> record(BlockPos origin, Consumer<Brush> drawing) {
        Map<BlockPos, BlockState> drawn = new HashMap<>();
        drawing.accept((x, y, z, state) -> drawn.put(origin.offset(x, y, z), state));
        return drawn;
    }

    static BlockState block(CompoundTag state) {
        return NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(), state);
    }

    static BlockState block(ResourceLocation id) {
        return BuiltInRegistries.BLOCK.get(id).defaultBlockState();
    }
}
