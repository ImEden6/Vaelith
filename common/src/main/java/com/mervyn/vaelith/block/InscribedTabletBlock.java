package com.mervyn.vaelith.block;

import com.mervyn.vaelith.revival.EngineRegistry;
import com.mervyn.vaelith.revival.KingdomRevivalData;
import com.mojang.serialization.MapCodec;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.Map;

public class InscribedTabletBlock extends ReliefBlock {

    public static final MapCodec<InscribedTabletBlock> CODEC = simpleCodec(InscribedTabletBlock::new);
    public static final int INSCRIPTIONS = 8;
    public static final IntegerProperty INSCRIPTION = IntegerProperty.create("inscription", 0, INSCRIPTIONS - 1);
    private static final Map<Direction, VoxelShape> SHAPES = Map.of(
            Direction.NORTH, Block.box(0, 0, 14, 16, 16, 16),
            Direction.SOUTH, Block.box(0, 0, 0, 16, 16, 2),
            Direction.WEST, Block.box(14, 0, 0, 16, 16, 16),
            Direction.EAST, Block.box(0, 0, 0, 2, 16, 16)
    );

    public InscribedTabletBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(INSCRIPTION, 0));
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return CODEC;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPES.get(state.getValue(FACING));
    }

    @Override
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        Direction facing = state.getValue(FACING);
        BlockPos behind = pos.relative(facing.getOpposite());
        return level.getBlockState(behind).isFaceSturdy(level, behind, facing);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        for (Direction dir : context.getNearestLookingDirections()) {
            if (dir.getAxis().isHorizontal()) {
                BlockState state = defaultBlockState().setValue(FACING, dir.getOpposite());
                if (state.canSurvive(context.getLevel(), context.getClickedPos())) {
                    return state;
                }
            }
        }
        return null;
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction dir, BlockState neighbor, LevelAccessor level, BlockPos pos, BlockPos neighborPos) {
        return state.canSurvive(level, pos) ? state : Blocks.AIR.defaultBlockState();
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level instanceof ServerLevel server) {
            var match = KingdomRevivalData.get(server).findQuarterAt(pos);
            if (match != null) {
                EngineRegistry.DistrictEngines mapping = EngineRegistry.INSTANCE.get(match.kingdom().theme(), match.quarter().districtType());
                if (mapping != null && !mapping.engines().isEmpty()) {
                    MutableComponent names = Component.empty();
                    for (int i = 0; i < mapping.engines().size(); i++) {
                        if (i > 0) {
                            names.append(", ");
                        }
                        names.append(Component.translatable(mapping.engines().get(i).displayName()));
                    }
                    player.displayClientMessage(Component.translatable("lore.vaelith.quarter." + match.quarter().districtType(), names)
                            .withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC), false);
                    level.playSound(null, pos, SoundEvents.BRUSH_GENERIC, SoundSource.BLOCKS, 0.6f, 0.8f);
                    return InteractionResult.sidedSuccess(level.isClientSide);
                }
            }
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
