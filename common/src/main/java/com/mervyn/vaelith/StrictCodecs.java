package com.mervyn.vaelith;

import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.MapLike;
import com.mojang.serialization.codecs.OptionalFieldCodec;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

// 1.20.1's own codecs turn an unknown block into air and drop an optional field with a mistake in it, both without a word
public class StrictCodecs {

    public static final Codec<Block> BLOCK = known(BuiltInRegistries.BLOCK);
    public static final Codec<Item> ITEM = known(BuiltInRegistries.ITEM);
    public static final Codec<BlockState> BLOCK_STATE = new Codec<>() {

        private final Codec<Block> name = BLOCK.fieldOf("Name").codec();

        @Override
        public <T> DataResult<Pair<BlockState, T>> decode(DynamicOps<T> ops, T input) {
            return name.parse(ops, input).flatMap(block -> BlockState.CODEC.decode(ops, input));
        }

        @Override
        public <T> DataResult<T> encode(BlockState state, DynamicOps<T> ops, T prefix) {
            return BlockState.CODEC.encode(state, ops, prefix);
        }
    };

    private static <A> Codec<A> known(Registry<A> registry) {
        return ResourceLocation.CODEC.flatXmap(
                id -> registry.getOptional(id).map(DataResult::success).orElseGet(() -> DataResult.error(() -> "Nothing in " + registry.key().location() + " is called " + id)),
                value -> DataResult.success(registry.getKey(value)));
    }

    public static <A> MapCodec<Optional<A>> optional(Codec<A> codec, String name) {
        return new OptionalFieldCodec<>(name, codec) {
            @Override
            public <T> DataResult<Optional<A>> decode(DynamicOps<T> ops, MapLike<T> input) {
                T value = input.get(name);
                if (value == null) {
                    return DataResult.success(Optional.empty());
                }
                DataResult<A> parsed = codec.parse(ops, value);
                return parsed.map(Optional::of).setPartial(parsed.resultOrPartial(error -> {
                }));
            }
        };
    }

    public static <A> MapCodec<A> optional(Codec<A> codec, String name, A fallback) {
        return optional(codec, name).xmap(value -> value.orElse(fallback), value -> Objects.equals(value, fallback) ? Optional.empty() : Optional.of(value));
    }

    // 1.20.1's list stops at the first mistake, this one leaves out only the entries that have one
    public static <A> Codec<List<A>> list(Codec<A> codec) {
        return new Codec<>() {
            @Override
            public <T> DataResult<Pair<List<A>, T>> decode(DynamicOps<T> ops, T input) {
                return ops.getList(input).flatMap(entries -> {
                    List<A> read = new ArrayList<>();
                    List<String> mistakes = new ArrayList<>();
                    entries.accept(entry -> codec.parse(ops, entry).resultOrPartial(mistakes::add).ifPresent(read::add));
                    Pair<List<A>, T> all = Pair.of(List.copyOf(read), ops.empty());
                    return mistakes.isEmpty() ? DataResult.success(all) : DataResult.error(() -> String.join("; ", mistakes), all);
                });
            }

            @Override
            public <T> DataResult<T> encode(List<A> list, DynamicOps<T> ops, T prefix) {
                return codec.listOf().encode(list, ops, prefix);
            }
        };
    }

    public static <A> Codec<List<A>> sized(Codec<A> codec, int least, int most) {
        return ExtraCodecs.validate(codec.listOf(), list -> list.size() >= least && list.size() <= most ? DataResult.success(list)
                : DataResult.error(() -> "Expected " + least + " to " + most + " entries, not " + list.size()));
    }
}
