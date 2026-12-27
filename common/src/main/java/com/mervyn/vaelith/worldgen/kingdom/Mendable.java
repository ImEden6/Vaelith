package com.mervyn.vaelith.worldgen.kingdom;

import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;
import java.util.Map;
import java.util.Set;

public interface Mendable {

    record Gap(BlockState left, BlockState placeholder) {
    }

    String quarter();

    Map<BlockPos, Block> placeholders(Set<Block> wanted);

    List<BlockPos> deadLights();

    default String palette() {
        return "";
    }

    default String twins() {
        return "";
    }

    default Set<Block> paintedAs(RegistryAccess access, Block placeholder) {
        return KingdomPalette.resolve(access, palette(), twins()).results(placeholder);
    }

    default List<BlockPos> dryBasins() {
        return List.of();
    }

    default Map<BlockPos, Gap> gaps() {
        return Map.of();
    }

    default BlockState whole(ServerLevel level, BlockPos pos, Gap gap) {
        return KingdomPalette.resolve(level.registryAccess(), palette(), twins()).paint(level, pos, gap.placeholder());
    }

    default BlockState fresh(ServerLevel level, BlockPos pos, Block block) {
        return KingdomPalette.resolve(level.registryAccess(), twins()).paint(level, pos, block.defaultBlockState());
    }

    default List<BlockPos> staysDark() {
        return List.of();
    }

    default List<Mooring> moorings() {
        return List.of();
    }

    default List<Glow> glows() {
        return List.of();
    }
}
