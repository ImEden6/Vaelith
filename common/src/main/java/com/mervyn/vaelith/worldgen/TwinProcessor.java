package com.mervyn.vaelith.worldgen;

import com.mervyn.vaelith.StrictCodecs;
import com.mervyn.vaelith.registry.VaelithProcessors;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorList;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorType;

import java.util.List;

public class TwinProcessor extends PaletteSwapProcessor {

    public record Twin(Block ours, ResourceLocation theirs) {
        public static final Codec<Twin> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                StrictCodecs.BLOCK.fieldOf("ours").forGetter(Twin::ours),
                ResourceLocation.CODEC.fieldOf("theirs").forGetter(Twin::theirs)
        ).apply(instance, Twin::new));
    }

    public static final Codec<TwinProcessor> CODEC = Twin.CODEC.listOf().fieldOf("blocks").xmap(TwinProcessor::new, TwinProcessor::twins).codec();

    private final List<Twin> twins;

    public TwinProcessor(List<Twin> twins) {
        super(allExist(twins) ? twins.stream().map(twin -> new Rule(twin.ours(), List.of(new Entry(BuiltInRegistries.BLOCK.get(twin.theirs()), 1)))).toList() : List.of());
        this.twins = twins;
    }

    public List<Twin> twins() {
        return twins;
    }

    public static boolean areAround(StructureProcessorList list) {
        return list.list().stream().allMatch(processor -> processor instanceof TwinProcessor pairs && allExist(pairs.twins));
    }

    private static boolean allExist(List<Twin> twins) {
        return twins.stream().map(Twin::theirs).allMatch(BuiltInRegistries.BLOCK::containsKey);
    }

    @Override
    protected StructureProcessorType<?> getType() {
        return VaelithProcessors.TWINS.get();
    }
}
