package com.mervyn.vaelith.block;

import com.mervyn.vaelith.registry.VaelithItems;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import org.joml.Vector3f;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Set;

public class VaultSealBlock extends HorizontalDirectionalBlock {

    public enum Mode implements StringRepresentable {
        KEY("key"),
        OATH("oath");

        private final String name;

        Mode(String name) {
            this.name = name;
        }

        @Override
        public String getSerializedName() {
            return name;
        }
    }

    public static final EnumProperty<Mode> MODE = EnumProperty.create("mode", Mode.class);
    public static final BooleanProperty UNLOCKED = BooleanProperty.create("unlocked");
    public static final int OATH_REACH = 4;
    public static final int OATH_HEIGHT = 2;
    public static final int MIN_LAMPS = 2;
    public static final int GRATE_LIMIT = 24;
    private static final DustParticleOptions AMBER = new DustParticleOptions(new Vector3f(0.97f, 0.66f, 0.24f), 1.4f);

    public VaultSealBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(MODE, Mode.KEY).setValue(UNLOCKED, false));
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    public float getDestroyProgress(BlockState state, Player player, BlockGetter level, BlockPos pos) {
        return state.getValue(UNLOCKED) ? super.getDestroyProgress(state, player, level, pos) : 0;
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        InteractionResult used = useItem(player.getItemInHand(hand), state, level, pos, player);
        return used == InteractionResult.PASS && hand == InteractionHand.MAIN_HAND ? useWithoutItem(state, level, pos, player) : used;
    }

    private InteractionResult useItem(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player) {
        if (state.getValue(UNLOCKED) || state.getValue(MODE) != Mode.KEY || !stack.is(VaelithItems.DOMINION_SEAL_KEY.get())) {
            return InteractionResult.PASS;
        }
        if (level instanceof ServerLevel server) {
            if (!player.getAbilities().instabuild) {
                stack.shrink(1);
            }
            unlock(server, pos);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    private InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player) {
        if (state.getValue(UNLOCKED)) {
            return InteractionResult.PASS;
        }
        if (level instanceof ServerLevel server) {
            if (state.getValue(MODE) == Mode.KEY) {
                refuse(level, pos, player, Component.translatable("message.vaelith.seal.needs_key"));
            } else {
                int cold = coldLamps(server, pos);
                if (cold == 0) {
                    unlock(server, pos);
                } else {
                    refuse(level, pos, player, Component.translatable("message.vaelith.seal.lamps_remaining", cold));
                }
            }
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    private static void refuse(Level level, BlockPos pos, Player player, MutableComponent message) {
        player.displayClientMessage(message.withStyle(ChatFormatting.GOLD), true);
        level.playSound(null, pos, SoundEvents.IRON_TRAPDOOR_CLOSE, SoundSource.BLOCKS, 0.6f, 0.6f);
    }

    public static int coldLamps(Level level, BlockPos seal) {
        int lit = 0;
        int cold = 0;
        for (BlockPos p : BlockPos.betweenClosed(seal.offset(-OATH_REACH, -OATH_HEIGHT, -OATH_REACH), seal.offset(OATH_REACH, OATH_HEIGHT, OATH_REACH))) {
            BlockState state = level.getBlockState(p);
            if (state.getBlock() instanceof BrazierBlock) {
                if (state.getValue(BrazierBlock.LIT)) {
                    lit++;
                } else {
                    cold++;
                }
            }
        }
        return cold + Math.max(0, MIN_LAMPS - lit - cold);
    }

    public static void answerOath(ServerLevel level, BlockPos brazier) {
        for (BlockPos p : BlockPos.betweenClosed(brazier.offset(-OATH_REACH, -OATH_HEIGHT, -OATH_REACH), brazier.offset(OATH_REACH, OATH_HEIGHT, OATH_REACH))) {
            BlockState state = level.getBlockState(p);
            if (state.getBlock() instanceof VaultSealBlock && state.getValue(MODE) == Mode.OATH && !state.getValue(UNLOCKED) && coldLamps(level, p) == 0) {
                unlock(level, p.immutable());
            }
        }
    }

    public static void unlock(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof VaultSealBlock) || state.getValue(UNLOCKED)) {
            return;
        }
        level.setBlock(pos, state.setValue(UNLOCKED, true), Block.UPDATE_ALL);
        level.playSound(null, pos, SoundEvents.BELL_BLOCK, SoundSource.BLOCKS, 1.0f, 0.6f);
        level.playSound(null, pos, SoundEvents.BELL_RESONATE, SoundSource.BLOCKS, 0.8f, 0.8f);
        level.sendParticles(AMBER, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 40, 0.6, 0.6, 0.6, 0.02);
        for (BlockPos grate : connectedGrates(level, pos)) {
            level.sendParticles(AMBER, grate.getX() + 0.5, grate.getY() + 0.5, grate.getZ() + 0.5, 6, 0.3, 0.4, 0.3, 0.01);
            level.removeBlock(grate, false);
        }
        level.playSound(null, pos, SoundEvents.IRON_DOOR_OPEN, SoundSource.BLOCKS, 1.0f, 0.5f);
    }

    public static Set<BlockPos> connectedGrates(Level level, BlockPos seal) {
        Set<BlockPos> found = new HashSet<>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        for (BlockPos p : BlockPos.betweenClosed(seal.offset(-1, -1, -1), seal.offset(1, 1, 1))) {
            if (level.getBlockState(p).getBlock() instanceof SealGrateBlock && found.size() < GRATE_LIMIT && found.add(p.immutable())) {
                queue.add(p.immutable());
            }
        }
        while (!queue.isEmpty() && found.size() < GRATE_LIMIT) {
            BlockPos p = queue.poll();
            for (Direction dir : Direction.values()) {
                BlockPos next = p.relative(dir);
                if (found.size() < GRATE_LIMIT && !found.contains(next) && level.getBlockState(next).getBlock() instanceof SealGrateBlock) {
                    found.add(next);
                    queue.add(next);
                }
            }
        }
        return found;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, MODE, UNLOCKED);
    }
}
