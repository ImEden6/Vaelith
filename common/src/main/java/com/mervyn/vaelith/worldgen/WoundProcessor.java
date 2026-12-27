package com.mervyn.vaelith.worldgen;

import com.mervyn.vaelith.StrictCodecs;
import com.mervyn.vaelith.registry.VaelithProcessors;
import com.mervyn.vaelith.worldgen.kingdom.Glow;
import com.mervyn.vaelith.worldgen.kingdom.WearSet.Part;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorType;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class WoundProcessor extends StructureProcessor {

    public static final Codec<WoundProcessor> CODEC = RecordCodecBuilder.create(i -> i.group(
            BlockPos.CODEC.listOf().fieldOf("cut").forGetter(p -> p.cut),
            Part.CODEC.listOf().fieldOf("parts").forGetter(p -> p.parts),
            StrictCodecs.optional(Glow.CODEC.listOf(), "glows", List.of()).forGetter(p -> p.glows)
    ).apply(i, WoundProcessor::new));

    private final List<BlockPos> cut;
    private final List<Part> parts;
    private final List<Glow> glows;
    private final Map<BlockPos, BlockState> left = new HashMap<>();

    public WoundProcessor(List<BlockPos> cut, List<Part> parts, List<Glow> glows) {
        this.cut = cut;
        this.parts = parts;
        this.glows = glows;
        cut.forEach(pos -> left.put(pos, Blocks.AIR.defaultBlockState()));
        parts.forEach(part -> left.put(part.pos(), part.block()));
    }

    public List<Part> parts() {
        return parts;
    }

    public List<Glow> glows() {
        return glows;
    }

    public Map<BlockPos, BlockState> left() {
        return left;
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
        BlockState state = left.get(original.pos());
        return state == null ? current : new StructureTemplate.StructureBlockInfo(current.pos(), state, null);
    }

    @Override
    protected StructureProcessorType<?> getType() {
        return VaelithProcessors.WOUND.get();
    }
}
