package com.mervyn.vaelith.gametest;

import net.minecraft.world.level.GameType;
import java.util.UUID;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.InteractionHand;
import net.minecraft.server.level.ClientInformation;
import com.mojang.authlib.GameProfile;
import com.mervyn.vaelith.Constants;
import com.mervyn.vaelith.block.InscribedTabletBlock;
import com.mervyn.vaelith.block.StatueBlock;
import com.mervyn.vaelith.registry.VaelithBlocks;
import com.mervyn.vaelith.registry.VaelithItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestGenerator;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.armortrim.ArmorTrim;
import net.minecraft.world.item.component.WrittenBookContent;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SmithingRecipeInput;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorList;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.function.Consumer;

public class VaelithGameTests {

    private static final String FLOOR = "vaelith:gametest/floor";
    private static final String PALACE = "kingdom/palace";
    private static final BlockPos TREASURY_CHEST = new BlockPos(17, 2, 4);
    private static final List<BlockPos> GUARD_SPAWNERS = List.of(new BlockPos(7, 2, 14), new BlockPos(27, 2, 14));
    private static final List<String> PALETTES = List.of("dominion", "celestial");
    private static final List<String> TEMPLATES = List.of(
            "catacomb/corridor_corner", "catacomb/corridor_straight", "catacomb/hub_rotunda", "catacomb/junction_cross",
            "catacomb/junction_t", "catacomb/room_ossuary", "catacomb/room_reliquary", "catacomb/room_treasury",
            "catacomb/term_alcove", "catacomb/term_collapsed", "crypt/tier1_burial_chamber", "kingdom/archive",
            "kingdom/dwelling_row", "kingdom/dwelling_tower", "kingdom/landmark_citadel", "kingdom/mausoleum",
            "kingdom/palace", "kingdom/sanctuary", "kingdom/scriptorium", "outpost/tier1_subterranean_outpost",
            "shrine/tier1_shrine", "vault/tier1_sealed_vault"
    );
    private static final List<String> BOOKS = List.of("lamp_oath", "last_entry", "ledger");

    @GameTestGenerator
    public static Collection<TestFunction> tests() {
        List<TestFunction> tests = new ArrayList<>();
        for (String template : TEMPLATES) {
            for (String palette : PALETTES) {
                tests.add(test("palette_" + palette + "_" + template.replace('/', '_'), Constants.MOD_ID + ":" + template, 20,
                        helper -> noPlaceholdersLeft(helper, template, palette)));
            }
        }
        tests.add(test("honour_guard_spawns", Constants.MOD_ID + ":" + PALACE, 400, VaelithGameTests::honourGuardSpawns));
        tests.add(test("treasury_holds_trim", Constants.MOD_ID + ":" + PALACE, 20, VaelithGameTests::treasuryHoldsTrim));
        tests.add(test("trim_applies_at_smithing_table", FLOOR, 20, VaelithGameTests::trimApplies));
        tests.add(test("trim_template_copies", FLOOR, 20, VaelithGameTests::trimCopies));
        tests.add(test("books_have_pages", FLOOR, 20, VaelithGameTests::booksHavePages));
        tests.add(test("tablet_needs_a_wall", FLOOR, 20, VaelithGameTests::tabletNeedsWall));
        tests.add(test("statue_halves_stay_paired", FLOOR, 20, VaelithGameTests::statueHalvesPaired));
        tests.add(test("statue_breaks_whole_by_hand", FLOOR, 20, helper -> statueBreaksWhole(helper, false)));
        tests.add(test("statue_breaks_whole_in_creative", FLOOR, 20, helper -> statueBreaksWhole(helper, true)));
        return tests;
    }

    private static TestFunction test(String name, String structure, int ticks, Consumer<GameTestHelper> body) {
        return new TestFunction("vaelith", "vaelith." + name, structure, ticks, 0, true, body);
    }

    private static void place(GameTestHelper helper, String template, String palette) {
        ServerLevel level = helper.getLevel();
        StructureTemplate structure = level.getStructureManager().getOrCreate(ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, template));
        StructureProcessorList processors = level.registryAccess().registryOrThrow(Registries.PROCESSOR_LIST)
                .getOrThrow(ResourceKey.create(Registries.PROCESSOR_LIST, ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "palette/" + palette)));
        StructurePlaceSettings settings = new StructurePlaceSettings();
        processors.list().forEach(settings::addProcessor);
        BlockPos origin = BlockPos.containing(helper.getBounds().minX, helper.getBounds().minY, helper.getBounds().minZ);
        structure.placeInWorld(level, origin, origin, settings, level.getRandom(), Block.UPDATE_CLIENTS);
    }

    private static void noPlaceholdersLeft(GameTestHelper helper, String template, String palette) {
        place(helper, template, palette);
        List<String> left = new ArrayList<>();
        helper.forEveryBlockInStructure(pos -> {
            ResourceLocation id = BuiltInRegistries.BLOCK.getKey(helper.getBlockState(pos).getBlock());
            if (id.getNamespace().equals(Constants.MOD_ID) && id.getPath().startsWith("placeholder_")) {
                left.add(id.getPath() + " at " + helper.relativePos(pos).toShortString());
            }
        });
        helper.assertTrue(left.isEmpty(), palette + " left " + left.size() + " placeholders in " + template + ": " + left.stream().limit(5).toList());
        helper.succeed();
    }

    private static void honourGuardSpawns(GameTestHelper helper) {
        place(helper, PALACE, "dominion");
        for (BlockPos spawner : GUARD_SPAWNERS) {
            helper.assertBlockPresent(Blocks.SPAWNER, spawner);
        }
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        Vec3 stand = helper.absoluteVec(new Vec3(17.5, 2, 12.5));
        player.moveTo(stand.x, stand.y, stand.z);
        helper.startSequence()
                .thenWaitUntil(() -> {
                    long guards = helper.getEntities(EntityType.SKELETON).stream()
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
        ResourceKey<LootTable> key = ResourceKey.create(Registries.LOOT_TABLE, ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "chests/palace_treasury"));
        if (!(helper.getBlockEntity(TREASURY_CHEST) instanceof RandomizableContainer chest) || !key.equals(chest.getLootTable())) {
            throw new GameTestAssertException("no palace_treasury chest at " + TREASURY_CHEST.toShortString());
        }
        LootTable table = helper.getLevel().getServer().reloadableRegistries().getLootTable(key);
        LootParams params = new LootParams.Builder(helper.getLevel())
                .withParameter(LootContextParams.ORIGIN, helper.absoluteVec(Vec3.atCenterOf(TREASURY_CHEST)))
                .create(LootContextParamSets.CHEST);
        for (long seed = 0; seed < 64; seed++) {
            boolean found = table.getRandomItems(params, seed).stream().anyMatch(s -> s.is(VaelithItems.DOMINION_ARMOR_TRIM_SMITHING_TEMPLATE.get()));
            helper.assertTrue(found, "treasury roll " + seed + " had no trim template");
        }
        helper.succeed();
    }

    private static void trimApplies(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        SmithingRecipeInput input = new SmithingRecipeInput(
                new ItemStack(VaelithItems.DOMINION_ARMOR_TRIM_SMITHING_TEMPLATE.get()), new ItemStack(Items.IRON_CHESTPLATE), new ItemStack(Items.GOLD_INGOT));
        ItemStack out = level.getRecipeManager().getRecipeFor(RecipeType.SMITHING, input, level)
                .orElseThrow(() -> new GameTestAssertException("no smithing recipe for the dominion trim"))
                .value().assemble(input, level.registryAccess());
        ArmorTrim trim = out.get(DataComponents.TRIM);
        helper.assertTrue(trim != null && trim.pattern().is(ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "dominion")),
                "chestplate came out with trim " + trim);
        helper.succeed();
    }

    private static void trimCopies(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ItemStack d = new ItemStack(Items.DIAMOND);
        ItemStack t = new ItemStack(VaelithItems.DOMINION_ARMOR_TRIM_SMITHING_TEMPLATE.get());
        ItemStack c = new ItemStack(VaelithBlocks.ANCIENT_STONE_BRICKS.get());
        CraftingInput input = CraftingInput.of(3, 3, List.of(d, t, d, d, c, d, d, d, d));
        ItemStack out = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, level)
                .orElseThrow(() -> new GameTestAssertException("no copy recipe for the dominion trim"))
                .value().assemble(input, level.registryAccess());
        helper.assertTrue(out.is(t.getItem()) && out.getCount() == 2, "copy recipe gave " + out);
        helper.succeed();
    }

    private static void booksHavePages(GameTestHelper helper) {
        LootParams params = new LootParams.Builder(helper.getLevel())
                .withParameter(LootContextParams.ORIGIN, helper.absoluteVec(Vec3.ZERO))
                .create(LootContextParamSets.CHEST);
        for (String book : BOOKS) {
            ResourceKey<LootTable> key = ResourceKey.create(Registries.LOOT_TABLE, ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "books/" + book));
            List<ItemStack> items = helper.getLevel().getServer().reloadableRegistries().getLootTable(key).getRandomItems(params, 0L);
            helper.assertTrue(items.size() == 1 && items.get(0).is(Items.WRITTEN_BOOK), book + " rolled " + items);
            WrittenBookContent content = items.get(0).get(DataComponents.WRITTEN_BOOK_CONTENT);
            helper.assertTrue(content != null && !content.pages().isEmpty() && !content.title().raw().isBlank(), book + " has no pages or title");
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
                ? helper.makeMockServerPlayerInLevel()
                : new ServerPlayer(level.getServer(), level, new GameProfile(UUID.randomUUID(), "statue-breaker"), ClientInformation.createDefault());
        if (creative) {
            player.setGameMode(GameType.CREATIVE);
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
