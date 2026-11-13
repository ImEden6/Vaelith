package com.mervyn.vaelith.worldgen.kingdom;

import com.mervyn.vaelith.registry.VaelithBlocks;
import com.mervyn.vaelith.registry.VaelithStructures;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.RoadKind;
import com.mervyn.vaelith.block.StatueBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;

public class KingdomRoadPiece extends StructurePiece {

    private final RoadKind kind;
    private final boolean alongX;
    private final int floorY;
    private final int[] lamps;
    private final String palette;
    private final RoadStyle style;
    private final int[] cross;

    public KingdomRoadPiece(RoadKind kind, boolean alongX, BoundingBox box, int floorY, int[] lamps, String palette, RoadStyle style) {
        this(kind, alongX, box, floorY, lamps, palette, style, new int[0]);
    }

    public KingdomRoadPiece(RoadKind kind, boolean alongX, BoundingBox box, int floorY, int[] lamps, String palette, RoadStyle style, int[] cross) {
        super(VaelithStructures.KINGDOM_ROAD.get(), 1, box);
        this.kind = kind;
        this.alongX = alongX;
        this.floorY = floorY;
        this.lamps = lamps;
        this.palette = palette;
        this.style = style;
        this.cross = cross;
    }

    public KingdomRoadPiece(CompoundTag tag) {
        super(VaelithStructures.KINGDOM_ROAD.get(), tag);
        this.kind = RoadKind.values()[Math.floorMod(tag.getInt("Kind"), RoadKind.values().length)];
        this.alongX = tag.getBoolean("AlongX");
        this.floorY = tag.getInt("FY");
        this.lamps = tag.getIntArray("Lamps");
        this.palette = tag.getString("Palette");
        this.style = RoadStyle.CODEC.parse(NbtOps.INSTANCE, tag.get("Style")).result().orElse(RoadStyle.DEFAULT);
        this.cross = tag.getIntArray("Cross");
    }

    public RoadKind kind() {
        return kind;
    }

    @Override
    protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
        tag.putInt("Kind", kind.ordinal());
        tag.putBoolean("AlongX", alongX);
        tag.putInt("FY", floorY);
        tag.putIntArray("Lamps", lamps);
        tag.putString("Palette", palette);
        RoadStyle.CODEC.encodeStart(NbtOps.INSTANCE, style).result().ifPresent(t -> tag.put("Style", t));
        if (cross.length > 0) {
            tag.putIntArray("Cross", cross);
        }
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
        KingdomPalette paint = KingdomPalette.resolve(level.registryAccess(), palette);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int x0 = Math.max(box.minX(), boundingBox.minX());
        int x1 = Math.min(box.maxX(), boundingBox.maxX());
        int z0 = Math.max(box.minZ(), boundingBox.minZ());
        int z1 = Math.min(box.maxZ(), boundingBox.maxZ());
        for (int x = x0; x <= x1; x++) {
            for (int z = z0; z <= z1; z++) {
                Block block = paving(x, z);
                if (block != null) {
                    paint.place(level, pos.set(x, floorY - 1, z), block.defaultBlockState());
                }
                for (int y = floorY; y <= floorY + 2; y++) {
                    if (!level.getBlockState(pos.set(x, y, z)).isAir()) {
                        level.setBlock(pos, Blocks.CAVE_AIR.defaultBlockState(), 2);
                    }
                }
            }
        }
        for (int i = 0; i + 1 < lamps.length; i += 2) {
            int x = lamps[i];
            int z = lamps[i + 1];
            if (x < x0 || x > x1 || z < z0 || z > z1) {
                continue;
            }
            paint.place(level, pos.set(x, floorY, z), VaelithBlocks.PLACEHOLDER_WALL_ALT.get().defaultBlockState());
            for (int h = 1; h <= style.lampPostHeight(); h++) {
                paint.place(level, pos.set(x, floorY + h, z), VaelithBlocks.PLACEHOLDER_PARAPET.get().defaultBlockState());
            }
            paint.place(level, pos.set(x, floorY + 1 + style.lampPostHeight(), z), VaelithBlocks.PLACEHOLDER_LANTERN.get().defaultBlockState());
        }
        if (kind == RoadKind.PLAZA && style.plazaStatues()) {
            int minX = boundingBox.minX() + style.plazaBorder();
            int maxX = boundingBox.maxX() - style.plazaBorder();
            int minZ = boundingBox.minZ() + style.plazaBorder();
            int maxZ = boundingBox.maxZ() - style.plazaBorder();
            int cx = (boundingBox.minX() + boundingBox.maxX()) / 2;
            int cz = (boundingBox.minZ() + boundingBox.maxZ()) / 2;
            int mouth = KingdomPlanner.AVENUE_HALF + 2;
            statue(level, paint, box, minX, minZ, Direction.SOUTH);
            statue(level, paint, box, maxX, minZ, Direction.SOUTH);
            statue(level, paint, box, minX, maxZ, Direction.NORTH);
            statue(level, paint, box, maxX, maxZ, Direction.NORTH);
            for (int side = -1; side <= 1; side += 2) {
                statue(level, paint, box, cx + side * mouth, minZ, Direction.NORTH);
                statue(level, paint, box, cx + side * mouth, maxZ, Direction.SOUTH);
                statue(level, paint, box, minX, cz + side * mouth, Direction.WEST);
                statue(level, paint, box, maxX, cz + side * mouth, Direction.EAST);
            }
        }
    }

    private void statue(WorldGenLevel level, KingdomPalette paint, BoundingBox box, int x, int z, Direction facing) {
        if (!box.isInside(x, floorY, z)) {
            return;
        }
        BlockState lower = VaelithBlocks.PLACEHOLDER_STATUE.get().defaultBlockState().setValue(StatueBlock.FACING, facing);
        paint.place(level, new BlockPos(x, floorY, z), VaelithBlocks.PLACEHOLDER_WALL_ALT.get().defaultBlockState());
        paint.place(level, new BlockPos(x, floorY + 1, z), lower);
        paint.place(level, new BlockPos(x, floorY + 2, z), lower.setValue(StatueBlock.HALF, DoubleBlockHalf.UPPER));
    }

    private Block paving(int x, int z) {
        boolean shared = false;
        boolean mouth = false;
        int band = kind == RoadKind.PLAZA ? style.plazaBorder() : 1;
        for (int i = 0; i + 5 < cross.length; i += 6) {
            int minX = cross[i];
            int minZ = cross[i + 1];
            int maxX = cross[i + 2];
            int maxZ = cross[i + 3];
            if (x >= minX && x <= maxX && z >= minZ && z <= maxZ) {
                if (cross[i + 4] < kind.ordinal()) {
                    return null;
                }
                shared |= cross[i + 4] == kind.ordinal();
            }
            if (cross[i + 4] < kind.ordinal()) {
                continue;
            }
            int reachX = cross[i + 5] == 1 ? band : -1;
            int reachZ = cross[i + 5] == 1 ? -1 : band;
            mouth |= x >= minX - reachX && x <= maxX + reachX && z >= minZ - reachZ && z <= maxZ + reachZ;
        }
        if (shared) {
            return VaelithBlocks.PLACEHOLDER_FLOOR.get();
        }
        int across = alongX ? z - boundingBox.minZ() : x - boundingBox.minX();
        int width = alongX ? boundingBox.getZSpan() : boundingBox.getXSpan();
        boolean edge = !mouth && (across == 0 || across == width - 1);
        return switch (kind) {
            case PLAZA -> {
                int lx = x - boundingBox.minX();
                int lz = z - boundingBox.minZ();
                int sx = boundingBox.getXSpan();
                int sz = boundingBox.getZSpan();
                int border = style.plazaBorder();
                if (!mouth && (lx < border || lz < border || lx >= sx - border || lz >= sz - border)) {
                    yield VaelithBlocks.PLACEHOLDER_TRIM.get();
                }
                int grid = style.plazaGrid();
                int cx = lx - sx / 2;
                int cz = lz - sz / 2;
                yield grid > 0 && (cx % grid == 0 || cz % grid == 0) ? VaelithBlocks.PLACEHOLDER_WALL_ALT.get() : VaelithBlocks.PLACEHOLDER_FLOOR.get();
            }
            case AVENUE -> edge ? VaelithBlocks.PLACEHOLDER_TRIM.get()
                    : style.avenueSpine() && across == width / 2 ? VaelithBlocks.PLACEHOLDER_WALL_ALT.get() : VaelithBlocks.PLACEHOLDER_FLOOR.get();
            case STREET -> edge ? VaelithBlocks.PLACEHOLDER_WALL_ALT.get() : VaelithBlocks.PLACEHOLDER_FLOOR.get();
        };
    }
}
