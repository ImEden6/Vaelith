package com.mervyn.vaelith.worldgen.kingdom;

import com.mervyn.vaelith.Constants;
import com.mervyn.vaelith.registry.VaelithBlocks;
import com.mervyn.vaelith.registry.VaelithStructures;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Buttress;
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
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;

import java.util.List;
import java.util.Map;
import java.util.Set;

public class KingdomWallPiece extends StructurePiece implements Mendable {

    private static final int BATTLEMENTS = 3;
    private static final int PLINTH = 2;
    private static final int PILLAR_EVERY = 8;
    private static final int MERLON_EVERY = 4;
    private static final int BUTTRESS_BELOW_THE_TOP = 3;
    private static final BlockState CORE = Blocks.COBBLED_DEEPSLATE.defaultBlockState();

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
        this.wall = Wall.CODEC.parse(NbtOps.INSTANCE, tag.get("Wall")).getOrThrow(false, Constants.LOG::error);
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
    public String palette() {
        return palette;
    }

    @Override
    public Map<BlockPos, Block> placeholders(Set<Block> wanted) {
        return Brush.placeholders(origin, wanted, this::draw);
    }

    @Override
    public List<BlockPos> deadLights() {
        return Brush.deadLights(origin, this::draw);
    }

    @Override
    protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
        tag.putLong("Origin", origin.asLong());
        tag.put("Wall", Wall.CODEC.encodeStart(NbtOps.INSTANCE, wall).getOrThrow(false, Constants.LOG::error));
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
        draw(Brush.onto(level, origin, box, palette));
    }

    private void draw(Brush brush) {
        Rect rect = wall.rect();
        for (int x = rect.minX(); x <= rect.maxX(); x++) {
            for (int z = rect.minZ(); z <= rect.maxZ(); z++) {
                column(brush, x, z);
            }
        }
        wall.buttresses().forEach(post -> buttress(brush, post));
        wall.fires().forEach(fire -> KingdomGroundPiece.fire(brush, fire));
    }

    private void column(Brush brush, int x, int z) {
        BlockState stone = VaelithBlocks.PLACEHOLDER_WALL_ALT.get().defaultBlockState();
        boolean front = isFace(wall.outward(), x, z);
        boolean face = front || isFace(wall.outward() + 2, x, z);
        boolean seen = face || isFace(wall.outward() + 1, x, z) || isFace(wall.outward() + 3, x, z);
        int walk = wall.level() + wall.height() - 1;
        for (int y = wall.level(); y < walk; y++) {
            brush.put(x, y, z, !seen ? CORE : y < wall.level() + PLINTH ? stone : y == walk - 1 ? VaelithBlocks.PLACEHOLDER_TRIM.get().defaultBlockState()
                    : (x + z) % PILLAR_EVERY == 0 ? VaelithBlocks.PLACEHOLDER_PILLAR.get().defaultBlockState() : VaelithBlocks.PLACEHOLDER_WALL.get().defaultBlockState());
        }
        brush.put(x, walk, z, (face ? VaelithBlocks.PLACEHOLDER_WALL : VaelithBlocks.PLACEHOLDER_FLOOR).get().defaultBlockState());
        if (front) {
            brush.put(x, walk + 1, z, stone);
            if (Math.floorMod(x + z, MERLON_EVERY) < MERLON_EVERY / 2) {
                brush.put(x, walk + 2, z, stone);
            }
        }
    }

    private boolean isFace(int side, int x, int z) {
        return KingdomGroundPiece.behindFront(wall.rect(), side, x, z) == 0;
    }

    private void buttress(Brush brush, Buttress post) {
        int x = post.at().x();
        int z = post.at().z();
        int top = wall.level() + wall.height() - BUTTRESS_BELOW_THE_TOP;
        for (int y = wall.level(); y < top; y++) {
            brush.put(x, y, z, (y < wall.level() + PLINTH ? VaelithBlocks.PLACEHOLDER_WALL_ALT : VaelithBlocks.PLACEHOLDER_PILLAR).get().defaultBlockState());
        }
        brush.put(x, top, z, KingdomGroundPiece.stair(VaelithBlocks.PLACEHOLDER_STAIRS.get().defaultBlockState(), post.side() + 2));
    }
}
