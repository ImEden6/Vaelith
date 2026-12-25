package com.mervyn.vaelith.folk;

import com.mervyn.vaelith.folk.FolkTheme.Belonging;
import net.minecraft.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.UnaryOperator;

public final class Belongings {

    public record Choice(Belonging spot, Block block) {
    }

    public static List<Block> tagged(TagKey<Block> tag) {
        return BuiltInRegistries.BLOCK.getTag(tag).stream().flatMap(HolderSet::stream).map(Holder::value).toList();
    }

    public static RandomSource seeded(BoundingBox box) {
        return RandomSource.create(Mth.getSeed(box.minX(), box.minY(), box.minZ()));
    }

    public static List<Choice> choose(List<Belonging> spots, Function<TagKey<Block>, List<Block>> blocks, RandomSource random, int least, int most) {
        List<Belonging> open = Util.toShuffledList(spots.stream().filter(spot -> !blocks.apply(spot.from()).isEmpty()), random);
        int max = Math.min(most, open.size());
        int count = Mth.nextInt(random, Math.min(least, max), max);
        return open.subList(0, count).stream().map(spot -> new Choice(spot, Util.getRandom(blocks.apply(spot.from()), random))).toList();
    }

    public static void put(ServerLevel level, List<Choice> choices, UnaryOperator<BlockPos> toWorld, Rotation rotation) {
        for (Choice choice : choices) {
            Belonging spot = choice.spot();
            BlockPos pos = toWorld.apply(spot.pos());
            BlockState old = level.getBlockState(pos);
            if (!spot.replaces().map(id -> BuiltInRegistries.BLOCK.getKey(old.getBlock()).equals(id)).orElse(old.isAir())) {
                continue;
            }
            BlockState state = spot.replaces().isPresent() ? choice.block().withPropertiesOf(old) : fresh(choice, rotation);
            if (state.canSurvive(level, pos)) {
                level.setBlockAndUpdate(pos, state);
            }
        }
    }

    private static BlockState fresh(Choice choice, Rotation rotation) {
        BlockState state = choice.block().defaultBlockState();
        for (Map.Entry<String, String> entry : choice.spot().state().entrySet()) {
            state = with(state, entry.getKey(), entry.getValue());
        }
        return choice.spot().facing().isEmpty() ? state
                : with(state, BlockStateProperties.FACING.getName(), rotation.rotate(choice.spot().facing().get()).getSerializedName());
    }

    private static BlockState with(BlockState state, String name, String value) {
        Property<?> property = state.getBlock().getStateDefinition().getProperty(name);
        return property == null ? state : with(state, property, value);
    }

    private static <T extends Comparable<T>> BlockState with(BlockState state, Property<T> property, String value) {
        return property.getValue(value).map(found -> state.setValue(property, found)).orElse(state);
    }
}
