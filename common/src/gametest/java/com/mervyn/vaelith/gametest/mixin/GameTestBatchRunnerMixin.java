package com.mervyn.vaelith.gametest.mixin;

import it.unimi.dsi.fastutil.longs.LongArrayList;
import net.minecraft.gametest.framework.GameTestBatchRunner;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameTestBatchRunner.class)
public class GameTestBatchRunnerMixin {

    @Shadow
    @Final
    ServerLevel level;

    @Inject(method = "runBatch", at = @At("HEAD"))
    private void vaelith$letGoOfTheLastBatch(int batch, CallbackInfo ci) {
        new LongArrayList(level.getForcedChunks()).forEach(chunk -> level.setChunkForced(ChunkPos.getX(chunk), ChunkPos.getZ(chunk), false));
    }
}
