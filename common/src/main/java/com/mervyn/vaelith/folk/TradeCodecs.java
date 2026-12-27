package com.mervyn.vaelith.folk;

import com.mervyn.vaelith.StrictCodecs;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.MerchantOffer;

import java.util.Optional;

public class TradeCodecs {

    private static final Codec<Item> NOT_AIR = ExtraCodecs.validate(StrictCodecs.ITEM, item -> item == Items.AIR ? DataResult.error(() -> "Nobody trades air") : DataResult.success(item));

    public static final Codec<ItemStack> STACK = RecordCodecBuilder.create(i -> i.group(
            NOT_AIR.fieldOf("id").forGetter(ItemStack::getItem),
            StrictCodecs.optional(Codec.intRange(1, Item.MAX_STACK_SIZE), "count", 1).forGetter(ItemStack::getCount),
            StrictCodecs.optional(CompoundTag.CODEC, "tag").forGetter(stack -> Optional.ofNullable(stack.getTag()))
    ).apply(i, TradeCodecs::stack));

    public static final Codec<MerchantOffer> OFFER = RecordCodecBuilder.create(i -> i.group(
            STACK.fieldOf("buy").forGetter(MerchantOffer::getBaseCostA),
            StrictCodecs.optional(STACK, "buyB").forGetter(offer -> Optional.of(offer.getCostB()).filter(cost -> !cost.isEmpty())),
            STACK.fieldOf("sell").forGetter(MerchantOffer::getResult),
            StrictCodecs.optional(Codec.INT, "uses", 0).forGetter(MerchantOffer::getUses),
            StrictCodecs.optional(Codec.INT, "maxUses", 4).forGetter(MerchantOffer::getMaxUses),
            StrictCodecs.optional(Codec.BOOL, "rewardExp", true).forGetter(MerchantOffer::shouldRewardExp),
            StrictCodecs.optional(Codec.INT, "specialPrice", 0).forGetter(MerchantOffer::getSpecialPriceDiff),
            StrictCodecs.optional(Codec.INT, "demand", 0).forGetter(MerchantOffer::getDemand),
            StrictCodecs.optional(Codec.FLOAT, "priceMultiplier", 0.0f).forGetter(MerchantOffer::getPriceMultiplier),
            StrictCodecs.optional(Codec.INT, "xp", 1).forGetter(MerchantOffer::getXp)
    ).apply(i, TradeCodecs::offer));

    private static ItemStack stack(Item item, int count, Optional<CompoundTag> tag) {
        ItemStack stack = new ItemStack(item, count);
        tag.ifPresent(stack::setTag);
        return stack;
    }

    private static MerchantOffer offer(ItemStack buy, Optional<ItemStack> buyB, ItemStack sell, int uses, int maxUses, boolean rewardExp, int specialPrice, int demand, float priceMultiplier, int xp) {
        CompoundTag tag = new MerchantOffer(buy, buyB.orElse(ItemStack.EMPTY), sell, uses, maxUses, xp, priceMultiplier, demand).createTag();
        tag.putBoolean("rewardExp", rewardExp);
        tag.putInt("specialPrice", specialPrice);
        return new MerchantOffer(tag);
    }
}
