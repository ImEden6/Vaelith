package com.mervyn.vaelith.worldgen.kingdom;

import com.mervyn.vaelith.folk.FolkTheme;
import com.mervyn.vaelith.folk.FolkTheme.Fixture;
import com.mervyn.vaelith.registry.VaelithBlocks;
import com.mervyn.vaelith.registry.VaelithStructures;
import com.mervyn.vaelith.worldgen.LightsOutProcessor;
import com.mervyn.vaelith.worldgen.WoundProcessor;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Side;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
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
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.TemplateStructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.levelgen.structure.templatesystem.BlockIgnoreProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorList;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

public class KingdomBuildingPiece extends TemplateStructurePiece implements Mendable {

    private final String palette;
    private final String district;
    private final Set<Side> flanks;
    private final String wound;

    public record Gap(BlockState left, BlockState placeholder) {
    }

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
        this(templates, access, template, pos, rotation, palette, district, flanks, "");
    }

    public KingdomBuildingPiece(
            StructureTemplateManager templates,
            RegistryAccess access,
            ResourceLocation template,
            BlockPos pos,
            Rotation rotation,
            String palette,
            String district,
            Set<Side> flanks,
            String wound
    ) {
        super(VaelithStructures.KINGDOM_BUILDING.get(), 2, templates, template, template.toString(),
                wounded(access, template, rotation, palette, wound), pos);
        this.palette = palette;
        this.district = district;
        this.flanks = flanks;
        this.wound = wound;
    }

    public KingdomBuildingPiece(StructurePieceSerializationContext context, CompoundTag tag) {
        super(VaelithStructures.KINGDOM_BUILDING.get(), tag, context.structureTemplateManager(),
                id -> wounded(context.registryAccess(), id, Rotation.valueOf(tag.getString("Rot")), tag.getString("Palette"), tag.getString("Wound")));
        this.palette = tag.getString("Palette");
        this.district = tag.getString("District");
        this.flanks = Set.copyOf(Side.CODEC.listOf().parse(NbtOps.INSTANCE, tag.get("Flanks")).getOrThrow());
        this.wound = tag.getString("Wound");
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

    private static StructurePlaceSettings wounded(RegistryAccess access, ResourceLocation template, Rotation rotation, String palette, String wound) {
        StructurePlaceSettings settings = dead(access, template, rotation, palette);
        if (!wound.isEmpty()) {
            KingdomPalette.resolve(access, wound).processors().forEach(settings::addProcessor);
        }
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
    public String palette() {
        return palette;
    }

    public String wound() {
        return wound;
    }

    private Stream<WoundProcessor> wounds() {
        return placeSettings.getProcessors().stream().filter(WoundProcessor.class::isInstance).map(WoundProcessor.class::cast);
    }

    public Map<BlockPos, Gap> gaps() {
        Map<BlockPos, BlockState> left = new HashMap<>();
        wounds().forEach(processor -> left.putAll(processor.left()));
        if (left.isEmpty()) {
            return Map.of();
        }
        Map<BlockPos, BlockState> flank = flankBlocks();
        Map<BlockPos, Gap> gaps = new HashMap<>();
        CompoundTag saved = template.save(new CompoundTag());
        ListTag states = saved.getList("palette", Tag.TAG_COMPOUND);
        for (Tag entry : saved.getList("blocks", Tag.TAG_COMPOUND)) {
            CompoundTag block = (CompoundTag) entry;
            ListTag at = block.getList("pos", Tag.TAG_INT);
            BlockPos inTemplate = new BlockPos(at.getInt(0), at.getInt(1), at.getInt(2));
            if (left.containsKey(inTemplate)) {
                BlockPos pos = toWorld(inTemplate);
                BlockState placeholder = flank.containsKey(pos) ? flank.get(pos).trySetValue(BlockStateProperties.LIT, true)
                        : NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(), states.getCompound(block.getInt("state")));
                gaps.put(pos, new Gap(left.remove(inTemplate).rotate(getRotation()), placeholder.rotate(getRotation())));
            }
        }
        left.forEach((inTemplate, state) -> {
            BlockPos pos = toWorld(inTemplate);
            if (flank.containsKey(pos)) {
                gaps.put(pos, new Gap(state.rotate(getRotation()), flank.get(pos).trySetValue(BlockStateProperties.LIT, true).rotate(getRotation())));
            }
        });
        return gaps;
    }

    public BlockState whole(ServerLevel level, BlockPos pos, Gap gap) {
        return KingdomPalette.resolve(level.registryAccess(), palette).paint(level, pos, gap.placeholder());
    }

    @Override
    public List<BlockPos> deadLights() {
        return flanksLeft().entrySet().stream().filter(entry -> entry.getValue().hasProperty(BlockStateProperties.LIT)).map(Map.Entry::getKey).toList();
    }

    private Map<BlockPos, BlockState> flankBlocks() {
        Map<BlockPos, BlockState> blocks = new HashMap<>();
        for (Side side : flanks) {
            for (Fixture fixture : FolkTheme.Loader.INSTANCE.flank(ResourceLocation.parse(templateName), side)) {
                BlockState state = NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(), fixture.block());
                blocks.put(toWorld(fixture.pos()), state.trySetValue(BlockStateProperties.LIT, false));
            }
        }
        return blocks;
    }

    private Map<BlockPos, BlockState> flanksLeft() {
        Map<BlockPos, BlockState> blocks = flankBlocks();
        torn().forEach(blocks::remove);
        return blocks;
    }

    private Stream<BlockPos> torn() {
        return wounds().flatMap(processor -> processor.left().keySet().stream()).map(this::toWorld);
    }

    public BlockPos toWorld(BlockPos inTemplate) {
        return StructureTemplate.calculateRelativePosition(new StructurePlaceSettings().setRotation(getRotation()), inTemplate).offset(templatePosition);
    }

    @Nullable
    public BlockPos altarPos() {
        var altars = template.filterBlocks(templatePosition, new StructurePlaceSettings().setRotation(getRotation()), VaelithBlocks.OATH_ALTAR.get());
        return altars.isEmpty() ? null : altars.getFirst().pos();
    }

    @Override
    public Map<BlockPos, Block> placeholders(Set<Block> wanted) {
        StructurePlaceSettings turned = new StructurePlaceSettings().setRotation(getRotation());
        Map<BlockPos, Block> found = new HashMap<>();
        wanted.forEach(block -> template.filterBlocks(templatePosition, turned, block).forEach(info -> found.put(info.pos(), block)));
        flanksLeft().forEach((pos, state) -> {
            found.remove(pos);
            if (wanted.contains(state.getBlock())) {
                found.put(pos, state.getBlock());
            }
        });
        torn().forEach(found::remove);
        return found;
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
        KingdomPalette colours = KingdomPalette.resolve(level.registryAccess(), palette);
        flanksLeft().forEach((pos, state) -> {
            if (box.isInside(pos)) {
                colours.place(level, pos, state.rotate(getRotation()));
            }
        });
        wounds().flatMap(processor -> processor.parts().stream()).forEach(part -> {
            BlockPos pos = toWorld(part.pos());
            if (box.isInside(pos)) {
                level.setBlock(pos, part.block().rotate(getRotation()), Block.UPDATE_CLIENTS);
            }
        });
        Brush.join(level, boundingBox, box);
    }

    @Override
    protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
        super.addAdditionalSaveData(context, tag);
        tag.putString("Rot", placeSettings.getRotation().name());
        tag.putString("Palette", palette);
        tag.putString("District", district);
        tag.put("Flanks", Side.CODEC.listOf().encodeStart(NbtOps.INSTANCE, flanks.stream().sorted().toList()).getOrThrow());
        tag.putString("Wound", wound);
    }

    @Override
    protected void handleDataMarker(String name, BlockPos pos, ServerLevelAccessor level, RandomSource random, BoundingBox box) {
    }
}
