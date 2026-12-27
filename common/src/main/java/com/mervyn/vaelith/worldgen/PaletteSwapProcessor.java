package com.mervyn.vaelith.worldgen;

import com.mervyn.vaelith.StrictCodecs;
import com.mervyn.vaelith.registry.VaelithProcessors;
import com.google.common.collect.Iterables;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorType;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

public class PaletteSwapProcessor extends StructureProcessor {

    public record Entry(Block block, int weight) {
        public static final Codec<Entry> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                StrictCodecs.BLOCK.fieldOf("block").forGetter(Entry::block),
                StrictCodecs.optional(Codec.INT, "weight", 1).forGetter(Entry::weight)
        ).apply(instance, Entry::new));
    }

    public record Rule(Block from, List<Entry> to) {
        public static final Codec<Rule> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                StrictCodecs.BLOCK.fieldOf("from").forGetter(Rule::from),
                Entry.CODEC.listOf().fieldOf("to").forGetter(Rule::to)
        ).apply(instance, Rule::new));
    }

    public static final Codec<PaletteSwapProcessor> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Rule.CODEC.listOf().fieldOf("rules").forGetter(p -> p.rules)
    ).apply(instance, PaletteSwapProcessor::new));

    private final List<Rule> rules;
    private final Map<Block, WeightedPool> lookup;

    public PaletteSwapProcessor(List<Rule> rules) {
        this.rules = rules;
        this.lookup = new HashMap<>(rules.size() * 2);
        for (Rule rule : rules) {
            int total = 0;
            for (Entry entry : rule.to()) {
                total += Math.max(1, entry.weight());
            }
            if (total > 0) {
                this.lookup.put(rule.from(), new WeightedPool(rule.to(), total));
            }
        }
    }

    public Set<Block> results(Block placeholder) {
        WeightedPool pool = lookup.get(placeholder);
        return pool == null ? Set.of(placeholder) : pool.entries().stream().map(Entry::block).collect(Collectors.toSet());
    }

    @Override
    public StructureTemplate.StructureBlockInfo processBlock(
            LevelReader level,
            BlockPos offset,
            BlockPos pos,
            StructureTemplate.StructureBlockInfo original,
            StructureTemplate.StructureBlockInfo current,
            StructurePlaceSettings settings
    ) {
        BlockState swapped = swap(current.state(), settings.getRandom(current.pos()));
        return swapped == current.state() ? current : new StructureTemplate.StructureBlockInfo(current.pos(), swapped, current.nbt());
    }

    public BlockState swap(BlockState state, RandomSource random) {
        WeightedPool pool = lookup.get(state.getBlock());
        return pool == null ? state : pool.pick(random).withPropertiesOf(state);
    }

    @Override
    protected StructureProcessorType<?> getType() {
        return VaelithProcessors.PALETTE_SWAP.get();
    }

    private record WeightedPool(List<Entry> entries, int totalWeight) {
        Block pick(RandomSource random) {
            if (entries.size() == 1) {
                return entries.get(0).block();
            }
            int roll = random.nextInt(totalWeight);
            int acc = 0;
            for (Entry entry : entries) {
                acc += Math.max(1, entry.weight());
                if (roll < acc) {
                    return entry.block();
                }
            }
            return Iterables.getLast(entries).block();
        }
    }
}
