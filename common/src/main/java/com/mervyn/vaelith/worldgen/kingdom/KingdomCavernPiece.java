package com.mervyn.vaelith.worldgen.kingdom;

import com.mervyn.vaelith.Constants;
import com.mervyn.vaelith.registry.VaelithBlocks;
import com.mervyn.vaelith.registry.VaelithStructures;
import com.mervyn.vaelith.worldgen.kingdom.CavernSet.Columns;
import com.mervyn.vaelith.worldgen.kingdom.CavernSet.Tiers;
import com.mervyn.vaelith.worldgen.kingdom.KingdomCavern.StarShape;
import com.mervyn.vaelith.worldgen.kingdom.KingdomCavern.Vein;
import com.mervyn.vaelith.worldgen.kingdom.KingdomGround.Kind;
import com.mervyn.vaelith.worldgen.kingdom.KingdomGround.Trait;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Point;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Portal;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Rect;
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
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.ChunkStatus;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.IntStream;
import java.util.stream.Stream;

public class KingdomCavernPiece extends StructurePiece implements Mendable {

    public static final TagKey<Block> SWEPT = TagKey.create(Registries.BLOCK, new ResourceLocation(Constants.MOD_ID, "swept_from_cities"));

    private static final BlockState STONE = Blocks.STONE.defaultBlockState();
    private static final BlockState DEEPSLATE = Blocks.DEEPSLATE.defaultBlockState();
    private static final BlockState AIR = Blocks.CAVE_AIR.defaultBlockState();
    private static final BlockState STAR_RAY = Blocks.CALCITE.defaultBlockState();
    private static final int CLOSED = Integer.MIN_VALUE;
    private static final int CROWN_REACH = 3;
    private static final int CROWN_INNER = 7;
    private static final int CROWN_OUTER = 10;

    private final BlockPos origin;
    private final KingdomCavern cavern;
    private final KingdomGround ground;
    private final Portal portal;
    private final List<Point> crowns;
    private final String palette;
    @Nullable
    private final ResourceLocation biome;
    private final int flat;
    private final int landmarkBack;
    private final List<Vein> veins;
    private final Map<BlockPos, BlockState> stars;

    public KingdomCavernPiece(BlockPos origin, KingdomCavern cavern, KingdomGround ground, Portal portal, List<Point> crowns, String palette, @Nullable ResourceLocation biome) {
        super(VaelithStructures.KINGDOM_CAVERN.get(), 0, box(origin, cavern, ground));
        this.origin = origin;
        this.cavern = cavern;
        this.ground = ground;
        this.portal = portal;
        this.crowns = crowns;
        this.palette = palette;
        this.biome = biome;
        this.flat = flat(ground);
        this.landmarkBack = landmarkBack(ground, cavern.turns());
        this.veins = cavern.veins();
        this.stars = Brush.record(BlockPos.ZERO, this::stars);
    }

    public KingdomCavernPiece(CompoundTag tag) {
        super(VaelithStructures.KINGDOM_CAVERN.get(), tag);
        this.origin = BlockPos.of(tag.getLong("Origin"));
        this.cavern = KingdomCavern.CODEC.parse(NbtOps.INSTANCE, tag.get("Cavern")).getOrThrow(false, Constants.LOG::error);
        this.ground = KingdomGround.load(tag.getCompound("Ground"));
        this.portal = Portal.CODEC.parse(NbtOps.INSTANCE, tag.get("Portal")).getOrThrow(false, Constants.LOG::error);
        this.crowns = Point.CODEC.listOf().parse(NbtOps.INSTANCE, tag.get("Crowns")).getOrThrow(false, Constants.LOG::error);
        this.palette = tag.getString("Palette");
        this.biome = tag.contains("Biome") ? new ResourceLocation(tag.getString("Biome")) : null;
        this.flat = flat(ground);
        this.landmarkBack = landmarkBack(ground, cavern.turns());
        this.veins = cavern.veins();
        this.stars = Brush.record(BlockPos.ZERO, this::stars);
    }

    private static BoundingBox box(BlockPos origin, KingdomCavern cavern, KingdomGround ground) {
        int e = cavern.extent();
        return new BoundingBox(
                origin.getX() - e, origin.getY() + ground.lowest() - KingdomCavern.FOUNDATION, origin.getZ() - e,
                origin.getX() + e, origin.getY() + cavern.top(), origin.getZ() + e
        );
    }

    private static int flat(KingdomGround ground) {
        return cells(ground).filter(at -> ground.kind(at.x(), at.z()) == Kind.BARE).mapToInt(at -> ground.level(at.x(), at.z())).min().orElse(0);
    }

    private static int landmarkBack(KingdomGround ground, int turns) {
        return cells(ground).filter(at -> ground.kind(at.x(), at.z()) == Kind.BUILDING && ground.quarter(at.x(), at.z()) == KingdomGround.LANDMARK)
                .mapToInt(at -> at.turned(-turns).z()).min().orElse(0);
    }

    private static Stream<Point> cells(KingdomGround ground) {
        Rect area = ground.area();
        return IntStream.rangeClosed(area.minX(), area.maxX()).boxed()
                .flatMap(x -> IntStream.rangeClosed(area.minZ(), area.maxZ()).mapToObj(z -> new Point(x, z)));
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
    public String palette() {
        return palette;
    }

    @Override
    public Map<BlockPos, Block> placeholders(Set<Block> wanted) {
        return Brush.placeholders(origin, wanted, this::hang);
    }

    @Override
    public List<BlockPos> deadLights() {
        return Brush.deadLights(origin, this::hang);
    }

    @Override
    protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
        tag.putLong("Origin", origin.asLong());
        tag.put("Cavern", KingdomCavern.CODEC.encodeStart(NbtOps.INSTANCE, cavern).getOrThrow(false, Constants.LOG::error));
        tag.put("Ground", ground.save());
        tag.put("Portal", Portal.CODEC.encodeStart(NbtOps.INSTANCE, portal).getOrThrow(false, Constants.LOG::error));
        tag.put("Crowns", Point.CODEC.listOf().encodeStart(NbtOps.INSTANCE, crowns).getOrThrow(false, Constants.LOG::error));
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
        int minX = Math.max(box.minX(), boundingBox.minX()) - centerX();
        int maxX = Math.min(box.maxX(), boundingBox.maxX()) - centerX();
        int minZ = Math.max(box.minZ(), boundingBox.minZ()) - centerZ();
        int maxZ = Math.min(box.maxZ(), boundingBox.maxZ()) - centerZ();
        Hall hall = new Hall(new Rect(minX, minZ, maxX, maxZ));
        Rock rock = new Rock(hall.area);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int dx = minX; dx <= maxX; dx++) {
            for (int dz = minZ; dz <= maxZ; dz++) {
                pos.set(centerX() + dx, 0, centerZ() + dz);
                if (hall.inside(dx, dz)) {
                    carve(level, pos, hall, rock, dx, dz);
                } else {
                    seal(level, pos, hall, rock, dx, dz);
                }
            }
        }
        hang(Brush.onto(level, origin, box, palette));
        sweepSpill(level, chunkPos);
        if (biome != null) {
            ChunkPos.rangeClosed(chunkPos, 1).map(at -> level.getChunk(at.x, at.z))
                    .filter(chunk -> chunk.getPos().equals(chunkPos) || !chunk.getStatus().isOrAfter(ChunkStatus.FEATURES))
                    .forEach(chunk -> stampBiome(level, chunk));
        }
    }

    private final class Hall {

        private final Rect area;
        private final int[] ceilings;

        private Hall(Rect drawn) {
            this.area = drawn.inflate(KingdomCavern.SHELL);
            this.ceilings = new int[area.sizeX() * area.sizeZ()];
            for (int dx = area.minX(); dx <= area.maxX(); dx++) {
                for (int dz = area.minZ(); dz <= area.maxZ(); dz++) {
                    ceilings[cell(dx, dz)] = cavern.inside(dx, dz) ? cavern.ceiling(dx, dz) : CLOSED;
                }
            }
        }

        private int cell(int dx, int dz) {
            return (dx - area.minX()) * area.sizeZ() + dz - area.minZ();
        }

        private int ceiling(int dx, int dz) {
            return ceilings[cell(dx, dz)];
        }

        private boolean inside(int dx, int dz) {
            return ceiling(dx, dz) != CLOSED;
        }

        private int highestExposed(int dx, int dz) {
            int beside = Math.max(Math.max(ceiling(dx - 1, dz), ceiling(dx + 1, dz)), Math.max(ceiling(dx, dz - 1), ceiling(dx, dz + 1)));
            return Math.max(ceiling(dx, dz), beside);
        }

        private int highestNear(int dx, int dz) {
            int highest = CLOSED;
            for (int x = dx - KingdomCavern.SHELL; x <= dx + KingdomCavern.SHELL; x++) {
                for (int z = dz - KingdomCavern.SHELL; z <= dz + KingdomCavern.SHELL; z++) {
                    highest = Math.max(highest, ceiling(x, z));
                }
            }
            return highest;
        }

        private int lowestBeside(int dx, int dz) {
            int lowest = Integer.MAX_VALUE;
            for (Direction side : Direction.Plane.HORIZONTAL) {
                if (inside(dx + side.getStepX(), dz + side.getStepZ())) {
                    lowest = Math.min(lowest, KingdomGroundPiece.floor(ground, dx + side.getStepX(), dz + side.getStepZ()));
                }
            }
            return lowest;
        }
    }

    private final class Rock {

        private final int bottom = boundingBox.minY() - floorY();
        private final BlockState[] layers = IntStream.rangeClosed(bottom, boundingBox.maxY() - floorY()).mapToObj(y -> Brush.block(cavern.shape().vault().block(y))).toArray(BlockState[]::new);
        private final int vaultFrom = cavern.shape().vault().layers().stream().mapToInt(CavernSet.Layer::from).max().orElse(bottom);
        private final List<Vein> near;

        private Rock(Rect area) {
            Rect drawn = area.turned(-cavern.turns());
            this.near = veins.stream().filter(vein -> vein.reaches(drawn)).toList();
        }

        private BlockState wall(int y) {
            return layers[y - bottom];
        }

        private Face face(int dx, int dz) {
            Point at = new Point(dx, dz).turned(-cavern.turns());
            return new Face(at, near.isEmpty() ? near : near.stream().filter(vein -> vein.isNear(at)).toList());
        }

        private BlockState vault(int y) {
            return wall(Math.max(y, vaultFrom));
        }
    }

    private record Face(Point at, List<Vein> veins) {

        private BlockState block(int y, BlockState plain) {
            for (Vein vein : veins) {
                ResourceLocation block = vein.block(at, y);
                if (block != null) {
                    return Brush.block(block);
                }
            }
            return plain;
        }
    }

    private void carve(WorldGenLevel level, BlockPos.MutableBlockPos pos, Hall hall, Rock rock, int dx, int dz) {
        int floor = KingdomGroundPiece.floor(ground, dx, dz);
        int ceiling = hall.ceiling(dx, dz);
        int lowest = Math.min(floor, hall.lowestBeside(dx, dz));
        for (int y = lowest - KingdomCavern.FOUNDATION; y < floor; y++) {
            plug(level, pos.setY(floorY() + y));
        }
        Face face = rock.face(dx, dz);
        if (ground.kind(dx, dz) == Kind.BARE) {
            cover(level, pos, face, lowest, floor, dx, dz);
        }
        for (int y = floor; y < ceiling; y++) {
            if (!level.getBlockState(pos.setY(floorY() + y)).is(Blocks.CAVE_AIR)) {
                level.setBlock(pos, AIR, Brush.IN_PLACE);
            }
        }
        int seen = hall.highestExposed(dx, dz);
        for (int y = ceiling; y <= seen; y++) {
            level.setBlock(pos.setY(floorY() + y), face.block(y, rock.vault(y)), Brush.IN_PLACE);
        }
        for (int y = seen + 1; y <= seen + KingdomCavern.SHELL; y++) {
            plug(level, pos.setY(floorY() + y));
        }
        if (ceiling > floor && cavern.glows(dx, dz, landmarkBack)) {
            BlockState glow = Brush.block(cavern.shape().glow().block());
            level.setBlock(pos.setY(floorY() + ceiling - 1), glow.trySetValue(BlockStateProperties.UP, true), Brush.IN_PLACE);
        }
    }

    private void seal(WorldGenLevel level, BlockPos.MutableBlockPos pos, Hall hall, Rock rock, int dx, int dz) {
        int top = hall.highestNear(dx, dz);
        if (top == CLOSED) {
            return;
        }
        int from = hall.lowestBeside(dx, dz);
        int to = hall.highestExposed(dx, dz);
        Face face = rock.face(dx, dz);
        for (int y = boundingBox.minY() - floorY(); y <= top; y++) {
            pos.setY(floorY() + y);
            if (y >= from && y <= to) {
                level.setBlock(pos, face.block(y, rock.wall(y)), Brush.IN_PLACE);
            } else {
                plug(level, pos);
            }
        }
    }

    private void cover(WorldGenLevel level, BlockPos.MutableBlockPos pos, Face face, int lowest, int floor, int dx, int dz) {
        BlockState body = Brush.block(cavern.shape().rim() instanceof Columns columns ? columns.body() : ((Tiers) cavern.shape().rim()).body());
        for (int y = lowest; y < floor - 1; y++) {
            level.setBlock(pos.setY(floorY() + y), face.block(y, body), Brush.IN_PLACE);
        }
        level.setBlock(pos.setY(floorY() + floor - 1), Brush.block(rimTop(floor, dx, dz)), Brush.IN_PLACE);
    }

    private ResourceLocation rimTop(int floor, int dx, int dz) {
        CavernSet.Ground bare = cavern.shape().ground();
        if (cavern.shape().rim() instanceof Columns columns) {
            return floor > flat ? columns.top() : around(dx, dz).anyMatch(at -> ground.kind(at.x(), at.z()).is(Trait.PAVED)) ? bare.border() : bare.block();
        }
        Tiers tiers = (Tiers) cavern.shape().rim();
        return floor == flat && around(dx, dz).anyMatch(at -> cavern.inside(at.x(), at.z()) && ground.level(at.x(), at.z()) < floor) && cavern.hasLip(dx, dz, tiers.lipShare()) ? tiers.lip()
                : cavern.buttressTop(dx, dz).orElse(tiers.body());
    }

    private static Stream<Point> around(int dx, int dz) {
        return IntStream.rangeClosed(-1, 1).boxed().flatMap(x -> IntStream.rangeClosed(-1, 1).mapToObj(z -> new Point(dx + x, dz + z)));
    }

    private void hang(Brush brush) {
        stars.forEach((at, state) -> brush.put(at.getX(), at.getY(), at.getZ(), state));
        cavern.shape().crowns().ifPresent(set -> crowns.forEach(at -> crown(brush, at, set.height())));
    }

    private void stars(Brush brush) {
        cavern.shape().stars().map(CavernSet.Stars::block).map(Brush::block).ifPresent(lamp -> cavern.stars().forEach(star -> {
            Point at = star.at();
            int y = cavern.ceiling(at.x(), at.z()) - 1;
            brush.put(at.x(), y, at.z(), lamp.trySetValue(BlockStateProperties.LIT, star.lit()));
            BlockState ray = star.shape() == StarShape.CROSS ? STAR_RAY : lamp.trySetValue(BlockStateProperties.LIT, star.lit());
            star.shape().rays().mapToObj(side -> at.step(side + cavern.turns(), 1)).filter(beside -> cavern.ceiling(beside.x(), beside.z()) > y)
                    .forEach(beside -> brush.put(beside.x(), y, beside.z(), ray));
        }));
    }

    private void crown(Brush brush, Point at, int y) {
        for (int up = y; up < cavern.ceiling(at.x(), at.z()); up++) {
            brush.put(at.x(), up, at.z(), Blocks.CHAIN.defaultBlockState());
        }
        BlockState ring = VaelithBlocks.PLACEHOLDER_TRIM_SLAB.get().defaultBlockState().setValue(BlockStateProperties.SLAB_TYPE, SlabType.TOP);
        BlockState lantern = VaelithBlocks.PLACEHOLDER_LANTERN.get().defaultBlockState().setValue(BlockStateProperties.LIT, false).setValue(BlockStateProperties.HANGING, true);
        for (int dx = -CROWN_REACH; dx <= CROWN_REACH; dx++) {
            for (int dz = -CROWN_REACH; dz <= CROWN_REACH; dz++) {
                int far = dx * dx + dz * dz;
                boolean rim = far >= CROWN_INNER && far <= CROWN_OUTER;
                if (rim || far > 0 && (dx == 0 || dz == 0)) {
                    brush.put(at.x() + dx, y, at.z() + dz, ring);
                }
                if (rim && (dx + dz & 1) == 1) {
                    brush.put(at.x() + dx, y - 1, at.z() + dz, lantern);
                }
            }
        }
    }

    private void stampBiome(WorldGenLevel level, ChunkAccess chunk) {
        Holder<Biome> stamped = level.registryAccess().registryOrThrow(Registries.BIOME)
                .getHolderOrThrow(ResourceKey.create(Registries.BIOME, biome));
        int bottom = ground.lowest() - KingdomCavern.BIOME_EDGE;
        Map<Point, Integer> tops = new HashMap<>();
        chunk.fillBiomesFromNoise((x, y, z, sampler) -> {
            int top = tops.computeIfAbsent(new Point(x, z), at -> cavern.biomeTop(QuartPos.toBlock(x) + 2 - centerX(), QuartPos.toBlock(z) + 2 - centerZ()));
            int h = QuartPos.toBlock(y) + 2 - floorY();
            return h <= top && h >= bottom ? stamped : chunk.getNoiseBiome(x, y, z);
        }, Climate.empty());
    }

    private void sweepSpill(WorldGenLevel level, ChunkPos drawn) {
        for (ChunkPos beside : ChunkPos.rangeClosed(drawn, 1).toList()) {
            if (!beside.equals(drawn) && boundingBox.intersects(beside.getMinBlockX(), beside.getMinBlockZ(), beside.getMaxBlockX(), beside.getMaxBlockZ())) {
                sweep(level, level.getChunk(beside.x, beside.z));
            }
        }
    }

    private void sweep(WorldGenLevel level, ChunkAccess chunk) {
        ChunkPos where = chunk.getPos();
        Hall hall = null;
        for (int i = 0; i < chunk.getSectionsCount(); i++) {
            int bottom = SectionPos.sectionToBlockCoord(chunk.getSectionYFromSectionIndex(i));
            LevelChunkSection section = chunk.getSection(i);
            if (bottom > boundingBox.maxY() || bottom + SectionPos.SECTION_MAX_INDEX < boundingBox.minY() || !section.maybeHas(KingdomCavernPiece::spilled)) {
                continue;
            }
            if (hall == null) {
                hall = new Hall(new Rect(where.getMinBlockX() - centerX(), where.getMinBlockZ() - centerZ(), where.getMaxBlockX() - centerX(), where.getMaxBlockZ() - centerZ()));
            }
            for (BlockPos at : BlockPos.betweenClosed(where.getMinBlockX(), bottom, where.getMinBlockZ(), where.getMaxBlockX(), bottom + SectionPos.SECTION_MAX_INDEX, where.getMaxBlockZ())) {
                BlockState state = section.getBlockState(at.getX() & SectionPos.SECTION_MASK, at.getY() & SectionPos.SECTION_MASK, at.getZ() & SectionPos.SECTION_MASK);
                if (spilled(state)) {
                    sweep(level, hall, at, state);
                }
            }
        }
    }

    private void sweep(WorldGenLevel level, Hall hall, BlockPos pos, BlockState state) {
        int dx = pos.getX() - centerX();
        int dz = pos.getZ() - centerZ();
        int y = pos.getY() - floorY();
        if (!boundingBox.isInside(pos) || KingdomGroundPiece.wet(ground, dx, dz) || ground.kind(dx, dz) == Kind.CHASM && y == KingdomGroundPiece.floor(ground, dx, dz) - 1
                || state.is(Blocks.DRIPSTONE_BLOCK) && ground.kind(dx, dz) == Kind.BUILDING && y >= KingdomGroundPiece.floor(ground, dx, dz)) {
            return;
        }
        boolean inside = hall.inside(dx, dz);
        if (inside && y >= KingdomGroundPiece.floor(ground, dx, dz) && y < hall.ceiling(dx, dz)) {
            level.setBlock(pos, AIR, Brush.IN_PLACE);
        } else if (y <= (inside ? hall.highestExposed(dx, dz) + KingdomCavern.SHELL : hall.highestNear(dx, dz))) {
            level.setBlock(pos, rock(pos.getY()), Brush.IN_PLACE);
        }
    }

    private void plug(WorldGenLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (!state.isSolidRender(level, pos) || state.getBlock() instanceof FallingBlock || sculk(state)) {
            level.setBlock(pos, rock(pos.getY()), Brush.IN_PLACE);
        }
    }

    private static boolean spilled(BlockState state) {
        return state.getBlock() instanceof LiquidBlock || state.is(Blocks.POINTED_DRIPSTONE) || state.is(Blocks.DRIPSTONE_BLOCK) || sculk(state) || state.is(SWEPT);
    }

    private static boolean sculk(BlockState state) {
        return state.is(Blocks.SCULK) || state.is(Blocks.SCULK_VEIN) || state.is(Blocks.SCULK_SENSOR)
                || state.is(Blocks.CALIBRATED_SCULK_SENSOR) || state.is(Blocks.SCULK_SHRIEKER) || state.is(Blocks.SCULK_CATALYST);
    }

    private static BlockState rock(int y) {
        return y < 0 ? DEEPSLATE : STONE;
    }
}
