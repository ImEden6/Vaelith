package com.mervyn.vaelith.worldgen.kingdom;

import com.mervyn.vaelith.worldgen.kingdom.WearSet.Part;
import net.minecraft.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;

import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

public final class Crates {

    public static List<Block> kinds(TagKey<Block> tag) {
        Map<String, Block> crates = new LinkedHashMap<>();
        BuiltInRegistries.BLOCK.getTagOrEmpty(tag).forEach(crate -> crates.putIfAbsent(crate.unwrapKey().orElseThrow().location().getPath(), crate.value()));
        return List.copyOf(crates.values());
    }

    public static List<Block> shuffled(List<Block> kinds, BlockPos at) {
        return Util.toShuffledList(kinds.stream(), RandomSource.create(Mth.getSeed(at)));
    }

    public static List<Part> stocked(List<Part> parts, BlockPos at, Function<TagKey<Block>, List<Block>> kinds) {
        Map<TagKey<Block>, Iterator<Block>> crates = new HashMap<>();
        return parts.stream().map(part -> part.from().map(tag -> crates.computeIfAbsent(tag, from -> shuffled(kinds.apply(from), at).iterator()))
                .filter(Iterator::hasNext).map(left -> new Part(part.pos(), left.next().defaultBlockState(), part.from())).orElse(part)).toList();
    }
}
