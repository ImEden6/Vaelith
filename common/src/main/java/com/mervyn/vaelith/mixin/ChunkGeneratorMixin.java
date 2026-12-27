package com.mervyn.vaelith.mixin;

import com.mervyn.vaelith.worldgen.UniquePlacement;
import com.mojang.datafixers.util.Pair;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacement;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Set;

// 1.21.1 asks the placement before it tries a chunk. Without that, locate plans a whole city for every cell that can't have one
@Mixin(ChunkGenerator.class)
public class ChunkGeneratorMixin {

    @Inject(method = "getStructureGeneratingAt", at = @At("HEAD"), cancellable = true)
    private static void vaelith$skipEmptyCells(Set<Holder<Structure>> structures, LevelReader level, StructureManager manager, boolean skipKnown, StructurePlacement placement, ChunkPos chunk, CallbackInfoReturnable<Pair<BlockPos, Holder<Structure>>> cir) {
        if (placement instanceof UniquePlacement unique && level instanceof ServerLevel server && !unique.chunks(server.getSeed()).contains(chunk)) {
            cir.setReturnValue(null);
        }
    }
}
