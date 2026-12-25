package com.mervyn.vaelith.worldgen.kingdom;

import com.mervyn.vaelith.registry.VaelithStructures;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.CompoundTag;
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
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;

import java.util.List;
import java.util.Map;
import java.util.Set;

public class KingdomFixturePiece extends TemplateStructurePiece implements Mendable {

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
        return lit ? KingdomBuildingPiece.settings(access, rotation, palette) : KingdomBuildingPiece.dead(access, template, rotation, palette);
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
    public Map<BlockPos, Block> placeholders(Set<Block> wanted) {
        return Map.of();
    }

    @Override
    public List<BlockPos> deadLights() {
        return List.of();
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
