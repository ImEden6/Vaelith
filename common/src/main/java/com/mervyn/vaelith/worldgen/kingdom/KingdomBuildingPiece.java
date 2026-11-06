package com.mervyn.vaelith.worldgen.kingdom;

import com.mervyn.vaelith.registry.VaelithStructures;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.TemplateStructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.levelgen.structure.templatesystem.BlockIgnoreProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;

public class KingdomBuildingPiece extends TemplateStructurePiece {

    private final String palette;
    private final String district;

    public KingdomBuildingPiece(
            StructureTemplateManager templates,
            RegistryAccess access,
            ResourceLocation template,
            BlockPos pos,
            Rotation rotation,
            String palette,
            String district
    ) {
        super(VaelithStructures.KINGDOM_BUILDING.get(), 2, templates, template, template.toString(),
                settings(access, rotation, palette), pos);
        this.palette = palette;
        this.district = district;
    }

    public KingdomBuildingPiece(StructurePieceSerializationContext context, CompoundTag tag) {
        super(VaelithStructures.KINGDOM_BUILDING.get(), tag, context.structureTemplateManager(),
                id -> settings(context.registryAccess(), Rotation.valueOf(tag.getString("Rot")), tag.getString("Palette")));
        this.palette = tag.getString("Palette");
        this.district = tag.getString("District");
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

    // rotation pivots on the template origin, so the rotated box can start at negative x/z;
    // shift the origin until the rotated box's min corner sits on the lot's min corner
    static BlockPos anchor(StructureTemplateManager templates, ResourceLocation template, Rotation rotation, int minX, int y, int minZ) {
        BoundingBox at0 = templates.getOrCreate(template)
                .getBoundingBox(new StructurePlaceSettings().setRotation(rotation), BlockPos.ZERO);
        return new BlockPos(minX - at0.minX(), y, minZ - at0.minZ());
    }

    public String templateName() {
        return templateName;
    }

    public String district() {
        return district;
    }

    @Override
    protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
        super.addAdditionalSaveData(context, tag);
        tag.putString("Rot", placeSettings.getRotation().name());
        tag.putString("Palette", palette);
        tag.putString("District", district);
    }

    @Override
    protected void handleDataMarker(String name, BlockPos pos, ServerLevelAccessor level, RandomSource random, BoundingBox box) {
    }
}
