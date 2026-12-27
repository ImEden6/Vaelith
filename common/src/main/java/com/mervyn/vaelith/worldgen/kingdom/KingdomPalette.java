package com.mervyn.vaelith.worldgen.kingdom;

import com.mervyn.vaelith.worldgen.PaletteSwapProcessor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorList;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

record KingdomPalette(List<StructureProcessor> processors) {

    private static final StructurePlaceSettings SETTINGS = new StructurePlaceSettings();

    static ResourceKey<StructureProcessorList> key(String id) {
        return ResourceKey.create(Registries.PROCESSOR_LIST, new ResourceLocation(id));
    }

    static KingdomPalette resolve(RegistryAccess access, String... ids) {
        Registry<StructureProcessorList> lists = access.registryOrThrow(Registries.PROCESSOR_LIST);
        return new KingdomPalette(Stream.of(ids).flatMap(id -> lists.getOptional(key(id)).stream()).flatMap(list -> list.list().stream()).toList());
    }

    Set<Block> results(Block placeholder) {
        Set<Block> results = Set.of(placeholder);
        for (StructureProcessor p : processors) {
            if (p instanceof PaletteSwapProcessor swap) {
                results = results.stream().flatMap(block -> swap.results(block).stream()).collect(Collectors.toSet());
            }
        }
        return results;
    }

    @Nullable
    BlockState paint(LevelReader level, BlockPos pos, BlockState placeholder) {
        StructureTemplate.StructureBlockInfo info = new StructureTemplate.StructureBlockInfo(pos, placeholder, null);
        for (StructureProcessor p : processors) {
            info = p.processBlock(level, pos, pos, info, info, SETTINGS);
            if (info == null) {
                return null;
            }
        }
        return info.state();
    }

    void place(WorldGenLevel level, BlockPos pos, BlockState placeholder, int flags) {
        BlockState state = paint(level, pos, placeholder);
        if (state != null) {
            level.setBlock(pos, state, flags);
        }
    }
}
