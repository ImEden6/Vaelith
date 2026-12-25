package com.mervyn.vaelith.worldgen.kingdom;

import com.mervyn.vaelith.registry.VaelithStructures;
import com.mervyn.vaelith.worldgen.kingdom.KingdomGround.Trait;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Point;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Portal;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Map;
import java.util.Set;

public class KingdomCavernPiece extends StructurePiece implements Mendable {

    private static final int SPILL = 16;
    private static final BlockState STONE = Blocks.STONE.defaultBlockState();
    private static final BlockState DEEPSLATE = Blocks.DEEPSLATE.defaultBlockState();
    private static final int RIM_MARGIN = 10;

    private final BlockPos origin;
    private final KingdomCavern cavern;
    private final KingdomGround ground;
    private final Portal portal;
    private final List<Point> crowns;
    private final String palette;
    @Nullable
    private final ResourceLocation biome;

    public KingdomCavernPiece(BlockPos origin, KingdomCavern cavern, KingdomGround ground, Portal portal, List<Point> crowns, String palette, @Nullable ResourceLocation biome) {
        super(VaelithStructures.KINGDOM_CAVERN.get(), 0, box(origin, cavern, ground));
        this.origin = origin;
        this.cavern = cavern;
        this.ground = ground;
        this.portal = portal;
        this.crowns = crowns;
        this.palette = palette;
        this.biome = biome;
    }

    public KingdomCavernPiece(CompoundTag tag) {
        super(VaelithStructures.KINGDOM_CAVERN.get(), tag);
        this.origin = BlockPos.of(tag.getLong("Origin"));
        this.cavern = KingdomCavern.CODEC.parse(NbtOps.INSTANCE, tag.get("Cavern")).getOrThrow();
        this.ground = KingdomGround.load(tag.getCompound("Ground"));
        this.portal = Portal.CODEC.parse(NbtOps.INSTANCE, tag.get("Portal")).getOrThrow();
        this.crowns = Point.CODEC.listOf().parse(NbtOps.INSTANCE, tag.get("Crowns")).getOrThrow();
        this.palette = tag.getString("Palette");
        this.biome = tag.contains("Biome") ? ResourceLocation.parse(tag.getString("Biome")) : null;
    }

    private static BoundingBox box(BlockPos origin, KingdomCavern cavern, KingdomGround ground) {
        int e = cavern.extent();
        return new BoundingBox(
                origin.getX() - e, origin.getY() + ground.lowest() - KingdomCavern.FOUNDATION, origin.getZ() - e,
                origin.getX() + e, origin.getY() + cavern.top(), origin.getZ() + e
        );
    }

    public KingdomCavern cavern() {
        return cavern;
    }

    public KingdomGround ground() {
        return ground;
    }

    public BlockPos origin() {
        return origin;
    }

    public int floorY() {
        return origin.getY();
    }

    public int centerX() {
        return origin.getX();
    }

    public int centerZ() {
        return origin.getZ();
    }

    public Portal portal() {
        return portal;
    }

    public BlockPos portalPos() {
        return origin.offset(portal.at().x(), portal.level(), portal.at().z());
    }

    @Nullable
    public ResourceLocation biome() {
        return biome;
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
        tag.put("Cavern", KingdomCavern.CODEC.encodeStart(NbtOps.INSTANCE, cavern).getOrThrow());
        tag.put("Ground", ground.save());
        tag.put("Portal", Portal.CODEC.encodeStart(NbtOps.INSTANCE, portal).getOrThrow());
        tag.put("Crowns", Point.CODEC.listOf().encodeStart(NbtOps.INSTANCE, crowns).getOrThrow());
        tag.putString("Palette", palette);
        if (biome != null) {
            tag.putString("Biome", biome.toString());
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
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int x0 = Math.max(box.minX(), boundingBox.minX());
        int x1 = Math.min(box.maxX(), boundingBox.maxX());
        int z0 = Math.max(box.minZ(), boundingBox.minZ());
        int z1 = Math.min(box.maxZ(), boundingBox.maxZ());
        for (int x = x0; x <= x1; x++) {
            for (int z = z0; z <= z1; z++) {
                int dx = x - centerX();
                int dz = z - centerZ();
                if (cavern.inside(dx, dz)) {
                    carveColumn(level, pos, x, z, dx, dz);
                } else if (cavern.outsideDistance(dx, dz) <= KingdomCavern.SHELL) {
                    int top = shellTop(dx, dz);
                    for (int y = boundingBox.minY(); y <= top; y++) {
                        plug(level, pos.set(x, y, z));
                    }
                }
            }
        }
        sweepSpill(level, pos, chunkPos);
        if (biome != null) {
            stampBiome(level, chunkPos);
        }
    }

    private int shellTop(int dx, int dz) {
        int top = cavern.rimHeight() + RIM_MARGIN;
        for (int x = dx - KingdomCavern.SHELL; x <= dx + KingdomCavern.SHELL; x++) {
            for (int z = dz - KingdomCavern.SHELL; z <= dz + KingdomCavern.SHELL; z++) {
                if (cavern.inside(x, z)) {
                    top = Math.max(top, cavern.ceiling(x, z));
                }
            }
        }
        return floorY() + top;
    }

    private int bottom(int dx, int dz) {
        int lowest = ground.level(dx, dz);
        for (Direction side : Direction.Plane.HORIZONTAL) {
            lowest = Math.min(lowest, ground.level(dx + side.getStepX(), dz + side.getStepZ()));
        }
        return floorY() + lowest - KingdomCavern.FOUNDATION;
    }

    private void stampBiome(WorldGenLevel level, ChunkPos chunkPos) {
        Holder<Biome> stamped = level.registryAccess().registryOrThrow(Registries.BIOME)
                .getHolderOrThrow(ResourceKey.create(Registries.BIOME, biome));
        ChunkAccess chunk = level.getChunk(chunkPos.x, chunkPos.z);
        chunk.fillBiomesFromNoise((x, y, z, sampler) -> {
            int dx = QuartPos.toBlock(x) + 2 - centerX();
            int dz = QuartPos.toBlock(z) + 2 - centerZ();
            int h = QuartPos.toBlock(y) + 2 - floorY();
            return cavern.hasBiome(dx, h, dz, ground.lowest()) ? stamped : chunk.getNoiseBiome(x, y, z);
        }, level.getLevel().getChunkSource().randomState().sampler());
    }

    private void sweepSpill(WorldGenLevel level, BlockPos.MutableBlockPos pos, ChunkPos chunk) {
        int x0 = Math.max(chunk.getMinBlockX() - SPILL, boundingBox.minX());
        int x1 = Math.min(chunk.getMaxBlockX() + SPILL, boundingBox.maxX());
        int z0 = Math.max(chunk.getMinBlockZ() - SPILL, boundingBox.minZ());
        int z1 = Math.min(chunk.getMaxBlockZ() + SPILL, boundingBox.maxZ());
        for (int x = x0; x <= x1; x++) {
            for (int z = z0; z <= z1; z++) {
                if (chunk.x == SectionPos.blockToSectionCoord(x) && chunk.z == SectionPos.blockToSectionCoord(z)) {
                    continue;
                }
                int dx = x - centerX();
                int dz = z - centerZ();
                if (ground.kind(dx, dz).is(Trait.WET)) {
                    continue;
                }
                if (cavern.inside(dx, dz)) {
                    int floor = floorY() + ground.level(dx, dz);
                    int top = floorY() + cavern.ceiling(dx, dz);
                    int roof = floorY() + cavern.roof(dx, dz);
                    for (int y = bottom(dx, dz); y <= roof; y++) {
                        BlockState state = level.getBlockState(pos.set(x, y, z));
                        boolean open = y >= floor && y < top;
                        if (state.getBlock() instanceof LiquidBlock) {
                            level.setBlock(pos, open ? Blocks.CAVE_AIR.defaultBlockState() : rock(y), 2);
                        } else if (open && (state.is(Blocks.POINTED_DRIPSTONE) || state.is(Blocks.DRIPSTONE_BLOCK))) {
                            level.setBlock(pos, Blocks.CAVE_AIR.defaultBlockState(), 2);
                        } else if (sculk(state)) {
                            level.setBlock(pos, open ? Blocks.CAVE_AIR.defaultBlockState() : rock(y), 2);
                        }
                    }
                } else if (cavern.outsideDistance(dx, dz) <= KingdomCavern.SHELL) {
                    int top = shellTop(dx, dz);
                    for (int y = boundingBox.minY(); y <= top; y++) {
                        if (level.getBlockState(pos.set(x, y, z)).getBlock() instanceof LiquidBlock) {
                            level.setBlock(pos, rock(y), 2);
                        }
                    }
                }
            }
        }
    }

    private void carveColumn(WorldGenLevel level, BlockPos.MutableBlockPos pos, int x, int z, int dx, int dz) {
        int floor = floorY() + ground.level(dx, dz);
        int top = floorY() + cavern.ceiling(dx, dz);
        for (int y = bottom(dx, dz); y < floor; y++) {
            BlockState state = level.getBlockState(pos.set(x, y, z));
            if (y == floor - 1 || !state.isSolidRender(level, pos) || state.getBlock() instanceof FallingBlock || sculk(state)) {
                level.setBlock(pos, rock(y), 2);
            }
        }
        for (int y = floor; y < top; y++) {
            if (!level.getBlockState(pos.set(x, y, z)).is(Blocks.CAVE_AIR)) {
                level.setBlock(pos, Blocks.CAVE_AIR.defaultBlockState(), 2);
            }
        }
        int roof = floorY() + cavern.roof(dx, dz);
        for (int y = top; y <= roof; y++) {
            plug(level, pos.set(x, y, z));
        }
    }

    private void plug(WorldGenLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (!state.isSolidRender(level, pos) || state.getBlock() instanceof FallingBlock || sculk(state)) {
            level.setBlock(pos, rock(pos.getY()), 2);
        }
    }

    private static boolean sculk(BlockState state) {
        return state.is(Blocks.SCULK) || state.is(Blocks.SCULK_VEIN) || state.is(Blocks.SCULK_SENSOR)
                || state.is(Blocks.CALIBRATED_SCULK_SENSOR) || state.is(Blocks.SCULK_SHRIEKER) || state.is(Blocks.SCULK_CATALYST);
    }

    private static BlockState rock(int y) {
        return y < 0 ? DEEPSLATE : STONE;
    }
}
