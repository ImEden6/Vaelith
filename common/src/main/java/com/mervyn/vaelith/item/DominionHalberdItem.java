package com.mervyn.vaelith.item;

import com.google.common.collect.ImmutableMultimap;
import com.google.common.collect.Multimap;
import com.mervyn.vaelith.Constants;
import com.mervyn.vaelith.registry.VaelithAttributes;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobType;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tier;
import net.minecraft.world.item.Tiers;
import net.minecraft.world.item.crafting.Ingredient;

import java.util.UUID;

public class DominionHalberdItem extends SwordItem {

    public static final TagKey<Item> REPAIR = TagKey.create(Registries.ITEM, new ResourceLocation(Constants.MOD_ID, "bronze_repair"));
    public static final double REACH = 0.75;
    public static final double SWEEP = 0.25;
    private static final UUID REACH_ID = UUID.fromString("75fe62ea-e957-42c3-93b7-f3028968b91f");
    private static final UUID SWEEP_ID = UUID.fromString("26e15bda-00c2-4065-a35a-c470698b3767");
    public static final Tier BRONZE = new Tier() {
        @Override
        public int getUses() {
            return 1100;
        }

        @Override
        public float getSpeed() {
            return 7.0f;
        }

        @Override
        public float getAttackDamageBonus() {
            return 3.0f;
        }

        @Override
        public int getLevel() {
            return Tiers.IRON.getLevel();
        }

        @Override
        public int getEnchantmentValue() {
            return 18;
        }

        @Override
        public Ingredient getRepairIngredient() {
            return Ingredient.of(REPAIR);
        }
    };

    private final Multimap<Attribute, AttributeModifier> modifiers;

    public DominionHalberdItem(Properties properties) {
        super(BRONZE, 4, -3.0f, properties);
        modifiers = ImmutableMultimap.<Attribute, AttributeModifier>builder()
                .putAll(super.getDefaultAttributeModifiers(EquipmentSlot.MAINHAND))
                .put(VaelithAttributes.ENTITY_INTERACTION_RANGE, new AttributeModifier(REACH_ID, "Halberd reach", REACH, AttributeModifier.Operation.ADDITION))
                .put(VaelithAttributes.SWEEPING_DAMAGE_RATIO, new AttributeModifier(SWEEP_ID, "Halberd sweep", SWEEP, AttributeModifier.Operation.ADDITION))
                .build();
    }

    @Override
    public Multimap<Attribute, AttributeModifier> getDefaultAttributeModifiers(EquipmentSlot slot) {
        return slot == EquipmentSlot.MAINHAND ? modifiers : super.getDefaultAttributeModifiers(slot);
    }

    @Override
    public boolean hurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
        if (attacker instanceof Player player && ((AttackCrit) player).vaelith$landedCrit() && target.getMobType() == MobType.UNDEAD) {
            target.setSecondsOnFire(4);
        }
        return super.hurtEnemy(stack, target, attacker);
    }
}
