package com.mervyn.vaelith.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.mervyn.vaelith.item.AttackCrit;
import com.mervyn.vaelith.registry.VaelithAttributes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Player.class)
public abstract class PlayerMixin implements AttackCrit {

    @Unique
    private boolean vaelith$crit;

    // third boolean local of attack() is the crit flag, on Forge it already holds the CriticalHitEvent result
    @Inject(method = "attack", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/ItemStack;hurtEnemy(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/entity/player/Player;)V"))
    private void vaelith$keepCrit(Entity target, CallbackInfo ci, @Local(ordinal = 2) boolean crit) {
        vaelith$crit = crit;
    }

    @ModifyReturnValue(method = "createAttributes", at = @At("RETURN"))
    private static AttributeSupplier.Builder vaelith$halberdAttributes(AttributeSupplier.Builder attributes) {
        return attributes.add(VaelithAttributes.ENTITY_INTERACTION_RANGE).add(VaelithAttributes.SWEEPING_DAMAGE_RATIO);
    }

    @ModifyExpressionValue(method = "attack", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/enchantment/EnchantmentHelper;getSweepingDamageRatio(Lnet/minecraft/world/entity/LivingEntity;)F"))
    private float vaelith$sweepWider(float ratio) {
        return ratio + (float) ((Player) (Object) this).getAttributeValue(VaelithAttributes.SWEEPING_DAMAGE_RATIO);
    }

    @Override
    public boolean vaelith$landedCrit() {
        return vaelith$crit;
    }
}
