package com.mervyn.vaelith.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.mervyn.vaelith.client.Haze;
import com.mervyn.vaelith.client.HazeBlend;
import com.mojang.blaze3d.shaders.FogShape;
import net.minecraft.Util;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.util.FastColor;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.material.FogType;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Slice;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.lang.ref.WeakReference;

@Mixin(FogRenderer.class)
public class FogRendererMixin {

    @Unique
    private static final HazeBlend vaelith$BLEND = new HazeBlend();

    @Unique
    private static WeakReference<ClientLevel> vaelith$level = new WeakReference<>(null);

    @Unique
    private static Haze vaelith$haze = Haze.NONE;

    @Shadow
    private static float fogRed;

    @Shadow
    private static float fogGreen;

    @Shadow
    private static float fogBlue;

    // the night vision maths reads the three fog colours twice each, so the seventh read is the first one after it. on NeoForge that's right before ComputeFogColor, so other mods still get the last word.
    // matched by type because the Fabric refmap only keeps the first match of a named field
    @Inject(method = "setupColor", at = @At(value = "FIELD", target = ":F", opcode = Opcodes.GETSTATIC, ordinal = 6, remap = false),
            slice = @Slice(from = @At(value = "INVOKE", target = "Ljava/lang/Math;min(FF)F")))
    private static void vaelith$hazeColour(Camera camera, float partialTick, ClientLevel level, int renderDistanceChunks, float bossColorModifier, CallbackInfo ci) {
        if (!vaelith$level.refersTo(level)) {
            vaelith$level = new WeakReference<>(level);
            vaelith$BLEND.forget();
        }
        BlockPos pos = camera.getBlockPosition();
        if (!level.getChunkSource().hasChunk(SectionPos.blockToSectionCoord(pos.getX()), SectionPos.blockToSectionCoord(pos.getZ()))) {
            vaelith$BLEND.forget();
            vaelith$haze = Haze.NONE;
            return;
        }
        boolean blinded = camera.getEntity() instanceof LivingEntity living && (living.hasEffect(MobEffects.BLINDNESS) || living.hasEffect(MobEffects.DARKNESS));
        long now = Util.getMillis();
        vaelith$BLEND.aim(blinded ? Haze.NONE : Haze.Loader.INSTANCE.get(level.getBiome(pos).unwrapKey().orElseThrow().location()), now);
        vaelith$haze = blinded || camera.getFluidInCamera() != FogType.NONE ? Haze.NONE : vaelith$BLEND.at(now);
        fogRed = vaelith$haze.over(fogRed, FastColor.ARGB32.red(vaelith$haze.colour()) / 255f);
        fogGreen = vaelith$haze.over(fogGreen, FastColor.ARGB32.green(vaelith$haze.colour()) / 255f);
        fogBlue = vaelith$haze.over(fogBlue, FastColor.ARGB32.blue(vaelith$haze.colour()) / 255f);
    }

    @ModifyExpressionValue(method = "setupFog", at = @At(value = "FIELD", target = "Lnet/minecraft/client/renderer/FogRenderer$FogData;start:F", opcode = Opcodes.GETFIELD))
    private static float vaelith$hazeStart(float start, Camera camera, FogRenderer.FogMode mode, float renderDistance) {
        return mode == FogRenderer.FogMode.FOG_TERRAIN ? vaelith$haze.over(start, vaelith$haze.within(renderDistance).start()) : start;
    }

    @ModifyExpressionValue(method = "setupFog", at = @At(value = "FIELD", target = "Lnet/minecraft/client/renderer/FogRenderer$FogData;end:F", opcode = Opcodes.GETFIELD),
            slice = @Slice(from = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/systems/RenderSystem;setShaderFogStart(F)V", remap = false)))
    private static float vaelith$hazeEnd(float end, Camera camera, FogRenderer.FogMode mode, float renderDistance) {
        return mode == FogRenderer.FogMode.FOG_TERRAIN ? vaelith$haze.over(end, vaelith$haze.within(renderDistance).end()) : end;
    }

    @ModifyExpressionValue(method = "setupFog", at = @At(value = "FIELD", target = "Lnet/minecraft/client/renderer/FogRenderer$FogData;shape:Lcom/mojang/blaze3d/shaders/FogShape;", opcode = Opcodes.GETFIELD))
    private static FogShape vaelith$hazeShape(FogShape shape, Camera camera, FogRenderer.FogMode mode) {
        return mode == FogRenderer.FogMode.FOG_TERRAIN && vaelith$haze.strength() > 0 ? FogShape.CYLINDER : shape;
    }
}
