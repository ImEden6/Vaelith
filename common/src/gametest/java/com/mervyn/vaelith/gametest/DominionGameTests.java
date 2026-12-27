package com.mervyn.vaelith.gametest;

import com.mervyn.vaelith.Constants;
import com.mervyn.vaelith.block.InscribedTabletBlock;
import com.mervyn.vaelith.block.StatueBlock;
import com.mervyn.vaelith.registry.VaelithBlocks;
import com.mervyn.vaelith.registry.VaelithItems;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestGenerator;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.WrittenBookItem;
import net.minecraft.world.item.armortrim.ArmorTrim;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

import static com.mervyn.vaelith.gametest.GameTestKit.FLOOR;
import static com.mervyn.vaelith.gametest.GameTestKit.PALACE;
import static com.mervyn.vaelith.gametest.GameTestKit.place;
import static com.mervyn.vaelith.gametest.GameTestKit.test;

public class DominionGameTests {

    private static final List<String> BOOKS = List.of("lamp_oath", "last_entry", "ledger");
    private static final double BEHIND_A_WINDOW = 3.5;

    @GameTestGenerator
    public static Collection<TestFunction> tests() {
        List<TestFunction> tests = new ArrayList<>();
        tests.add(test("honour_guard_spawns", Constants.MOD_ID + ":" + PALACE, 400, DominionGameTests::honourGuardSpawns));
        tests.add(test("treasury_holds_trim", Constants.MOD_ID + ":" + PALACE, 20, DominionGameTests::treasuryHoldsTrim));
        tests.add(test("palace_windows_have_lamps", Constants.MOD_ID + ":" + PALACE, 20, DominionGameTests::windowsHaveLamps));
        tests.add(test("trim_applies_at_smithing_table", FLOOR, 20, helper -> trimApplies(helper, VaelithItems.DOMINION_ARMOR_TRIM_SMITHING_TEMPLATE.get(), "dominion")));
        tests.add(test("trim_template_copies", FLOOR, 20, helper -> trimCopies(helper, VaelithItems.DOMINION_ARMOR_TRIM_SMITHING_TEMPLATE.get(), VaelithBlocks.ANCIENT_STONE_BRICKS.get())));
        tests.add(test("celestial_trim_applies_at_smithing_table", FLOOR, 20, helper -> trimApplies(helper, VaelithItems.CELESTIAL_ARMOR_TRIM_SMITHING_TEMPLATE.get(), "celestial")));
        tests.add(test("celestial_trim_template_copies", FLOOR, 20, helper -> trimCopies(helper, VaelithItems.CELESTIAL_ARMOR_TRIM_SMITHING_TEMPLATE.get(), VaelithBlocks.PALE_STONE_BRICKS.get())));
        tests.add(test("celestial_blocks_can_be_made", FLOOR, 20, DominionGameTests::celestialBlocksCanBeMade));
        tests.add(test("books_have_pages", FLOOR, 20, DominionGameTests::booksHavePages));
        tests.add(test("tablet_needs_a_wall", FLOOR, 20, DominionGameTests::tabletNeedsWall));
        tests.add(test("statue_halves_stay_paired", FLOOR, 20, DominionGameTests::statueHalvesPaired));
        tests.add(test("statue_breaks_whole_by_hand", FLOOR, 20, helper -> statueBreaksWhole(helper, false)));
        tests.add(test("statue_breaks_whole_in_creative", FLOOR, 20, helper -> statueBreaksWhole(helper, true)));
        return tests;
    }

    private static void honourGuardSpawns(GameTestHelper helper) {
        place(helper, PALACE, "dominion");
        List<BlockPos> spawners = new ArrayList<>();
        helper.forEveryBlockInStructure(pos -> {
            if (helper.getBlockState(pos).is(Blocks.SPAWNER)) {
                spawners.add(pos.immutable());
            }
        });
        helper.assertTrue(spawners.size() == 2, "palace has " + spawners.size() + " spawners, wanted 2 honour guards");
        ServerPlayer player = GameTestKit.mockPlayer(helper);
        Vec3 stand = helper.absoluteVec(new Vec3(17.5, 2, 12.5));
        player.moveTo(stand.x, stand.y, stand.z);
        helper.startSequence()
                .thenWaitUntil(() -> {
                    long guards = GameTestKit.entities(helper, EntityType.SKELETON).stream()
                            .filter(s -> s.getItemBySlot(EquipmentSlot.CHEST).is(Items.IRON_CHESTPLATE))
                            .count();
                    if (guards < 2) {
                        throw new GameTestAssertException("only " + guards + " armoured skeletons so far");
                    }
                })
                .thenExecute(() -> helper.getLevel().getServer().getPlayerList().remove(player))
                .thenSucceed();
    }

    private static void treasuryHoldsTrim(GameTestHelper helper) {
        place(helper, PALACE, "dominion");
        ResourceLocation key = new ResourceLocation(Constants.MOD_ID, "chests/palace_treasury");
        List<BlockPos> chests = new ArrayList<>();
        helper.forEveryBlockInStructure(pos -> {
            if (helper.getLevel().getBlockEntity(helper.absolutePos(pos)) instanceof RandomizableContainerBlockEntity chest && key.toString().equals(GameTestKit.lootTable(chest))) {
                chests.add(pos.immutable());
            }
        });
        helper.assertTrue(chests.size() == 1, "palace has " + chests.size() + " palace_treasury chests");
        LootTable table = helper.getLevel().getServer().getLootData().getLootTable(key);
        LootParams params = new LootParams.Builder(helper.getLevel())
                .withParameter(LootContextParams.ORIGIN, helper.absoluteVec(Vec3.atCenterOf(chests.get(0))))
                .create(LootContextParamSets.CHEST);
        for (long seed = 0; seed < 64; seed++) {
            boolean found = table.getRandomItems(params, seed).stream().anyMatch(s -> s.is(VaelithItems.DOMINION_ARMOR_TRIM_SMITHING_TEMPLATE.get()));
            helper.assertTrue(found, "treasury roll " + seed + " had no trim template");
        }
        helper.succeed();
    }

    private static void windowsHaveLamps(GameTestHelper helper) {
        place(helper, PALACE, "dominion");
        List<BlockPos> panes = new ArrayList<>();
        List<BlockPos> lights = new ArrayList<>();
        helper.forEveryBlockInStructure(pos -> {
            BlockState state = helper.getBlockState(pos);
            if (state.is(VaelithBlocks.AMBER_LEADED_GLASS_PANE.get())) {
                panes.add(pos.immutable());
            } else if (state.getLightEmission() > 0) {
                lights.add(pos.immutable());
            }
        });
        helper.assertTrue(panes.size() > 100, "only " + panes.size() + " panes");
        panes.forEach(pane -> helper.assertTrue(lights.stream().anyMatch(light -> light.closerThan(pane, BEHIND_A_WINDOW)), "no light by the window at " + pane.toShortString()));
        helper.succeed();
    }

    private static void trimApplies(GameTestHelper helper, Item template, String pattern) {
        ServerLevel level = helper.getLevel();
        SimpleContainer input = new SimpleContainer(
                new ItemStack(template), new ItemStack(Items.IRON_CHESTPLATE), new ItemStack(Items.GOLD_INGOT));
        ItemStack out = level.getRecipeManager().getRecipeFor(RecipeType.SMITHING, input, level)
                .orElseThrow(() -> new GameTestAssertException("no smithing recipe for the " + pattern + " trim"))
                .assemble(input, level.registryAccess());
        ArmorTrim trim = ArmorTrim.getTrim(level.registryAccess(), out).orElse(null);
        helper.assertTrue(trim != null && trim.pattern().is(new ResourceLocation(Constants.MOD_ID, pattern)),
                "chestplate came out with trim " + trim);
        helper.succeed();
    }

    private static void trimCopies(GameTestHelper helper, Item template, Block brick) {
        ServerLevel level = helper.getLevel();
        ItemStack d = new ItemStack(Items.DIAMOND);
        ItemStack t = new ItemStack(template);
        ItemStack c = new ItemStack(brick);
        CraftingContainer input = table(List.of(d, t, d, d, c, d, d, d, d));
        ItemStack out = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, level)
                .orElseThrow(() -> new GameTestAssertException("no copy recipe for " + template))
                .assemble(input, level.registryAccess());
        helper.assertTrue(out.is(t.getItem()) && out.getCount() == 2, "copy recipe gave " + out);
        helper.succeed();
    }

    private static CraftingContainer table(List<ItemStack> grid) {
        return new TransientCraftingContainer(null, 3, 3, NonNullList.of(ItemStack.EMPTY, grid.toArray(ItemStack[]::new)));
    }

    private static void celestialBlocksCanBeMade(GameTestHelper helper) {
        ItemStack tiles = new ItemStack(VaelithBlocks.PALE_STONE_TILES.get());
        ItemStack pane = new ItemStack(VaelithBlocks.CELESTIAL_LEADED_GLASS_PANE.get());
        ItemStack stone = new ItemStack(Items.COBBLED_DEEPSLATE);
        crafts(helper, List.of(tiles, tiles, tiles, tiles, new ItemStack(VaelithBlocks.CELESTIAL_LEADED_GLASS.get()), tiles, tiles, tiles, tiles), VaelithBlocks.CELESTIAL_BLUE_TILES.get(), 8);
        crafts(helper, List.of(pane, pane, pane, pane, new ItemStack(Items.GOLD_NUGGET), pane, pane, pane, pane), VaelithBlocks.CELESTIAL_WARM_GLASS_PANE.get(), 8);
        crafts(helper, List.of(ItemStack.EMPTY, stone, ItemStack.EMPTY, stone, new ItemStack(VaelithBlocks.PALE_STONE_LAMP.get()), stone, ItemStack.EMPTY, stone, ItemStack.EMPTY), VaelithBlocks.CELESTIAL_LAKE_STAR.get(), 1);
        helper.succeed();
    }

    private static void crafts(GameTestHelper helper, List<ItemStack> grid, Block wanted, int count) {
        ServerLevel level = helper.getLevel();
        CraftingContainer input = table(grid);
        ItemStack out = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, level)
                .orElseThrow(() -> new GameTestAssertException("no recipe for " + wanted))
                .assemble(input, level.registryAccess());
        helper.assertTrue(out.is(wanted.asItem()) && out.getCount() == count, wanted + " recipe gave " + out);
        BlockState state = wanted.defaultBlockState();
        List<ItemStack> drops = Block.getDrops(state, level, helper.absolutePos(BlockPos.ZERO), null, null, new ItemStack(Items.IRON_PICKAXE));
        helper.assertTrue(drops.size() == 1 && drops.get(0).is(wanted.asItem()) && state.is(BlockTags.MINEABLE_WITH_PICKAXE), wanted + " mined with a pickaxe gave " + drops);
    }

    private static void booksHavePages(GameTestHelper helper) {
        LootParams params = new LootParams.Builder(helper.getLevel())
                .withParameter(LootContextParams.ORIGIN, helper.absoluteVec(Vec3.ZERO))
                .create(LootContextParamSets.CHEST);
        for (String book : BOOKS) {
            ResourceLocation key = new ResourceLocation(Constants.MOD_ID, "books/" + book);
            List<ItemStack> items = helper.getLevel().getServer().getLootData().getLootTable(key).getRandomItems(params, 0L);
            helper.assertTrue(items.size() == 1 && items.get(0).is(Items.WRITTEN_BOOK), book + " rolled " + items);
            CompoundTag content = items.get(0).getTag();
            helper.assertTrue(content != null && !content.getList(WrittenBookItem.TAG_PAGES, Tag.TAG_STRING).isEmpty() && !content.getString(WrittenBookItem.TAG_TITLE).isBlank(), book + " has no pages or title");
        }
        helper.succeed();
    }

    private static void tabletNeedsWall(GameTestHelper helper) {
        BlockPos wall = new BlockPos(3, 2, 4);
        BlockPos tablet = new BlockPos(3, 2, 3);
        helper.setBlock(wall, VaelithBlocks.ANCIENT_STONE_BRICKS.get());
        BlockState state = VaelithBlocks.INSCRIBED_TABLET.get().defaultBlockState()
                .setValue(HorizontalDirectionalBlock.FACING, Direction.NORTH)
                .setValue(InscribedTabletBlock.INSCRIPTION, 3);
        helper.assertTrue(state.canSurvive(helper.getLevel(), helper.absolutePos(tablet)), "tablet can't hang on a brick wall");
        helper.setBlock(tablet, state);
        helper.assertTrue(!state.canSurvive(helper.getLevel(), helper.absolutePos(new BlockPos(5, 2, 3))), "tablet survives with air behind it");
        helper.setBlock(wall, Blocks.AIR);
        helper.assertBlockNotPresent(VaelithBlocks.INSCRIBED_TABLET.get(), tablet);
        helper.succeed();
    }

    private static void statueHalvesPaired(GameTestHelper helper) {
        List<Block> statues = List.of(VaelithBlocks.ANCIENT_STONE_STATUE.get(), VaelithBlocks.PALE_STONE_STATUE.get());
        for (int i = 0; i < statues.size(); i++) {
            Block statue = statues.get(i);
            BlockPos lower = new BlockPos(2 + i * 3, 2, 2);
            BlockState state = statue.defaultBlockState();
            helper.setBlock(lower, state);
            statue.setPlacedBy(helper.getLevel(), helper.absolutePos(lower), state, null, ItemStack.EMPTY);
            BlockState upper = helper.getBlockState(lower.above());
            helper.assertTrue(upper.is(statue) && upper.getValue(StatueBlock.HALF) == DoubleBlockHalf.UPPER, "no upper half on " + statue);
            helper.assertTrue(upper.getLightEmission() == 7, statue + " upper half gives light " + upper.getLightEmission());
            helper.destroyBlock(lower.above());
            helper.assertBlockNotPresent(statue, lower);
        }
        helper.succeed();
    }

    private static void statueBreaksWhole(GameTestHelper helper, boolean creative) {
        ServerLevel level = helper.getLevel();
        ServerPlayer player = creative
                ? GameTestKit.mockPlayer(helper)
                : new ServerPlayer(level.getServer(), level, new GameProfile(UUID.randomUUID(), "statue-breaker"));
        if (creative) {
            player.setGameMode(GameType.CREATIVE);
        } else {
            new ServerGamePacketListenerImpl(level.getServer(), GameTestKit.connection(), player);
        }
        List<Block> statues = List.of(VaelithBlocks.ANCIENT_STONE_STATUE.get(), VaelithBlocks.PALE_STONE_STATUE.get(), VaelithBlocks.PLACEHOLDER_STATUE.get());
        for (int i = 0; i < statues.size(); i++) {
            for (int broken = 0; broken < 2; broken++) {
                Block statue = statues.get(i);
                BlockPos lower = new BlockPos(1 + i * 2, 2, 1 + broken * 3);
                BlockPos floor = helper.absolutePos(lower.below());
                player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(statue));
                new ItemStack(statue).useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(floor), Direction.UP, floor, false)));
                helper.assertBlockPresent(statue, lower);
                helper.assertBlockPresent(statue, lower.above());
                BlockPos hit = broken == 0 ? lower : lower.above();
                player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                player.gameMode.destroyBlock(helper.absolutePos(hit));
                helper.assertBlockNotPresent(statue, lower);
                helper.assertBlockNotPresent(statue, lower.above());
            }
        }
        if (creative) {
            level.getServer().getPlayerList().remove(player);
        }
        helper.succeed();
    }
}
