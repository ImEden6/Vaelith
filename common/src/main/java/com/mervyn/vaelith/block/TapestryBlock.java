package com.mervyn.vaelith.block;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.Map;

public class TapestryBlock extends HorizontalDirectionalBlock {

    public static final MapCodec<TapestryBlock> CODEC = simpleCodec(TapestryBlock::new);
    public static final BooleanProperty TAIL = BooleanProperty.create("tail");
    private static final Map<Direction, VoxelShape> SHAPES = Map.of(
            Direction.NORTH, Block.box(1, 0, 15, 15, 16, 16),
            Direction.SOUTH, Block.box(1, 0, 0, 15, 16, 1),
            Direction.WEST, Block.box(15, 0, 1, 16, 16, 15),
            Direction.EAST, Block.box(0, 0, 1, 1, 16, 15)
    );

    public TapestryBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(TAIL, true));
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
        if (level.getBlockState(behind).isFaceSturdy(level, behind, facing)) {
            return true;
        }
        BlockState above = level.getBlockState(pos.above());
        return above.is(this) && above.getValue(FACING) == facing;
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        for (Direction dir : context.getNearestLookingDirections()) {
            if (dir.getAxis().isHorizontal()) {
                BlockState state = defaultBlockState().setValue(FACING, dir.getOpposite());
                if (state.canSurvive(context.getLevel(), context.getClickedPos())) {
                    return state.setValue(TAIL, !hangsAbove(state, context.getLevel().getBlockState(context.getClickedPos().below())));
                }
            }
        }
        return null;
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction dir, BlockState neighbor, LevelAccessor level, BlockPos pos, BlockPos neighborPos) {
        if (!state.canSurvive(level, pos)) {
            return Blocks.AIR.defaultBlockState();
        }
        if (dir == Direction.DOWN) {
            return state.setValue(TAIL, !hangsAbove(state, neighbor));
        }
        return state;
    }

    private boolean hangsAbove(BlockState state, BlockState below) {
        return below.is(this) && below.getValue(FACING) == state.getValue(FACING);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, TAIL);
    }
}
