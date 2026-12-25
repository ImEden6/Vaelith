package com.mervyn.vaelith.worldgen.kingdom;

import com.mervyn.vaelith.registry.VaelithBlocks;
import com.mervyn.vaelith.registry.VaelithStructures;
import com.mervyn.vaelith.worldgen.LightsOutProcessor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.TemplateStructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import java.util.stream.Stream;

public class KingdomFixturePiece extends TemplateStructurePiece implements Mendable {

    private static final List<Supplier<Block>> LIGHTS = List.of(VaelithBlocks.PLACEHOLDER_LIGHT, VaelithBlocks.PLACEHOLDER_LANTERN, VaelithBlocks.PLACEHOLDER_BRAZIER);

    private final String palette;
    private final String quarter;
    private final boolean lit;

    public KingdomFixturePiece(
            StructureTemplateManager templates,
            RegistryAccess access,
            ResourceLocation template,
            BlockPos pos,
            Rotation rotation,
            String palette,
            String quarter,
            boolean lit
    ) {
        super(VaelithStructures.KINGDOM_FIXTURE.get(), 3, templates, template, template.toString(), settings(access, template, rotation, palette, lit), pos);
        this.palette = palette;
        this.quarter = quarter;
        this.lit = lit;
    }

    public KingdomFixturePiece(StructurePieceSerializationContext context, CompoundTag tag) {
        super(VaelithStructures.KINGDOM_FIXTURE.get(), tag, context.structureTemplateManager(), id -> settings(
                context.registryAccess(), id, Rotation.valueOf(tag.getString("Rot")), tag.getString("Palette"), tag.getBoolean("Lit")));
        this.palette = tag.getString("Palette");
        this.quarter = tag.getString("Quarter");
        this.lit = tag.getBoolean("Lit");
    }

    private static StructurePlaceSettings settings(RegistryAccess access, ResourceLocation template, Rotation rotation, String palette, boolean lit) {
        StructurePlaceSettings settings = lit ? KingdomBuildingPiece.settings(access, rotation, palette) : KingdomBuildingPiece.dead(access, template, rotation, palette);
        return settings.setKnownShape(true);
    }

    public String templateName() {
        return templateName;
    }

    public boolean lit() {
        return lit;
    }

    @Override
    public String quarter() {
        return quarter;
    }

    @Override
    public String palette() {
        return palette;
    }

    @Override
    public Map<BlockPos, Block> placeholders(Set<Block> wanted) {
        Map<BlockPos, Block> found = new HashMap<>();
        wanted.forEach(block -> inTemplate(block).forEach(at -> found.put(toWorld(at), block)));
        return found;
    }

    @Override
    public List<BlockPos> deadLights() {
        return placeSettings.getProcessors().stream()
                .filter(LightsOutProcessor.class::isInstance)
                .map(LightsOutProcessor.class::cast)
                .flatMap(out -> LIGHTS.stream().flatMap(light -> inTemplate(light.get())).filter(at -> !out.staysLit().contains(at)))
                .map(this::toWorld)
                .sorted()
                .toList();
    }

    @Override
    public List<BlockPos> dryBasins() {
        return lit ? List.of() : inTemplate(Blocks.WATER).map(this::toWorld).sorted().toList();
    }

    private Stream<BlockPos> inTemplate(Block block) {
        return template.filterBlocks(BlockPos.ZERO, new StructurePlaceSettings(), block, false).stream().map(StructureTemplate.StructureBlockInfo::pos);
    }

    private BlockPos toWorld(BlockPos at) {
        return StructureTemplate.calculateRelativePosition(new StructurePlaceSettings().setRotation(getRotation()), at).offset(templatePosition);
    }

    @Override
    protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
        super.addAdditionalSaveData(context, tag);
        tag.putString("Rot", placeSettings.getRotation().name());
        tag.putString("Palette", palette);
        tag.putString("Quarter", quarter);
        tag.putBoolean("Lit", lit);
    }

    @Override
    protected void handleDataMarker(String name, BlockPos pos, ServerLevelAccessor level, RandomSource random, BoundingBox box) {
    }
}
