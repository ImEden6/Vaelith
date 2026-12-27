package com.mervyn.vaelith.worldgen.kingdom;

import com.mervyn.vaelith.Constants;
import com.mervyn.vaelith.registry.VaelithStructures;
import com.mervyn.vaelith.worldgen.kingdom.WearSet.Part;
import com.mervyn.vaelith.worldgen.kingdom.WearSet.Prop;
import com.google.common.collect.Lists;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Container;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

public class KingdomWearPiece extends StructurePiece implements Mendable {

    public static final int DEAD = 0;
    public static final int REVIVED = 1;
    public static final int REBUILT = 2;
    public static final int GONE = 3;
    private static final int HEADROOM = 3;
    private static final double RAGGED = 0.5;
    private static final long PAVING_SALT = 24;

    private final BlockPos at;
    private final Rotation rotation;
    private final String quarter;
    private final Prop prop;
    private final String twins;

    public KingdomWearPiece(BlockPos at, Rotation rotation, String quarter, Prop prop) {
        this(at, rotation, quarter, prop, "");
    }

    public KingdomWearPiece(BlockPos at, Rotation rotation, String quarter, Prop prop, String twins) {
        super(VaelithStructures.KINGDOM_WEAR.get(), 2, around(at, rotation, prop));
        this.at = at;
        this.rotation = rotation;
        this.quarter = quarter;
        this.prop = prop;
        this.twins = twins;
    }

    public KingdomWearPiece(CompoundTag tag) {
        super(VaelithStructures.KINGDOM_WEAR.get(), tag);
        this.at = BlockPos.of(tag.getLong("At"));
        this.rotation = Rotation.valueOf(tag.getString("Rot"));
        this.quarter = tag.getString("Quarter");
        this.prop = Prop.CODEC.parse(NbtOps.INSTANCE, tag.get("Prop")).getOrThrow(false, Constants.LOG::error);
        this.twins = tag.getString("Twins");
    }

    private static BoundingBox around(BlockPos at, Rotation rotation, Prop prop) {
        BoundingBox parts = BoundingBox.encapsulatingPositions(Stream.of(prop.dead(), prop.revived(), prop.rebuilt()).flatMap(List::stream)
                .map(part -> at.offset(part.pos().rotate(rotation))).toList()).orElseThrow();
        if (prop.paving().isEmpty()) {
            return parts;
        }
        BoundingBox lot = lot(at, rotation);
        return new BoundingBox(lot.minX() - 1, at.getY() - 1, lot.minZ() - 1, lot.maxX() + 1, Math.max(parts.maxY(), at.getY() + HEADROOM - 1), lot.maxZ() + 1);
    }

    private static BoundingBox lot(BlockPos at, Rotation rotation) {
        return BoundingBox.fromCorners(at, at.offset(new BlockPos(KingdomWear.WIDE - 1, 0, KingdomWear.DEEP - 1).rotate(rotation)));
    }

    public BlockPos at() {
        return at;
    }

    @Override
    public String quarter() {
        return quarter;
    }

    @Override
    public String twins() {
        return twins;
    }

    private Prop prop(LevelReader level) {
        KingdomPalette pairs = KingdomPalette.resolve(level.registryAccess(), twins);
        return prop.painted(state -> pairs.paint(level, at, state));
    }

    public Set<BlockPos> cells() {
        return prop.cells().stream().map(this::toWorld).collect(Collectors.toSet());
    }

    public Set<BlockPos> footprint() {
        return prop.footprint().stream().map(this::toWorld).collect(Collectors.toSet());
    }

    public List<Glow> ownGlows() {
        return prop.glows().stream().map(glow -> glow.moved(toWorld(glow.pos()))).toList();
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
        tag.putLong("At", at.asLong());
        tag.putString("Rot", rotation.name());
        tag.putString("Quarter", quarter);
        tag.put("Prop", Prop.CODEC.encodeStart(NbtOps.INSTANCE, prop).getOrThrow(false, Constants.LOG::error));
        tag.putString("Twins", twins);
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
        Prop prop = prop(level);
        prop.paving().ifPresent(paving -> slabs().filter(box::isInside).forEach(slab -> {
            level.setBlock(slab, paving.worn().defaultBlockState(), Brush.IN_PLACE);
            for (int up = 1; up <= HEADROOM; up++) {
                level.setBlock(slab.above(up), Blocks.CAVE_AIR.defaultBlockState(), Brush.IN_PLACE);
            }
        }));
        Stream.of(prop.dead(), prop.revived(), prop.rebuilt()).flatMap(List::stream).map(part -> toWorld(part).above(part.pos().getY() < 0 ? 1 : 0))
                .filter(pos -> box.isInside(pos) && level.getBlockState(pos).getBlock() instanceof BushBlock)
                .forEach(pos -> level.setBlock(pos, Blocks.CAVE_AIR.defaultBlockState(), Brush.IN_PLACE));
        for (Part part : prop.dead()) {
            BlockPos pos = toWorld(part);
            if (box.isInside(pos)) {
                level.setBlock(pos, turned(part.block()), Brush.IN_PLACE);
            }
        }
        if (prop.joins()) {
            prop.dead().stream().map(this::toWorld).filter(box::isInside).forEach(pos -> Brush.join(level, pos));
        }
    }

    private Stream<BlockPos> slabs() {
        BoundingBox lot = lot(at, rotation);
        return BlockPos.betweenClosedStream(boundingBox).filter(pos -> pos.getY() == at.getY() - 1)
                .filter(pos -> lot.isInside(pos.above()) || KingdomCavern.hash01(PAVING_SALT, pos.getX(), pos.getZ()) < RAGGED).map(BlockPos::immutable);
    }

    // A beehive on Fabric 1.20.1 doesn't know how to turn
    private BlockState turned(BlockState state) {
        BlockState turned = state.rotate(rotation);
        return turned == state && state.hasProperty(BlockStateProperties.HORIZONTAL_FACING)
                ? state.setValue(BlockStateProperties.HORIZONTAL_FACING, rotation.rotate(state.getValue(BlockStateProperties.HORIZONTAL_FACING))) : turned;
    }

    private BlockPos toWorld(Part part) {
        return toWorld(part.pos());
    }

    private BlockPos toWorld(BlockPos inProp) {
        return at.offset(inProp.rotate(rotation));
    }

    public int dress(ServerLevel level, int from, int to) {
        Prop prop = prop(level);
        for (int stage = from; stage < to; stage++) {
            List<Part> old = prop.at(stage);
            List<Part> next = prop.at(stage + 1);
            if (next.equals(old)) {
                continue;
            }
            if (next.isEmpty()) {
                clear(level, stage);
                continue;
            }
            Set<BlockPos> standing = standing(level, stage);
            if (standing.size() * 2 < old.size() || !next.stream().map(this::toWorld).allMatch(pos -> standing.contains(pos) || level.isEmptyBlock(pos))) {
                return GONE;
            }
            clear(level, stage);
            List<Part> stocked = Crates.stocked(next, at, Crates::kinds);
            stocked.forEach(part -> level.setBlockAndUpdate(toWorld(part), turned(part.block())));
            stocked.stream().filter(part -> !next.contains(part)).map(this::toWorld).forEach(pos -> level.getBlockState(pos).updateNeighbourShapes(level, pos, Block.UPDATE_CLIENTS));
            if (prop.joins()) {
                next.forEach(part -> Brush.join(level, toWorld(part)));
            }
        }
        if (to == REBUILT) {
            prop.paving().ifPresent(paving -> slabs().filter(slab -> level.getBlockState(slab).is(paving.worn()))
                    .forEach(slab -> level.setBlockAndUpdate(slab, paving.mended().defaultBlockState())));
        }
        return to;
    }

    public Set<BlockPos> standing(ServerLevel level, int stage) {
        return prop(level).at(stage).stream().filter(part -> stands(level, part)).map(this::toWorld).collect(Collectors.toSet());
    }

    public void clear(ServerLevel level, int stage) {
        Lists.reverse(prop(level).at(stage)).stream().filter(part -> stands(level, part))
                .forEach(part -> level.setBlock(toWorld(part), Blocks.AIR.defaultBlockState(), Brush.IN_PLACE));
    }

    private boolean stands(ServerLevel level, Part part) {
        BlockPos pos = toWorld(part);
        BlockState there = level.getBlockState(pos);
        boolean soil = part.block().is(BlockTags.DIRT) && there.is(BlockTags.DIRT);
        return (soil || there.is(part.block().getBlock()) || part.from().filter(there::is).isPresent()) && !(level.getBlockEntity(pos) instanceof Container container && !container.isEmpty());
    }
}
