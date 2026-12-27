package com.mervyn.vaelith.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.mervyn.vaelith.worldgen.RuinStructure;
import it.unimi.dsi.fastutil.objects.ObjectListIterator;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.levelgen.Beardifier;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pools.JigsawJunction;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

import java.util.ArrayList;
import java.util.List;

// 1.21.1 has the "encapsulate" terrain adaptation, this does it for the ruins
@Mixin(Beardifier.class)
public class BeardifierMixin {

    @Shadow
    @Final
    private ObjectListIterator<JigsawJunction> junctionIterator;

    @Unique
    private final List<BoundingBox> vaelith$ruins = new ArrayList<>();

    @ModifyReturnValue(method = "forStructuresInChunk", at = @At("RETURN"))
    private static Beardifier vaelith$findRuins(Beardifier beardifier, StructureManager structures, ChunkPos chunk) {
        ((BeardifierMixin) (Object) beardifier).vaelith$bury(structures, chunk);
        return beardifier;
    }

    @Unique
    private void vaelith$bury(StructureManager structures, ChunkPos chunk) {
        structures.startsForStructure(chunk, structure -> structure instanceof RuinStructure).forEach(start -> {
            for (StructurePiece piece : start.getPieces()) {
                if (piece.isCloseToChunk(chunk, RuinStructure.BURIED_BY)) {
                    vaelith$ruins.add(piece.getBoundingBox());
                    ((PoolElementStructurePiece) piece).getJunctions().stream().filter(junction -> vaelith$near(junction, chunk)).forEach(junctionIterator::add);
                }
            }
        });
        junctionIterator.back(Integer.MAX_VALUE);
    }

    @Unique
    private static boolean vaelith$near(JigsawJunction junction, ChunkPos chunk) {
        return junction.getSourceX() > chunk.getMinBlockX() - RuinStructure.BURIED_BY && junction.getSourceZ() > chunk.getMinBlockZ() - RuinStructure.BURIED_BY
                && junction.getSourceX() < chunk.getMaxBlockX() + RuinStructure.BURIED_BY && junction.getSourceZ() < chunk.getMaxBlockZ() + RuinStructure.BURIED_BY;
    }

    @ModifyReturnValue(method = "compute", at = @At("RETURN"))
    private double vaelith$buryRuins(double density, DensityFunction.FunctionContext at) {
        for (BoundingBox box : vaelith$ruins) {
            density += RuinStructure.buried(box, at);
        }
        return density;
    }
}
