package com.mervyn.vaelith.block;

import com.mervyn.vaelith.folk.FolkLife;
import com.mervyn.vaelith.item.OathSealKeyItem;
import com.mervyn.vaelith.registry.VaelithItems;
import com.mervyn.vaelith.revival.EngineRegistry;
import com.mervyn.vaelith.revival.KingdomRevival;
import com.mervyn.vaelith.revival.KingdomRevivalData;
import com.mervyn.vaelith.revival.KingdomRevivalData.EngineProgress;
import com.mervyn.vaelith.revival.KingdomRevivalData.EngineStatus;
import com.mervyn.vaelith.revival.KingdomRevivalData.KingdomRecord;
import com.mervyn.vaelith.revival.KingdomRevivalData.QuarterState;
import com.mojang.serialization.MapCodec;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

public class OathAltarBlock extends BaseEntityBlock {

    public static final MapCodec<OathAltarBlock> CODEC = simpleCodec(OathAltarBlock::new);
    public static final BooleanProperty LIT = BlockStateProperties.LIT;
    public static final BooleanProperty SEALED = BooleanProperty.create("sealed");
    private static final VoxelShape SHAPE = Block.box(1, 0, 1, 15, 14, 15);

    public OathAltarBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(LIT, false).setValue(SEALED, false));
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new OathAltarBlockEntity(pos, state);
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (!(level instanceof ServerLevel server)) {
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
        if (state.getValue(SEALED)) {
            player.displayClientMessage(Component.translatable("message.vaelith.altar.sealed").withStyle(ChatFormatting.GOLD), true);
            level.playSound(null, pos, SoundEvents.IRON_TRAPDOOR_CLOSE, SoundSource.BLOCKS, 0.6f, 0.6f);
            return ItemInteractionResult.SUCCESS;
        }
        if (!(level.getBlockEntity(pos) instanceof OathAltarBlockEntity altar)) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        KingdomRecord record = KingdomRevivalData.get(server).findById(altar.kingdomId());
        if (record == null) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        QuarterState quarter = record.quarter(altar.quarterId());
        if (quarter == null) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }

        if (stack.is(VaelithItems.OATH_SEAL_KEY.get()) && !OathSealKeyItem.isAttuned(stack)) {
            OathSealKeyItem.attune(stack, record.kingdomId(), quarter.quarterId(), quarter.districtType(), pos);
            player.displayClientMessage(Component.translatable("message.vaelith.altar.attuned", quarter.districtType()).withStyle(ChatFormatting.GOLD), true);
            level.playSound(null, pos, SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.BLOCKS, 0.8f, 1.1f);
            return ItemInteractionResult.SUCCESS;
        }

        EngineRegistry.DistrictEngines mapping = EngineRegistry.INSTANCE.get(record.theme(), quarter.districtType());
        if (mapping != null) {
            ResourceLocation heldId = BuiltInRegistries.ITEM.getKey(stack.getItem());
            for (EngineRegistry.EngineEntry entry : mapping.engines()) {
                EngineProgress prog = quarter.engines().get(entry.id());
                if ((prog == null || !prog.isResolved()) && entry.relicItem().equals(heldId)) {
                    altar.addRelic(stack);
                    stack.consume(1, player);
                    KingdomRevival.resolveEngine(server, record, quarter, entry.id(), EngineStatus.KILLED, null);
                    level.playSound(null, pos, SoundEvents.BEACON_POWER_SELECT, SoundSource.BLOCKS, 1.0f, 1.0f);
                    player.displayClientMessage(Component.translatable("message.vaelith.altar.relic_placed").withStyle(ChatFormatting.GOLD), true);
                    return ItemInteractionResult.SUCCESS;
                }
            }
        }
        return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!(level instanceof ServerLevel server)) {
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        if (state.getValue(SEALED)) {
            player.displayClientMessage(Component.translatable("message.vaelith.altar.sealed").withStyle(ChatFormatting.GOLD), true);
            return InteractionResult.SUCCESS;
        }
        if (!(level.getBlockEntity(pos) instanceof OathAltarBlockEntity altar)) {
            return InteractionResult.PASS;
        }
        KingdomRecord record = KingdomRevivalData.get(server).findById(altar.kingdomId());
        if (record == null) {
            return InteractionResult.PASS;
        }
        QuarterState quarter = record.quarter(altar.quarterId());
        if (quarter == null) {
            return InteractionResult.PASS;
        }
        if (!quarter.isRevived()) {
            KingdomRevival.followBosses(record, quarter);
            EngineRegistry.DistrictEngines mapping = EngineRegistry.INSTANCE.get(record.theme(), quarter.districtType());
            if (mapping != null) {
                for (EngineRegistry.EngineEntry entry : mapping.engines()) {
                    EngineProgress prog = quarter.engines().get(entry.id());
                    boolean pending = prog == null || !prog.isResolved();
                    boolean noExternal = entry.siteStructureTag() == null;
                    boolean noLive = prog == null || prog.boundEntityUuid() == null || server.getEntity(prog.boundEntityUuid()) == null;
                    if (pending && noExternal && noLive) {
                        KingdomRevival.spawnFallbackGuardian(server, record, quarter, entry);
                        level.playSound(null, pos, SoundEvents.BELL_BLOCK, SoundSource.BLOCKS, 1.0f, 0.7f);
                        player.displayClientMessage(Component.translatable("message.vaelith.altar.summoned", Component.translatable(entry.displayName())).withStyle(ChatFormatting.GOLD), true);
                        return InteractionResult.SUCCESS;
                    }
                }
            }
        }
        FolkLife life = record.isRestored() ? KingdomRevivalData.get(server).life(server, record) : null;
        if (life != null && life.works() != null) {
            player.displayClientMessage(life.works().status(quarter, record.folk()).copy().withStyle(ChatFormatting.GRAY), true);
            return InteractionResult.SUCCESS;
        }
        long resolved = quarter.engines().values().stream().filter(EngineProgress::isResolved).count();
        player.displayClientMessage(Component.translatable("message.vaelith.altar.status", quarter.districtType(), resolved, quarter.engines().size()).withStyle(ChatFormatting.GRAY), true);
        return InteractionResult.SUCCESS;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(LIT, SEALED);
    }

    @Override
    protected boolean isPathfindable(BlockState state, PathComputationType type) {
        return false;
    }
}
