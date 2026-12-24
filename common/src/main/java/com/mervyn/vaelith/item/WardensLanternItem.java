package com.mervyn.vaelith.item;

import com.mervyn.vaelith.Constants;
import com.mervyn.vaelith.block.BrazierBlock;
import com.mervyn.vaelith.block.LampBlock;
import com.mervyn.vaelith.registry.VaelithBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.CandleBlock;
import net.minecraft.world.level.block.CandleCakeBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.levelgen.Heightmap;

public class WardensLanternItem extends Item {

    public static final TagKey<Item> REPAIR = TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "lantern_repair"));
    public static final int SIGHT_TICKS = 260;
    public static final int SIGHT_REFRESH = 220;

    public WardensLanternItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        BlockPos pos = context.getClickedPos();
        BlockState state = level.getBlockState(pos);
        Player player = context.getPlayer();
        int cost;
        if (state.getBlock() instanceof BrazierBlock && !state.getValue(BrazierBlock.LIT)) {
            if (!level.isClientSide) {
                BrazierBlock.light(level, pos, player);
            }
            cost = 1;
        } else if (CampfireBlock.canLight(state) || CandleBlock.canLight(state) || CandleCakeBlock.canLight(state) || LampBlock.canLight(state)) {
            if (!level.isClientSide) {
                level.setBlock(pos, state.setValue(BlockStateProperties.LIT, true), Block.UPDATE_ALL_IMMEDIATE);
                level.gameEvent(player, GameEvent.BLOCK_CHANGE, pos);
            }
            cost = 1;
        } else {
            BlockPos flame = pos.relative(context.getClickedFace());
            if (!level.getBlockState(flame).canBeReplaced()) {
                return InteractionResult.FAIL;
            }
            if (!level.isClientSide) {
                level.setBlock(flame, VaelithBlocks.WARD_FLAME.get().defaultBlockState(), Block.UPDATE_ALL);
                level.gameEvent(player, GameEvent.BLOCK_PLACE, flame);
            }
            cost = 2;
        }
        level.playSound(player, pos, SoundEvents.FIRECHARGE_USE, SoundSource.BLOCKS, 0.7f, 1.2f + level.getRandom().nextFloat() * 0.2f);
        if (player != null) {
            context.getItemInHand().hurtAndBreak(cost, player, LivingEntity.getSlotForHand(context.getHand()));
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity entity, int slot, boolean selected) {
        if (level.isClientSide || !(entity instanceof Player player) || (!selected && player.getOffhandItem() != stack)) {
            return;
        }
        player.removeEffect(MobEffects.DARKNESS);
        BlockPos eyes = BlockPos.containing(player.getEyePosition());
        if (eyes.getY() < level.getSeaLevel() && eyes.getY() < level.getHeight(Heightmap.Types.MOTION_BLOCKING, eyes.getX(), eyes.getZ())) {
            MobEffectInstance sight = player.getEffect(MobEffects.NIGHT_VISION);
            if (sight == null || (sight.isAmbient() && sight.getDuration() < SIGHT_REFRESH)) {
                player.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, SIGHT_TICKS, 0, true, false, true));
            }
        }
    }

    @Override
    public boolean isValidRepairItem(ItemStack stack, ItemStack repair) {
        return repair.is(REPAIR);
    }
}
