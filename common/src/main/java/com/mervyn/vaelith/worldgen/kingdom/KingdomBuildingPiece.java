package com.mervyn.vaelith.worldgen.kingdom;

import com.mervyn.vaelith.Constants;
import com.mervyn.vaelith.folk.FolkTheme;
import com.mervyn.vaelith.folk.FolkTheme.Fixture;
import com.mervyn.vaelith.registry.VaelithBlocks;
import com.mervyn.vaelith.registry.VaelithStructures;
import com.mervyn.vaelith.worldgen.LightsOutProcessor;
import com.mervyn.vaelith.worldgen.OutfitProcessor;
import com.mervyn.vaelith.worldgen.PaletteSwapProcessor;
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
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessor;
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
    private final List<ResourceLocation> outfits;
    private final List<ResourceLocation> wounds;
    private final String twins;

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
        this(templates, access, template, pos, rotation, palette, district, flanks, List.of(), List.of());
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
            List<ResourceLocation> outfits,
            List<ResourceLocation> wounds
    ) {
        this(templates, access, template, pos, rotation, palette, district, flanks, outfits, wounds, "");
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
            List<ResourceLocation> outfits,
            List<ResourceLocation> wounds,
            String twins
    ) {
        super(VaelithStructures.KINGDOM_BUILDING.get(), 2, templates, template, template.toString(),
                dressed(access, template, rotation, outfits, wounds, palette, twins), pos);
        this.palette = palette;
        this.district = district;
        this.flanks = flanks;
        this.outfits = outfits;
        this.wounds = wounds;
        this.twins = twins;
    }

    public KingdomBuildingPiece(StructurePieceSerializationContext context, CompoundTag tag) {
        super(VaelithStructures.KINGDOM_BUILDING.get(), tag, context.structureTemplateManager(),
                id -> dressed(context.registryAccess(), id, Rotation.valueOf(tag.getString("Rot")), lists(tag, "Outfits"), wounds(tag), tag.getString("Palette"), tag.getString("Twins")));
        this.palette = tag.getString("Palette");
        this.district = tag.getString("District");
        this.flanks = Set.copyOf(Side.CODEC.listOf().parse(NbtOps.INSTANCE, tag.get("Flanks")).getOrThrow(false, Constants.LOG::error));
        this.outfits = lists(tag, "Outfits");
        this.wounds = wounds(tag);
        this.twins = tag.getString("Twins");
    }

    private static List<ResourceLocation> lists(CompoundTag tag, String name) {
        return ResourceLocation.CODEC.listOf().parse(NbtOps.INSTANCE, tag.getList(name, Tag.TAG_STRING)).getOrThrow(false, Constants.LOG::error);
    }

    private static List<ResourceLocation> wounds(CompoundTag tag) {
        String only = tag.getString("Wound");
        return only.isEmpty() ? lists(tag, "Wounds") : List.of(new ResourceLocation(only));
    }

    static StructurePlaceSettings settings(RegistryAccess access, Rotation rotation, String palette) {
        return settings(access, rotation, List.of(), palette);
    }

    private static StructurePlaceSettings settings(RegistryAccess access, Rotation rotation, List<ResourceLocation> outfits, String... palettes) {
        StructurePlaceSettings settings = new StructurePlaceSettings()
                .setRotation(rotation)
                .addProcessor(BlockIgnoreProcessor.STRUCTURE_BLOCK);
        addAll(settings, access, outfits);
        for (var p : KingdomPalette.resolve(access, palettes).processors()) {
            settings.addProcessor(p);
        }
        return settings;
    }

    private static void addAll(StructurePlaceSettings settings, RegistryAccess access, List<ResourceLocation> lists) {
        lists.forEach(list -> KingdomPalette.resolve(access, list.toString()).processors().forEach(settings::addProcessor));
    }

    static StructurePlaceSettings dead(RegistryAccess access, ResourceLocation template, Rotation rotation, String palette) {
        return dead(access, template, rotation, List.of(), palette);
    }

    private static StructurePlaceSettings dead(RegistryAccess access, ResourceLocation template, Rotation rotation, List<ResourceLocation> outfits, String... palettes) {
        StructurePlaceSettings settings = settings(access, rotation, outfits, palettes);
        List<BlockPos> lit = settings.getProcessors().stream().filter(OutfitProcessor.class::isInstance).map(OutfitProcessor.class::cast).flatMap(outfit -> outfit.lit().stream()).toList();
        access.registryOrThrow(Registries.PROCESSOR_LIST)
                .getOptional(template.withPrefix("lights_out/"))
                .map(StructureProcessorList::list)
                .orElse(List.of(new LightsOutProcessor(List.of())))
                .forEach(processor -> settings.addProcessor(processor instanceof LightsOutProcessor out ? out.sparing(lit) : processor));
        return settings;
    }

    private static StructurePlaceSettings dressed(RegistryAccess access, ResourceLocation template, Rotation rotation, List<ResourceLocation> outfits, List<ResourceLocation> wounds, String... palettes) {
        StructurePlaceSettings settings = dead(access, template, rotation, outfits, palettes);
        addAll(settings, access, wounds);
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

    @Override
    public String twins() {
        return twins;
    }

    public List<ResourceLocation> outfits() {
        return outfits;
    }

    public List<ResourceLocation> wounds() {
        return wounds;
    }

    private <T> Stream<T> processors(Class<T> type) {
        return placeSettings.getProcessors().stream().filter(type::isInstance).map(type::cast);
    }

    private Map<BlockPos, BlockState> worn() {
        Map<BlockPos, BlockState> worn = new HashMap<>();
        processors(OutfitProcessor.class).forEach(outfit -> worn.putAll(outfit.worn()));
        return worn;
    }

    private Map<BlockPos, BlockState> left() {
        Map<BlockPos, BlockState> left = new HashMap<>();
        processors(WoundProcessor.class).forEach(wound -> left.putAll(wound.left()));
        left.replaceAll(this::painted);
        return left;
    }

    public BlockState painted(BlockPos inTemplate, BlockState state) {
        return painted(placeSettings, toWorld(inTemplate), state);
    }

    static BlockState painted(StructurePlaceSettings settings, BlockPos pos, BlockState state) {
        BlockState painted = state;
        for (StructureProcessor processor : settings.getProcessors()) {
            if (processor instanceof PaletteSwapProcessor swaps) {
                painted = swaps.swap(painted, settings.getRandom(pos));
            }
        }
        return painted;
    }

    static Map<BlockPos, BlockState> blocks(StructureTemplate template) {
        Map<BlockPos, BlockState> blocks = new HashMap<>();
        CompoundTag saved = template.save(new CompoundTag());
        ListTag states = saved.getList("palette", Tag.TAG_COMPOUND);
        for (Tag entry : saved.getList("blocks", Tag.TAG_COMPOUND)) {
            CompoundTag block = (CompoundTag) entry;
            ListTag at = block.getList("pos", Tag.TAG_INT);
            blocks.put(new BlockPos(at.getInt(0), at.getInt(1), at.getInt(2)), NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(), states.getCompound(block.getInt("state"))));
        }
        return blocks;
    }

    private Map<BlockPos, BlockState> added() {
        Map<BlockPos, BlockState> added = new HashMap<>();
        for (Side side : flanks) {
            for (Fixture fixture : FolkTheme.Loader.INSTANCE.flank(new ResourceLocation(templateName), side)) {
                added.put(fixture.pos(), NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(), fixture.block()));
            }
        }
        added.putAll(worn());
        return added;
    }

    private Map<BlockPos, BlockState> addedAndLeft() {
        Map<BlockPos, BlockState> added = added();
        left().keySet().forEach(added::remove);
        return added;
    }

    @Override
    public Map<BlockPos, Gap> gaps() {
        Map<BlockPos, BlockState> left = left();
        if (left.isEmpty()) {
            return Map.of();
        }
        Map<BlockPos, BlockState> whole = blocks(template);
        whole.keySet().retainAll(left.keySet());
        added().forEach((inTemplate, state) -> whole.put(inTemplate, state.trySetValue(BlockStateProperties.LIT, true)));
        whole.keySet().retainAll(left.keySet());
        processors(OutfitProcessor.class).flatMap(outfit -> outfit.dark().stream()).forEach(dark -> whole.computeIfPresent(dark, (at, state) -> state.trySetValue(BlockStateProperties.LIT, false)));
        Map<BlockPos, Gap> gaps = new HashMap<>();
        whole.forEach((inTemplate, state) -> gaps.put(toWorld(inTemplate), new Gap(left.get(inTemplate).rotate(getRotation()), state.rotate(getRotation()))));
        return gaps;
    }

    @Override
    public List<BlockPos> deadLights() {
        List<BlockPos> dark = staysDark();
        return addedAndLeft().entrySet().stream().filter(entry -> entry.getValue().hasProperty(BlockStateProperties.LIT)).map(entry -> toWorld(entry.getKey()))
                .filter(light -> !dark.contains(light)).toList();
    }

    @Override
    public List<BlockPos> staysDark() {
        return processors(OutfitProcessor.class).flatMap(outfit -> outfit.dark().stream()).map(this::toWorld).distinct().toList();
    }

    public List<Glow> ownGlows() {
        return Stream.concat(processors(OutfitProcessor.class).map(OutfitProcessor::glows), processors(WoundProcessor.class).map(WoundProcessor::glows))
                .flatMap(List::stream).map(glow -> glow.moved(toWorld(glow.pos()))).toList();
    }

    public BlockPos toWorld(BlockPos inTemplate) {
        return StructureTemplate.calculateRelativePosition(new StructurePlaceSettings().setRotation(getRotation()), inTemplate).offset(templatePosition);
    }

    @Nullable
    public BlockPos altarPos() {
        var altars = template.filterBlocks(templatePosition, new StructurePlaceSettings().setRotation(getRotation()), VaelithBlocks.OATH_ALTAR.get());
        return altars.isEmpty() ? null : altars.get(0).pos();
    }

    @Override
    public Map<BlockPos, Block> placeholders(Set<Block> wanted) {
        StructurePlaceSettings turned = new StructurePlaceSettings().setRotation(getRotation());
        Map<BlockPos, Block> found = new HashMap<>();
        wanted.forEach(block -> template.filterBlocks(templatePosition, turned, block).forEach(info -> found.put(info.pos(), block)));
        addedAndLeft().forEach((inTemplate, state) -> {
            found.remove(toWorld(inTemplate));
            if (wanted.contains(state.getBlock())) {
                found.put(toWorld(inTemplate), state.getBlock());
            }
        });
        left().keySet().forEach(inTemplate -> found.remove(toWorld(inTemplate)));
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
        KingdomPalette colours = KingdomPalette.resolve(level.registryAccess(), palette, twins);
        Set<BlockPos> worn = worn().keySet();
        addedAndLeft().forEach((inTemplate, state) -> {
            BlockPos pos = toWorld(inTemplate);
            if (box.isInside(pos) && worn.contains(inTemplate)) {
                level.setBlock(pos, processed(level, inTemplate, state).rotate(getRotation()), Block.UPDATE_CLIENTS);
            } else if (box.isInside(pos)) {
                colours.place(level, pos, state.trySetValue(BlockStateProperties.LIT, false).rotate(getRotation()), Block.UPDATE_CLIENTS);
            }
        });
        left().forEach((inTemplate, state) -> {
            BlockPos pos = toWorld(inTemplate);
            if (box.isInside(pos) && !state.isAir()) {
                level.setBlock(pos, state.rotate(getRotation()), Block.UPDATE_CLIENTS);
            }
        });
        Brush.join(level, boundingBox, box);
    }

    private BlockState processed(WorldGenLevel level, BlockPos inTemplate, BlockState state) {
        StructureTemplate.StructureBlockInfo original = new StructureTemplate.StructureBlockInfo(inTemplate, state, null);
        StructureTemplate.StructureBlockInfo current = new StructureTemplate.StructureBlockInfo(toWorld(inTemplate), state, null);
        for (StructureProcessor processor : placeSettings.getProcessors()) {
            current = processor.processBlock(level, templatePosition, templatePosition, original, current, placeSettings);
        }
        return current.state();
    }

    @Override
    protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
        super.addAdditionalSaveData(context, tag);
        tag.putString("Rot", placeSettings.getRotation().name());
        tag.putString("Palette", palette);
        tag.putString("Twins", twins);
        tag.putString("District", district);
        tag.put("Flanks", Side.CODEC.listOf().encodeStart(NbtOps.INSTANCE, flanks.stream().sorted().toList()).getOrThrow(false, Constants.LOG::error));
        tag.put("Outfits", ResourceLocation.CODEC.listOf().encodeStart(NbtOps.INSTANCE, outfits).getOrThrow(false, Constants.LOG::error));
        tag.put("Wounds", ResourceLocation.CODEC.listOf().encodeStart(NbtOps.INSTANCE, wounds).getOrThrow(false, Constants.LOG::error));
    }

    @Override
    protected void handleDataMarker(String name, BlockPos pos, ServerLevelAccessor level, RandomSource random, BoundingBox box) {
    }
}
