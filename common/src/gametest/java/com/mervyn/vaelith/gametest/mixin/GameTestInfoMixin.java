package com.mervyn.vaelith.gametest.mixin;

import com.mervyn.vaelith.gametest.GameTestKit;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestInfo;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.entity.StructureBlockEntity;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// 1.21.1 boxes a test in, waits till its chunks tick, and only then places the template and starts the clock
@Mixin(GameTestInfo.class)
public abstract class GameTestInfoMixin {

    @Shadow
    @Final
    private ServerLevel level;
    @Shadow
    @Final
    private TestFunction testFunction;
    @Shadow
    private long startTick;
    @Shadow
    private StructureBlockEntity structureBlockEntity;
    @Shadow
    private Throwable error;

    @Unique
    private boolean vaelith$chunksTick;
    @Unique
    private int vaelith$ticksToWait = 20;
    @Unique
    private boolean vaelith$placed;

    @Inject(method = "spawnStructure", at = @At("TAIL"))
    private void vaelith$boxItIn(BlockPos corner, int unused, CallbackInfo ci) {
        GameTestKit.addBarriers(GameTestKit.box(structureBlockEntity), level);
    }

    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void vaelith$waitForItsChunks(CallbackInfo ci) {
        if (vaelith$placed) {
            return;
        }
        BoundingBox box = GameTestKit.box(structureBlockEntity);
        vaelith$chunksTick = vaelith$chunksTick || GameTestKit.chunks(box).allMatch(chunk -> level.isPositionEntityTicking(chunk.getWorldPosition()));
        if (!vaelith$chunksTick || vaelith$ticksToWait-- > 0) {
            ci.cancel();
            return;
        }
        vaelith$placed = true;
        structureBlockEntity.loadStructure(level, false, level.getStructureManager().getOrCreate(new ResourceLocation(testFunction.getStructureName())));
        level.getBlockTicks().clearArea(box);
        level.clearBlockEvents(box);
        startTick = level.getGameTime() + testFunction.getSetupTicks();
    }

    @Inject(method = "getStructureBlockEntity", at = @At("HEAD"), cancellable = true)
    private void vaelith$rememberTheBlock(CallbackInfoReturnable<StructureBlockEntity> cir) {
        if (structureBlockEntity != null) {
            cir.setReturnValue(structureBlockEntity);
        }
    }

    @Inject(method = "succeed", at = @At("TAIL"))
    private void vaelith$clearOutEntities(CallbackInfo ci) {
        if (error == null) {
            level.getEntitiesOfClass(Entity.class, AABB.of(GameTestKit.box(structureBlockEntity)).inflate(1), entity -> !(entity instanceof Player)).forEach(Entity::discard);
        }
    }
}
