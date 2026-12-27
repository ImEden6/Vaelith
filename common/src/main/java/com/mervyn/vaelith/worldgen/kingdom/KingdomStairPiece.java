package com.mervyn.vaelith.worldgen.kingdom;

import com.mervyn.vaelith.Constants;
import com.mervyn.vaelith.block.StatueBlock;
import com.mervyn.vaelith.registry.VaelithBlocks;
import com.mervyn.vaelith.registry.VaelithStructures;
import com.mervyn.vaelith.worldgen.kingdom.StairPlanner.Stairs;
import com.mervyn.vaelith.worldgen.kingdom.WayUp.Lamps;
import com.mervyn.vaelith.worldgen.kingdom.WayUp.Passage;
import com.mervyn.vaelith.worldgen.kingdom.WayUp.Spiral;
import com.google.common.collect.Iterables;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LightBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.ChunkStatus;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.IntStream;

public class KingdomStairPiece extends StructurePiece implements Mendable {

    static final int NEIGHBOURS = SectionPos.SECTION_SIZE;
    private static final int BAND = 2;
    private static final int STATUE = 3;
    private static final int HEADROOM = 3;
    private static final BlockState AIR = Blocks.CAVE_AIR.defaultBlockState();

    private final Stairs stairs;
    private final Spiral spiral;
    private final Lamps lamps;
    private final Passage passage;
    private final String palette;
    private final int wall;
    private final int half;
    private final int ruin;
    private final int side;

    public KingdomStairPiece(Stairs stairs, WayUp way, String palette) {
        super(VaelithStructures.KINGDOM_STAIR.get(), 5, box(stairs, way.spiral(), way.passage()));
        this.stairs = stairs;
        this.spiral = way.spiral();
        this.lamps = way.lamps();
        this.passage = way.passage();
        this.palette = palette;
        this.wall = spiral.inside() / 2 + 1;
        this.half = spiral.core() / 2;
        this.ruin = stairs.drop() - 1;
        this.side = passage.width() / 2;
    }

    public KingdomStairPiece(CompoundTag tag) {
        super(VaelithStructures.KINGDOM_STAIR.get(), tag);
        this.stairs = Stairs.CODEC.parse(NbtOps.INSTANCE, tag.get("Stairs")).getOrThrow(false, Constants.LOG::error);
        this.spiral = Spiral.CODEC.parse(NbtOps.INSTANCE, tag.get("Spiral")).getOrThrow(false, Constants.LOG::error);
        this.lamps = Lamps.CODEC.parse(NbtOps.INSTANCE, tag.get("Lamps")).getOrThrow(false, Constants.LOG::error);
        this.passage = Passage.CODEC.parse(NbtOps.INSTANCE, tag.get("Passage")).getOrThrow(false, Constants.LOG::error);
        this.palette = tag.getString("Palette");
        this.wall = spiral.inside() / 2 + 1;
        this.half = spiral.core() / 2;
        this.ruin = stairs.drop() - 1;
        this.side = passage.width() / 2;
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
        return Brush.deadLights(stairs.foot(), this::lamps);
    }

    @Override
    protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
        tag.put("Stairs", Stairs.CODEC.encodeStart(NbtOps.INSTANCE, stairs).getOrThrow(false, Constants.LOG::error));
        tag.put("Spiral", Spiral.CODEC.encodeStart(NbtOps.INSTANCE, spiral).getOrThrow(false, Constants.LOG::error));
        tag.put("Lamps", Lamps.CODEC.encodeStart(NbtOps.INSTANCE, lamps).getOrThrow(false, Constants.LOG::error));
        tag.put("Passage", Passage.CODEC.encodeStart(NbtOps.INSTANCE, passage).getOrThrow(false, Constants.LOG::error));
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
        KingdomPalette colours = KingdomPalette.resolve(level.registryAccess(), palette);
        Map<ChunkPos, Map<BlockPos, BlockState>> chunks = new HashMap<>();
        Brush.record(stairs.foot(), this::draw).forEach((pos, state) -> chunks.computeIfAbsent(new ChunkPos(pos), at -> new HashMap<>()).put(pos, state));
        chunks.forEach((at, cells) -> {
            if (at.equals(chunkPos)) {
                cells.keySet().removeIf(pos -> !box.isInside(pos));
                place(level, colours, cells);
            } else if (at.getChessboardDistance(chunkPos) == 1 && level.getChunk(at.x, at.z).getStatus().isOrAfter(ChunkStatus.FEATURES)) {
                place(level, colours, cells);
            }
        });
    }

    private void place(WorldGenLevel level, KingdomPalette colours, Map<BlockPos, BlockState> cells) {
        cells.forEach((pos, placeholder) -> {
            BlockState now = level.getBlockState(pos);
            if (isShownInTheTunnel(pos) && now.isSolidRender(level, pos)) {
                return;
            }
            BlockState state = colours.paint(level, pos, placeholder);
            if (state != null && state != now) {
                level.setBlock(pos, state, Brush.IN_PLACE);
            }
        });
        cells.keySet().forEach(pos -> Brush.join(level, pos));
    }

    private boolean isShownInTheTunnel(BlockPos pos) {
        BlockPos from = pos.subtract(stairs.gate());
        int across = Math.abs(along(from, facing(stairs.side() + 1)));
        boolean endWall = along(from, facing(stairs.side())) == 0 && across <= CityBuilder.PORTAL_HALF && from.getY() >= 0 && from.getY() < CityBuilder.TUNNEL_HEIGHT;
        return endWall && (across > side || from.getY() >= passage.height());
    }

    private static Direction facing(int side) {
        return Direction.from2DDataValue(side & 3);
    }

    private static int along(BlockPos from, Direction way) {
        return from.getX() * way.getStepX() + from.getZ() * way.getStepZ();
    }

    private void draw(Brush brush) {
        shaft(brush);
        passage(brush);
        int flights = stairs.drop() / spiral.rise();
        for (int flight = 0; flight <= flights; flight++) {
            int corner = stairs.landingAfter(flight).ordinal();
            int level = flight * spiral.rise() - 1;
            landing(brush, corner, level);
            if (flight < flights) {
                put(brush, corner(corner, half + 1, half + 1).above(level + 1), glow());
                flight(brush, facing(stairs.clockwise() ? corner + 2 : corner - 1), facing(stairs.clockwise() ? corner + 1 : corner), level);
            }
        }
        lamps(brush);
    }

    private static void put(Brush brush, BlockPos at, BlockState state) {
        brush.put(at.getX(), at.getY(), at.getZ(), state);
    }

    private static BlockPos corner(int corner, int out, int across) {
        return BlockPos.ZERO.relative(facing(corner), out).relative(facing(corner + 1), across);
    }

    private BlockState glow() {
        return Blocks.LIGHT.defaultBlockState().setValue(LightBlock.LEVEL, lamps.landingGlow());
    }

    private boolean isBand(int y) {
        int round = 4 * spiral.rise();
        int course = (ruin - y) % round - round / 2;
        return course >= 0 && course < BAND;
    }

    private void shaft(Brush brush) {
        for (int x = -wall; x <= wall; x++) {
            for (int z = -wall; z <= wall; z++) {
                boolean isWall = Math.max(Math.abs(x), Math.abs(z)) == wall;
                boolean pier = spiral.caged() && Math.min(Math.abs(x), Math.abs(z)) == half;
                brush.put(x, -1, z, Brush.block(isWall ? spiral.blocks().wall() : spiral.blocks().landing()));
                for (int y = 0; y <= (isWall ? ruin - 1 : ruin); y++) {
                    brush.put(x, y, z, isWall ? Brush.block(isBand(y) ? spiral.blocks().band() : pier ? spiral.blocks().pier() : spiral.blocks().wall()) : AIR);
                }
            }
        }
        if (spiral.caged()) {
            for (int corner = 0; corner < 4; corner++) {
                BlockPos pier = corner(corner, half, half);
                for (int y = 0; y < ruin - 1; y++) {
                    put(brush, pier.above(y), Brush.block(isBand(y) ? spiral.blocks().band() : spiral.blocks().pier()));
                }
                put(brush, pier.above(ruin - 1), Brush.block(spiral.blocks().band()));
                put(brush, pier.above(ruin), ledge());
            }
        }
    }

    private void passage(Brush brush) {
        Direction out = facing(stairs.side());
        BlockPos gate = stairs.gate().subtract(stairs.foot());
        BlockPos end = Iterables.getLast(stairs.passage()).subtract(stairs.foot());
        int shift = shift();
        Direction way = way(shift);
        if (shift != 0) {
            corridor(brush, gate, way, out, Math.abs(shift));
            opening(brush, end, out);
        }
        opening(brush, gate, way);
        put(brush, gate, glow());
    }

    private int shift() {
        return along(Iterables.getLast(stairs.passage()).subtract(stairs.gate()), facing(stairs.side() + 1));
    }

    private Direction way(int shift) {
        return facing(shift > 0 ? stairs.side() + 1 : stairs.side() - 1);
    }

    private void corridor(Brush brush, BlockPos gate, Direction way, Direction out, int length) {
        for (int far = -side - 1; far < length; far++) {
            for (int across = 0; across <= passage.width() + 1; across++) {
                boolean open = far >= -side && across > 0 && across <= passage.width();
                BlockPos at = gate.relative(way, far).relative(out, across);
                ResourceLocation stone = far % (spiral.core() + 1) == 0 ? spiral.blocks().pier() : spiral.blocks().wall();
                put(brush, at.below(), Brush.block(open ? spiral.blocks().landing() : spiral.blocks().wall()));
                for (int y = 0; y < passage.height(); y++) {
                    put(brush, at.above(y), open ? AIR : Brush.block(y == 0 ? spiral.blocks().band() : stone));
                }
                put(brush, at.above(passage.height()), Brush.block(spiral.blocks().wall()));
            }
        }
        int reach = Math.max(0, lamps.landingGlow() - 1 - side);
        for (int far = 0; far < length; far += 2 * reach + 1) {
            put(brush, gate.relative(way, far).relative(out, side + 1), glow());
        }
        if (side > 0 && passage.height() > STATUE) {
            statue(brush, gate.relative(way, -side).relative(out, side + 1), way);
        }
    }

    private void opening(Brush brush, BlockPos middle, Direction across) {
        for (int i = -side; i <= side; i++) {
            put(brush, middle.relative(across, i).below(), Brush.block(spiral.blocks().landing()));
            for (int y = 0; y < passage.height(); y++) {
                put(brush, middle.relative(across, i).above(y), AIR);
            }
        }
    }

    private void statue(Brush brush, BlockPos at, Direction facing) {
        BlockState lower = VaelithBlocks.PLACEHOLDER_STATUE.get().defaultBlockState().setValue(StatueBlock.FACING, facing);
        put(brush, at, Brush.block(spiral.blocks().band()));
        put(brush, at.above(), lower);
        put(brush, at.above(2), lower.setValue(StatueBlock.HALF, DoubleBlockHalf.UPPER));
    }

    private void landing(Brush brush, int corner, int level) {
        for (int out = half + 1; out < wall; out++) {
            for (int across = half + 1; across < wall; across++) {
                BlockPos at = corner(corner, out, across).above(level);
                put(brush, at, Brush.block(spiral.blocks().landing()));
                if (level >= 0) {
                    put(brush, at.below(), Brush.block(spiral.blocks().under()).trySetValue(BlockStateProperties.SLAB_TYPE, SlabType.TOP));
                }
            }
        }
    }

    private void flight(Brush brush, Direction up, Direction out, int level) {
        BlockState step = Brush.block(spiral.blocks().step()).trySetValue(BlockStateProperties.HORIZONTAL_FACING, up);
        BlockState soffit = step.trySetValue(BlockStateProperties.HORIZONTAL_FACING, up.getOpposite()).trySetValue(BlockStateProperties.HALF, Half.TOP);
        for (int rise = 1; rise <= spiral.rise(); rise++) {
            BlockPos inner = BlockPos.ZERO.relative(up, rise - 1 - half).above(level + rise);
            for (int across = half + 1; across < wall; across++) {
                put(brush, inner.relative(out, across), step);
                if (level + rise > 0) {
                    put(brush, inner.relative(out, across).below(), soffit);
                }
            }
            if (!spiral.caged() || Math.abs(rise - 1 - half) < half) {
                kerb(brush, inner.relative(out, half), !spiral.caged() && rise == spiral.rise());
            }
        }
    }

    private void kerb(Brush brush, BlockPos at, boolean newel) {
        put(brush, at, Brush.block(spiral.blocks().band()));
        if (at.getY() < ruin) {
            put(brush, at.above(), Brush.block(newel ? spiral.blocks().band() : spiral.blocks().rail()));
        }
        if (newel && at.getY() + 1 < ruin) {
            put(brush, at.above(2), ledge());
        }
    }

    private BlockState ledge() {
        return Brush.block(spiral.blocks().under()).trySetValue(BlockStateProperties.SLAB_TYPE, SlabType.BOTTOM);
    }

    private void lamps(Brush brush) {
        for (int y = lamps.apart(); y <= ruin; y++) {
            boolean lamp = y % lamps.apart() == 0 && y < ruin;
            brush.put(0, y, 0, lamp ? lantern(y / lamps.apart() - 1, lamps.litEvery()) : Brush.block(lamps.chain()));
        }
        for (int flight = 0; flight * spiral.rise() + HEADROOM + 1 < ruin; flight++) {
            bracket(brush, corner(stairs.landingAfter(flight).ordinal(), wall - 1, wall - 1).above(flight * spiral.rise()), flight + 1);
        }
        int middle = spiral.rise() / 2 + 1;
        for (int flight = 0; spiral.caged() && flight * spiral.rise() + middle + HEADROOM + 1 < ruin; flight++) {
            Direction out = facing(stairs.landingAfter(stairs.clockwise() ? flight + 1 : flight).ordinal());
            bracket(brush, BlockPos.ZERO.relative(out, wall - 1).above(flight * spiral.rise() + middle), flight + 1);
        }
        BlockPos gate = stairs.gate().subtract(stairs.foot());
        int shift = shift();
        if (shift == 0) {
            IntStream.of(stairs.side(), stairs.side() + 3 & 3).filter(corner -> corner != stairs.landing().ordinal() && corner != stairs.landingAfter(1).ordinal()).forEach(corner -> bracket(brush, corner(corner, wall - 1, wall - 1), 1));
            return;
        }
        BlockPos ceiling = gate.relative(facing(stairs.side()), side + 1).above(passage.height() - 1);
        put(brush, ceiling.relative(way(shift), -side), lantern(0, lamps.wayLitEvery()));
        for (int lamp = 1; side + 1 + (lamp - 1) * lamps.passageApart() < Math.abs(shift); lamp++) {
            put(brush, ceiling.relative(way(shift), side + 1 + (lamp - 1) * lamps.passageApart()), lantern(lamp, lamps.wayLitEvery()));
        }
    }

    private void bracket(Brush brush, BlockPos feet, int lamp) {
        BlockPos at = feet.above(HEADROOM);
        put(brush, at, lantern(lamp, lamps.wayLitEvery()));
        put(brush, at.above(), ledge());
    }

    private BlockState lantern(int lamp, int litEvery) {
        return Brush.block(lamps.block()).trySetValue(BlockStateProperties.HANGING, true).trySetValue(BlockStateProperties.LIT, lamp % litEvery == 0);
    }
}
