package com.mervyn.vaelith.registry;

import com.mervyn.vaelith.block.BedrollBlock;
import com.mervyn.vaelith.block.BrazierBlock;
import com.mervyn.vaelith.block.GlassLampBlock;
import com.mervyn.vaelith.block.InscribedTabletBlock;
import com.mervyn.vaelith.block.KingdomLanternBlock;
import com.mervyn.vaelith.block.LampBlock;
import com.mervyn.vaelith.block.OathAltarBlock;
import com.mervyn.vaelith.block.ReliefBlock;
import com.mervyn.vaelith.block.SealGrateBlock;
import com.mervyn.vaelith.block.StatueBlock;
import com.mervyn.vaelith.block.TapestryBlock;
import com.mervyn.vaelith.block.VaelithStairBlock;
import com.mervyn.vaelith.block.VaultSealBlock;
import com.mervyn.vaelith.block.WardFlameBlock;
import net.minecraft.core.particles.ParticleTypes;
import com.mervyn.vaelith.platform.Services;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.StainedGlassBlock;
import net.minecraft.world.level.block.StainedGlassPaneBlock;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.material.PushReaction;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Supplier;

public class VaelithBlocks {

    private static final List<Supplier<? extends Item>> BLOCK_ITEMS = new ArrayList<>();

    public static final Supplier<Block> ANCIENT_STONE = register("ancient_stone", () -> new Block(ancientStoneBaseProps()));
    public static final Supplier<Block> ANCIENT_STONE_BRICKS = register("ancient_stone_bricks", () -> new Block(ancientStoneProps()));
    public static final Supplier<Block> CRACKED_ANCIENT_STONE_BRICKS = register("cracked_ancient_stone_bricks", () -> new Block(ancientStoneProps()));
    public static final Supplier<Block> MOSSY_ANCIENT_STONE_BRICKS = register("mossy_ancient_stone_bricks", () -> new Block(ancientStoneProps()));
    public static final Supplier<Block> ANCIENT_STONE_TILES = register("ancient_stone_tiles", () -> new Block(ancientStoneProps()));
    public static final Supplier<Block> ANCIENT_STONE_PILLAR = register("ancient_stone_pillar", () -> new RotatedPillarBlock(ancientStoneProps()));
    public static final Supplier<Block> ANCIENT_STONE_BRICK_STAIRS = register(
            "ancient_stone_brick_stairs",
            () -> new VaelithStairBlock(ANCIENT_STONE_BRICKS.get().defaultBlockState(), ancientStoneProps())
    );
    public static final Supplier<Block> ANCIENT_STONE_BRICK_SLAB = register("ancient_stone_brick_slab", () -> new SlabBlock(ancientStoneProps()));
    public static final Supplier<Block> ANCIENT_STONE_BRICK_WALL = register("ancient_stone_brick_wall", () -> new WallBlock(ancientStoneProps()));

    public static final Supplier<Block> DARK_MARBLE = register("dark_marble", () -> new Block(darkMarbleProps()));
    public static final Supplier<Block> DARK_MARBLE_BRICKS = register("dark_marble_bricks", () -> new Block(darkMarbleProps()));
    public static final Supplier<Block> CRACKED_DARK_MARBLE_BRICKS = register("cracked_dark_marble_bricks", () -> new Block(darkMarbleProps()));
    public static final Supplier<Block> MOSSY_DARK_MARBLE_BRICKS = register("mossy_dark_marble_bricks", () -> new Block(darkMarbleProps()));
    public static final Supplier<Block> DARK_MARBLE_TILES = register("dark_marble_tiles", () -> new Block(darkMarbleProps()));
    public static final Supplier<Block> DARK_MARBLE_PILLAR = register("dark_marble_pillar", () -> new RotatedPillarBlock(darkMarbleProps()));
    public static final Supplier<Block> DARK_MARBLE_BRICK_STAIRS = register(
            "dark_marble_brick_stairs",
            () -> new VaelithStairBlock(DARK_MARBLE_BRICKS.get().defaultBlockState(), darkMarbleProps())
    );
    public static final Supplier<Block> DARK_MARBLE_BRICK_SLAB = register("dark_marble_brick_slab", () -> new SlabBlock(darkMarbleProps()));
    public static final Supplier<Block> DARK_MARBLE_BRICK_WALL = register("dark_marble_brick_wall", () -> new WallBlock(darkMarbleProps()));

    public static final Supplier<Block> ANCIENT_METAL_BLOCK = register("ancient_metal_block", () -> new Block(ancientMetalProps()));
    public static final Supplier<Block> ANCIENT_METAL_BRICKS = register("ancient_metal_bricks", () -> new Block(ancientMetalProps()));
    public static final Supplier<Block> TARNISHED_ANCIENT_METAL_BRICKS = register("tarnished_ancient_metal_bricks", () -> new Block(ancientMetalProps()));
    public static final Supplier<Block> ANCIENT_METAL_TILES = register("ancient_metal_tiles", () -> new Block(ancientMetalProps()));
    public static final Supplier<Block> ANCIENT_METAL_PILLAR = register("ancient_metal_pillar", () -> new RotatedPillarBlock(ancientMetalProps()));
    public static final Supplier<Block> ANCIENT_METAL_BRICK_STAIRS = register(
            "ancient_metal_brick_stairs",
            () -> new VaelithStairBlock(ANCIENT_METAL_BRICKS.get().defaultBlockState(), ancientMetalProps())
    );
    public static final Supplier<Block> ANCIENT_METAL_BRICK_SLAB = register("ancient_metal_brick_slab", () -> new SlabBlock(ancientMetalProps()));
    public static final Supplier<Block> ANCIENT_METAL_BRICK_WALL = register("ancient_metal_brick_wall", () -> new WallBlock(ancientMetalProps()));
    public static final Supplier<Block> ANCIENT_METAL_LAMP = register(
            "ancient_metal_lamp",
            () -> new LampBlock(ancientMetalProps().sound(SoundType.LANTERN).lightLevel(state -> state.getValue(LampBlock.LIT) ? 12 : 0))
    );
    public static final Supplier<Block> ANCIENT_METAL_LANTERN = register(
            "ancient_metal_lantern",
            () -> new KingdomLanternBlock(BlockBehaviour.Properties.of()
                    .requiresCorrectToolForDrops()
                    .strength(3.5f)
                    .sound(SoundType.LANTERN)
                    .lightLevel(state -> state.getValue(LampBlock.LIT) ? 15 : 0)
                    .noOcclusion()
                    .pushReaction(PushReaction.DESTROY))
    );

    public static final Supplier<Block> POLISHED_TUFF = register("polished_tuff", () -> new Block(tuffProps()));
    public static final Supplier<Block> TUFF_SLAB = register("tuff_slab", () -> new SlabBlock(tuffProps()));
    public static final Supplier<Block> TUFF_BRICKS = register("tuff_bricks", () -> new Block(tuffProps()));
    public static final Supplier<Block> TUFF_BRICK_STAIRS = register(
            "tuff_brick_stairs",
            () -> new VaelithStairBlock(TUFF_BRICKS.get().defaultBlockState(), tuffProps())
    );
    public static final Supplier<Block> TUFF_BRICK_SLAB = register("tuff_brick_slab", () -> new SlabBlock(tuffProps()));
    public static final Supplier<Block> TUFF_BRICK_WALL = register("tuff_brick_wall", () -> new WallBlock(tuffProps().forceSolidOn()));

    public static final Supplier<Block> PALE_STONE = register("pale_stone", () -> new Block(paleStoneProps()));
    public static final Supplier<Block> PALE_STONE_BRICKS = register("pale_stone_bricks", () -> new Block(paleStoneProps()));
    public static final Supplier<Block> CRACKED_PALE_STONE_BRICKS = register("cracked_pale_stone_bricks", () -> new Block(paleStoneProps()));
    public static final Supplier<Block> MOSSY_PALE_STONE_BRICKS = register("mossy_pale_stone_bricks", () -> new Block(paleStoneProps()));
    public static final Supplier<Block> PALE_STONE_TILES = register("pale_stone_tiles", () -> new Block(paleStoneProps()));
    public static final Supplier<Block> PALE_STONE_PILLAR = register("pale_stone_pillar", () -> new RotatedPillarBlock(paleStoneProps()));
    public static final Supplier<Block> PALE_STONE_BRICK_STAIRS = register(
            "pale_stone_brick_stairs",
            () -> new VaelithStairBlock(PALE_STONE_BRICKS.get().defaultBlockState(), paleStoneProps())
    );
    public static final Supplier<Block> PALE_STONE_BRICK_SLAB = register("pale_stone_brick_slab", () -> new SlabBlock(paleStoneProps()));
    public static final Supplier<Block> PALE_STONE_BRICK_WALL = register("pale_stone_brick_wall", () -> new WallBlock(paleStoneProps()));
    public static final Supplier<Block> PALE_STONE_LAMP = register(
            "pale_stone_lamp",
            () -> new LampBlock(paleStoneProps().sound(SoundType.LANTERN).lightLevel(state -> state.getValue(LampBlock.LIT) ? 11 : 0))
    );
    public static final Supplier<Block> PALE_STONE_LANTERN = register(
            "pale_stone_lantern",
            () -> new KingdomLanternBlock(BlockBehaviour.Properties.of()
                    .requiresCorrectToolForDrops()
                    .strength(2.5f)
                    .sound(SoundType.LANTERN)
                    .lightLevel(state -> state.getValue(LampBlock.LIT) ? 14 : 0)
                    .noOcclusion()
                    .pushReaction(PushReaction.DESTROY))
    );

    public static final Supplier<Block> CELESTIAL_BLUE_TILES = register("celestial_blue_tiles", () -> new Block(paleStoneProps()));
    public static final Supplier<Block> CELESTIAL_LAKE_STAR = register(
            "celestial_lake_star",
            () -> new LampBlock(paleStoneProps().sound(SoundType.LANTERN).lightLevel(state -> state.getValue(LampBlock.LIT) ? 11 : 0))
    );

    public static final Supplier<Block> AMBER_LEADED_GLASS = register(
            "amber_leaded_glass",
            () -> new StainedGlassBlock(DyeColor.ORANGE, leadedGlassProps())
    );
    public static final Supplier<Block> AMBER_LEADED_GLASS_PANE = register(
            "amber_leaded_glass_pane",
            () -> new StainedGlassPaneBlock(DyeColor.ORANGE, leadedGlassProps())
    );
    public static final Supplier<Block> CELESTIAL_LEADED_GLASS = register(
            "celestial_leaded_glass",
            () -> new StainedGlassBlock(DyeColor.LIGHT_BLUE, leadedGlassProps())
    );
    public static final Supplier<Block> CELESTIAL_LEADED_GLASS_PANE = register(
            "celestial_leaded_glass_pane",
            () -> new StainedGlassPaneBlock(DyeColor.LIGHT_BLUE, leadedGlassProps())
    );
    public static final Supplier<Block> CELESTIAL_WARM_GLASS_PANE = register(
            "celestial_warm_glass_pane",
            () -> new StainedGlassPaneBlock(DyeColor.YELLOW, leadedGlassProps())
    );
    public static final Supplier<Block> CELESTIAL_DOME_GLASS = register("celestial_dome_glass", () -> new GlassLampBlock(domeGlassProps()));
    public static final Supplier<Block> SMOKED_LEADED_GLASS = register(
            "smoked_leaded_glass",
            () -> new StainedGlassBlock(DyeColor.GRAY, leadedGlassProps())
    );
    public static final Supplier<Block> SMOKED_LEADED_GLASS_PANE = register(
            "smoked_leaded_glass_pane",
            () -> new StainedGlassPaneBlock(DyeColor.GRAY, leadedGlassProps())
    );

    public static final Supplier<Block> ANCIENT_STONE_STATUE = register("ancient_stone_statue", () -> new StatueBlock(ancientStoneProps().noOcclusion().lightLevel(state -> state.getValue(StatueBlock.HALF) == DoubleBlockHalf.UPPER ? 7 : 0)));
    public static final Supplier<Block> PALE_STONE_STATUE = register("pale_stone_statue", () -> new StatueBlock(paleStoneProps().noOcclusion().lightLevel(state -> state.getValue(StatueBlock.HALF) == DoubleBlockHalf.UPPER ? 7 : 0)));
    public static final Supplier<Block> DOMINION_RELIEF = register("dominion_relief", () -> new ReliefBlock(darkMarbleProps()));
    public static final Supplier<Block> PALE_STONE_RELIEF = register("pale_stone_relief", () -> new ReliefBlock(paleStoneProps()));
    public static final Supplier<Block> INSCRIBED_TABLET = register("inscribed_tablet", () -> new InscribedTabletBlock(ancientStoneProps().noOcclusion()));
    public static final Supplier<Block> DOMINION_BANNER = register("dominion_banner", () -> new TapestryBlock(bannerProps()));
    public static final Supplier<Block> CELESTIAL_BANNER = register("celestial_banner", () -> new TapestryBlock(bannerProps()));
    public static final Supplier<Block> BEDROLL = register("bedroll", () -> new BedrollBlock(bannerProps().strength(0.2f)));
    public static final Supplier<Block> PALE_BEDROLL = register("pale_bedroll", () -> new BedrollBlock(bannerProps().strength(0.2f)));
    public static final Supplier<Block> ANCIENT_METAL_BRAZIER = register(
            "ancient_metal_brazier",
            () -> new BrazierBlock(ParticleTypes.FLAME, ancientMetalProps().noOcclusion().lightLevel(state -> state.getValue(BrazierBlock.LIT) ? 15 : 0))
    );
    public static final Supplier<Block> PALE_STONE_BRAZIER = register(
            "pale_stone_brazier",
            () -> new BrazierBlock(ParticleTypes.SOUL_FIRE_FLAME, paleStoneProps().noOcclusion().lightLevel(state -> state.getValue(BrazierBlock.LIT) ? 13 : 0))
    );
    public static final Supplier<Block> VAULT_SEAL = register("vault_seal", () -> new VaultSealBlock(sealProps(ancientMetalProps())));
    public static final Supplier<Block> SEAL_GRATE = register("seal_grate", () -> new SealGrateBlock(grateProps()));
    public static final Supplier<Block> WARD_FLAME = Services.REGISTRY.registerBlock("ward_flame", () -> new WardFlameBlock(BlockBehaviour.Properties.of()
            .noCollission()
            .instabreak()
            .replaceable()
            .noLootTable()
            .lightLevel(state -> 14)
            .sound(SoundType.WOOL)
            .pushReaction(PushReaction.DESTROY)));

    public static final Supplier<Block> PLACEHOLDER_WALL = register("placeholder_wall", () -> new Block(placeholderProps()));
    public static final Supplier<Block> PLACEHOLDER_WALL_ALT = register("placeholder_wall_alt", () -> new Block(placeholderProps()));
    public static final Supplier<Block> PLACEHOLDER_FLOOR = register("placeholder_floor", () -> new Block(placeholderProps()));
    public static final Supplier<Block> PLACEHOLDER_TRIM = register("placeholder_trim", () -> new Block(placeholderProps()));
    public static final Supplier<Block> PLACEHOLDER_PILLAR = register("placeholder_pillar", () -> new RotatedPillarBlock(placeholderProps()));
    public static final Supplier<Block> PLACEHOLDER_STAIRS = register(
            "placeholder_stairs",
            () -> new VaelithStairBlock(PLACEHOLDER_WALL.get().defaultBlockState(), placeholderProps())
    );
    public static final Supplier<Block> PLACEHOLDER_SLAB = register("placeholder_slab", () -> new SlabBlock(placeholderProps()));
    public static final Supplier<Block> PLACEHOLDER_PARAPET = register("placeholder_parapet", () -> new WallBlock(placeholderProps()));
    public static final Supplier<Block> PLACEHOLDER_LIGHT = register(
            "placeholder_light",
            () -> new LampBlock(placeholderProps().lightLevel(state -> state.getValue(LampBlock.LIT) ? 12 : 0))
    );
    public static final Supplier<Block> PLACEHOLDER_ROOF = register("placeholder_roof", () -> new Block(placeholderProps()));
    public static final Supplier<Block> PLACEHOLDER_ROOF_STAIRS = register(
            "placeholder_roof_stairs",
            () -> new VaelithStairBlock(PLACEHOLDER_ROOF.get().defaultBlockState(), placeholderProps())
    );
    public static final Supplier<Block> PLACEHOLDER_ROOF_SLAB = register("placeholder_roof_slab", () -> new SlabBlock(placeholderProps()));
    public static final Supplier<Block> PLACEHOLDER_TRIM_STAIRS = register(
            "placeholder_trim_stairs",
            () -> new VaelithStairBlock(PLACEHOLDER_TRIM.get().defaultBlockState(), placeholderProps())
    );
    public static final Supplier<Block> PLACEHOLDER_TRIM_SLAB = register("placeholder_trim_slab", () -> new SlabBlock(placeholderProps()));
    public static final Supplier<Block> PLACEHOLDER_LANTERN = register(
            "placeholder_lantern",
            () -> new KingdomLanternBlock(BlockBehaviour.Properties.of()
                    .strength(1.5f, 6.0f)
                    .sound(SoundType.LANTERN)
                    .lightLevel(state -> state.getValue(LampBlock.LIT) ? 14 : 0)
                    .noOcclusion()
                    .pushReaction(PushReaction.DESTROY))
    );
    public static final Supplier<Block> PLACEHOLDER_GLASS = register(
            "placeholder_glass",
            () -> new StainedGlassBlock(DyeColor.CYAN, leadedGlassProps())
    );
    public static final Supplier<Block> PLACEHOLDER_GLASS_PANE = register(
            "placeholder_glass_pane",
            () -> new StainedGlassPaneBlock(DyeColor.CYAN, leadedGlassProps())
    );

    public static final Supplier<Block> PLACEHOLDER_DOME_GLASS = register("placeholder_dome_glass", () -> new GlassLampBlock(domeGlassProps()));

    public static final Supplier<Block> PLACEHOLDER_STATUE = register("placeholder_statue", () -> new StatueBlock(placeholderProps().noOcclusion().lightLevel(state -> state.getValue(StatueBlock.HALF) == DoubleBlockHalf.UPPER ? 7 : 0)));
    public static final Supplier<Block> PLACEHOLDER_RELIEF = register("placeholder_relief", () -> new ReliefBlock(placeholderProps()));
    public static final Supplier<Block> PLACEHOLDER_TABLET = register("placeholder_tablet", () -> new InscribedTabletBlock(placeholderProps().noOcclusion()));
    public static final Supplier<Block> PLACEHOLDER_BANNER = register("placeholder_banner", () -> new TapestryBlock(bannerProps()));
    public static final Supplier<Block> PLACEHOLDER_BRAZIER = register(
            "placeholder_brazier",
            () -> new BrazierBlock(ParticleTypes.FLAME, placeholderProps().noOcclusion().lightLevel(state -> state.getValue(BrazierBlock.LIT) ? 15 : 0))
    );
    public static final Supplier<Block> PLACEHOLDER_VAULT_SEAL = register("placeholder_vault_seal", () -> new VaultSealBlock(sealProps(placeholderProps())));
    public static final Supplier<Block> PLACEHOLDER_SEAL_GRATE = register("placeholder_seal_grate", () -> new SealGrateBlock(grateProps()));
    public static final Supplier<Block> OATH_ALTAR = register(
            "oath_altar",
            () -> new OathAltarBlock(ancientMetalProps().noOcclusion().lightLevel(state -> state.getValue(OathAltarBlock.LIT) ? 12 : 0))
    );
    public static final Supplier<Block> CELESTIAL_OATH_ALTAR = register(
            "celestial_oath_altar",
            () -> new OathAltarBlock(paleStoneProps().noOcclusion().lightLevel(state -> state.getValue(OathAltarBlock.LIT) ? 12 : 0))
    );

    private static BlockBehaviour.Properties ancientStoneBaseProps() {
        return BlockBehaviour.Properties.of().requiresCorrectToolForDrops().strength(2.5f, 6.0f).sound(SoundType.DEEPSLATE);
    }

    private static BlockBehaviour.Properties ancientStoneProps() {
        return BlockBehaviour.Properties.of().requiresCorrectToolForDrops().strength(2.5f, 6.0f).sound(SoundType.DEEPSLATE_BRICKS);
    }

    private static BlockBehaviour.Properties darkMarbleProps() {
        return BlockBehaviour.Properties.of().requiresCorrectToolForDrops().strength(3.0f, 7.0f).sound(SoundType.DEEPSLATE_TILES);
    }

    private static BlockBehaviour.Properties ancientMetalProps() {
        return BlockBehaviour.Properties.of().requiresCorrectToolForDrops().strength(3.5f, 8.0f).sound(SoundType.METAL);
    }

    private static BlockBehaviour.Properties tuffProps() {
        return BlockBehaviour.Properties.copy(Blocks.TUFF);
    }

    private static BlockBehaviour.Properties paleStoneProps() {
        return BlockBehaviour.Properties.of().requiresCorrectToolForDrops().strength(2.0f, 6.0f).sound(SoundType.STONE);
    }

    private static BlockBehaviour.Properties domeGlassProps() {
        return leadedGlassProps().lightLevel(state -> state.getValue(LampBlock.LIT) ? 8 : 0);
    }

    private static BlockBehaviour.Properties leadedGlassProps() {
        return BlockBehaviour.Properties.of()
                .strength(1.2f, 4.0f)
                .sound(SoundType.GLASS)
                .noOcclusion()
                .isValidSpawn((state, level, pos, entityType) -> false)
                .isRedstoneConductor((state, level, pos) -> false)
                .isSuffocating((state, level, pos) -> false)
                .isViewBlocking((state, level, pos) -> false);
    }

    private static BlockBehaviour.Properties bannerProps() {
        return BlockBehaviour.Properties.of()
                .strength(0.8f)
                .sound(SoundType.WOOL)
                .noCollission()
                .ignitedByLava()
                .pushReaction(PushReaction.DESTROY);
    }

    private static BlockBehaviour.Properties sealProps(BlockBehaviour.Properties base) {
        return base.explosionResistance(1200.0f).pushReaction(PushReaction.BLOCK).lightLevel(state -> state.getValue(VaultSealBlock.UNLOCKED) ? 7 : 0);
    }

    private static BlockBehaviour.Properties grateProps() {
        return BlockBehaviour.Properties.of()
                .strength(-1.0f, 3600000.0f)
                .sound(SoundType.CHAIN)
                .noOcclusion()
                .noLootTable()
                .pushReaction(PushReaction.BLOCK)
                .isValidSpawn((state, level, pos, entityType) -> false);
    }

    private static BlockBehaviour.Properties placeholderProps() {
        return BlockBehaviour.Properties.of().strength(1.5f, 6.0f).sound(SoundType.STONE);
    }

    private static <T extends Block> Supplier<T> register(String name, Supplier<T> factory) {
        Supplier<T> block = Services.REGISTRY.registerBlock(name, factory);
        Supplier<Item> item = Services.REGISTRY.registerItem(name, () -> new BlockItem(block.get(), new Item.Properties()));
        BLOCK_ITEMS.add(item);
        return block;
    }

    public static List<Supplier<? extends Item>> allItems() {
        return Collections.unmodifiableList(BLOCK_ITEMS);
    }

    public static void init() {
    }
}
