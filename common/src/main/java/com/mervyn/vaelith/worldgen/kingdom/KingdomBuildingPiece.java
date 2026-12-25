package com.mervyn.vaelith.worldgen.kingdom;

import com.mervyn.vaelith.block.BrazierBlock;
import com.mervyn.vaelith.registry.VaelithBlocks;
import com.mervyn.vaelith.registry.VaelithStructures;
import com.mervyn.vaelith.worldgen.LightsOutProcessor;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Side;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.TemplateStructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.levelgen.structure.templatesystem.BlockIgnoreProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorList;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class KingdomBuildingPiece extends TemplateStructurePiece implements Mendable {

    private final String palette;
    private final String district;
    private final Set<Side> flanks;
    private boolean yardAltar;

    public KingdomBuildingPiece(
            StructureTemplateManager templates,
            RegistryAccess access,
            ResourceLocation template,
            BlockPos pos,
            Rotation rotation,
            String palette,
            String district
    ) {
        this(templates, access, template, pos, rotation, palette, district, Set.of());
    }

    public KingdomBuildingPiece(
            StructureTemplateManager templates,
            RegistryAccess access,
            ResourceLocation template,
            BlockPos pos,
            Rotation rotation,
            String palette,
            String district,
            Set<Side> flanks
    ) {
        super(VaelithStructures.KINGDOM_BUILDING.get(), 2, templates, template, template.toString(),
                dead(access, template, rotation, palette), pos);
        this.palette = palette;
        this.district = district;
        this.flanks = flanks;
    }

    public KingdomBuildingPiece(StructurePieceSerializationContext context, CompoundTag tag) {
        super(VaelithStructures.KINGDOM_BUILDING.get(), tag, context.structureTemplateManager(),
                id -> dead(context.registryAccess(), id, Rotation.valueOf(tag.getString("Rot")), tag.getString("Palette")));
        this.palette = tag.getString("Palette");
        this.district = tag.getString("District");
        this.flanks = Set.copyOf(Side.CODEC.listOf().parse(NbtOps.INSTANCE, tag.get("Flanks")).getOrThrow());
        this.yardAltar = tag.getBoolean("YardAltar");
    }

    static StructurePlaceSettings settings(RegistryAccess access, Rotation rotation, String palette) {
        StructurePlaceSettings settings = new StructurePlaceSettings()
                .setRotation(rotation)
                .addProcessor(BlockIgnoreProcessor.STRUCTURE_BLOCK);
        for (var p : KingdomPalette.resolve(access, palette).processors()) {
            settings.addProcessor(p);
        }
        return settings;
    }

    static StructurePlaceSettings dead(RegistryAccess access, ResourceLocation template, Rotation rotation, String palette) {
        StructurePlaceSettings settings = settings(access, rotation, palette);
        access.registryOrThrow(Registries.PROCESSOR_LIST)
                .getOptional(template.withPrefix("lights_out/"))
                .map(StructureProcessorList::list)
                .orElse(List.of(new LightsOutProcessor(List.of())))
                .forEach(settings::addProcessor);
        return settings;
    }

    // rotation pivots on the template origin, so the rotated box can start at negative x/z;
    // shift the origin until the rotated box's min corner sits on the lot's min corner
    public static BlockPos anchor(StructureTemplateManager templates, ResourceLocation template, Rotation rotation, int minX, int y, int minZ) {
        BoundingBox at0 = templates.getOrCreate(template)
                .getBoundingBox(new StructurePlaceSettings().setRotation(rotation), BlockPos.ZERO);
        return new BlockPos(minX - at0.minX(), y, minZ - at0.minZ());
    }

    public static void put(ServerLevel level, ResourceLocation template, BoundingBox box, Rotation rotation, String palette) {
        BlockPos pos = anchor(level.getStructureManager(), template, rotation, box.minX(), box.minY(), box.minZ());
        level.getStructureManager().getOrCreate(template)
                .placeInWorld(level, pos, pos, settings(level.registryAccess(), rotation, palette), level.getRandom(), Block.UPDATE_ALL);
    }

    public String templateName() {
        return templateName;
    }

    public String district() {
        return district;
    }

    @Override
    public String quarter() {
        return district;
    }

    public int level() {
        return templatePosition.getY();
    }

    public Set<Side> flanks() {
        return flanks;
    }

    @Override
    public List<BlockPos> deadLights() {
        return List.of();
    }

    public BlockPos toWorld(BlockPos inTemplate) {
        return StructureTemplate.calculateRelativePosition(new StructurePlaceSettings().setRotation(getRotation()), inTemplate).offset(templatePosition);
    }

    public BlockPos altarPos() {
        StructurePlaceSettings turned = new StructurePlaceSettings().setRotation(getRotation());
        var altars = templateAltars(turned);
        if (!altars.isEmpty()) {
            return altars.getFirst().pos();
        }
        BlockPos yard = new BlockPos(1, 0, template.getSize().getZ() - 2);
        return StructureTemplate.calculateRelativePosition(turned, yard).offset(templatePosition);
    }

    private List<StructureTemplate.StructureBlockInfo> templateAltars(StructurePlaceSettings turned) {
        return template.filterBlocks(templatePosition, turned, VaelithBlocks.OATH_ALTAR.get());
    }

    @Override
    public Map<BlockPos, Block> placeholders(Set<Block> wanted) {
        StructurePlaceSettings turned = new StructurePlaceSettings().setRotation(getRotation());
        Map<BlockPos, Block> found = new HashMap<>();
        wanted.forEach(block -> template.filterBlocks(templatePosition, turned, block).forEach(info -> found.put(info.pos(), block)));
        if (hasYardAltar() && wanted.contains(VaelithBlocks.PLACEHOLDER_TRIM.get())) {
            BlockPos pad = altarPos().below();
            found.put(pad, VaelithBlocks.PLACEHOLDER_TRIM.get());
            Direction.Plane.HORIZONTAL.forEach(side -> found.put(pad.relative(side), VaelithBlocks.PLACEHOLDER_TRIM.get()));
        }
        return found;
    }

    public static void markQuarters(List<KingdomBuildingPiece> buildings) {
        Set<String> seen = new HashSet<>();
        for (KingdomBuildingPiece building : buildings) {
            building.yardAltar = seen.add(building.district);
        }
    }

    public boolean hasYardAltar() {
        return yardAltar && templateAltars(new StructurePlaceSettings().setRotation(getRotation())).isEmpty();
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
        super.postProcess(level, structureManager, generator, random, box, chunkPos, pivot);
        if (hasYardAltar()) {
            paintYard(level, box);
        }
    }

    private void paintYard(WorldGenLevel level, BoundingBox box) {
        KingdomPalette colours = KingdomPalette.resolve(level.registryAccess(), palette);
        BlockPos altar = altarPos();
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                Block pad = dx == 0 || dz == 0 ? VaelithBlocks.PLACEHOLDER_TRIM.get() : VaelithBlocks.PLACEHOLDER_FLOOR.get();
                paint(level, colours, box, altar, new BlockPos(dx, -1, dz), pad.defaultBlockState());
            }
        }
        BlockState post = VaelithBlocks.PLACEHOLDER_PARAPET.get().defaultBlockState();
        BlockState lantern = VaelithBlocks.PLACEHOLDER_LANTERN.get().defaultBlockState();
        BlockState brazier = VaelithBlocks.PLACEHOLDER_BRAZIER.get().defaultBlockState().setValue(BrazierBlock.LIT, false);
        for (int dx = -1; dx <= 1; dx += 2) {
            paint(level, colours, box, altar, new BlockPos(dx, 0, -1), post);
            paint(level, colours, box, altar, new BlockPos(dx, 1, -1), lantern);
            paint(level, colours, box, altar, new BlockPos(dx, 0, 0), brazier);
        }
    }

    private void paint(WorldGenLevel level, KingdomPalette colours, BoundingBox box, BlockPos altar, BlockPos offset, BlockState state) {
        BlockPos pos = altar.offset(offset.rotate(getRotation()));
        if (box.isInside(pos)) {
            colours.place(level, pos, state);
        }
    }

    @Override
    protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
        super.addAdditionalSaveData(context, tag);
        tag.putString("Rot", placeSettings.getRotation().name());
        tag.putString("Palette", palette);
        tag.putString("District", district);
        tag.put("Flanks", Side.CODEC.listOf().encodeStart(NbtOps.INSTANCE, flanks.stream().sorted().toList()).getOrThrow());
        tag.putBoolean("YardAltar", yardAltar);
    }

    @Override
    protected void handleDataMarker(String name, BlockPos pos, ServerLevelAccessor level, RandomSource random, BoundingBox box) {
    }
}
