package com.mervyn.vaelith.worldgen.kingdom;

import com.mervyn.vaelith.registry.VaelithBlocks;
import com.mervyn.vaelith.registry.VaelithStructures;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.MultifaceBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;

public class KingdomCavernPiece extends StructurePiece {

    private static final int SPILL = 16;
    private static final BlockState STONE = Blocks.STONE.defaultBlockState();
    private static final BlockState DEEPSLATE = Blocks.DEEPSLATE.defaultBlockState();
    private static final BlockState LICHEN = Blocks.GLOW_LICHEN.defaultBlockState().setValue(MultifaceBlock.getFaceProperty(Direction.UP), true);

    private final int centerX;
    private final int centerZ;
    private final int floorY;
    private final KingdomCavern cavern;
    private final int[] pillars;
    private final int[] lamps;
    private final String palette;
    private final ResourceLocation biome;

    public KingdomCavernPiece(int centerX, int floorY, int centerZ, KingdomCavern cavern, int[] pillars, int[] lamps, String palette,
                              ResourceLocation biome) {
        super(VaelithStructures.KINGDOM_CAVERN.get(), 0, box(centerX, floorY, centerZ, cavern));
        this.centerX = centerX;
        this.centerZ = centerZ;
        this.floorY = floorY;
        this.cavern = cavern;
        this.pillars = pillars;
        this.lamps = lamps;
        this.palette = palette;
        this.biome = biome;
    }

    public KingdomCavernPiece(CompoundTag tag) {
        super(VaelithStructures.KINGDOM_CAVERN.get(), tag);
        this.centerX = tag.getInt("CX");
        this.centerZ = tag.getInt("CZ");
        this.floorY = tag.getInt("FY");
        this.cavern = new KingdomCavern(tag.getInt("RX"), tag.getInt("RZ"), tag.getInt("Dome"), tag.getInt("Rim"), tag.getLong("Seed"));
        this.pillars = tag.getIntArray("Pillars");
        this.lamps = tag.getIntArray("Lamps");
        this.palette = tag.getString("Palette");
        this.biome = tag.contains("Biome") ? ResourceLocation.parse(tag.getString("Biome")) : null;
    }

    private static BoundingBox box(int cx, int fy, int cz, KingdomCavern cavern) {
        int e = cavern.extent();
        return new BoundingBox(
                cx - e, fy - KingdomCavern.FOUNDATION, cz - e,
                cx + e, fy + cavern.domeHeight() + KingdomCavern.SHELL + 4, cz + e
        );
    }

    public KingdomCavern cavern() {
        return cavern;
    }

    public int floorY() {
        return floorY;
    }

    public int centerX() {
        return centerX;
    }

    public int centerZ() {
        return centerZ;
    }

    public ResourceLocation biome() {
        return biome;
    }

    public boolean pillarNear(int dx, int dz) {
        return nearestPillar(dx, dz) >= 0;
    }

    @Override
    protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
        tag.putInt("CX", centerX);
        tag.putInt("CZ", centerZ);
        tag.putInt("FY", floorY);
        tag.putInt("RX", cavern.radiusX());
        tag.putInt("RZ", cavern.radiusZ());
        tag.putInt("Dome", cavern.domeHeight());
        tag.putInt("Rim", cavern.rimHeight());
        tag.putLong("Seed", cavern.seed());
        tag.putIntArray("Pillars", pillars);
        tag.putIntArray("Lamps", lamps);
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
        int bottom = floorY - KingdomCavern.FOUNDATION;
        for (int x = x0; x <= x1; x++) {
            for (int z = z0; z <= z1; z++) {
                int dx = x - centerX;
                int dz = z - centerZ;
                if (cavern.inside(dx, dz)) {
                    carveColumn(level, pos, x, z, dx, dz, bottom);
                } else if (cavern.outsideDistance(dx, dz) <= KingdomCavern.SHELL) {
                    int top = floorY + cavern.rimHeight() + 10;
                    for (int y = bottom; y <= top; y++) {
                        plug(level, pos.set(x, y, z));
                    }
                }
            }
        }
        sweepSpill(level, pos, chunkPos, bottom);
        hangLamps(level, box, pos);
        if (biome != null) {
            stampBiome(level, chunkPos);
        }
    }

    private void stampBiome(WorldGenLevel level, ChunkPos chunkPos) {
        Holder<Biome> stamped = level.registryAccess().registryOrThrow(Registries.BIOME)
                .getHolderOrThrow(ResourceKey.create(Registries.BIOME, biome));
        ChunkAccess chunk = level.getChunk(chunkPos.x, chunkPos.z);
        chunk.fillBiomesFromNoise((x, y, z, sampler) -> {
            int dx = QuartPos.toBlock(x) + 2 - centerX;
            int dz = QuartPos.toBlock(z) + 2 - centerZ;
            int h = QuartPos.toBlock(y) + 2 - floorY;
            return cavern.inside(dx, dz) && h >= cavern.floor(dx, dz) - 4 && h <= cavern.ceiling(dx, dz) + KingdomCavern.SHELL
                    ? stamped
                    : chunk.getNoiseBiome(x, y, z);
        }, level.getLevel().getChunkSource().randomState().sampler());
    }

    private void sweepSpill(WorldGenLevel level, BlockPos.MutableBlockPos pos, ChunkPos chunk, int bottom) {
        int x0 = Math.max(chunk.getMinBlockX() - SPILL, boundingBox.minX());
        int x1 = Math.min(chunk.getMaxBlockX() + SPILL, boundingBox.maxX());
        int z0 = Math.max(chunk.getMinBlockZ() - SPILL, boundingBox.minZ());
        int z1 = Math.min(chunk.getMaxBlockZ() + SPILL, boundingBox.maxZ());
        for (int x = x0; x <= x1; x++) {
            for (int z = z0; z <= z1; z++) {
                if (chunk.x == SectionPos.blockToSectionCoord(x) && chunk.z == SectionPos.blockToSectionCoord(z)) {
                    continue;
                }
                int dx = x - centerX;
                int dz = z - centerZ;
                if (cavern.inside(dx, dz)) {
                    int ground = floorY + cavern.floor(dx, dz);
                    int top = floorY + cavern.ceiling(dx, dz);
                    int roof = floorY + cavern.roof(dx, dz);
                    for (int y = bottom; y <= roof; y++) {
                        BlockState state = level.getBlockState(pos.set(x, y, z));
                        boolean open = y >= ground && y < top;
                        if (state.getBlock() instanceof LiquidBlock) {
                            level.setBlock(pos, open ? Blocks.CAVE_AIR.defaultBlockState() : rock(y), 2);
                        } else if (open && (state.is(Blocks.POINTED_DRIPSTONE) || state.is(Blocks.DRIPSTONE_BLOCK))) {
                            level.setBlock(pos, Blocks.CAVE_AIR.defaultBlockState(), 2);
                        } else if (sculk(state)) {
                            level.setBlock(pos, open ? Blocks.CAVE_AIR.defaultBlockState() : rock(y), 2);
                        }
                    }
                } else if (cavern.outsideDistance(dx, dz) <= KingdomCavern.SHELL) {
                    int top = floorY + cavern.rimHeight() + 10;
                    for (int y = bottom; y <= top; y++) {
                        if (level.getBlockState(pos.set(x, y, z)).getBlock() instanceof LiquidBlock) {
                            level.setBlock(pos, rock(y), 2);
                        }
                    }
                }
            }
        }
    }

    private void carveColumn(WorldGenLevel level, BlockPos.MutableBlockPos pos, int x, int z, int dx, int dz, int bottom) {
        int ground = floorY + cavern.floor(dx, dz);
        int ceiling = cavern.ceiling(dx, dz);
        int top = floorY + ceiling;
        for (int y = bottom; y < ground; y++) {
            BlockState state = level.getBlockState(pos.set(x, y, z));
            if (y == ground - 1 || !state.isSolidRender(level, pos) || state.getBlock() instanceof FallingBlock || sculk(state)) {
                level.setBlock(pos, rock(y), 2);
            }
        }
        int pillar = nearestPillar(dx, dz);
        for (int y = ground; y < top; y++) {
            pos.set(x, y, z);
            if (pillar >= 0 && inPillar(pillar, dx, dz, y - floorY, ceiling)) {
                level.setBlock(pos, rock(y), 2);
            } else if (!level.getBlockState(pos).is(Blocks.CAVE_AIR)) {
                level.setBlock(pos, Blocks.CAVE_AIR.defaultBlockState(), 2);
            }
        }
        int roof = floorY + cavern.roof(dx, dz);
        for (int y = top; y <= roof; y++) {
            plug(level, pos.set(x, y, z));
        }
        if (pillar < 0) {
            dress(level, pos, x, z, dx, dz, ground, top);
        }
    }

    private void dress(WorldGenLevel level, BlockPos.MutableBlockPos pos, int x, int z, int dx, int dz, int ground, int top) {
        long seed = cavern.seed();
        double depth = cavern.depth(dx, dz);
        double moss = KingdomCavern.noise(seed + KingdomCavern.MOSS_SALT, dx, dz, KingdomCavern.MOSS_CELL) + (depth - 0.85) * 4.0;
        if (depth > 0.8 && moss > 0.35) {
            level.setBlock(pos.set(x, ground - 1, z), Blocks.MOSS_BLOCK.defaultBlockState(), 2);
            if (moss > 0.7 && KingdomCavern.hash01(seed + KingdomCavern.CARPET_SALT, dx, dz) < 0.6) {
                level.setBlock(pos.set(x, ground, z), Blocks.MOSS_CARPET.defaultBlockState(), 2);
            }
        }
        if (top - ground < 8) {
            return;
        }
        double roll = KingdomCavern.hash01(seed + KingdomCavern.CEILING_ROLL_SALT, dx, dz);
        double patch = KingdomCavern.noise(seed + KingdomCavern.CEILING_PATCH_SALT, dx, dz, KingdomCavern.CEILING_PATCH_CELL);
        pos.set(x, top - 1, z);
        if (patch > 0.2 && roll < 0.18) {
            level.setBlock(pos, LICHEN, 2);
        } else if (patch < -0.3 && roll < 0.08) {
            level.setBlock(pos, Blocks.HANGING_ROOTS.defaultBlockState(), 2);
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

    private int nearestPillar(int dx, int dz) {
        for (int i = 0; i + 2 < pillars.length; i += 3) {
            int r = pillars[i + 2] + 4;
            if (Math.abs(dx - pillars[i]) <= r && Math.abs(dz - pillars[i + 1]) <= r) {
                return i;
            }
        }
        return -1;
    }

    private boolean inPillar(int i, int dx, int dz, int h, int ceiling) {
        double ax = dx - pillars[i];
        double az = dz - pillars[i + 1];
        double dist = Math.sqrt(ax * ax + az * az);
        double low = Math.max(0.0, 1.0 - h / 7.0);
        double high = Math.max(0.0, 1.0 - (ceiling - h) / 7.0);
        double wobble = 0.6 * KingdomCavern.noise(cavern.seed() + i, dx + h, dz - h, KingdomCavern.PILLAR_WOBBLE_CELL);
        return dist <= pillars[i + 2] + 3.0 * (low * low + high * high) + wobble;
    }

    private void hangLamps(WorldGenLevel level, BoundingBox box, BlockPos.MutableBlockPos pos) {
        KingdomPalette paint = null;
        for (int i = 0; i + 1 < lamps.length; i += 2) {
            int x = centerX + lamps[i];
            int z = centerZ + lamps[i + 1];
            if (x < box.minX() || x > box.maxX() || z < box.minZ() || z > box.maxZ()) {
                continue;
            }
            int ceiling = cavern.ceiling(lamps[i], lamps[i + 1]);
            int lantern = Math.max(14, ceiling - 12);
            if (lantern >= ceiling - 1) {
                continue;
            }
            for (int h = lantern + 1; h < ceiling; h++) {
                level.setBlock(pos.set(x, floorY + h, z), Blocks.CHAIN.defaultBlockState(), 2);
            }
            if (paint == null) {
                paint = KingdomPalette.resolve(level.registryAccess(), palette);
            }
            paint.place(level, pos.set(x, floorY + lantern, z).immutable(),
                    VaelithBlocks.PLACEHOLDER_LANTERN.get().defaultBlockState().setValue(LanternBlock.HANGING, true));
        }
    }

    private static BlockState rock(int y) {
        return y < 0 ? DEEPSLATE : STONE;
    }
}
