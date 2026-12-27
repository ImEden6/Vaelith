package com.mervyn.vaelith.gametest.mixin;

import com.mojang.datafixers.util.Pair;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacement;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

import java.util.Set;

@Mixin(ChunkGenerator.class)
public interface ChunkGeneratorInvoker {

    @Invoker("getStructureGeneratingAt")
    static Pair<BlockPos, Holder<Structure>> vaelith$lookAt(Set<Holder<Structure>> structures, LevelReader level, StructureManager manager, boolean skipKnown, StructurePlacement placement, ChunkPos chunk) {
        throw new AssertionError();
    }
}
