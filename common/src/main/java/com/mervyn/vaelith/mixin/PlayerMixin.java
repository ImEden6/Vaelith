package com.mervyn.vaelith.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import com.mervyn.vaelith.item.AttackCrit;
import net.minecraft.world.entity.Entity;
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

    // third boolean local of attack() is the crit flag, on NeoForge it already holds the CriticalHitEvent result
    @Inject(method = "attack", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/ItemStack;hurtEnemy(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/entity/player/Player;)Z"))
    private void vaelith$keepCrit(Entity target, CallbackInfo ci, @Local(ordinal = 2) boolean crit) {
        vaelith$crit = crit;
    }

    @Override
    public boolean vaelith$landedCrit() {
        return vaelith$crit;
    }
}
