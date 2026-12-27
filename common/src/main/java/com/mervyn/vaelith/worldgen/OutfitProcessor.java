package com.mervyn.vaelith.worldgen;

import com.mervyn.vaelith.StrictCodecs;
import com.mervyn.vaelith.registry.VaelithProcessors;
import com.mervyn.vaelith.worldgen.kingdom.Glow;
import com.mervyn.vaelith.worldgen.kingdom.WearSet.Part;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorType;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class OutfitProcessor extends StructureProcessor {

    public static final Codec<OutfitProcessor> CODEC = RecordCodecBuilder.create(i -> i.group(
            StrictCodecs.optional(Part.CODEC.listOf(), "parts", List.of()).forGetter(p -> p.parts),
            StrictCodecs.optional(BlockPos.CODEC.listOf(), "dark", List.of()).forGetter(p -> p.dark),
            StrictCodecs.optional(BlockPos.CODEC.listOf(), "lit", List.of()).forGetter(p -> p.lit),
            StrictCodecs.optional(Glow.CODEC.listOf(), "glows", List.of()).forGetter(p -> p.glows)
    ).apply(i, OutfitProcessor::new));

    private final List<Part> parts;
    private final List<BlockPos> dark;
    private final List<BlockPos> lit;
    private final List<Glow> glows;
    private final Map<BlockPos, BlockState> worn = new HashMap<>();

    public OutfitProcessor(List<Part> parts, List<BlockPos> dark, List<BlockPos> lit, List<Glow> glows) {
        this.parts = parts;
        this.dark = dark;
        this.lit = lit;
        this.glows = glows;
        parts.forEach(part -> worn.put(part.pos(), part.block()));
    }

    public Map<BlockPos, BlockState> worn() {
        return worn;
    }

    public List<BlockPos> dark() {
        return dark;
    }

    public List<BlockPos> lit() {
        return lit;
    }

    public List<Glow> glows() {
        return glows;
    }

    @Override
    public StructureTemplate.StructureBlockInfo processBlock(
            LevelReader level,
            BlockPos offset,
            BlockPos pos,
            StructureTemplate.StructureBlockInfo original,
            StructureTemplate.StructureBlockInfo current,
            StructurePlaceSettings settings
    ) {
        BlockState state = worn.get(original.pos());
        return state == null ? current : new StructureTemplate.StructureBlockInfo(current.pos(), state, null);
    }

    @Override
    protected StructureProcessorType<?> getType() {
        return VaelithProcessors.OUTFIT.get();
    }
}
