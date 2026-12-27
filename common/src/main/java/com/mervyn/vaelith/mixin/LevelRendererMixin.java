package com.mervyn.vaelith.mixin;

import com.mervyn.vaelith.Constants;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.biome.Biome;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelRenderer.class)
public class LevelRendererMixin {

    @Unique
    private static final TagKey<Biome> vaelith$NO_SKY = TagKey.create(Registries.BIOME, new ResourceLocation(Constants.MOD_ID, "no_sky"));

    @Shadow
    private ClientLevel level;

    @Inject(method = "renderSky", at = @At("HEAD"), cancellable = true)
    private void vaelith$noSkyUnderground(PoseStack poses, Matrix4f projection, float partialTick, Camera camera, boolean foggy, Runnable fogSetup, CallbackInfo ci) {
        if (level.getBiome(camera.getBlockPosition()).is(vaelith$NO_SKY)) {
            ci.cancel();
        }
    }
}
