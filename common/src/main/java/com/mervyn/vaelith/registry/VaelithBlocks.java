package com.mervyn.vaelith.registry;

import com.mervyn.vaelith.block.VaelithStairBlock;
import com.mervyn.vaelith.platform.Services;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockBehaviour;
import java.util.*;
import java.util.function.Supplier;

public class VaelithBlocks {
    private static final List<Supplier<? extends Item>> BLOCK_ITEMS = new ArrayList<>();
    public static final Supplier<Block> PLACEHOLDER_WALL = register("placeholder_wall", () -> new Block(placeholderProps()));
    public static final Supplier<Block> PLACEHOLDER_WALL_ALT = register("placeholder_wall_alt", () -> new Block(placeholderProps()));
    public static final Supplier<Block> PLACEHOLDER_FLOOR = register("placeholder_floor", () -> new Block(placeholderProps()));
    public static final Supplier<Block> PLACEHOLDER_TRIM = register("placeholder_trim", () -> new Block(placeholderProps()));
    public static final Supplier<Block> PLACEHOLDER_PILLAR = register("placeholder_pillar", () -> new RotatedPillarBlock(placeholderProps()));
    public static final Supplier<Block> PLACEHOLDER_STAIRS = register("placeholder_stairs", () -> new VaelithStairBlock(PLACEHOLDER_WALL.get().defaultBlockState(), placeholderProps()));
    public static final Supplier<Block> PLACEHOLDER_SLAB = register("placeholder_slab", () -> new SlabBlock(placeholderProps()));
    public static final Supplier<Block> PLACEHOLDER_LIGHT = register("placeholder_light", () -> new Block(placeholderProps().lightLevel(s -> 12)));
    private static BlockBehaviour.Properties placeholderProps() { return BlockBehaviour.Properties.of().strength(1.5f, 6.0f).sound(SoundType.STONE); }
    private static <T extends Block> Supplier<T> register(String name, Supplier<T> factory) {
        Supplier<T> block = Services.REGISTRY.registerBlock(name, factory);
        BLOCK_ITEMS.add(Services.REGISTRY.registerItem(name, () -> new BlockItem(block.get(), new Item.Properties())));
        return block;
    }
    public static List<Supplier<? extends Item>> allItems() { return Collections.unmodifiableList(BLOCK_ITEMS); }
    public static void init() {}
}
