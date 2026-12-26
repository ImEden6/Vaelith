package com.mervyn.vaelith.worldgen.kingdom;

import com.mervyn.vaelith.registry.VaelithStructures;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Rect;
import com.mervyn.vaelith.worldgen.kingdom.StairPlanner.Spot;
import com.mervyn.vaelith.worldgen.kingdom.StairPlanner.Step;
import com.mervyn.vaelith.worldgen.kingdom.WayUp.Approach;
import com.mervyn.vaelith.worldgen.kingdom.WayUp.Fallen;
import com.mervyn.vaelith.worldgen.kingdom.WayUp.Footings;
import com.mervyn.vaelith.worldgen.kingdom.WayUp.Ground;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.TemplateStructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

public class KingdomRuinPiece extends TemplateStructurePiece implements Mendable {

    private final String palette;
    private final Rect shaft;
    private final BlockPos entrance;
    private final Ground ground;
    private final Footings footings;
    private final Optional<Approach> approach;
    private final List<Step> steps;
    private final List<Fallen> fallen;
    private final List<Integer> lies;
    private final List<Glow> glows;
    private final Optional<Integer> surface;

    public KingdomRuinPiece(StructureTemplateManager templates, RegistryAccess access, WayUp way, Spot spot, BlockPos center, String palette) {
        super(VaelithStructures.KINGDOM_RUIN.get(), 6, templates, way.ruin().template(), way.ruin().template().toString(),
                settings(access, way.ruin().template(), KingdomStructure.rotation(spot.turns()), palette),
                KingdomBuildingPiece.anchor(templates, way.ruin().template(), KingdomStructure.rotation(spot.turns()),
                        center.getX() + spot.ruin().minX(), spot.floor(), center.getZ() + spot.ruin().minZ()));
        BlockPos foot = spot.stairs().foot();
        this.palette = palette;
        this.shaft = Rect.centered(foot.getX(), foot.getZ(), way.spiral().inside(), way.spiral().inside()).inflate(1);
        this.entrance = toWorld(way.ruin().entrance());
        this.ground = way.ground();
        this.footings = way.footings();
        this.approach = way.approach();
        this.steps = spot.approach();
        this.fallen = way.fallen();
        this.lies = spot.fallen();
        this.surface = spot.surface();
        this.glows = way.glows().stream().map(glow -> glow.moved(toWorld(glow.pos()))).toList();
        this.boundingBox = box();
    }

    public KingdomRuinPiece(StructurePieceSerializationContext context, CompoundTag tag) {
        super(VaelithStructures.KINGDOM_RUIN.get(), tag, context.structureTemplateManager(),
                id -> settings(context.registryAccess(), id, Rotation.valueOf(tag.getString("Rot")), tag.getString("Palette")));
        this.palette = tag.getString("Palette");
        this.shaft = Rect.CODEC.parse(NbtOps.INSTANCE, tag.get("Shaft")).getOrThrow();
        this.entrance = BlockPos.of(tag.getLong("Entrance"));
        this.ground = Ground.CODEC.parse(NbtOps.INSTANCE, tag.get("Ground")).getOrThrow();
        this.footings = Footings.CODEC.parse(NbtOps.INSTANCE, tag.get("Footings")).getOrThrow();
        this.approach = Approach.CODEC.optionalFieldOf("Approach").codec().parse(NbtOps.INSTANCE, tag).getOrThrow();
        this.steps = Step.CODEC.listOf().parse(NbtOps.INSTANCE, tag.get("Steps")).getOrThrow();
        this.fallen = Fallen.CODEC.listOf().parse(NbtOps.INSTANCE, tag.get("Fallen")).getOrThrow();
        this.lies = Arrays.stream(tag.getIntArray("Lies")).boxed().toList();
        this.glows = Glow.CODEC.listOf().parse(NbtOps.INSTANCE, tag.get("Glows")).getOrThrow();
        this.surface = tag.contains("Surface") ? Optional.of(tag.getInt("Surface")) : Optional.empty();
        this.boundingBox = box();
    }

    private static StructurePlaceSettings settings(RegistryAccess access, ResourceLocation template, Rotation rotation, String palette) {
        return KingdomBuildingPiece.dead(access, template, rotation, palette).setKnownShape(true);
    }

    private BoundingBox box() {
        BoundingBox stone = stone();
        BoundingBox all = BoundingBox.encapsulatingPositions(Stream.concat(Stream.of(new BlockPos(stone.minX(), stone.minY(), stone.minZ()), new BlockPos(stone.maxX(), stone.maxY(), stone.maxZ())), steps.stream().map(Step::at)).toList()).orElseThrow();
        int lowest = Math.min(all.minY() - footings.deepest(), surface.map(water -> water - footings.deepestInWater()).orElse(Integer.MAX_VALUE));
        return new BoundingBox(all.minX() - KingdomStairPiece.NEIGHBOURS, lowest, all.minZ() - KingdomStairPiece.NEIGHBOURS,
                all.maxX() + KingdomStairPiece.NEIGHBOURS, all.maxY(), all.maxZ() + KingdomStairPiece.NEIGHBOURS);
    }

    private BlockPos toWorld(BlockPos at) {
        return StructureTemplate.calculateRelativePosition(placeSettings, at).offset(templatePosition);
    }

    public BoundingBox stone() {
        return template.getBoundingBox(placeSettings, templatePosition);
    }

    public BlockPos entrance() {
        return entrance;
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
        return List.of();
    }

    @Override
    public List<Glow> glows() {
        return glows;
    }

    @Override
    protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
        super.addAdditionalSaveData(context, tag);
        tag.putString("Rot", placeSettings.getRotation().name());
        tag.putString("Palette", palette);
        tag.put("Shaft", Rect.CODEC.encodeStart(NbtOps.INSTANCE, shaft).getOrThrow());
        tag.putLong("Entrance", entrance.asLong());
        tag.put("Ground", Ground.CODEC.encodeStart(NbtOps.INSTANCE, ground).getOrThrow());
        tag.put("Footings", Footings.CODEC.encodeStart(NbtOps.INSTANCE, footings).getOrThrow());
        approach.ifPresent(strip -> tag.put("Approach", Approach.CODEC.encodeStart(NbtOps.INSTANCE, strip).getOrThrow()));
        tag.put("Steps", Step.CODEC.listOf().encodeStart(NbtOps.INSTANCE, steps).getOrThrow());
        tag.put("Fallen", Fallen.CODEC.listOf().encodeStart(NbtOps.INSTANCE, fallen).getOrThrow());
        tag.putIntArray("Lies", lies);
        surface.ifPresent(water -> tag.putInt("Surface", water));
        tag.put("Glows", Glow.CODEC.listOf().encodeStart(NbtOps.INSTANCE, glows).getOrThrow());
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
    }

    @Override
    protected void handleDataMarker(String name, BlockPos pos, ServerLevelAccessor level, RandomSource random, BoundingBox box) {
    }
}
