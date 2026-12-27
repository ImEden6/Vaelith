package com.mervyn.vaelith.gametest.mixin;

import com.mervyn.vaelith.gametest.GameTestKit;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.StructureUtils;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.StructureBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// Only a test's own chunks stay loaded and its template isn't placed yet, like on 1.21.1
@Mixin(StructureUtils.class)
public class StructureUtilsMixin {

    @Inject(method = "forceLoadChunks", at = @At("HEAD"), cancellable = true)
    private static void vaelith$leaveTheChunksAround(BlockPos corner, ServerLevel level, CallbackInfo ci) {
        ci.cancel();
    }

    @ModifyVariable(method = "spawnStructure", at = @At("HEAD"), argsOnly = true)
    private static boolean vaelith$placeItLater(boolean onlyIfTheSizeIsKnown) {
        return true;
    }

    @Inject(method = "spawnStructure", at = @At("RETURN"))
    private static void vaelith$forceItsOwnChunks(String name, BlockPos corner, Rotation rotation, int unused, ServerLevel level, boolean strict, CallbackInfoReturnable<StructureBlockEntity> cir) {
        GameTestKit.chunks(GameTestKit.box(cir.getReturnValue())).forEach(chunk -> level.setChunkForced(chunk.x, chunk.z, true));
    }
}
