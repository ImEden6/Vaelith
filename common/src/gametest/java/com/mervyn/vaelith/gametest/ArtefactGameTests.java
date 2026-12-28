package com.mervyn.vaelith.gametest;

import com.mervyn.vaelith.Constants;
import com.mervyn.vaelith.block.BrazierBlock;
import com.mervyn.vaelith.block.LampBlock;
import com.mervyn.vaelith.entity.BronzeSentinel;
import com.mervyn.vaelith.item.DepthAstrolabeItem;
import com.mervyn.vaelith.item.DominionHalberdItem;
import com.mervyn.vaelith.item.VisitedSites;
import com.mervyn.vaelith.item.WardensLanternItem;
import com.mervyn.vaelith.registry.VaelithBlocks;
import com.mervyn.vaelith.registry.VaelithEntities;
import com.mervyn.vaelith.registry.VaelithItems;
import com.mervyn.vaelith.revival.EngineRegistry;
import com.mervyn.vaelith.revival.KingdomRevivalData;
import com.mervyn.vaelith.revival.KingdomRevivalData.KingdomRecord;
import com.mervyn.vaelith.revival.KingdomRevivalData.QuarterState;
import com.mervyn.vaelith.worldgen.LightsOutProcessor;
import com.mervyn.vaelith.worldgen.StructureSearch;
import com.mervyn.vaelith.worldgen.kingdom.KingdomCavernPiece;
import com.mervyn.vaelith.worldgen.kingdom.KingdomRuinPiece;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestGenerator;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.tags.StructureTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureCheckResult;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.pieces.PiecesContainer;
import net.minecraft.world.level.levelgen.structure.structures.BuriedTreasurePieces;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;

import it.unimi.dsi.fastutil.longs.LongSet;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

import static com.mervyn.vaelith.gametest.GameTestKit.FLOOR;
import static com.mervyn.vaelith.gametest.GameTestKit.hit;
import static com.mervyn.vaelith.gametest.GameTestKit.listener;
import static com.mervyn.vaelith.gametest.GameTestKit.place;
import static com.mervyn.vaelith.gametest.GameTestKit.survivor;
import static com.mervyn.vaelith.gametest.GameTestKit.test;

public class ArtefactGameTests {

    private record FocusDrop(String table, String quarter, Supplier<Item> item, double chance) {
    }

    private static final List<FocusDrop> FOCUS_DROPS = List.of(
            new FocusDrop("burial_chamber", "necropolis", VaelithItems.BELL_SHARD, 1),
            new FocusDrop("archive", "scholars", VaelithItems.STAR_PRISM, 1),
            new FocusDrop("scriptorium", "scholars", VaelithItems.STAR_PRISM, 0.25),
            new FocusDrop("sealed_vault", "garrison", VaelithItems.IRON_INSIGNIA, 1),
            new FocusDrop("outpost", "garrison", VaelithItems.IRON_INSIGNIA, 0.6),
            new FocusDrop("dwelling", "residential", VaelithItems.HEARTH_TOKEN, 1),
            new FocusDrop("palace_treasury", "palace", VaelithItems.WARDEN_CREST, 1),
            new FocusDrop("catacomb_treasury", "palace", VaelithItems.WARDEN_CREST, 1)
    );

    @GameTestGenerator
    public static Collection<TestFunction> tests() {
        List<TestFunction> tests = new ArrayList<>();
        tests.add(test("sentinel_stats", FLOOR, 20, ArtefactGameTests::sentinelStats));
        tests.add(test("sentinel_always_drops_key", FLOOR, 20, ArtefactGameTests::sentinelDropsKey));
        tests.add(test("sentinel_slams_below_half", FLOOR, 200, ArtefactGameTests::sentinelSlams));
        tests.add(test("sentinel_slam_ends_with_it", FLOOR, 60, ArtefactGameTests::sentinelSlamEndsWithIt));
        tests.add(test("sentinel_waits_when_placed_by_structure", FLOOR, 20, ArtefactGameTests::sentinelPersists));
        tests.add(test("lantern_lights_and_wards", FLOOR, 20, ArtefactGameTests::lanternLights));
        tests.add(test("lake_star_goes_out_and_wakes", FLOOR, 20, ArtefactGameTests::lakeStarSleeps));
        tests.add(test("lantern_pushes_back_darkness", FLOOR, 20, ArtefactGameTests::lanternClearsDarkness));
        tests.add(test("astrolabe_needs_fuel_and_knows_sites", FLOOR, 20, ArtefactGameTests::astrolabeBasics));
        tests.add(test("fuel_and_repair_come_from_tags", FLOOR, 20, ArtefactGameTests::itemTags));
        tests.add(test("halberd_reaches_further", FLOOR, 20, ArtefactGameTests::halberdBasics));
        tests.add(test("halberd_burns_only_on_charged_crit", FLOOR, 20, ArtefactGameTests::halberdCritNeedsCharge));
        tests.add(test("halberd_and_lantern_take_enchantments", FLOOR, 20, ArtefactGameTests::enchantments));
        tests.add(test("loot_guarantees", FLOOR, 20, ArtefactGameTests::lootGuarantees));
        tests.add(test("loot_odds", FLOOR, 20, ArtefactGameTests::lootOdds));
        tests.add(test("focus_loot_stays_in_its_quarter", FLOOR, 20, ArtefactGameTests::focusLootStaysInItsQuarter));
        tests.add(test("focus_items_match_their_quarter", FLOOR, 20, ArtefactGameTests::focusItemsMatchTheirQuarter));
        tests.add(test("ruins_hold_seeds", FLOOR, 20, ArtefactGameTests::seedsInTheRuins));
        tests.add(test("dwelling_row_has_a_chest", "vaelith:kingdom/dwelling_row", 20, ArtefactGameTests::dwellingRowHasAChest));
        tests.add(test("astrolabe_waits_for_its_search", FLOOR, 40, ArtefactGameTests::astrolabeWaits));
        tests.add(test("structure_search_finds_the_nearest", FLOOR, 1200, ArtefactGameTests::structureSearch));
        tests.add(test("structure_search_skips_visited_places", FLOOR, 1200, ArtefactGameTests::searchSkipsVisited));
        tests.add(test("cities_are_found_by_their_portal", FLOOR, 20, ArtefactGameTests::cityFoundByItsPortal));
        tests.add(test("standing_in_a_site_marks_it_visited", FLOOR, 20, ArtefactGameTests::standingInASiteMarksIt));
        tests.add(test("astrolabe_takes_focus_from_the_other_hand", FLOOR, 20, ArtefactGameTests::astrolabeTakesFocusFromTheOtherHand));
        return tests;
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

    private static void sentinelSlamEndsWithIt(GameTestHelper helper) {
        BronzeSentinel sentinel = helper.spawn(VaelithEntities.BRONZE_SENTINEL.get(), new BlockPos(1, 2, 1));
        Pig near = helper.spawnWithNoFreeWill(EntityType.PIG, new BlockPos(4, 2, 1));
        sentinel.setNoAi(true);
        sentinel.startSlam();
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(sentinel.slamTicks() <= 10, "wind-up not far enough yet"))
                .thenExecute(sentinel::kill)
                .thenExecuteAfter(15, () -> {
                    helper.assertTrue(!sentinel.isAlive() && !sentinel.isRemoved(), "the body should still be there");
                    helper.assertTrue(near.getHealth() == near.getMaxHealth(), "a dead sentinel still slammed");
                })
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

    private static void lakeStarSleeps(GameTestHelper helper) {
        BlockState star = VaelithBlocks.CELESTIAL_LAKE_STAR.get().defaultBlockState();
        StructureTemplate.StructureBlockInfo info = new StructureTemplate.StructureBlockInfo(BlockPos.ZERO, star, null);
        BlockState out = new LightsOutProcessor(List.of()).processBlock(helper.getLevel(), BlockPos.ZERO, BlockPos.ZERO, info, info, new StructurePlaceSettings()).state();
        helper.assertTrue(star.getLightEmission() == 11 && out.getLightEmission() == 0, "the lake star gives " + star.getLightEmission() + " lit and " + out.getLightEmission() + " out");
        helper.assertTrue(LampBlock.canLight(out) && !LampBlock.canLight(star), "a restored city wouldn't light the lake star");
        helper.succeed();
    }

    private static void lanternLights(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ServerPlayer player = survivor(helper);
        ItemStack lantern = new ItemStack(VaelithItems.WARDENS_LANTERN.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, lantern);
        BlockPos brazier = new BlockPos(1, 2, 1);
        BlockPos campfire = new BlockPos(3, 2, 1);
        BlockPos lamp = new BlockPos(5, 2, 1);
        BlockPos floor = new BlockPos(5, 1, 5);
        helper.setBlock(lamp, VaelithBlocks.PALE_STONE_LAMP.get().defaultBlockState().setValue(LampBlock.LIT, false));
        helper.setBlock(brazier, VaelithBlocks.ANCIENT_METAL_BRAZIER.get().defaultBlockState().setValue(BrazierBlock.LIT, false));
        helper.setBlock(campfire, Blocks.CAMPFIRE.defaultBlockState().setValue(BlockStateProperties.LIT, false));
        lantern.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit(helper, brazier)));
        helper.assertBlockProperty(brazier, BrazierBlock.LIT, true);
        lantern.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit(helper, campfire)));
        helper.assertBlockProperty(campfire, BlockStateProperties.LIT, true);
        lantern.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit(helper, lamp)));
        helper.assertBlockProperty(lamp, LampBlock.LIT, true);
        lantern.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit(helper, floor)));
        helper.assertBlockPresent(VaelithBlocks.WARD_FLAME.get(), floor.above());
        helper.assertTrue(helper.getBlockState(floor.above()).getLightEmission() == 14, "ward flame light " + helper.getBlockState(floor.above()).getLightEmission());
        helper.assertTrue(lantern.getDamageValue() == 5, "lantern took " + lantern.getDamageValue() + " damage, expected 1 + 1 + 1 + 2");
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

    private static void enchantments(GameTestHelper helper) {
        takesTheSame(helper, VaelithItems.DOMINION_HALBERD.get(), Items.IRON_SWORD);
        takesTheSame(helper, VaelithItems.WARDENS_LANTERN.get(), Items.FLINT_AND_STEEL);
        helper.succeed();
    }

    private static void takesTheSame(GameTestHelper helper, Item ours, Item vanilla) {
        helper.assertTrue(ours.getEnchantmentValue() > 0 == vanilla.getEnchantmentValue() > 0, ours + " and " + vanilla + " don't both go in the enchanting table");
        List<String> expected = enchantmentsOn(helper, vanilla);
        List<String> taken = enchantmentsOn(helper, ours);
        helper.assertTrue(!expected.isEmpty() && taken.equals(expected), ours + " takes " + taken + " and not " + expected);
    }

    private static List<String> enchantmentsOn(GameTestHelper helper, Item item) {
        ItemStack stack = new ItemStack(item);
        return helper.getLevel().registryAccess().registryOrThrow(Registries.ENCHANTMENT).holders()
                .filter(enchantment -> enchantment.value().isSupportedItem(stack))
                .map(enchantment -> enchantment.getRegisteredName() + (enchantment.value().isPrimaryItem(stack) ? " (primary)" : ""))
                .sorted().toList();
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

    private static List<List<ItemStack>> rolls(GameTestHelper helper, String table, int count) {
        return rolls(helper, table, count, helper.absoluteVec(Vec3.ZERO));
    }

    private static List<List<ItemStack>> rolls(GameTestHelper helper, String table, int count, Vec3 origin) {
        ResourceKey<LootTable> key = ResourceKey.create(Registries.LOOT_TABLE, ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "chests/" + table));
        LootTable loot = helper.getLevel().getServer().reloadableRegistries().getLootTable(key);
        helper.assertTrue(loot != LootTable.EMPTY, "no loot table " + table);
        LootParams params = new LootParams.Builder(helper.getLevel())
                .withParameter(LootContextParams.ORIGIN, origin)
                .create(LootContextParamSets.CHEST);
        List<List<ItemStack>> out = new ArrayList<>();
        for (long seed = 0; seed < count; seed++) {
            out.add(loot.getRandomItems(params, seed));
        }
        return out;
    }

    private static void seedsInTheRuins(GameTestHelper helper) {
        TagKey<Item> seeds = TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "old_seeds"));
        for (List<ItemStack> roll : rolls(helper, "old_seeds", 64)) {
            helper.assertTrue(roll.size() == 1 && roll.getFirst().is(seeds) && roll.getFirst().getCount() <= 3, "seeds rolled " + roll);
        }
        for (String table : List.of("dwelling", "outpost")) {
            helper.assertTrue(rolls(helper, table, 256).stream().anyMatch(roll -> roll.stream().anyMatch(stack -> stack.is(seeds))), "no seeds in " + table);
        }
        helper.succeed();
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

    private static Map<String, Vec3> focusQuarters(GameTestHelper helper) {
        List<String> names = List.of("necropolis", "scholars", "garrison", "residential", "palace");
        Map<String, Vec3> origins = new LinkedHashMap<>();
        Map<String, QuarterState> quarters = new LinkedHashMap<>();
        for (int i = 0; i < names.size(); i++) {
            BlockPos at = helper.absolutePos(new BlockPos(3, 60 + i * 4, 3));
            origins.put(names.get(i), Vec3.atCenterOf(at));
            quarters.put(names.get(i), new QuarterState(names.get(i), names.get(i), at, List.of(new BoundingBox(at))));
        }
        QuarterState palace = quarters.remove("palace");
        BlockPos bottom = quarters.get("necropolis").anchorPos();
        KingdomRevivalData.get(helper.getLevel()).put(new KingdomRecord("dominion:focus_loot_test", "dominion", bottom,
                BoundingBox.fromCorners(bottom, palace.anchorPos()), palace, quarters));
        return origins;
    }

    private static void focusLootStaysInItsQuarter(GameTestHelper helper) {
        Map<String, Vec3> origins = focusQuarters(helper);
        origins.put("no", helper.absoluteVec(new Vec3(0, 60, 0)));
        for (FocusDrop drop : FOCUS_DROPS) {
            Item item = drop.item().get();
            origins.forEach((quarter, origin) -> {
                List<List<ItemStack>> all = rolls(helper, drop.table(), 400, origin);
                List<ItemStack> found = all.stream().flatMap(List::stream).filter(s -> s.is(item)).toList();
                double seen = found.size() / (double) all.size();
                double chance = quarter.equals(drop.quarter()) ? drop.chance() : 0;
                boolean fits = chance == 0 || chance == 1 ? seen == chance : Math.abs(seen - chance) < 0.08;
                helper.assertTrue(fits, drop.table() + " gave " + item + " in " + seen + " of rolls in " + quarter + " quarter, wanted " + chance);
                if (item == VaelithItems.WARDEN_CREST.get()) {
                    helper.assertTrue(found.stream().allMatch(s -> s.getCount() == 2 || s.getCount() == 3), drop.table() + " gave a crest stack outside 2 to 3");
                }
            });
        }
        helper.succeed();
    }

    private static void focusItemsMatchTheirQuarter(GameTestHelper helper) {
        Map<String, Item> items = Map.of(
                "necropolis", VaelithItems.BELL_SHARD.get(),
                "scholars", VaelithItems.STAR_PRISM.get(),
                "garrison", VaelithItems.IRON_INSIGNIA.get(),
                "residential", VaelithItems.HEARTH_TOKEN.get(),
                "palace", VaelithItems.WARDEN_CREST.get());
        items.forEach((quarter, item) -> tagHolds(helper, EngineRegistry.INSTANCE.get("dominion", quarter).focusItemTag(), item));
        helper.succeed();
    }

    private static void dwellingRowHasAChest(GameTestHelper helper) {
        place(helper, "kingdom/dwelling_row", "dominion");
        ServerLevel level = helper.getLevel();
        List<BlockPos> chests = new ArrayList<>();
        helper.forEveryBlockInStructure(pos -> {
            if (level.getBlockEntity(helper.absolutePos(pos)) instanceof RandomizableContainer) {
                chests.add(pos.immutable());
            }
        });
        BlockPos corner = new BlockPos(2, 2, 2);
        helper.assertTrue(chests.equals(List.of(corner)), "dwelling row has chests at " + chests);
        BlockPos abs = helper.absolutePos(corner);
        ResourceKey<LootTable> key = ResourceKey.create(Registries.LOOT_TABLE, ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "chests/dwelling"));
        ResourceKey<LootTable> table = ((RandomizableContainer) level.getBlockEntity(abs)).getLootTable();
        helper.assertTrue(key.equals(table), "dwelling chest rolls " + table);
        helper.assertTrue(!ChestBlock.isChestBlockedAt(level, abs), "dwelling chest can't open");
        helper.succeed();
    }

    private static void astrolabeWaits(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ServerPlayer player = listener(helper);
        ItemStack astrolabe = new ItemStack(VaelithItems.DEPTH_ASTROLABE.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, astrolabe);
        player.getInventory().setItem(1, new ItemStack(Items.AMETHYST_SHARD, 3));
        Supplier<Integer> shards = () -> player.getInventory().countItem(Items.AMETHYST_SHARD);

        CompletableFuture<BlockPos> found = new CompletableFuture<>();
        DepthAstrolabeItem.turn(level, player, found, DepthAstrolabeItem.FUEL, 1);
        InteractionResult again = astrolabe.use(level, player, InteractionHand.MAIN_HAND).getResult();
        helper.assertTrue(again == InteractionResult.FAIL && shards.get() == 3, "used while the rings turn: " + again + ", " + shards.get() + " shards left");
        found.complete(player.blockPosition().offset(500, 0, 0));
        helper.assertTrue(shards.get() == 2, "a found site left " + shards.get() + " shards");

        CompletableFuture<BlockPos> nothing = new CompletableFuture<>();
        DepthAstrolabeItem.turn(level, player, nothing, DepthAstrolabeItem.FUEL, 1);
        nothing.complete(null);
        helper.assertTrue(shards.get() == 2, "finding nothing left " + shards.get() + " shards");

        CompletableFuture<BlockPos> broken = new CompletableFuture<>();
        DepthAstrolabeItem.turn(level, player, broken, DepthAstrolabeItem.FUEL, 1);
        broken.completeExceptionally(new IllegalStateException("broken on purpose by a test"));
        InteractionResult after = astrolabe.use(level, player, InteractionHand.MAIN_HAND).getResult();
        helper.assertTrue(after == InteractionResult.CONSUME, "stuck after a search broke: " + after);

        CompletableFuture<BlockPos> late = new CompletableFuture<>();
        DepthAstrolabeItem.turn(level, player, late, DepthAstrolabeItem.FUEL, 1);
        level.getServer().getPlayerList().remove(player);
        late.complete(player.blockPosition());
        helper.assertTrue(shards.get() == 2, "a player who left paid, " + shards.get() + " shards left");
        helper.succeed();
    }

    private static void structureSearch(GameTestHelper helper) {
        ServerLevel nether = helper.getLevel().getServer().getLevel(Level.NETHER);
        BlockPos from = new BlockPos(1000, 64, -3000);
        CompletableFuture<StructureSearch.Candidate> search = CompletableFuture.supplyAsync(
                () -> StructureSearch.scan(nether, StructureSearch.candidates(nether, StructureTags.RUINED_PORTAL, from).iterator()));
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(search.isDone(), "still searching"))
                .thenExecute(() -> {
                    StructureSearch.Candidate found = search.join();
                    helper.assertTrue(found != null, "no portal in the whole nether");
                    double reach = Math.sqrt(found.chunk().getWorldPosition().atY(0).distSqr(from.atY(0)));
                    for (StructureSearch.Candidate c : StructureSearch.candidates(nether, StructureTags.RUINED_PORTAL, from)) {
                        double distance = Math.sqrt(c.chunk().getWorldPosition().atY(0).distSqr(from.atY(0)));
                        boolean here = c.structures().stream().anyMatch(s ->
                                nether.structureManager().checkStructurePresence(c.chunk(), s.value(), c.placement(), false) != StructureCheckResult.START_NOT_PRESENT);
                        if (c.chunk().equals(found.chunk())) {
                            helper.assertTrue(here, "vanilla has no portal at " + c.chunk());
                            break;
                        }
                        helper.assertTrue(distance <= reach && !here, "found " + found.chunk() + ", but " + c.chunk() + " is nearer");
                    }
                })
                .thenSucceed();
    }

    private static void searchSkipsVisited(GameTestHelper helper) {
        ServerLevel nether = helper.getLevel().getServer().getLevel(Level.NETHER);
        BlockPos from = new BlockPos(-2000, 64, 1000);
        CompletableFuture<List<StructureSearch.Candidate>> search = CompletableFuture.supplyAsync(() -> {
            StructureSearch.Candidate near = StructureSearch.scan(nether, StructureSearch.candidates(nether, StructureTags.RUINED_PORTAL, from).iterator());
            LongSet visited = LongSet.of(near.chunk().toLong());
            return List.of(near, StructureSearch.scan(nether, StructureSearch.candidates(nether, StructureTags.RUINED_PORTAL, from, visited).iterator()));
        });
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(search.isDone(), "still searching"))
                .thenExecute(() -> {
                    ChunkPos near = search.join().getFirst().chunk();
                    ChunkPos next = search.join().getLast().chunk();
                    helper.assertFalse(next.equals(near), "visited " + near + " and got it again");
                    helper.assertTrue(next.getWorldPosition().atY(0).distSqr(from.atY(0)) >= near.getWorldPosition().atY(0).distSqr(from.atY(0)),
                            next + " is nearer than the first answer " + near);
                })
                .thenSucceed();
    }

    private static void cityFoundByItsPortal(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos origin = helper.absolutePos(new BlockPos(1, 2, 1));
        BlockPos located = origin.offset(3, 0, 5);
        LevelChunk chunk = level.getChunkAt(origin);
        for (String city : GameTestKit.PALETTES) {
            KingdomCavernPiece cavern = GameTestKit.cavern(level, city, origin, 30, 40);
            Structure kingdom = GameTestKit.kingdom(level, city);
            StructureStart start = new StructureStart(kingdom, chunk.getPos(), 0, new PiecesContainer(List.of(cavern)));
            helper.assertTrue(StructureSearch.wayIn(start, located).equals(origin.offset(0, 0, 40)), city + " is found at " + StructureSearch.wayIn(start, located));

            StructureStart open = KingdomGameTests.start(level, city, chunk.getPos());
            BlockPos entrance = open.getPieces().stream().filter(KingdomRuinPiece.class::isInstance).map(ruin -> ((KingdomRuinPiece) ruin).entrance()).findFirst().orElseThrow();
            helper.assertTrue(StructureSearch.wayIn(open, located).equals(entrance), city + " has a ruin and is found at " + StructureSearch.wayIn(open, located));

            chunk.setStartForStructure(kingdom, start);
            chunk.addReferenceForStructure(kingdom, chunk.getPos().toLong());
            ServerPlayer visitor = listener(helper);
            visitor.setPos(Vec3.atBottomCenterOf(origin));
            VisitedSites sites = new VisitedSites();
            sites.visit(level, visitor);
            chunk.setAllStarts(Map.of());
            chunk.setAllReferences(Map.of());
            helper.assertTrue(sites.of(visitor).equals(LongSet.of(chunk.getPos().toLong())), "remembers " + sites.of(visitor) + " and not the chunk the city starts in");
        }
        StructureStart other = new StructureStart(GameTestKit.kingdom(level, "dominion"), chunk.getPos(), 0, new PiecesContainer(List.of(new BuriedTreasurePieces.BuriedTreasurePiece(origin))));
        helper.assertTrue(StructureSearch.wayIn(other, located).equals(located), "a site without a portal is found at " + StructureSearch.wayIn(other, located));
        helper.succeed();
    }

    private static void standingInASiteMarksIt(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos inside = helper.absolutePos(new BlockPos(1, 2, 1));
        LevelChunk chunk = level.getChunkAt(inside);
        Structure catacomb = level.registryAccess().registryOrThrow(Registries.STRUCTURE)
                .get(ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "dominion_catacomb"));
        chunk.setStartForStructure(catacomb, new StructureStart(catacomb, chunk.getPos(), 0,
                new PiecesContainer(List.of(new BuriedTreasurePieces.BuriedTreasurePiece(inside)))));
        chunk.addReferenceForStructure(catacomb, chunk.getPos().toLong());

        ServerPlayer visitor = listener(helper);
        ServerPlayer passerby = listener(helper);
        VisitedSites sites = new VisitedSites();
        visitor.setPos(Vec3.atBottomCenterOf(inside));
        passerby.setPos(Vec3.atBottomCenterOf(inside.above(3)));
        sites.visit(level, visitor);
        sites.visit(level, passerby);
        chunk.setAllStarts(Map.of());
        chunk.setAllReferences(Map.of());

        helper.assertTrue(sites.of(visitor).equals(LongSet.of(chunk.getPos().toLong())), "visitor has been to " + sites.of(visitor));
        helper.assertTrue(sites.of(passerby).isEmpty(), "standing above counted as a visit");
        VisitedSites loaded = VisitedSites.load(sites.save(new CompoundTag(), level.registryAccess()), level.registryAccess());
        helper.assertTrue(loaded.of(visitor).equals(sites.of(visitor)), "forgotten after a restart: " + loaded.of(visitor));
        helper.succeed();
    }

    private static void astrolabeTakesFocusFromTheOtherHand(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        focusQuarters(helper);
        ServerPlayer player = listener(helper);
        Vec3 stand = helper.absoluteVec(new Vec3(3.5, 2, 3.5));
        player.setPos(stand.x, stand.y, stand.z);
        ItemStack astrolabe = new ItemStack(VaelithItems.DEPTH_ASTROLABE.get());
        ItemStack shards = new ItemStack(VaelithItems.BELL_SHARD.get(), 2);
        player.setItemInHand(InteractionHand.MAIN_HAND, astrolabe);
        player.getInventory().setItem(1, shards);
        InteractionResult packed = astrolabe.use(level, player, InteractionHand.MAIN_HAND).getResult();
        helper.assertTrue(packed == InteractionResult.FAIL && shards.getCount() == 2, "shards in the pack: " + packed + ", " + shards.getCount() + " left");
        player.getInventory().setItem(1, ItemStack.EMPTY);
        player.setItemInHand(InteractionHand.OFF_HAND, shards);
        InteractionResult offhand = astrolabe.use(level, player, InteractionHand.MAIN_HAND).getResult();
        helper.assertTrue(offhand == InteractionResult.CONSUME && shards.getCount() == 1, "shards in the off hand: " + offhand + ", " + shards.getCount() + " left");
        player.getCooldowns().removeCooldown(astrolabe.getItem());
        player.setItemInHand(InteractionHand.MAIN_HAND, shards);
        player.setItemInHand(InteractionHand.OFF_HAND, astrolabe);
        InteractionResult swapped = astrolabe.use(level, player, InteractionHand.OFF_HAND).getResult();
        helper.assertTrue(swapped == InteractionResult.CONSUME && shards.isEmpty(), "shard in the main hand: " + swapped + ", " + shards.getCount() + " left");
        level.getServer().getPlayerList().remove(player);
        helper.succeed();
    }
}
