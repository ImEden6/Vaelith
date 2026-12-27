package com.mervyn.vaelith.worldgen;

import com.mervyn.vaelith.registry.VaelithStructures;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.util.Mth;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.WorldGenerationContext;
import net.minecraft.world.level.levelgen.heightproviders.HeightProvider;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pools.JigsawPlacement;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;

import java.util.Optional;

public class RuinStructure extends Structure {

    // How far 1.21.1's "encapsulate" reaches round a piece, and how much rock it adds inside it
    public static final int BURIED_BY = 12;
    private static final double BURIED_DENSITY = 0.8;
    private static final int MOST_DEPTH = 7;
    private static final int MOST_REACH = 128;

    public static final Codec<RuinStructure> CODEC = ExtraCodecs.validate(RecordCodecBuilder.<RuinStructure>mapCodec(i -> i.group(
            settingsCodec(i),
            StructureTemplatePool.CODEC.fieldOf("start_pool").forGetter(s -> s.startPool),
            Codec.intRange(0, MOST_DEPTH).fieldOf("size").forGetter(s -> s.maxDepth),
            HeightProvider.CODEC.fieldOf("start_height").forGetter(s -> s.startHeight),
            Codec.intRange(1, MOST_REACH).fieldOf("max_distance_from_center").forGetter(s -> s.maxDistanceFromCentre)
    ).apply(i, RuinStructure::new)), s -> s.maxDistanceFromCentre + BURIED_BY > MOST_REACH
            ? DataResult.error(() -> "max_distance_from_center can't be over " + (MOST_REACH - BURIED_BY))
            : DataResult.success(s)).codec();

    private final Holder<StructureTemplatePool> startPool;
    private final int maxDepth;
    private final HeightProvider startHeight;
    private final int maxDistanceFromCentre;

    public RuinStructure(StructureSettings settings, Holder<StructureTemplatePool> startPool, int maxDepth, HeightProvider startHeight, int maxDistanceFromCentre) {
        super(settings);
        this.startPool = startPool;
        this.maxDepth = maxDepth;
        this.startHeight = startHeight;
        this.maxDistanceFromCentre = maxDistanceFromCentre;
    }

    public static double buried(BoundingBox box, DensityFunction.FunctionContext at) {
        double x = Math.max(0, Math.max(box.minX() - at.blockX(), at.blockX() - box.maxX()));
        double y = Math.max(0, Math.max(box.minY() - at.blockY(), at.blockY() - box.maxY()));
        double z = Math.max(0, Math.max(box.minZ() - at.blockZ(), at.blockZ() - box.maxZ()));
        return Mth.clampedMap(Mth.length(x, y, z), 0, BURIED_BY, BURIED_DENSITY, 0);
    }

    @Override
    public BoundingBox adjustBoundingBox(BoundingBox box) {
        return box.inflatedBy(BURIED_BY);
    }

    @Override
    public Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
        int y = startHeight.sample(context.random(), new WorldGenerationContext(context.chunkGenerator(), context.heightAccessor()));
        BlockPos start = new BlockPos(context.chunkPos().getMinBlockX(), y, context.chunkPos().getMinBlockZ());
        return JigsawPlacement.addPieces(context, startPool, Optional.empty(), maxDepth, start, false, Optional.empty(), maxDistanceFromCentre);
    }

    @Override
    public StructureType<?> type() {
        return VaelithStructures.RUIN.get();
    }
}
