package com.mervyn.vaelith.gametest;

import com.mervyn.vaelith.Constants;
import com.mervyn.vaelith.block.BrazierBlock;
import com.mervyn.vaelith.block.InscribedTabletBlock;
import com.mervyn.vaelith.block.SealGrateBlock;
import com.mervyn.vaelith.block.StatueBlock;
import com.mervyn.vaelith.block.VaultSealBlock;
import com.mervyn.vaelith.entity.BronzeSentinel;
import com.mervyn.vaelith.item.DepthAstrolabeItem;
import com.mervyn.vaelith.item.DominionHalberdItem;
import com.mervyn.vaelith.item.WardensLanternItem;
import com.mervyn.vaelith.registry.VaelithBlocks;
import com.mervyn.vaelith.registry.VaelithCreativeTabs;
import com.mervyn.vaelith.registry.VaelithEntities;
import com.mervyn.vaelith.registry.VaelithItems;
import com.mervyn.vaelith.worldgen.kingdom.RoadStyle;
import com.mervyn.vaelith.worldgen.kingdom.KingdomRoadPiece;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout;
import com.mervyn.vaelith.worldgen.UniquePlacement;
import com.mervyn.vaelith.worldgen.SpreadPlacement;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestGenerator;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.armortrim.ArmorTrim;
import net.minecraft.world.item.component.WrittenBookContent;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SmithingRecipeInput;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.tags.TagKey;
import net.minecraft.core.HolderSet;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorList;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

public class VaelithGameTests {

    private static final String FLOOR = "vaelith:gametest/floor";
    private static final String PALACE = "kingdom/palace";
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
    private static final List<Encounter> ENCOUNTERS = List.of(
            new Encounter("crypt/tier1_burial_chamber", 1, null, 0, 0, 0),
            new Encounter("outpost/tier1_subterranean_outpost", 1, null, 0, 0, 0),
            new Encounter("vault/tier1_sealed_vault", 1, VaultSealBlock.Mode.OATH, 9, 2, 0),
            new Encounter("catacomb/hub_rotunda", 1, null, 0, 0, 0),
            new Encounter("catacomb/room_treasury", 1, null, 0, 0, 1),
            new Encounter("kingdom/sanctuary", 0, VaultSealBlock.Mode.OATH, 6, 4, 0),
            new Encounter("kingdom/palace", 2, VaultSealBlock.Mode.KEY, 3, 0, 1)
    );

    private static final List<Guard> GUARDS = List.of(
            new Guard("crypt/tier1_burial_chamber", new BlockPos(9, 1, 12), EntityType.SKELETON),
            new Guard("outpost/tier1_subterranean_outpost", new BlockPos(14, 1, 9), EntityType.SKELETON),
            new Guard("vault/tier1_sealed_vault", new BlockPos(9, 1, 11), EntityType.ZOMBIE),
            new Guard("catacomb/hub_rotunda", new BlockPos(7, 1, 10), EntityType.SKELETON),
            new Guard("catacomb/room_treasury", new BlockPos(5, 1, 3), EntityType.SKELETON)
    );

    private record Guard(String template, BlockPos spawner, EntityType<? extends Mob> mob) {
    }

    private record Encounter(String template, int spawners, VaultSealBlock.Mode seal, int grates, int coldBraziers, int sentinels) {
    }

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
        tests.add(test("brazier_lights_and_douses", FLOOR, 20, VaelithGameTests::brazierLightsAndDouses));
        tests.add(test("palettes_keep_seal_states", FLOOR, 20, VaelithGameTests::palettesKeepSealStates));
        tests.add(test("key_seal_opens_with_key", FLOOR, 20, VaelithGameTests::keySealOpens));
        tests.add(test("oath_seal_opens_when_lamps_lit", FLOOR, 20, VaelithGameTests::oathSealOpens));
        tests.add(test("grate_holds_until_unsealed", FLOOR, 20, VaelithGameTests::grateHolds));
        tests.add(test("grate_clear_stops_at_limit", FLOOR, 20, VaelithGameTests::grateClearStopsAtLimit));
        tests.add(test("sentinel_stats", FLOOR, 20, VaelithGameTests::sentinelStats));
        tests.add(test("sentinel_always_drops_key", FLOOR, 20, VaelithGameTests::sentinelDropsKey));
        tests.add(test("sentinel_slams_below_half", FLOOR, 200, VaelithGameTests::sentinelSlams));
        tests.add(test("sentinel_waits_when_placed_by_structure", FLOOR, 20, VaelithGameTests::sentinelPersists));
        tests.add(test("lantern_lights_and_wards", FLOOR, 20, VaelithGameTests::lanternLights));
        tests.add(test("lantern_pushes_back_darkness", FLOOR, 20, VaelithGameTests::lanternClearsDarkness));
        tests.add(test("astrolabe_needs_fuel_and_knows_sites", FLOOR, 20, VaelithGameTests::astrolabeBasics));
        tests.add(test("fuel_and_repair_come_from_tags", FLOOR, 20, VaelithGameTests::itemTags));
        tests.add(test("halberd_reaches_further", FLOOR, 20, VaelithGameTests::halberdBasics));
        tests.add(test("halberd_burns_only_on_charged_crit", FLOOR, 20, VaelithGameTests::halberdCritNeedsCharge));
        for (Encounter encounter : ENCOUNTERS) {
            tests.add(test("encounter_" + encounter.template().replace('/', '_'), Constants.MOD_ID + ":" + encounter.template(), 20,
                    helper -> encounterWired(helper, encounter)));
        }
        for (Guard guard : GUARDS) {
            tests.add(test("guard_spawns_" + guard.template().replace('/', '_'), Constants.MOD_ID + ":" + guard.template(), 400,
                    helper -> guardSpawns(helper, guard)));
        }
        tests.add(test("vault_opens_when_braziers_lit", Constants.MOD_ID + ":vault/tier1_sealed_vault", 20, helper -> oathOpensInPlace(helper,
                "vault/tier1_sealed_vault", new BlockPos(7, 3, 14), List.of(new BlockPos(7, 2, 16), new BlockPos(11, 2, 16)))));
        tests.add(test("sanctuary_opens_when_braziers_lit", Constants.MOD_ID + ":kingdom/sanctuary", 20, helper -> oathOpensInPlace(helper,
                "kingdom/sanctuary", new BlockPos(13, 4, 4), List.of(new BlockPos(10, 2, 6), new BlockPos(16, 2, 6), new BlockPos(10, 2, 8), new BlockPos(16, 2, 8)))));
        tests.add(test("palace_treasury_opens_with_key", Constants.MOD_ID + ":" + PALACE, 20, VaelithGameTests::palaceOpensWithKey));
        tests.add(test("loot_guarantees", FLOOR, 20, VaelithGameTests::lootGuarantees));
        tests.add(test("road_style_comes_from_data", FLOOR, 20, VaelithGameTests::roadStyleFromData));
        tests.add(test("road_junctions_read_as_one", FLOOR, 20, VaelithGameTests::roadJunctions));
        tests.add(test("one_kingdom_per_type", FLOOR, 20, VaelithGameTests::oneKingdomPerType));
        tests.add(test("creative_tab_hides_placeholders", FLOOR, 20, VaelithGameTests::creativeTabHidesPlaceholders));
        tests.add(test("loot_odds", FLOOR, 20, VaelithGameTests::lootOdds));
        return tests;
    }

    private static ServerPlayer survivor(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        return new ServerPlayer(level.getServer(), level, new GameProfile(UUID.randomUUID(), "vault-breaker"), ClientInformation.createDefault());
    }

    private static ServerPlayer listener(GameTestHelper helper) {
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setGameMode(GameType.SURVIVAL);
        return player;
    }

    private static BlockHitResult hit(GameTestHelper helper, BlockPos pos) {
        BlockPos abs = helper.absolutePos(pos);
        return new BlockHitResult(Vec3.atCenterOf(abs), Direction.UP, abs, false);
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
                left.add(id.getPath() + " at " + pos.toShortString());
            }
        });
        helper.assertTrue(left.isEmpty(), palette + " left " + left.size() + " placeholders in " + template + ": " + left.stream().limit(5).toList());
        helper.succeed();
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
        List<BlockPos> chests = new ArrayList<>();
        helper.forEveryBlockInStructure(pos -> {
            if (helper.getLevel().getBlockEntity(helper.absolutePos(pos)) instanceof RandomizableContainer chest && key.equals(chest.getLootTable())) {
                chests.add(pos.immutable());
            }
        });
        helper.assertTrue(chests.size() == 1, "palace has " + chests.size() + " palace_treasury chests");
        LootTable table = helper.getLevel().getServer().reloadableRegistries().getLootTable(key);
        LootParams params = new LootParams.Builder(helper.getLevel())
                .withParameter(LootContextParams.ORIGIN, helper.absoluteVec(Vec3.atCenterOf(chests.get(0))))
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

    private static void brazierLightsAndDouses(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ServerPlayer player = survivor(helper);
        BlockPos pos = new BlockPos(3, 2, 3);
        helper.setBlock(pos, VaelithBlocks.ANCIENT_METAL_BRAZIER.get());
        helper.assertBlockProperty(pos, BrazierBlock.LIT, true);
        helper.assertTrue(helper.getBlockState(pos).getLightEmission() == 15, "lit brazier gives light " + helper.getBlockState(pos).getLightEmission());
        ItemStack shovel = new ItemStack(Items.IRON_SHOVEL);
        player.setItemInHand(InteractionHand.MAIN_HAND, shovel);
        helper.getBlockState(pos).useItemOn(shovel, level, player, InteractionHand.MAIN_HAND, hit(helper, pos));
        helper.assertBlockProperty(pos, BrazierBlock.LIT, false);
        helper.assertTrue(helper.getBlockState(pos).getLightEmission() == 0, "cold brazier gives light " + helper.getBlockState(pos).getLightEmission());
        ItemStack flint = new ItemStack(Items.FLINT_AND_STEEL);
        player.setItemInHand(InteractionHand.MAIN_HAND, flint);
        helper.getBlockState(pos).useItemOn(flint, level, player, InteractionHand.MAIN_HAND, hit(helper, pos));
        helper.assertBlockProperty(pos, BrazierBlock.LIT, true);
        helper.assertTrue(flint.getDamageValue() == 1, "flint and steel took " + flint.getDamageValue() + " damage");
        helper.succeed();
    }

    private static void palettesKeepSealStates(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockState brazier = VaelithBlocks.PLACEHOLDER_BRAZIER.get().defaultBlockState().setValue(BrazierBlock.LIT, false);
        BlockState seal = VaelithBlocks.PLACEHOLDER_VAULT_SEAL.get().defaultBlockState()
                .setValue(VaultSealBlock.FACING, Direction.EAST).setValue(VaultSealBlock.MODE, VaultSealBlock.Mode.OATH);
        BlockState grate = VaelithBlocks.PLACEHOLDER_SEAL_GRATE.get().defaultBlockState().setValue(SealGrateBlock.AXIS, Direction.Axis.Z);
        helper.setBlock(new BlockPos(1, 2, 1), brazier);
        helper.setBlock(new BlockPos(2, 2, 1), seal);
        helper.setBlock(new BlockPos(3, 2, 1), grate);
        StructureTemplate template = new StructureTemplate();
        template.fillFromWorld(level, helper.absolutePos(new BlockPos(1, 2, 1)), new Vec3i(3, 1, 1), false, null);
        List<Block> braziers = List.of(VaelithBlocks.ANCIENT_METAL_BRAZIER.get(), VaelithBlocks.PALE_STONE_BRAZIER.get());
        for (int i = 0; i < PALETTES.size(); i++) {
            StructureProcessorList processors = level.registryAccess().registryOrThrow(Registries.PROCESSOR_LIST)
                    .getOrThrow(ResourceKey.create(Registries.PROCESSOR_LIST, ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "palette/" + PALETTES.get(i))));
            StructurePlaceSettings settings = new StructurePlaceSettings();
            processors.list().forEach(settings::addProcessor);
            BlockPos at = new BlockPos(1, 2, 3 + i * 2);
            template.placeInWorld(level, helper.absolutePos(at), helper.absolutePos(at), settings, level.getRandom(), Block.UPDATE_CLIENTS);
            String palette = PALETTES.get(i);
            helper.assertTrue(helper.getBlockState(at).is(braziers.get(i)) && !helper.getBlockState(at).getValue(BrazierBlock.LIT),
                    palette + " brazier came out " + helper.getBlockState(at));
            BlockState placedSeal = helper.getBlockState(at.east());
            helper.assertTrue(placedSeal.is(VaelithBlocks.VAULT_SEAL.get()) && placedSeal.getValue(VaultSealBlock.MODE) == VaultSealBlock.Mode.OATH
                    && placedSeal.getValue(VaultSealBlock.FACING) == Direction.EAST && !placedSeal.getValue(VaultSealBlock.UNLOCKED),
                    palette + " seal came out " + placedSeal);
            BlockState placedGrate = helper.getBlockState(at.east(2));
            helper.assertTrue(placedGrate.is(VaelithBlocks.SEAL_GRATE.get()) && placedGrate.getValue(SealGrateBlock.AXIS) == Direction.Axis.Z,
                    palette + " grate came out " + placedGrate);
        }
        helper.succeed();
    }

    private static void keySealOpens(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ServerPlayer player = listener(helper);
        BlockPos seal = new BlockPos(1, 2, 2);
        helper.setBlock(seal, VaelithBlocks.VAULT_SEAL.get().defaultBlockState().setValue(VaultSealBlock.FACING, Direction.SOUTH));
        List<BlockPos> gate = List.of(new BlockPos(2, 2, 2), new BlockPos(2, 3, 2), new BlockPos(3, 2, 2), new BlockPos(3, 3, 2));
        BlockPos loose = new BlockPos(6, 2, 2);
        gate.forEach(p -> helper.setBlock(p, VaelithBlocks.SEAL_GRATE.get()));
        helper.setBlock(loose, VaelithBlocks.SEAL_GRATE.get());
        helper.getBlockState(seal).useWithoutItem(level, player, hit(helper, seal));
        ItemStack stick = new ItemStack(Items.STICK);
        helper.getBlockState(seal).useItemOn(stick, level, player, InteractionHand.MAIN_HAND, hit(helper, seal));
        helper.assertBlockProperty(seal, VaultSealBlock.UNLOCKED, false);
        gate.forEach(p -> helper.assertBlockPresent(VaelithBlocks.SEAL_GRATE.get(), p));
        ItemStack key = new ItemStack(VaelithItems.DOMINION_SEAL_KEY.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, key);
        helper.getBlockState(seal).useItemOn(key, level, player, InteractionHand.MAIN_HAND, hit(helper, seal));
        helper.assertBlockProperty(seal, VaultSealBlock.UNLOCKED, true);
        gate.forEach(p -> helper.assertBlockNotPresent(VaelithBlocks.SEAL_GRATE.get(), p));
        helper.assertBlockPresent(VaelithBlocks.SEAL_GRATE.get(), loose);
        helper.assertTrue(key.isEmpty(), "key wasn't used up: " + key);
        level.getServer().getPlayerList().remove(player);
        helper.succeed();
    }

    private static void oathSealOpens(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ServerPlayer player = listener(helper);
        BlockPos seal = new BlockPos(3, 3, 3);
        BlockPos grate = new BlockPos(4, 3, 3);
        BlockPos west = new BlockPos(0, 2, 3);
        BlockPos east = new BlockPos(7, 2, 3);
        helper.setBlock(seal, VaelithBlocks.VAULT_SEAL.get().defaultBlockState().setValue(VaultSealBlock.MODE, VaultSealBlock.Mode.OATH));
        helper.setBlock(grate, VaelithBlocks.SEAL_GRATE.get());
        helper.setBlock(west, VaelithBlocks.ANCIENT_METAL_BRAZIER.get().defaultBlockState().setValue(BrazierBlock.LIT, false));
        helper.getBlockState(seal).useWithoutItem(level, player, hit(helper, seal));
        helper.assertTrue(VaultSealBlock.coldLamps(level, helper.absolutePos(seal)) == 2, "one cold lamp should leave 2 to light");
        BrazierBlock.light(level, helper.absolutePos(west), player);
        helper.assertBlockProperty(seal, VaultSealBlock.UNLOCKED, false);
        helper.setBlock(east, VaelithBlocks.PALE_STONE_BRAZIER.get().defaultBlockState().setValue(BrazierBlock.LIT, false));
        helper.getBlockState(seal).useWithoutItem(level, player, hit(helper, seal));
        helper.assertBlockProperty(seal, VaultSealBlock.UNLOCKED, false);
        helper.assertBlockPresent(VaelithBlocks.SEAL_GRATE.get(), grate);
        BrazierBlock.light(level, helper.absolutePos(east), player);
        helper.assertBlockProperty(seal, VaultSealBlock.UNLOCKED, true);
        helper.assertBlockNotPresent(VaelithBlocks.SEAL_GRATE.get(), grate);
        helper.assertTrue(helper.getBlockState(seal).getLightEmission() == 7, "open seal gives light " + helper.getBlockState(seal).getLightEmission());
        level.getServer().getPlayerList().remove(player);
        helper.succeed();
    }

    private static void grateHolds(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ServerPlayer player = survivor(helper);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.NETHERITE_PICKAXE));
        BlockPos grate = new BlockPos(2, 2, 2);
        BlockPos seal = new BlockPos(5, 2, 2);
        helper.setBlock(grate, VaelithBlocks.SEAL_GRATE.get());
        helper.setBlock(seal, VaelithBlocks.VAULT_SEAL.get());
        BlockPos absGrate = helper.absolutePos(grate);
        BlockState state = helper.getBlockState(grate);
        helper.assertTrue(state.getDestroyProgress(player, level, absGrate) == 0, "grate can be mined");
        helper.assertTrue(state.getBlock().getExplosionResistance() >= 1200, "grate blast resistance " + state.getBlock().getExplosionResistance());
        BlockPos absSeal = helper.absolutePos(seal);
        helper.assertTrue(helper.getBlockState(seal).getDestroyProgress(player, level, absSeal) == 0, "locked seal can be mined");
        VaultSealBlock.unlock(level, absSeal);
        helper.assertTrue(helper.getBlockState(seal).getDestroyProgress(player, level, absSeal) > 0, "open seal can't be mined");
        helper.succeed();
    }

    private static void grateClearStopsAtLimit(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos seal = new BlockPos(0, 2, 3);
        helper.setBlock(seal, VaelithBlocks.VAULT_SEAL.get());
        for (int x = 1; x <= 7; x++) {
            for (int y = 2; y <= 5; y++) {
                helper.setBlock(new BlockPos(x, y, 3), VaelithBlocks.SEAL_GRATE.get());
            }
        }
        VaultSealBlock.unlock(level, helper.absolutePos(seal));
        int left = 0;
        for (int x = 1; x <= 7; x++) {
            for (int y = 2; y <= 5; y++) {
                if (helper.getBlockState(new BlockPos(x, y, 3)).is(VaelithBlocks.SEAL_GRATE.get())) {
                    left++;
                }
            }
        }
        helper.assertTrue(left == 28 - VaultSealBlock.GRATE_LIMIT, left + " grates left of 28, limit " + VaultSealBlock.GRATE_LIMIT);
        helper.succeed();
    }

    private static void sentinelStats(GameTestHelper helper) {
        BronzeSentinel sentinel = helper.spawn(VaelithEntities.BRONZE_SENTINEL.get(), new BlockPos(3, 2, 3));
        helper.assertTrue(sentinel.getMaxHealth() == 56, "max health " + sentinel.getMaxHealth());
        helper.assertTrue(sentinel.getAttributeValue(Attributes.ARMOR) == 8, "armor " + sentinel.getAttributeValue(Attributes.ARMOR));
        helper.assertTrue(sentinel.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE) == 0.7, "knockback resistance " + sentinel.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE));
        helper.assertTrue(sentinel.fireImmune(), "sentinel burns");
        helper.assertTrue(!sentinel.canSlam(), "slam ready at full health");
        sentinel.setHealth(28);
        helper.assertTrue(sentinel.canSlam(), "no slam at half health");
        helper.succeed();
    }

    private static void sentinelDropsKey(GameTestHelper helper) {
        BronzeSentinel sentinel = helper.spawn(VaelithEntities.BRONZE_SENTINEL.get(), new BlockPos(3, 2, 3));
        LootTable table = helper.getLevel().getServer().reloadableRegistries().getLootTable(sentinel.getLootTable());
        LootParams params = new LootParams.Builder(helper.getLevel())
                .withParameter(LootContextParams.THIS_ENTITY, sentinel)
                .withParameter(LootContextParams.ORIGIN, sentinel.position())
                .withParameter(LootContextParams.DAMAGE_SOURCE, helper.getLevel().damageSources().generic())
                .create(LootContextParamSets.ENTITY);
        for (long seed = 0; seed < 64; seed++) {
            List<ItemStack> drops = table.getRandomItems(params, seed);
            helper.assertTrue(drops.stream().anyMatch(st -> st.is(VaelithItems.DOMINION_SEAL_KEY.get())), "roll " + seed + " had no key: " + drops);
        }
        sentinel.discard();
        helper.succeed();
    }

    private static void sentinelSlams(GameTestHelper helper) {
        BronzeSentinel sentinel = helper.spawn(VaelithEntities.BRONZE_SENTINEL.get(), new BlockPos(1, 2, 1));
        Pig near = helper.spawnWithNoFreeWill(EntityType.PIG, new BlockPos(4, 2, 1));
        Pig far = helper.spawnWithNoFreeWill(EntityType.PIG, new BlockPos(6, 2, 6));
        sentinel.setHealth(20);
        sentinel.setTarget(near);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(sentinel.slamTicks() > 0, "no wind-up yet"))
                .thenExecute(() -> helper.assertTrue(near.getHealth() == near.getMaxHealth(), "pig hurt during the wind-up"))
                .thenWaitUntil(() -> helper.assertTrue(!near.isAlive() || near.getHealth() < near.getMaxHealth(), "pig not hit yet"))
                .thenExecute(() -> helper.assertTrue(far.getHealth() == far.getMaxHealth(), "pig outside the ring was hurt"))
                .thenExecute(() -> helper.assertTrue(!sentinel.canSlam(), "slam ready again right away"))
                .thenSucceed();
    }

    private static void sentinelPersists(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BronzeSentinel placed = VaelithEntities.BRONZE_SENTINEL.get().create(level);
        BronzeSentinel wandering = VaelithEntities.BRONZE_SENTINEL.get().create(level);
        BlockPos pos = helper.absolutePos(new BlockPos(3, 2, 3));
        placed.moveTo(Vec3.atBottomCenterOf(pos));
        wandering.moveTo(Vec3.atBottomCenterOf(pos));
        placed.finalizeSpawn(level, level.getCurrentDifficultyAt(pos), MobSpawnType.STRUCTURE, null);
        wandering.finalizeSpawn(level, level.getCurrentDifficultyAt(pos), MobSpawnType.SPAWN_EGG, null);
        helper.assertTrue(placed.isPersistenceRequired(), "structure sentinel can despawn");
        helper.assertTrue(!wandering.isPersistenceRequired(), "egg sentinel marked persistent");
        helper.succeed();
    }

    private static void lanternLights(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ServerPlayer player = survivor(helper);
        ItemStack lantern = new ItemStack(VaelithItems.WARDENS_LANTERN.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, lantern);
        BlockPos brazier = new BlockPos(1, 2, 1);
        BlockPos campfire = new BlockPos(3, 2, 1);
        BlockPos floor = new BlockPos(5, 1, 5);
        helper.setBlock(brazier, VaelithBlocks.ANCIENT_METAL_BRAZIER.get().defaultBlockState().setValue(BrazierBlock.LIT, false));
        helper.setBlock(campfire, Blocks.CAMPFIRE.defaultBlockState().setValue(BlockStateProperties.LIT, false));
        lantern.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit(helper, brazier)));
        helper.assertBlockProperty(brazier, BrazierBlock.LIT, true);
        lantern.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit(helper, campfire)));
        helper.assertBlockProperty(campfire, BlockStateProperties.LIT, true);
        lantern.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit(helper, floor)));
        helper.assertBlockPresent(VaelithBlocks.WARD_FLAME.get(), floor.above());
        helper.assertTrue(helper.getBlockState(floor.above()).getLightEmission() == 14, "ward flame light " + helper.getBlockState(floor.above()).getLightEmission());
        helper.assertTrue(lantern.getDamageValue() == 4, "lantern took " + lantern.getDamageValue() + " damage, expected 1 + 1 + 2");
        helper.assertTrue(lantern.getItem().isValidRepairItem(lantern, new ItemStack(Items.COAL)) && lantern.getItem().isValidRepairItem(lantern, new ItemStack(Items.GOLD_INGOT))
                && !lantern.getItem().isValidRepairItem(lantern, new ItemStack(Items.STICK)), "lantern repair items wrong");
        helper.succeed();
    }

    private static void lanternClearsDarkness(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ServerPlayer player = listener(helper);
        for (int x = 2; x <= 4; x++) {
            for (int z = 2; z <= 4; z++) {
                helper.setBlock(new BlockPos(x, 5, z), Blocks.STONE);
            }
        }
        Vec3 stand = helper.absoluteVec(new Vec3(3.5, 2, 3.5));
        player.setPos(stand.x, stand.y, stand.z);
        ItemStack lantern = new ItemStack(VaelithItems.WARDENS_LANTERN.get());
        player.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 200));
        lantern.inventoryTick(level, player, 0, false);
        helper.assertTrue(player.hasEffect(MobEffects.DARKNESS), "lantern in the pack cleared darkness");
        player.setItemInHand(InteractionHand.OFF_HAND, lantern);
        lantern.inventoryTick(level, player, 40, false);
        helper.assertTrue(!player.hasEffect(MobEffects.DARKNESS), "offhand lantern left darkness on");
        helper.assertTrue(player.hasEffect(MobEffects.NIGHT_VISION), "no cave sight under a roof below sea level");
        level.getServer().getPlayerList().remove(player);
        helper.succeed();
    }

    private static void astrolabeBasics(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ServerPlayer player = listener(helper);
        ItemStack astrolabe = new ItemStack(VaelithItems.DEPTH_ASTROLABE.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, astrolabe);
        var result = astrolabe.use(level, player, InteractionHand.MAIN_HAND);
        helper.assertTrue(result.getResult() == InteractionResult.FAIL, "astrolabe turned without fuel: " + result.getResult());
        helper.assertTrue(!player.getCooldowns().isOnCooldown(astrolabe.getItem()), "cooldown spent without fuel");
        var sites = level.registryAccess().registryOrThrow(Registries.STRUCTURE).getTag(DepthAstrolabeItem.MAJOR_SITES)
                .orElseThrow(() -> new GameTestAssertException("no major_sites tag"));
        List<String> ids = sites.stream().map(h -> h.unwrapKey().orElseThrow().location().getPath()).sorted().toList();
        helper.assertTrue(ids.equals(List.of("celestial_catacomb", "celestial_kingdom", "dominion_catacomb", "dominion_kingdom")), "major_sites holds " + ids);
        helper.assertTrue(DepthAstrolabeItem.band(40) == 0 && DepthAstrolabeItem.band(200) == 1 && DepthAstrolabeItem.band(600) == 2 && DepthAstrolabeItem.band(5000) == 3, "distance bands off");
        level.getServer().getPlayerList().remove(player);
        helper.succeed();
    }

    private static void tagHolds(GameTestHelper helper, TagKey<Item> tag, Item... items) {
        List<Item> held = new ArrayList<>();
        BuiltInRegistries.ITEM.getTagOrEmpty(tag).forEach(h -> held.add(h.value()));
        helper.assertTrue(Set.copyOf(held).equals(Set.of(items)), tag.location() + " holds " + held);
    }

    private static void itemTags(GameTestHelper helper) {
        tagHolds(helper, DepthAstrolabeItem.FUEL, Items.AMETHYST_SHARD, Items.GOLD_INGOT);
        tagHolds(helper, WardensLanternItem.REPAIR, Items.COAL, Items.CHARCOAL, Items.GOLD_INGOT);
        tagHolds(helper, DominionHalberdItem.REPAIR, Items.GOLD_INGOT);
        ServerPlayer player = listener(helper);
        ItemStack astrolabe = new ItemStack(VaelithItems.DEPTH_ASTROLABE.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, astrolabe);
        for (Item fuel : List.of(Items.AMETHYST_SHARD, Items.GOLD_INGOT)) {
            player.getInventory().setItem(1, new ItemStack(fuel));
            player.getCooldowns().removeCooldown(astrolabe.getItem());
            InteractionResult result = astrolabe.use(helper.getLevel(), player, InteractionHand.MAIN_HAND).getResult();
            helper.assertTrue(result == InteractionResult.CONSUME, fuel + " didn't fuel the astrolabe: " + result);
        }
        helper.getLevel().getServer().getPlayerList().remove(player);
        helper.succeed();
    }

    private static void halberdBasics(GameTestHelper helper) {
        ServerPlayer player = survivor(helper);
        ItemStack halberd = new ItemStack(VaelithItems.DOMINION_HALBERD.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, halberd);
        halberd.forEachModifier(EquipmentSlot.MAINHAND, (attribute, modifier) -> player.getAttribute(attribute).addTransientModifier(modifier));
        double reach = player.getAttributeValue(Attributes.ENTITY_INTERACTION_RANGE);
        helper.assertTrue(Math.abs(reach - 3.75) < 1e-6, "reach with halberd " + reach);
        double damage = player.getAttributeValue(Attributes.ATTACK_DAMAGE);
        helper.assertTrue(damage == 8, "halberd damage " + damage);
        helper.assertTrue(halberd.getItem().isValidRepairItem(halberd, new ItemStack(Items.GOLD_INGOT)), "halberd won't take gold");
        helper.succeed();
    }

    private static void halberdCritNeedsCharge(GameTestHelper helper) {
        ServerPlayer player = listener(helper);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(VaelithItems.DOMINION_HALBERD.get()));
        Zombie hasty = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, new BlockPos(2, 2, 2));
        Zombie charged = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, new BlockPos(4, 2, 4));
        Pig pig = helper.spawnWithNoFreeWill(EntityType.PIG, new BlockPos(6, 2, 6));
        player.setOnGround(false);
        player.fallDistance = 1.0f;
        player.attack(hasty);
        helper.assertTrue(hasty.getHealth() < hasty.getMaxHealth(), "uncharged hit missed");
        helper.assertTrue(!hasty.isOnFire(), "uncharged hit lit the zombie");
        player.getAttribute(Attributes.ATTACK_SPEED).setBaseValue(1024);
        player.attack(charged);
        player.attack(pig);
        helper.assertTrue(charged.isOnFire(), "critical hit didn't light the zombie");
        helper.assertTrue(!pig.isOnFire(), "critical hit lit a pig");
        helper.getLevel().getServer().getPlayerList().remove(player);
        helper.succeed();
    }

    private static void guardSpawns(GameTestHelper helper, Guard guard) {
        place(helper, guard.template(), "dominion");
        helper.assertBlockPresent(Blocks.SPAWNER, guard.spawner());
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        Vec3 stand = helper.absoluteVec(Vec3.atBottomCenterOf(guard.spawner().above()));
        player.moveTo(stand.x, stand.y, stand.z);
        helper.startSequence()
                .thenWaitUntil(() -> {
                    long armoured = helper.getEntities(guard.mob()).stream()
                            .filter(m -> !m.getItemBySlot(EquipmentSlot.CHEST).isEmpty())
                            .count();
                    if (armoured < 1) {
                        throw new GameTestAssertException("no armoured guard from the " + guard.template() + " spawner yet");
                    }
                })
                .thenExecute(() -> helper.getLevel().getServer().getPlayerList().remove(player))
                .thenSucceed();
    }

    private static void encounterWired(GameTestHelper helper, Encounter encounter) {
        place(helper, encounter.template(), "dominion");
        int[] counts = new int[4];
        List<String> seals = new ArrayList<>();
        helper.forEveryBlockInStructure(pos -> {
            BlockState state = helper.getBlockState(pos);
            if (state.is(Blocks.SPAWNER)) {
                counts[0]++;
            } else if (state.is(VaelithBlocks.SEAL_GRATE.get())) {
                counts[1]++;
            } else if (state.hasProperty(BrazierBlock.LIT) && !state.getValue(BrazierBlock.LIT)) {
                counts[2]++;
            } else if (state.is(VaelithBlocks.VAULT_SEAL.get())) {
                seals.add(state.getValue(VaultSealBlock.MODE) + (state.getValue(VaultSealBlock.UNLOCKED) ? " open" : ""));
            }
        });
        StructureTemplate structure = helper.getLevel().getStructureManager().getOrCreate(ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, encounter.template()));
        String sentinelId = BuiltInRegistries.ENTITY_TYPE.getKey(VaelithEntities.BRONZE_SENTINEL.get()).toString();
        for (Tag entity : structure.save(new CompoundTag()).getList("entities", Tag.TAG_COMPOUND)) {
            if (((CompoundTag) entity).getCompound("nbt").getString("id").equals(sentinelId)) {
                counts[3]++;
            }
        }
        String where = encounter.template() + ": ";
        helper.assertTrue(counts[0] == encounter.spawners(), where + counts[0] + " spawners");
        helper.assertTrue(counts[1] == encounter.grates(), where + counts[1] + " grates");
        helper.assertTrue(counts[2] == encounter.coldBraziers(), where + counts[2] + " cold braziers");
        helper.assertTrue(counts[3] == encounter.sentinels(), where + counts[3] + " sentinels");
        List<String> expected = encounter.seal() == null ? List.of() : List.of(encounter.seal().toString());
        helper.assertTrue(seals.equals(expected), where + "seals " + seals);
        helper.succeed();
    }

    private static void oathOpensInPlace(GameTestHelper helper, String template, BlockPos seal, List<BlockPos> braziers) {
        ServerLevel level = helper.getLevel();
        place(helper, template, "dominion");
        ServerPlayer player = listener(helper);
        for (BlockPos brazier : braziers) {
            helper.assertBlockProperty(seal, VaultSealBlock.UNLOCKED, false);
            helper.assertBlockProperty(brazier, BrazierBlock.LIT, false);
            BrazierBlock.light(level, helper.absolutePos(brazier), player);
        }
        helper.assertBlockProperty(seal, VaultSealBlock.UNLOCKED, true);
        helper.forEveryBlockInStructure(pos -> helper.assertTrue(!helper.getBlockState(pos).is(VaelithBlocks.SEAL_GRATE.get()),
                template + " still has a grate at " + pos.toShortString()));
        level.getServer().getPlayerList().remove(player);
        helper.succeed();
    }

    private static void palaceOpensWithKey(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        place(helper, PALACE, "dominion");
        ServerPlayer player = listener(helper);
        BlockPos seal = new BlockPos(11, 3, 10);
        List<BlockPos> gate = List.of(new BlockPos(12, 2, 10), new BlockPos(12, 3, 10), new BlockPos(12, 4, 10));
        helper.getBlockState(seal).useWithoutItem(level, player, hit(helper, seal));
        gate.forEach(p -> helper.assertBlockPresent(VaelithBlocks.SEAL_GRATE.get(), p));
        helper.assertTrue(helper.getBlockState(new BlockPos(22, 2, 9)).isSolid(), "east treasury door is still open");
        ItemStack key = new ItemStack(VaelithItems.DOMINION_SEAL_KEY.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, key);
        helper.getBlockState(seal).useItemOn(key, level, player, InteractionHand.MAIN_HAND, hit(helper, seal));
        helper.assertBlockProperty(seal, VaultSealBlock.UNLOCKED, true);
        gate.forEach(p -> helper.assertBlockNotPresent(VaelithBlocks.SEAL_GRATE.get(), p));
        helper.assertTrue(!helper.getEntities(VaelithEntities.BRONZE_SENTINEL.get()).isEmpty(), "no sentinel guarding the treasury");
        level.getServer().getPlayerList().remove(player);
        helper.succeed();
    }

    private static List<List<ItemStack>> rolls(GameTestHelper helper, String table, int count) {
        ResourceKey<LootTable> key = ResourceKey.create(Registries.LOOT_TABLE, ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "chests/" + table));
        LootTable loot = helper.getLevel().getServer().reloadableRegistries().getLootTable(key);
        helper.assertTrue(loot != LootTable.EMPTY, "no loot table " + table);
        LootParams params = new LootParams.Builder(helper.getLevel())
                .withParameter(LootContextParams.ORIGIN, helper.absoluteVec(Vec3.ZERO))
                .create(LootContextParamSets.CHEST);
        List<List<ItemStack>> out = new ArrayList<>();
        for (long seed = 0; seed < count; seed++) {
            out.add(loot.getRandomItems(params, seed));
        }
        return out;
    }

    private static void always(GameTestHelper helper, String table, Item... items) {
        for (List<ItemStack> roll : rolls(helper, table, 64)) {
            for (Item item : items) {
                helper.assertTrue(roll.stream().anyMatch(s -> s.is(item)), table + " roll missed " + item + ": " + roll);
            }
        }
    }

    private static void lootGuarantees(GameTestHelper helper) {
        always(helper, "sanctuary", VaelithItems.WARDENS_LANTERN.get(), Items.GOLDEN_APPLE, Items.ENCHANTED_BOOK);
        always(helper, "palace_treasury", VaelithItems.DOMINION_HALBERD.get(), VaelithItems.DOMINION_ARMOR_TRIM_SMITHING_TEMPLATE.get());
        always(helper, "archive", VaelithItems.DEPTH_ASTROLABE.get());
        always(helper, "sealed_vault", Items.DIAMOND, Items.ENCHANTED_BOOK);
        for (List<ItemStack> roll : rolls(helper, "burial_chamber", 64)) {
            helper.assertTrue(roll.stream().noneMatch(s -> s.is(Items.DIAMOND)), "burial chamber gave diamonds");
        }
        helper.succeed();
    }

    private static void odds(GameTestHelper helper, String table, Item item, double chance) {
        List<List<ItemStack>> all = rolls(helper, table, 400);
        double seen = all.stream().filter(roll -> roll.stream().anyMatch(s -> s.is(item))).count() / (double) all.size();
        helper.assertTrue(Math.abs(seen - chance) < 0.08, table + " gave " + item + " in " + Math.round(seen * 100) + "% of rolls, wanted ~" + Math.round(chance * 100) + "%");
    }

    private static void lootOdds(GameTestHelper helper) {
        odds(helper, "outpost", VaelithItems.DOMINION_SEAL_KEY.get(), 0.2);
        odds(helper, "sealed_vault", VaelithItems.WARDENS_LANTERN.get(), 0.25);
        odds(helper, "catacomb_reliquary", VaelithItems.DOMINION_SEAL_KEY.get(), 0.5);
        odds(helper, "catacomb_reliquary", VaelithItems.WARDENS_LANTERN.get(), 0.35);
        odds(helper, "catacomb_treasury", VaelithItems.DEPTH_ASTROLABE.get(), 0.25);
        odds(helper, "catacomb_treasury", VaelithItems.WARDENS_LANTERN.get(), 0.25);
        helper.succeed();
    }

    private static void creativeTabHidesPlaceholders(GameTestHelper helper) {
        CreativeModeTab tab = VaelithCreativeTabs.MAIN.get();
        tab.buildContents(new CreativeModeTab.ItemDisplayParameters(helper.getLevel().enabledFeatures(), false, helper.getLevel().registryAccess()));
        List<String> shown = tab.getDisplayItems().stream().map(s -> BuiltInRegistries.ITEM.getKey(s.getItem()).getPath()).toList();
        helper.assertTrue(shown.stream().noneMatch(name -> name.startsWith("placeholder_")), "placeholders in the creative tab: " + shown.stream().filter(name -> name.startsWith("placeholder_")).limit(5).toList());
        helper.assertTrue(shown.contains("ancient_stone_bricks") && shown.contains("vault_seal") && shown.contains("dominion_halberd"), "creative tab lost real items: " + shown.size() + " shown");
        helper.succeed();
    }

    private static void roadStyleFromData(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        RoadStyle style = new RoadStyle(8, 10, 14, 3, 1, 0, false, false);
        BlockPos min = helper.absolutePos(new BlockPos(0, 1, 0));
        BlockPos lamp = helper.absolutePos(new BlockPos(3, 2, 3));
        BoundingBox box = new BoundingBox(min.getX(), min.getY(), min.getZ(), min.getX() + 6, min.getY() + 2 + style.lampPostHeight(), min.getZ() + 6);
        KingdomRoadPiece piece = new KingdomRoadPiece(KingdomLayout.RoadKind.PLAZA, true, box, min.getY() + 1,
                new int[]{lamp.getX(), lamp.getZ()}, Constants.MOD_ID + ":gametest/no_palette", style);
        CompoundTag saved = piece.createTag(StructurePieceSerializationContext.fromLevel(level));
        KingdomRoadPiece loaded = new KingdomRoadPiece(saved);
        helper.assertTrue(loaded.createTag(StructurePieceSerializationContext.fromLevel(level)).equals(saved), "road style didn't survive a save");
        loaded.postProcess(level, level.structureManager(), level.getChunkSource().getGenerator(), level.getRandom(), box, new ChunkPos(min), min);
        helper.assertBlockPresent(VaelithBlocks.PLACEHOLDER_PARAPET.get(), new BlockPos(3, 5, 3));
        helper.assertBlockPresent(VaelithBlocks.PLACEHOLDER_LANTERN.get(), new BlockPos(3, 6, 3));
        helper.assertBlockPresent(VaelithBlocks.PLACEHOLDER_TRIM.get(), new BlockPos(0, 1, 3));
        helper.assertBlockPresent(VaelithBlocks.PLACEHOLDER_FLOOR.get(), new BlockPos(1, 1, 3));
        helper.assertBlockPresent(VaelithBlocks.PLACEHOLDER_FLOOR.get(), new BlockPos(3, 1, 1));
        helper.forEveryBlockInStructure(pos -> helper.assertBlockNotPresent(VaelithBlocks.PLACEHOLDER_STATUE.get(), pos));
        helper.succeed();
    }

    private static void roadJunctions(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos min = helper.absolutePos(new BlockPos(0, 1, 0));
        int y = min.getY();
        int[][] rects = {{0, 0, 7, 4}, {2, 5, 4, 7}, {0, 5, 7, 7}};
        KingdomLayout.RoadKind[] kinds = {KingdomLayout.RoadKind.AVENUE, KingdomLayout.RoadKind.STREET, KingdomLayout.RoadKind.STREET};
        boolean[] alongX = {true, false, true};
        List<KingdomRoadPiece> pieces = new ArrayList<>();
        for (int i = 0; i < rects.length; i++) {
            List<Integer> cross = new ArrayList<>();
            for (int j = 0; j < rects.length; j++) {
                if (j != i) {
                    int[] r = rects[j];
                    cross.addAll(List.of(min.getX() + r[0], min.getZ() + r[1], min.getX() + r[2], min.getZ() + r[3], kinds[j].ordinal(), alongX[j] ? 1 : 0));
                }
            }
            int[] r = rects[i];
            BoundingBox box = new BoundingBox(min.getX() + r[0], y, min.getZ() + r[1], min.getX() + r[2], y + 2, min.getZ() + r[3]);
            KingdomRoadPiece piece = new KingdomRoadPiece(kinds[i], alongX[i], box, y + 1, new int[0], Constants.MOD_ID + ":gametest/no_palette",
                    RoadStyle.DEFAULT, cross.stream().mapToInt(Integer::intValue).toArray());
            CompoundTag saved = piece.createTag(StructurePieceSerializationContext.fromLevel(level));
            KingdomRoadPiece loaded = new KingdomRoadPiece(saved);
            helper.assertTrue(loaded.createTag(StructurePieceSerializationContext.fromLevel(level)).equals(saved), "road junctions didn't survive a save");
            pieces.add(loaded);
        }
        BoundingBox all = new BoundingBox(min.getX(), y, min.getZ(), min.getX() + 7, y + 2, min.getZ() + 7);
        for (int i = pieces.size() - 1; i >= 0; i--) {
            pieces.get(i).postProcess(level, level.structureManager(), level.getChunkSource().getGenerator(), level.getRandom(), all, new ChunkPos(min), min);
        }
        helper.assertBlockPresent(VaelithBlocks.PLACEHOLDER_TRIM.get(), new BlockPos(0, 1, 4));
        helper.assertBlockPresent(VaelithBlocks.PLACEHOLDER_TRIM.get(), new BlockPos(6, 1, 4));
        helper.assertBlockPresent(VaelithBlocks.PLACEHOLDER_WALL_ALT.get(), new BlockPos(3, 1, 2));
        helper.assertBlockPresent(VaelithBlocks.PLACEHOLDER_TRIM.get(), new BlockPos(2, 1, 4));
        helper.assertBlockPresent(VaelithBlocks.PLACEHOLDER_FLOOR.get(), new BlockPos(3, 1, 4));
        helper.assertBlockPresent(VaelithBlocks.PLACEHOLDER_TRIM.get(), new BlockPos(4, 1, 4));
        for (int x = 2; x <= 4; x++) {
            for (int z = 5; z <= 7; z++) {
                helper.assertBlockPresent(VaelithBlocks.PLACEHOLDER_FLOOR.get(), new BlockPos(x, 1, z));
            }
        }
        helper.assertBlockPresent(VaelithBlocks.PLACEHOLDER_WALL_ALT.get(), new BlockPos(0, 1, 5));
        helper.assertBlockPresent(VaelithBlocks.PLACEHOLDER_WALL_ALT.get(), new BlockPos(6, 1, 7));
        helper.succeed();
    }

    private static void oneKingdomPerType(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ChunkGeneratorStructureState state = level.getChunkSource().getGeneratorState();
        var sets = level.registryAccess().registryOrThrow(Registries.STRUCTURE_SET);
        HolderSet.Named<StructureSet> kingdoms = sets.getTag(TagKey.create(Registries.STRUCTURE_SET, ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "kingdoms"))).orElseThrow();
        helper.assertTrue(kingdoms.size() == 2, "kingdoms tag has " + kingdoms.size() + " sets");
        List<ChunkPos> found = new ArrayList<>();
        for (var set : kingdoms) {
            helper.assertTrue(set.value().placement() instanceof UniquePlacement, set.getRegisteredName() + " isn't placed once per world");
            helper.assertTrue(set.value().structures().size() == 1, set.getRegisteredName() + " holds more than one kingdom");
            UniquePlacement placement = (UniquePlacement) set.value().placement();
            List<ChunkPos> candidates = placement.chunks(state.getLevelSeed());
            helper.assertTrue(candidates.equals(placement.chunks(state.getLevelSeed())), set.getRegisteredName() + " candidates change between calls");
            helper.assertTrue(new HashSet<>(candidates).size() == candidates.size(), set.getRegisteredName() + " repeats a candidate: " + candidates);
            int hits = 0;
            for (int x = -200; x <= 200; x++) {
                for (int z = -200; z <= 200; z++) {
                    if (placement.isStructureChunk(state, x, z)) {
                        helper.assertTrue(candidates.contains(new ChunkPos(x, z)), set.getRegisteredName() + " starts at " + x + "," + z + ", not a candidate");
                        hits++;
                    }
                }
            }
            helper.assertTrue(hits == candidates.size(), set.getRegisteredName() + " has " + hits + " start chunks for " + candidates.size() + " candidates");
            for (ChunkPos c : candidates) {
                helper.assertTrue(placement.getPotentialStructureChunk(state.getLevelSeed(), c.x, c.z).equals(c), "locate can't find candidate " + c);
            }
            found.addAll(candidates);
        }
        for (int i = 0; i < found.size(); i++) {
            for (int j = i + 1; j < found.size(); j++) {
                helper.assertTrue(found.get(i).getChessboardDistance(found.get(j)) > 14, "kingdom candidates overlap: " + found.get(i) + " and " + found.get(j));
            }
        }
        for (String name : List.of("shrine", "catacomb")) {
            StructureSet set = sets.getOrThrow(ResourceKey.create(Registries.STRUCTURE_SET, ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, name)));
            helper.assertTrue(set.placement() instanceof SpreadPlacement, name + " doesn't avoid kingdoms");
            for (ChunkPos k : found) {
                for (int x = k.x - 9; x <= k.x + 9; x++) {
                    for (int z = k.z - 9; z <= k.z + 9; z++) {
                        helper.assertFalse(set.placement().isStructureChunk(state, x, z), name + " starts at " + x + "," + z + " inside kingdom " + k);
                    }
                }
            }
        }
        helper.succeed();
    }
}
