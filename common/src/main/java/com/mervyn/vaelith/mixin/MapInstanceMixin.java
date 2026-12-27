package com.mervyn.vaelith.mixin;

import com.google.common.collect.Iterables;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.mervyn.vaelith.client.ChartIcons;
import com.mervyn.vaelith.folk.ChartMarker;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.level.saveddata.maps.MapDecoration;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "net.minecraft.client.gui.MapRenderer$MapInstance")
public class MapInstanceMixin {

    @Shadow
    private MapItemSavedData data;

    @ModifyExpressionValue(method = "draw", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/saveddata/maps/MapItemSavedData;getDecorations()Ljava/lang/Iterable;"))
    private Iterable<MapDecoration> vaelith$leaveOutKingdoms(Iterable<MapDecoration> decorations) {
        return Iterables.filter(decorations, decoration -> ChartMarker.of(decoration) == null);
    }

    @Inject(method = "draw", at = @At("TAIL"))
    private void vaelith$drawKingdoms(PoseStack poses, MultiBufferSource buffers, boolean framed, int light, CallbackInfo ci) {
        ChartIcons.draw(data.getDecorations(), poses, buffers, light);
    }
}
