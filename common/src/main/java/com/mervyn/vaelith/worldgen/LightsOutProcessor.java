package com.mervyn.vaelith.worldgen;

import com.mervyn.vaelith.block.BrazierBlock;
import com.mervyn.vaelith.block.KingdomLanternBlock;
import com.mervyn.vaelith.block.LampBlock;
import com.mervyn.vaelith.registry.VaelithProcessors;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorType;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

public class LightsOutProcessor extends StructureProcessor {

    public static final LightsOutProcessor INSTANCE = new LightsOutProcessor();
    public static final MapCodec<LightsOutProcessor> CODEC = MapCodec.unit(INSTANCE);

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
        if (block instanceof LampBlock || block instanceof KingdomLanternBlock || block instanceof BrazierBlock) {
            return new StructureTemplate.StructureBlockInfo(current.pos(), current.state().setValue(LampBlock.LIT, false), current.nbt());
        }
        return current;
    }

    @Override
    protected StructureProcessorType<?> getType() {
        return VaelithProcessors.LIGHTS_OUT.get();
    }
}
