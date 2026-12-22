package com.mervyn.vaelith.item;

import com.mervyn.vaelith.revival.EngineRegistry;
import com.mervyn.vaelith.revival.KingdomRevival;
import com.mervyn.vaelith.revival.KingdomRevivalData;
import com.mervyn.vaelith.revival.KingdomRevivalData.EngineProgress;
import com.mervyn.vaelith.revival.KingdomRevivalData.EngineStatus;
import com.mervyn.vaelith.revival.KingdomRevivalData.KingdomRecord;
import com.mervyn.vaelith.revival.KingdomRevivalData.QuarterState;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public class OathSealKeyItem extends Item {

    public OathSealKeyItem(Properties properties) {
        super(properties);
    }

    public static boolean isAttuned(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        return data != null && data.copyTag().contains("kingdom_id");
    }

    public static void attune(ItemStack stack, String kingdomId, String quarterId, String districtType, BlockPos anchor) {
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> {
            tag.putString("kingdom_id", kingdomId);
            tag.putString("quarter_id", quarterId);
            tag.putString("district_type", districtType);
            tag.putInt("anchor_x", anchor.getX());
            tag.putInt("anchor_y", anchor.getY());
            tag.putInt("anchor_z", anchor.getZ());
        });
    }

    @Nullable
    public static String kingdomId(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        return data != null ? data.copyTag().getString("kingdom_id") : null;
    }

    @Nullable
    public static String quarterId(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        return data != null ? data.copyTag().getString("quarter_id") : null;
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return isAttuned(stack) || super.isFoil(stack);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        if (data != null) {
            CompoundTag tag = data.copyTag();
            if (tag.contains("district_type")) {
                tooltip.add(Component.translatable("tooltip.vaelith.oath_seal_key.attuned", tag.getString("district_type")).withStyle(ChatFormatting.GOLD));
                return;
            }
        }
        tooltip.add(Component.translatable("tooltip.vaelith.oath_seal_key.blank").withStyle(ChatFormatting.GRAY));
    }

    @Override
    public InteractionResult interactLivingEntity(ItemStack stack, Player player, LivingEntity target, InteractionHand hand) {
        if (!(player.level() instanceof ServerLevel server)) {
            return InteractionResult.sidedSuccess(player.level().isClientSide);
        }
        if (!isAttuned(stack) || !target.getType().is(EngineRegistry.KINGDOM_ENGINES)) {
            return InteractionResult.PASS;
        }
        String kId = kingdomId(stack);
        String qId = quarterId(stack);
        KingdomRecord record = kId != null ? KingdomRevivalData.get(server).findById(kId) : null;
        QuarterState quarter = record != null && qId != null ? record.quarter(qId) : null;
        if (record == null || quarter == null) {
            return InteractionResult.FAIL;
        }

        EngineRegistry.DistrictEngines mapping = EngineRegistry.INSTANCE.get(record.theme(), quarter.districtType());
        EngineRegistry.EngineEntry matched = mapping != null ? mapping.find(target) : null;
        String boundKingdom = KingdomRevival.getTagValue(target, KingdomRevival.TAG_BOUND_KINGDOM_PREFIX);
        String boundQuarter = KingdomRevival.getTagValue(target, KingdomRevival.TAG_BOUND_DISTRICT_PREFIX);
        if (matched == null || boundKingdom != null && !boundKingdom.equals(kId) || boundQuarter != null && !boundQuarter.equals(qId)) {
            player.displayClientMessage(Component.translatable("message.vaelith.seal_key.wrong_quarter", target.getDisplayName()).withStyle(ChatFormatting.RED), true);
            return InteractionResult.FAIL;
        }
        EngineProgress prog = quarter.engines().get(matched.id());
        if (prog != null && prog.isResolved()) {
            return InteractionResult.FAIL;
        }
        if (!matched.tameable()) {
            player.displayClientMessage(Component.translatable("message.vaelith.seal_key.untameable", target.getDisplayName()).withStyle(ChatFormatting.RED), true);
            return InteractionResult.FAIL;
        }
        if (target.getHealth() > target.getMaxHealth() * 0.25f) {
            player.displayClientMessage(Component.translatable("message.vaelith.seal_key.too_strong").withStyle(ChatFormatting.RED), true);
            return InteractionResult.FAIL;
        }

        stack.consume(1, player);
        target.addTag(KingdomRevival.TAG_TAMED);
        target.addTag(KingdomRevival.TAG_BOUND_KINGDOM_PREFIX + record.kingdomId());
        target.addTag(KingdomRevival.TAG_BOUND_DISTRICT_PREFIX + quarter.quarterId());
        if (target instanceof Mob mob) {
            mob.setPersistenceRequired();
            mob.setTarget(null);
        }
        BlockPos anchor = quarter.anchorPos();
        target.teleportTo(anchor.getX() + 0.5, anchor.getY() + 1.0, anchor.getZ() + 0.5);
        KingdomRevival.resolveEngine(server, record, quarter, matched.id(), EngineStatus.TAMED, target.getUUID());
        server.playSound(null, target.blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 1.0f, 1.2f);
        player.displayClientMessage(Component.translatable("message.vaelith.seal_key.bound", target.getDisplayName()).withStyle(ChatFormatting.GOLD), true);
        return InteractionResult.CONSUME;
    }
}
