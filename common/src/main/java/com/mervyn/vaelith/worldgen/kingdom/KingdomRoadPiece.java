package com.mervyn.vaelith.worldgen.kingdom;

import com.mervyn.vaelith.registry.VaelithBlocks;
import com.mervyn.vaelith.registry.VaelithStructures;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.RoadKind;
import com.mervyn.vaelith.block.LampBlock;
import com.mervyn.vaelith.block.StatueBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.ResourceLocation;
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

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class KingdomRoadPiece extends StructurePiece {

    private final RoadKind kind;
    private final boolean alongX;
    private final int floorY;
    private final int[] lamps;
    private final int[] innerLamps;
    private final String palette;
    private final RoadSet roads;
    private final int[] junctions;

    public KingdomRoadPiece(RoadKind kind, boolean alongX, BoundingBox box, int floorY, int[] lamps, int[] innerLamps, String palette, RoadSet roads, int[] junctions) {
        super(VaelithStructures.KINGDOM_ROAD.get(), 1, box);
        this.kind = kind;
        this.alongX = alongX;
        this.floorY = floorY;
        this.lamps = lamps;
        this.innerLamps = innerLamps;
        this.palette = palette;
        this.roads = roads;
        this.junctions = junctions;
    }

    public KingdomRoadPiece(CompoundTag tag) {
        super(VaelithStructures.KINGDOM_ROAD.get(), tag);
        this.kind = RoadKind.values()[Math.floorMod(tag.getInt("Kind"), RoadKind.values().length)];
        this.alongX = tag.getBoolean("AlongX");
        this.floorY = tag.getInt("FY");
        this.lamps = tag.getIntArray("Lamps");
        this.innerLamps = tag.getIntArray("InnerLamps");
        this.palette = tag.getString("Palette");
        this.roads = RoadSet.CODEC.parse(NbtOps.INSTANCE, tag.get("Roads")).getOrThrow();
        this.junctions = tag.getIntArray("Junctions");
    }

    public RoadKind kind() {
        return kind;
    }

    public String palette() {
        return palette;
    }

    @Override
    protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
        tag.putInt("Kind", kind.ordinal());
        tag.putBoolean("AlongX", alongX);
        tag.putInt("FY", floorY);
        tag.putIntArray("Lamps", lamps);
        tag.putIntArray("InnerLamps", innerLamps);
        tag.putString("Palette", palette);
        tag.put("Roads", RoadSet.CODEC.encodeStart(NbtOps.INSTANCE, roads).getOrThrow());
        tag.putIntArray("Junctions", junctions);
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
                if (inJunction(x, z)) {
                    continue;
                }
                paint.place(level, pos.set(x, floorY - 1, z), BuiltInRegistries.BLOCK.get(paving(x, z)).defaultBlockState());
                for (int y = floorY; y <= floorY + 2; y++) {
                    if (!level.getBlockState(pos.set(x, y, z)).isAir()) {
                        level.setBlock(pos, Blocks.CAVE_AIR.defaultBlockState(), 2);
                    }
                }
            }
        }
        light(level, paint, pos, lamps, true, x0, x1, z0, z1);
        light(level, paint, pos, innerLamps, false, x0, x1, z0, z1);
        statueSpots().forEach((spot, facing) -> statue(level, paint, box, spot.getX(), spot.getZ(), facing));
    }

    private void light(WorldGenLevel level, KingdomPalette paint, BlockPos.MutableBlockPos pos, int[] spots, boolean lit, int x0, int x1, int z0, int z1) {
        for (int i = 0; i + 1 < spots.length; i += 2) {
            int x = spots[i];
            int z = spots[i + 1];
            if (x < x0 || x > x1 || z < z0 || z > z1) {
                continue;
            }
            paint.place(level, pos.set(x, floorY, z), VaelithBlocks.PLACEHOLDER_WALL_ALT.get().defaultBlockState());
            for (int h = 1; h <= roads.lampPostHeight(); h++) {
                paint.place(level, pos.set(x, floorY + h, z), VaelithBlocks.PLACEHOLDER_PARAPET.get().defaultBlockState());
            }
            paint.place(level, pos.set(x, floorY + 1 + roads.lampPostHeight(), z), VaelithBlocks.PLACEHOLDER_LANTERN.get().defaultBlockState().setValue(LampBlock.LIT, lit));
        }
    }

    private Map<BlockPos, Direction> statueSpots() {
        return kind == RoadKind.PLAZA ? roads.statueSpots(boundingBox, floorY) : Map.of();
    }

    public List<BlockPos> obstacles() {
        List<BlockPos> obstacles = new ArrayList<>(statueSpots().keySet());
        obstacles.addAll(at(lamps, floorY));
        obstacles.addAll(at(innerLamps, floorY));
        return obstacles;
    }

    public List<BlockPos> innerLanterns() {
        return at(innerLamps, floorY + 1 + roads.lampPostHeight());
    }

    private static List<BlockPos> at(int[] spots, int y) {
        List<BlockPos> found = new ArrayList<>();
        for (int i = 0; i + 1 < spots.length; i += 2) {
            found.add(new BlockPos(spots[i], y, spots[i + 1]));
        }
        return found;
    }

    public Map<BlockPos, Block> placeholders(Set<Block> wanted) {
        Map<BlockPos, Block> found = new HashMap<>();
        for (int x = boundingBox.minX(); x <= boundingBox.maxX(); x++) {
            for (int z = boundingBox.minZ(); z <= boundingBox.maxZ(); z++) {
                if (!inJunction(x, z)) {
                    found.put(new BlockPos(x, floorY - 1, z), BuiltInRegistries.BLOCK.get(paving(x, z)));
                }
            }
        }
        obstacles().forEach(foot -> found.put(foot.atY(floorY), VaelithBlocks.PLACEHOLDER_WALL_ALT.get()));
        found.values().retainAll(wanted);
        return found;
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

    private boolean inJunction(int x, int z) {
        for (int i = 0; i < junctions.length; i += 4) {
            if (x >= junctions[i] && z >= junctions[i + 1] && x <= junctions[i + 2] && z <= junctions[i + 3]) {
                return true;
            }
        }
        return false;
    }

    private ResourceLocation paving(int x, int z) {
        if (kind != RoadKind.PLAZA) {
            List<ResourceLocation> profile = (kind == RoadKind.AVENUE ? roads.avenue() : roads.street()).profile();
            return profile.get(alongX ? z - boundingBox.minZ() : x - boundingBox.minX());
        }
        RoadSet.Plaza plaza = roads.plaza();
        int lx = x - boundingBox.minX();
        int lz = z - boundingBox.minZ();
        int sx = boundingBox.getXSpan();
        int sz = boundingBox.getZSpan();
        int border = plaza.borderWidth();
        if (lx < border || lz < border || lx >= sx - border || lz >= sz - border) {
            return plaza.border();
        }
        return plaza.inside(lx - sx / 2, lz - sz / 2);
    }
}
