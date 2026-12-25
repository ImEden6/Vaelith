package com.mervyn.vaelith.worldgen.kingdom;

import com.mervyn.vaelith.registry.VaelithStructures;
import com.mervyn.vaelith.worldgen.kingdom.OldLayout.JunctionType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

public class KingdomJunctionPiece extends StructurePiece {

    private final JunctionType type;
    private final int turns;
    private final int floorY;
    private final String palette;
    private final OldRoadSet roads;
    private final BoundingBox through;
    private final BoundingBox branch;
    private final ResourceLocation template;

    public KingdomJunctionPiece(StructureTemplateManager templates, JunctionType type, int turns, BoundingBox box, int floorY,
                                String palette, OldRoadSet roads, BoundingBox through, BoundingBox branch) {
        super(VaelithStructures.KINGDOM_JUNCTION.get(), 1, box);
        this.type = type;
        this.turns = turns;
        this.floorY = floorY;
        this.palette = palette;
        this.roads = roads;
        this.through = through;
        this.branch = branch;
        ResourceLocation wanted = roads.junctions().get(type);
        this.template = wanted != null && fits(templates, wanted) ? wanted : null;
    }

    public KingdomJunctionPiece(CompoundTag tag) {
        super(VaelithStructures.KINGDOM_JUNCTION.get(), tag);
        this.type = JunctionType.values()[Math.floorMod(tag.getInt("Type"), JunctionType.values().length)];
        this.turns = tag.getInt("Turns");
        this.floorY = tag.getInt("FY");
        this.palette = tag.getString("Palette");
        this.roads = OldRoadSet.CODEC.parse(NbtOps.INSTANCE, tag.get("Roads")).getOrThrow();
        this.through = BoundingBox.CODEC.parse(NbtOps.INSTANCE, tag.get("Through")).getOrThrow();
        this.branch = BoundingBox.CODEC.parse(NbtOps.INSTANCE, tag.get("Branch")).getOrThrow();
        this.template = tag.contains("Template") ? ResourceLocation.parse(tag.getString("Template")) : null;
    }

    private boolean fits(StructureTemplateManager templates, ResourceLocation id) {
        Vec3i size = templates.getOrCreate(id).getSize(KingdomStructure.rotation(turns));
        return size.getX() == boundingBox.getXSpan() && size.getZ() == boundingBox.getZSpan();
    }

    boolean missedTemplate() {
        return template == null && roads.junctions().containsKey(type);
    }

    @Override
    protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
        tag.putInt("Type", type.ordinal());
        tag.putInt("Turns", turns);
        tag.putInt("FY", floorY);
        tag.putString("Palette", palette);
        tag.put("Roads", OldRoadSet.CODEC.encodeStart(NbtOps.INSTANCE, roads).getOrThrow());
        tag.put("Through", BoundingBox.CODEC.encodeStart(NbtOps.INSTANCE, through).getOrThrow());
        tag.put("Branch", BoundingBox.CODEC.encodeStart(NbtOps.INSTANCE, branch).getOrThrow());
        if (template != null) {
            tag.putString("Template", template.toString());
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
        KingdomPalette paint = KingdomPalette.resolve(level.registryAccess(), palette);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int x = Math.max(box.minX(), boundingBox.minX()); x <= Math.min(box.maxX(), boundingBox.maxX()); x++) {
            for (int z = Math.max(box.minZ(), boundingBox.minZ()); z <= Math.min(box.maxZ(), boundingBox.maxZ()); z++) {
                if (template == null) {
                    paint.place(level, pos.set(x, floorY - 1, z), BuiltInRegistries.BLOCK.get(paving(x, z)).defaultBlockState());
                }
                for (int y = floorY; y <= floorY + 2; y++) {
                    if (!level.getBlockState(pos.set(x, y, z)).isAir()) {
                        level.setBlock(pos, Blocks.CAVE_AIR.defaultBlockState(), 2);
                    }
                }
            }
        }
        if (template != null) {
            StructureTemplateManager templates = level.getLevel().getStructureManager();
            Rotation rotation = KingdomStructure.rotation(turns);
            BlockPos at = KingdomBuildingPiece.anchor(templates, template, rotation, boundingBox.minX(), floorY - 1, boundingBox.minZ());
            templates.getOrCreate(template).placeInWorld(level, at, at,
                    KingdomBuildingPiece.settings(level.registryAccess(), rotation, palette).setBoundingBox(box), random, 2);
        }
    }

    public Map<BlockPos, Block> placeholders(Set<Block> wanted) {
        if (template != null) {
            return Map.of();
        }
        Map<BlockPos, Block> found = new HashMap<>();
        for (int x = boundingBox.minX(); x <= boundingBox.maxX(); x++) {
            for (int z = boundingBox.minZ(); z <= boundingBox.maxZ(); z++) {
                found.put(new BlockPos(x, floorY - 1, z), BuiltInRegistries.BLOCK.get(paving(x, z)));
            }
        }
        found.values().retainAll(wanted);
        return found;
    }

    // a plaza mouth keeps the border on the branch's edge columns so the corners stay closed, a tee opens the whole
    // width of its branch, and a cross closes its four corner cells so the edge lines turn the corner
    private ResourceLocation paving(int x, int z) {
        if (type == JunctionType.PLAZA_MOUTH) {
            boolean overX = (turns & 1) == 0;
            int across = overX ? x : z;
            boolean corner = !branch.isInside(x, floorY, z)
                    && (across == (overX ? branch.minX() : branch.minZ()) || across == (overX ? branch.maxX() : branch.maxZ()));
            OldRoadSet.Plaza plaza = roads.plaza();
            return corner ? plaza.border() : plaza.inside(x - through.minX() - through.getXSpan() / 2, z - through.minZ() - through.getZSpan() / 2);
        }
        OldRoadSet.Strip strip = type == JunctionType.AVENUE_TEE ? roads.avenue() : roads.street();
        boolean corner = type == JunctionType.STREET_CROSS
                && (x == boundingBox.minX() || x == boundingBox.maxX())
                && (z == boundingBox.minZ() || z == boundingBox.maxZ());
        return strip.profile().get(corner ? 0 : 1);
    }
}
