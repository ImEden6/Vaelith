package com.mervyn.vaelith.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.mervyn.vaelith.registry.VaelithAttributes;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.util.Mth;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(GameRenderer.class)
public class GameRendererMixin {

    @Shadow
    @Final
    Minecraft minecraft;

    @ModifyExpressionValue(method = "pick", at = @At(value = "CONSTANT", args = "doubleValue=9.0"))
    private double vaelith$reach(double squared) {
        return Mth.square(Math.sqrt(squared) + minecraft.player.getAttributeValue(VaelithAttributes.ENTITY_INTERACTION_RANGE));
    }
}
