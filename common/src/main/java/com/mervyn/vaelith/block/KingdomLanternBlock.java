package com.mervyn.vaelith.block;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;

public class KingdomLanternBlock extends LanternBlock {

    public KingdomLanternBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(LampBlock.LIT, true));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(LampBlock.LIT);
    }
}
