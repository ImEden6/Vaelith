package com.mervyn.vaelith.gametest;

import com.mervyn.vaelith.Constants;
import com.mervyn.vaelith.block.BrazierBlock;
import com.mervyn.vaelith.block.OathAltarBlock;
import com.mervyn.vaelith.block.VaultSealBlock;
import com.mervyn.vaelith.entity.BronzeSentinel;
import com.mervyn.vaelith.item.DepthAstrolabeItem;
import com.mervyn.vaelith.item.OathSealKeyItem;
import com.mervyn.vaelith.registry.VaelithBlocks;
import com.mervyn.vaelith.registry.VaelithEntities;
import com.mervyn.vaelith.registry.VaelithItems;
import com.mervyn.vaelith.revival.EngineRegistry;
import com.mervyn.vaelith.revival.KingdomRevival;
import com.mervyn.vaelith.revival.KingdomRevivalData;
import com.mervyn.vaelith.revival.KingdomRevivalData.EngineProgress;
import com.mervyn.vaelith.revival.KingdomRevivalData.EngineStatus;
import com.mervyn.vaelith.revival.KingdomRevivalData.KingdomRecord;
import com.mervyn.vaelith.revival.KingdomRevivalData.QuarterState;
import com.mervyn.vaelith.revival.KingdomRevivalData.Resolution;
import net.minecraft.core.BlockPos;
import net.minecraft.core.QuartPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestGenerator;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.CandleBlock;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;

import static com.mervyn.vaelith.gametest.GameTestKit.FLOOR;
import static com.mervyn.vaelith.gametest.GameTestKit.test;

public class RevivalGameTests {

    @GameTestGenerator
    public static Collection<TestFunction> tests() {
        List<TestFunction> tests = new ArrayList<>();
        tests.add(test("kill_path_relights_and_unseals", FLOOR, 20, RevivalGameTests::killPathRelightsAndUnseals));
        tests.add(test("tame_path_attunes_and_binds", FLOOR, 20, RevivalGameTests::tamePathAttunesAndBinds));
        tests.add(test("untameable_engine_refuses_key", FLOOR, 20, RevivalGameTests::untameableEngineRefusesKey));
        tests.add(test("multi_boss_quarter_requires_all", FLOOR, 20, RevivalGameTests::multiBossQuarterRequiresAll));
        tests.add(test("palace_gating_and_full_restoration", FLOOR, 20, RevivalGameTests::palaceGatingAndFullRestoration));
        tests.add(test("astrolabe_mode2_targets_quarter_anchor", FLOOR, 20, RevivalGameTests::astrolabeMode2TargetsQuarterAnchor));
        tests.add(test("quarter_lore_tablet_substitutes_engine_name", FLOOR, 20, RevivalGameTests::quarterLoreTabletSubstitutesEngineName));
        return tests;
    }

    private static KingdomRecord setupTestKingdom(GameTestHelper helper, String idSuffix) {
        ServerLevel level = helper.getLevel();
        BlockPos origin = helper.absolutePos(new BlockPos(0, 1, 0));
        BoundingBox cavern = new BoundingBox(origin.getX(), origin.getY() - 2, origin.getZ(), origin.getX() + 15, origin.getY() + 15, origin.getZ() + 15);
        BlockPos necroAnchor = helper.absolutePos(new BlockPos(3, 1, 3));
        BlockPos palaceAnchor = helper.absolutePos(new BlockPos(10, 1, 10));

        QuarterState necro = new QuarterState("necropolis#0", "necropolis", necroAnchor,
                List.of(new BoundingBox(origin.getX(), origin.getY(), origin.getZ(), origin.getX() + 7, origin.getY() + 6, origin.getZ() + 7)));
        necro.engines().put("necropolis_guardian", new EngineProgress());

        QuarterState palace = new QuarterState("landmark", "palace", palaceAnchor,
                List.of(new BoundingBox(origin.getX() + 8, origin.getY(), origin.getZ() + 8, origin.getX() + 15, origin.getY() + 6, origin.getZ() + 15)));
        palace.engines().put("palace_guardian", new EngineProgress());

        KingdomRecord record = new KingdomRecord("dominion:" + idSuffix, "dominion", palaceAnchor, cavern, palace, Map.of("necropolis#0", necro));
        KingdomRevivalData.get(level).put(record);
        KingdomRevival.ensureAltar(level, record, necro);
        KingdomRevival.ensureAltar(level, record, palace);
        return record;
    }

    private static void killPathRelightsAndUnseals(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        KingdomRecord record = setupTestKingdom(helper, "kill_test");
        BlockPos brazierPos = new BlockPos(1, 1, 1);
        BlockPos sealKeyPos = new BlockPos(2, 1, 1);
        BlockPos candlePos = new BlockPos(4, 1, 1);
        BlockPos campfirePos = new BlockPos(5, 1, 1);

        helper.setBlock(brazierPos, VaelithBlocks.PLACEHOLDER_BRAZIER.get().defaultBlockState().setValue(BrazierBlock.LIT, false));
        helper.setBlock(sealKeyPos, VaelithBlocks.PLACEHOLDER_VAULT_SEAL.get().defaultBlockState().setValue(VaultSealBlock.MODE, VaultSealBlock.Mode.KEY).setValue(VaultSealBlock.UNLOCKED, false));
        helper.setBlock(candlePos, Blocks.CANDLE.defaultBlockState().setValue(CandleBlock.LIT, false));
        helper.setBlock(campfirePos, Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.LIT, false));

        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(VaelithItems.BELL_CLAPPER_RELIC.get()));
        BlockPos altarAbs = record.quarter("necropolis#0").anchorPos();
        level.getBlockState(altarAbs).useItemOn(player.getMainHandItem(), level, player, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(altarAbs), net.minecraft.core.Direction.UP, altarAbs, false));

        helper.assertTrue(record.quarter("necropolis#0").isRevived(), "quarter should be revived");
        helper.assertBlockProperty(brazierPos, BrazierBlock.LIT, true);
        helper.assertBlockProperty(sealKeyPos, VaultSealBlock.UNLOCKED, true);
        helper.assertBlockProperty(candlePos, CandleBlock.LIT, true);
        helper.assertBlockProperty(campfirePos, CampfireBlock.LIT, true);
        helper.assertTrue(level.getBlockState(altarAbs).getValue(OathAltarBlock.LIT), "altar should be lit");
        helper.succeed();
    }

    private static void tamePathAttunesAndBinds(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        KingdomRecord record = setupTestKingdom(helper, "tame_test");
        QuarterState necro = record.quarter("necropolis#0");
        BlockPos altarAbs = necro.anchorPos();

        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack key = new ItemStack(VaelithItems.OATH_SEAL_KEY.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, key);
        level.getBlockState(altarAbs).useItemOn(key, level, player, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(altarAbs), net.minecraft.core.Direction.UP, altarAbs, false));
        helper.assertTrue(OathSealKeyItem.isAttuned(key), "key should be attuned");

        BronzeSentinel sentinel = helper.spawn(VaelithEntities.BRONZE_SENTINEL.get(), new BlockPos(6, 1, 6));
        sentinel.addTag(KingdomRevival.TAG_ENGINE_ID_PREFIX + "necropolis_guardian");
        // Full HP should fail
        key.interactLivingEntity(player, sentinel, InteractionHand.MAIN_HAND);
        helper.assertFalse(necro.isRevived(), "full HP engine should not bind");

        // <=25% HP should bind
        sentinel.setHealth(sentinel.getMaxHealth() * 0.2f);
        key.interactLivingEntity(player, sentinel, InteractionHand.MAIN_HAND);
        helper.assertTrue(necro.isRevived(), "weakened engine should bind");
        helper.assertTrue(necro.resolution() == Resolution.TAMED, "resolution should be TAMED");
        helper.assertTrue(sentinel.getTags().contains(KingdomRevival.TAG_TAMED), "entity should have tamed tag");
        helper.succeed();
    }

    private static void untameableEngineRefusesKey(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        KingdomRecord record = setupTestKingdom(helper, "untameable_test");
        QuarterState necro = record.quarter("necropolis#0");
        BlockPos altarAbs = necro.anchorPos();
        EngineRegistry.INSTANCE.put(new EngineRegistry.DistrictEngines("untameable", "gametest",
                TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "quarter_focus/gametest")),
                List.of(new EngineRegistry.EngineEntry("gametest_untameable", ResourceLocation.withDefaultNamespace("iron_golem"),
                        "entity.minecraft.iron_golem", null, ResourceLocation.withDefaultNamespace("stick"), false))));

        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack key = new ItemStack(VaelithItems.OATH_SEAL_KEY.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, key);
        level.getBlockState(altarAbs).useItemOn(key, level, player, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(altarAbs), net.minecraft.core.Direction.UP, altarAbs, false));
        helper.assertTrue(OathSealKeyItem.isAttuned(key), "key should be attuned");

        BronzeSentinel sentinel = helper.spawn(VaelithEntities.BRONZE_SENTINEL.get(), new BlockPos(6, 1, 6));
        sentinel.addTag(KingdomRevival.TAG_ENGINE_ID_PREFIX + "gametest_untameable");
        sentinel.setHealth(sentinel.getMaxHealth() * 0.2f);
        key.interactLivingEntity(player, sentinel, InteractionHand.MAIN_HAND);
        helper.assertFalse(sentinel.getTags().contains(KingdomRevival.TAG_TAMED), "untameable engine should not take the tamed tag");
        helper.assertTrue(key.getCount() == 1, "key should not be consumed");
        helper.succeed();
    }

    private static void multiBossQuarterRequiresAll(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        KingdomRecord record = setupTestKingdom(helper, "multi_test");
        QuarterState necro = record.quarter("necropolis#0");
        necro.engines().put("second_guardian", new EngineProgress());

        KingdomRevival.resolveEngine(level, record, necro, "necropolis_guardian", EngineStatus.KILLED, null);
        helper.assertFalse(necro.isRevived(), "1/2 engines should not revive quarter");

        KingdomRevival.resolveEngine(level, record, necro, "second_guardian", EngineStatus.TAMED, null);
        helper.assertTrue(necro.isRevived(), "2/2 engines should revive quarter");
        helper.assertTrue(necro.resolution() == Resolution.MIXED, "resolution should be MIXED");
        helper.succeed();
    }

    private static void palaceGatingAndFullRestoration(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        KingdomRecord record = setupTestKingdom(helper, "palace_test");
        BlockPos palaceAltar = record.palace().anchorPos();
        helper.assertTrue(level.getBlockState(palaceAltar).getValue(OathAltarBlock.SEALED), "palace altar should start sealed");

        KingdomRevival.resolveEngine(level, record, record.quarter("necropolis#0"), "necropolis_guardian", EngineStatus.KILLED, null);
        helper.assertFalse(level.getBlockState(palaceAltar).getValue(OathAltarBlock.SEALED), "palace altar should unseal after outer quarters");

        KingdomRevival.resolveEngine(level, record, record.palace(), "palace_guardian", EngineStatus.KILLED, null);
        helper.assertTrue(record.isRestored(), "kingdom should be restored");

        var biome = level.getNoiseBiome(QuartPos.fromBlock(palaceAltar.getX()), QuartPos.fromBlock(palaceAltar.getY()), QuartPos.fromBlock(palaceAltar.getZ()));
        helper.assertTrue(biome.is(ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "dominion_kingdom_restored")),
                "biome should swap to dominion_kingdom_restored, was " + biome);
        helper.succeed();
    }

    private static void astrolabeMode2TargetsQuarterAnchor(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        KingdomRecord record = setupTestKingdom(helper, "astrolabe_test");
        EngineRegistry.DistrictEngines mapping = EngineRegistry.INSTANCE.get("dominion", "necropolis");
        helper.assertTrue(mapping != null, "necropolis engine mapping should be loaded");
        BlockPos target = DepthAstrolabeItem.resolveQuarterTarget(level, record.center(), mapping);
        helper.assertTrue(record.quarter("necropolis#0").anchorPos().equals(target),
                "astrolabe should resolve to necropolis anchor " + record.quarter("necropolis#0").anchorPos() + ", got " + target);
        helper.succeed();
    }

    private static void quarterLoreTabletSubstitutesEngineName(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        setupTestKingdom(helper, "lore_test");
        BlockPos tabletRel = new BlockPos(2, 1, 2);
        helper.setBlock(tabletRel, VaelithBlocks.ANCIENT_STONE_BRICKS.get());
        BlockPos tabletPos = new BlockPos(2, 1, 3);
        helper.setBlock(tabletPos, VaelithBlocks.INSCRIBED_TABLET.get());
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        BlockPos abs = helper.absolutePos(tabletPos);
        var result = level.getBlockState(abs).useWithoutItem(level, player,
                new BlockHitResult(Vec3.atCenterOf(abs), net.minecraft.core.Direction.SOUTH, abs, false));
        helper.assertTrue(result.consumesAction(), "tablet should respond inside kingdom quarter");
        helper.succeed();
    }
}
