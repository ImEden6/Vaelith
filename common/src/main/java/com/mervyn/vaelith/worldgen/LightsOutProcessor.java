package com.mervyn.vaelith.worldgen;

import com.mervyn.vaelith.StrictCodecs;
import com.mervyn.vaelith.block.BrazierBlock;
import com.mervyn.vaelith.block.KingdomLanternBlock;
import com.mervyn.vaelith.block.LampBlock;
import com.mervyn.vaelith.registry.VaelithProcessors;
import com.mojang.serialization.Codec;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorType;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

import java.util.List;
import java.util.stream.Stream;

public class LightsOutProcessor extends StructureProcessor {

    public static final Codec<LightsOutProcessor> CODEC = StrictCodecs.optional(BlockPos.CODEC.listOf(), "stays_lit", List.of())
            .xmap(LightsOutProcessor::new, LightsOutProcessor::staysLit).codec();

    private final List<BlockPos> staysLit;

    public LightsOutProcessor(List<BlockPos> staysLit) {
        this.staysLit = staysLit;
    }

    public List<BlockPos> staysLit() {
        return staysLit;
    }

    public LightsOutProcessor sparing(List<BlockPos> more) {
        return more.isEmpty() ? this : new LightsOutProcessor(Stream.concat(staysLit.stream(), more.stream()).toList());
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
        Block block = current.state().getBlock();
        boolean light = block instanceof LampBlock || block instanceof KingdomLanternBlock || block instanceof BrazierBlock;
        if (light && !staysLit.contains(original.pos())) {
            return new StructureTemplate.StructureBlockInfo(current.pos(), current.state().setValue(LampBlock.LIT, false), current.nbt());
        }
        return current;
    }

    @Override
    protected StructureProcessorType<?> getType() {
        return VaelithProcessors.LIGHTS_OUT.get();
    }
}
