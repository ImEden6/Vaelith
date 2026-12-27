package com.mervyn.vaelith.worldgen;

import com.mervyn.vaelith.StrictCodecs;
import com.mervyn.vaelith.registry.VaelithStructures;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.RegistryCodecs;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.Registries;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadType;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacementType;

import java.util.Optional;

public class SpreadPlacement extends RandomSpreadStructurePlacement {

    public static final Codec<SpreadPlacement> CODEC = ExtraCodecs.validate(RecordCodecBuilder.<SpreadPlacement>mapCodec(i -> i.group(
            ExtraCodecs.NON_NEGATIVE_INT.fieldOf("salt").forGetter(p -> p.salt()),
            Codec.intRange(0, 4096).fieldOf("spacing").forGetter(RandomSpreadStructurePlacement::spacing),
            Codec.intRange(0, 4096).fieldOf("separation").forGetter(RandomSpreadStructurePlacement::separation),
            StrictCodecs.optional(RandomSpreadType.CODEC, "spread_type", RandomSpreadType.LINEAR).forGetter(RandomSpreadStructurePlacement::spreadType),
            RegistryCodecs.homogeneousList(Registries.STRUCTURE_SET).fieldOf("avoid").forGetter(p -> p.avoid),
            Codec.intRange(1, 16).fieldOf("avoid_chunk_count").forGetter(p -> p.avoidChunkCount)
    ).apply(i, SpreadPlacement::new)), p -> p.spacing() > p.separation()
            ? DataResult.success(p)
            : DataResult.error(() -> "Spacing has to be larger than separation")).codec();

    private final HolderSet<StructureSet> avoid;
    private final int avoidChunkCount;

    public SpreadPlacement(int salt, int spacing, int separation, RandomSpreadType spreadType, HolderSet<StructureSet> avoid, int avoidChunkCount) {
        super(Vec3i.ZERO, FrequencyReductionMethod.DEFAULT, 1.0F, salt, Optional.empty(), spacing, separation, spreadType);
        this.avoid = avoid;
        this.avoidChunkCount = avoidChunkCount;
    }

    @Override
    public boolean isStructureChunk(ChunkGeneratorStructureState structureState, int x, int z) {
        if (!super.isStructureChunk(structureState, x, z)) {
            return false;
        }
        for (Holder<StructureSet> set : avoid) {
            if (structureState.hasStructureChunkInRange(set, x, z, avoidChunkCount)) {
                return false;
            }
        }
        return true;
    }

    @Override
    public StructurePlacementType<?> type() {
        return VaelithStructures.SPREAD_PLACEMENT.get();
    }
}
