package com.mervyn.vaelith.worldgen;

import com.mervyn.vaelith.StrictCodecs;
import com.mervyn.vaelith.registry.VaelithStructures;
import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.pools.SinglePoolElement;
import net.minecraft.world.level.levelgen.structure.pools.StructurePoolElementType;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorList;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate.StructureBlockInfo;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;

import java.util.List;
import java.util.Map;

public class RuinPoolElement extends SinglePoolElement {

    public static final Codec<RuinPoolElement> CODEC = RecordCodecBuilder.create(i -> i.group(
            templateCodec(),
            processorsCodec(),
            projectionCodec(),
            StrictCodecs.optional(Codec.unboundedMap(ResourceLocation.CODEC, ResourceLocation.CODEC), "pools", Map.of()).forGetter(e -> e.pools)
    ).apply(i, RuinPoolElement::new));

    private final Map<ResourceLocation, ResourceLocation> pools;

    public RuinPoolElement(Either<ResourceLocation, StructureTemplate> template, Holder<StructureProcessorList> processors, StructureTemplatePool.Projection projection,
                           Map<ResourceLocation, ResourceLocation> pools) {
        super(template, processors, projection);
        this.pools = pools;
    }

    @Override
    public List<StructureBlockInfo> getShuffledJigsawBlocks(StructureTemplateManager templates, BlockPos pos, Rotation rotation, RandomSource random) {
        return super.getShuffledJigsawBlocks(templates, pos, rotation, random).stream().map(this::ownPool).toList();
    }

    private StructureBlockInfo ownPool(StructureBlockInfo jigsaw) {
        ResourceLocation pool = pools.get(new ResourceLocation(jigsaw.nbt().getString("pool")));
        if (pool == null) {
            return jigsaw;
        }
        CompoundTag nbt = jigsaw.nbt().copy();
        nbt.putString("pool", pool.toString());
        return new StructureBlockInfo(jigsaw.pos(), jigsaw.state(), nbt);
    }

    @Override
    protected StructurePlaceSettings getSettings(Rotation rotation, BoundingBox box, boolean keepJigsaws) {
        return super.getSettings(rotation, box, keepJigsaws).setKeepLiquids(false);
    }

    @Override
    public StructurePoolElementType<?> getType() {
        return VaelithStructures.RUIN_PIECE.get();
    }
}
