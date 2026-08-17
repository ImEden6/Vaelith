package com.mervyn.vaelith.block;

import com.mojang.serialization.MapCodec;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;

public class InscribedTabletBlock extends ReliefBlock {

    public static final MapCodec<InscribedTabletBlock> CODEC = simpleCodec(InscribedTabletBlock::new);
    public static final int INSCRIPTIONS = 8;
    public static final IntegerProperty INSCRIPTION = IntegerProperty.create("inscription", 0, INSCRIPTIONS - 1);

    public InscribedTabletBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(INSCRIPTION, 0));
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return CODEC;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!level.isClientSide) {
            player.displayClientMessage(Component.translatable("lore.vaelith.tablet." + state.getValue(INSCRIPTION))
                    .withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC), false);
            level.playSound(null, pos, SoundEvents.BRUSH_GENERIC, SoundSource.BLOCKS, 0.6f, 0.8f);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(INSCRIPTION);
    }
}
