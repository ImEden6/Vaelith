package com.mervyn.vaelith.gametest;

import com.mervyn.vaelith.Constants;
import com.mervyn.vaelith.block.BrazierBlock;
import com.mervyn.vaelith.block.OathAltarBlock;
import com.mervyn.vaelith.block.OathAltarBlockEntity;
import com.mervyn.vaelith.block.VaultSealBlock;
import com.mervyn.vaelith.entity.BronzeSentinel;
import com.mervyn.vaelith.item.DepthAstrolabeItem;
import com.mervyn.vaelith.item.OathSealKeyItem;
import com.mervyn.vaelith.platform.Services;
import com.mervyn.vaelith.registry.VaelithBlocks;
import com.mervyn.vaelith.registry.VaelithEntities;
import com.mervyn.vaelith.registry.VaelithItems;
import com.mervyn.vaelith.registry.VaelithStructures;
import com.mervyn.vaelith.revival.EngineRegistry;
import com.mervyn.vaelith.revival.KingdomRevival;
import com.mervyn.vaelith.revival.KingdomRevivalData;
import com.mervyn.vaelith.revival.KingdomRevivalData.EngineProgress;
import com.mervyn.vaelith.revival.KingdomRevivalData.EngineStatus;
import com.mervyn.vaelith.revival.KingdomRevivalData.KingdomRecord;
import com.mervyn.vaelith.revival.KingdomRevivalData.QuarterState;
import com.mervyn.vaelith.revival.KingdomRevivalData.Resolution;
import com.mervyn.vaelith.worldgen.kingdom.KingdomCavern;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.QuartPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestGenerator;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.commands.FillBiomeCommand;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.util.random.WeightedRandomList;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.CandleBlock;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.stream.Stream;

import static com.mervyn.vaelith.gametest.GameTestKit.FLOOR;
import static com.mervyn.vaelith.gametest.GameTestKit.listener;
import static com.mervyn.vaelith.gametest.GameTestKit.test;

public class RevivalGameTests {

    @GameTestGenerator
    public static Collection<TestFunction> tests() {
        List<TestFunction> tests = new ArrayList<>();
        if (!Services.PLATFORM.isModLoaded("beastwright")) {
            tests.add(test("tame_path_attunes_and_binds", FLOOR, 20, RevivalGameTests::tamePathAttunesAndBinds));
            tests.add(test("untameable_engine_refuses_key", FLOOR, 20, RevivalGameTests::untameableEngineRefusesKey));
            tests.add(test("summoned_guardian_drops_its_relic", FLOOR, 20, RevivalGameTests::summonedGuardianDropsItsRelic));
            tests.add(test("site_engine_matches_by_type", FLOOR, 20, RevivalGameTests::siteEngineMatchesByType));
            tests.add(alone("tamed_sentinel_stops_targeting_players", RevivalGameTests::tamedSentinelStopsTargetingPlayers));
        }
        tests.add(test("kill_path_relights_and_unseals", FLOOR, 20, RevivalGameTests::killPathRelightsAndUnseals));
        tests.add(test("celestial_altar_key_relic_seal", FLOOR, 20, RevivalGameTests::celestialAltarKeyRelicSeal));
        tests.add(test("ordinary_sentinel_drops_no_relic", FLOOR, 20, RevivalGameTests::ordinarySentinelDropsNoRelic));
        tests.add(test("seal_key_refuses_ordinary_sentinel", FLOOR, 20, RevivalGameTests::sealKeyRefusesOrdinarySentinel));
        tests.add(test("seal_key_refuses_other_quarters_guardian", FLOOR, 20, RevivalGameTests::sealKeyRefusesOtherQuartersGuardian));
        tests.add(test("multi_boss_quarter_requires_all", FLOOR, 20, RevivalGameTests::multiBossQuarterRequiresAll));
        tests.add(test("quarter_follows_its_new_bosses", FLOOR, 20, RevivalGameTests::quarterFollowsItsNewBosses));
        tests.add(test("palace_gating_and_full_restoration", FLOOR, 20, RevivalGameTests::palaceGatingAndFullRestoration));
        tests.add(test("astrolabe_mode2_targets_quarter_anchor", FLOOR, 20, RevivalGameTests::astrolabeMode2TargetsQuarterAnchor));
        tests.add(test("quarter_lore_tablet_substitutes_engine_name", FLOOR, 20, RevivalGameTests::quarterLoreTabletSubstitutesEngineName));
        tests.add(test("stale_chunk_catches_up_once", FLOOR, 20, RevivalGameTests::staleChunkCatchesUpOnce));
        tests.add(test("stale_chunk_swaps_biome_once", FLOOR, 20, RevivalGameTests::staleChunkSwapsBiomeOnce));
        tests.add(test("chunk_past_the_cavern_swaps_its_biome", FLOOR, 20, RevivalGameTests::chunkPastTheCavernSwapsItsBiome));
        tests.add(test("restored_kingdom_offers_no_monsters", FLOOR, 20, RevivalGameTests::restoredKingdomOffersNoMonsters));
        tests.add(alone("tamed_guardian_never_targets_itself", RevivalGameTests::tamedGuardianNeverTargetsItself));
        tests.add(alone("tamed_guardian_targets_zombie", RevivalGameTests::tamedGuardianTargetsZombie));
        tests.add(alone("tamed_guardian_moves_on_after_a_kill", RevivalGameTests::tamedGuardianMovesOnAfterAKill));
        tests.add(alone("tamed_guardians_leave_each_other_alone", RevivalGameTests::tamedGuardiansLeaveEachOtherAlone));
        tests.add(alone("tamed_slam_spares_players", helper -> slamBesidePlayer(helper, true)));
        tests.add(alone("tamed_slam_spares_tamed_guardians", RevivalGameTests::tamedSlamSparesTamedGuardians));
        tests.add(alone("untamed_slam_hits_players", helper -> slamBesidePlayer(helper, false)));
        return tests;
    }

    private static TestFunction alone(String name, Consumer<GameTestHelper> body) {
        return new TestFunction("vaelith_" + name, "vaelith." + name, FLOOR, 120, 0, true, body);
    }

    private static KingdomRecord setupTestKingdom(GameTestHelper helper, String theme, String idSuffix) {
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

        KingdomRecord record = new KingdomRecord(theme + ":" + idSuffix, theme, palaceAnchor, cavern, palace, Map.of("necropolis#0", necro));
        KingdomRevivalData.get(level).put(record);
        KingdomRevival.ensureAltar(level, record, necro);
        KingdomRevival.ensureAltar(level, record, palace);
        return record;
    }

    private static void killPathRelightsAndUnseals(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        KingdomRecord record = setupTestKingdom(helper, "dominion", "kill_test");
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

    private static void celestialAltarKeyRelicSeal(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        KingdomRecord record = setupTestKingdom(helper, "celestial", "altar_test");
        QuarterState necro = record.quarter("necropolis#0");
        BlockPos necroAltar = necro.anchorPos();
        BlockPos palaceAltar = record.palace().anchorPos();
        Block altar = VaelithBlocks.CELESTIAL_OATH_ALTAR.get();
        helper.assertTrue(level.getBlockState(necroAltar).is(altar) && level.getBlockState(palaceAltar).is(altar), "both anchors should hold the celestial altar");
        helper.assertTrue(level.getBlockState(palaceAltar).getValue(OathAltarBlock.SEALED), "palace altar should start sealed");

        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack key = new ItemStack(VaelithItems.OATH_SEAL_KEY.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, key);
        level.getBlockState(palaceAltar).useItemOn(key, level, player, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(palaceAltar), Direction.UP, palaceAltar, false));
        helper.assertFalse(OathSealKeyItem.isAttuned(key), "sealed altar should leave the key unattuned");
        level.getBlockState(necroAltar).useItemOn(key, level, player, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(necroAltar), Direction.UP, necroAltar, false));
        helper.assertTrue(OathSealKeyItem.isAttuned(key), "key should be attuned");

        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(VaelithItems.BELL_CLAPPER_RELIC.get()));
        level.getBlockState(necroAltar).useItemOn(player.getMainHandItem(), level, player, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(necroAltar), Direction.UP, necroAltar, false));
        helper.assertTrue(necro.isRevived(), "quarter should be revived");
        helper.assertTrue(level.getBlockEntity(necroAltar) instanceof OathAltarBlockEntity entity && entity.placedRelics().size() == 1, "altar should hold the relic");
        helper.assertTrue(player.getMainHandItem().isEmpty(), "relic should leave the hand");
        helper.assertTrue(level.getBlockState(necroAltar).is(altar) && level.getBlockState(necroAltar).getValue(OathAltarBlock.LIT), "altar is " + level.getBlockState(necroAltar));
        helper.assertTrue(level.getBlockState(palaceAltar).is(altar) && !level.getBlockState(palaceAltar).getValue(OathAltarBlock.SEALED), "palace altar is " + level.getBlockState(palaceAltar));
        helper.succeed();
    }

    private static void tamePathAttunesAndBinds(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        KingdomRecord record = setupTestKingdom(helper, "dominion", "tame_test");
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
        KingdomRecord record = setupTestKingdom(helper, "dominion", "untameable_test");
        QuarterState necro = record.quarter("necropolis#0");
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack key = attunedKey(record, necro);
        BronzeSentinel sentinel = weakSentinel(helper);
        sentinel.addTag(KingdomRevival.TAG_ENGINE_ID_PREFIX + "necropolis_guardian");

        withNecropolisEngine(null, false, () -> key.interactLivingEntity(player, sentinel, InteractionHand.MAIN_HAND));
        helper.assertFalse(sentinel.getTags().contains(KingdomRevival.TAG_TAMED), "untameable engine should not take the tamed tag");
        assertRefused(helper, key, necro, "untameable engine");

        key.interactLivingEntity(player, sentinel, InteractionHand.MAIN_HAND);
        helper.assertTrue(necro.isRevived(), "the same engine should bind once it is tameable");
        helper.succeed();
    }

    private static ItemStack attunedKey(KingdomRecord record, QuarterState quarter) {
        ItemStack key = new ItemStack(VaelithItems.OATH_SEAL_KEY.get());
        OathSealKeyItem.attune(key, record.kingdomId(), quarter.quarterId(), quarter.districtType(), quarter.anchorPos());
        return key;
    }

    private static BronzeSentinel weakSentinel(GameTestHelper helper) {
        BronzeSentinel sentinel = helper.spawn(VaelithEntities.BRONZE_SENTINEL.get(), new BlockPos(5, 2, 5));
        sentinel.setHealth(sentinel.getMaxHealth() * 0.2f);
        return sentinel;
    }

    private static void withNecropolisEngine(TagKey<Structure> site, boolean tameable, Runnable body) {
        EngineRegistry.DistrictEngines shipped = EngineRegistry.INSTANCE.get("dominion", "necropolis");
        EngineRegistry.EngineEntry entry = shipped.engines().getFirst();
        EngineRegistry.INSTANCE.put(new EngineRegistry.DistrictEngines(shipped.district(), shipped.theme(), shipped.focusItemTag(),
                List.of(new EngineRegistry.EngineEntry(entry.id(), entry.entityType(), entry.displayName(), site, entry.relicItem(), tameable)), false));
        try {
            body.run();
        } finally {
            EngineRegistry.INSTANCE.put(shipped);
        }
    }

    private static void withTwinEngines(Runnable body) {
        EngineRegistry.DistrictEngines shipped = EngineRegistry.INSTANCE.get("dominion", "necropolis");
        EngineRegistry.EngineEntry old = shipped.engines().getFirst();
        EngineRegistry.INSTANCE.put(new EngineRegistry.DistrictEngines(shipped.district(), shipped.theme(), shipped.focusItemTag(),
                Stream.of("first_twin", "second_twin").map(id -> new EngineRegistry.EngineEntry(id, old.entityType(), old.displayName(), null, old.relicItem(), true)).toList(), false));
        try {
            body.run();
        } finally {
            EngineRegistry.INSTANCE.put(shipped);
        }
    }

    private static void quarterFollowsItsNewBosses(GameTestHelper helper) {
        KingdomRecord record = setupTestKingdom(helper, "dominion", "new_bosses_test");
        QuarterState necro = record.quarter("necropolis#0");
        withTwinEngines(() -> {
            helper.assertTrue(necro.engines().keySet().equals(Set.of("necropolis_guardian")), "the kingdom should start with its old guardian");
            KingdomRevival.followBosses(record, necro);
            helper.assertTrue(necro.engines().keySet().equals(Set.of("first_twin", "second_twin")), "the quarter waits for " + necro.engines().keySet());
        });
        KingdomRevival.followBosses(record, necro);
        helper.assertTrue(necro.engines().keySet().equals(Set.of("necropolis_guardian")), "without the twins it should want its guardian back, not " + necro.engines().keySet());
        helper.succeed();
    }

    private static void assertRefused(GameTestHelper helper, ItemStack key, QuarterState quarter, String what) {
        helper.assertTrue(key.getCount() == 1, what + " should not consume the key");
        helper.assertTrue(quarter.engines().keySet().equals(Set.of("necropolis_guardian")), what + " left engines " + quarter.engines().keySet());
        helper.assertFalse(quarter.engines().get("necropolis_guardian").isResolved(), what + " should leave the real engine pending");
    }

    private static List<ItemStack> relicsAround(GameTestHelper helper, BlockPos abs) {
        return helper.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(abs).inflate(3)).stream()
                .map(ItemEntity::getItem)
                .filter(stack -> EngineRegistry.INSTANCE.findByRelic(stack) != null)
                .toList();
    }

    private static void summonedGuardianDropsItsRelic(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        QuarterState necro = setupTestKingdom(helper, "dominion", "guardian_death_test").quarter("necropolis#0");
        BlockPos altar = necro.anchorPos();
        level.getBlockState(altar).useWithoutItem(level, helper.makeMockPlayer(GameType.SURVIVAL),
                new BlockHitResult(Vec3.atCenterOf(altar), Direction.UP, altar, false));
        UUID summoned = necro.engines().get("necropolis_guardian").boundEntityUuid();
        helper.assertTrue(summoned != null, "altar should summon the guardian");

        level.getEntity(summoned).kill();
        List<ItemStack> relics = relicsAround(helper, altar);
        helper.assertTrue(relics.size() == 1 && relics.getFirst().is(VaelithItems.BELL_CLAPPER_RELIC.get()),
                "guardian should drop one bell clapper, dropped " + relics);
        helper.succeed();
    }

    private static void ordinarySentinelDropsNoRelic(GameTestHelper helper) {
        BronzeSentinel sentinel = weakSentinel(helper);
        sentinel.kill();
        helper.assertTrue(sentinel.isDeadOrDying(), "sentinel should be dead");
        List<ItemStack> relics = relicsAround(helper, sentinel.blockPosition());
        helper.assertTrue(relics.isEmpty(), "ordinary sentinel dropped " + relics);
        helper.succeed();
    }

    private static void siteEngineMatchesByType(GameTestHelper helper) {
        KingdomRecord record = setupTestKingdom(helper, "dominion", "site_engine_test");
        QuarterState necro = record.quarter("necropolis#0");
        TagKey<Structure> site = TagKey.create(Registries.STRUCTURE, ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "major_sites"));
        withNecropolisEngine(site, true, () -> {
            BronzeSentinel killed = weakSentinel(helper);
            killed.kill();
            List<ItemStack> relics = relicsAround(helper, killed.blockPosition());
            helper.assertTrue(relics.size() == 1 && relics.getFirst().is(VaelithItems.BELL_CLAPPER_RELIC.get()),
                    "untagged site engine should drop one bell clapper, dropped " + relics);

            ItemStack key = attunedKey(record, necro);
            key.interactLivingEntity(helper.makeMockPlayer(GameType.SURVIVAL), weakSentinel(helper), InteractionHand.MAIN_HAND);
            helper.assertTrue(necro.resolution() == Resolution.TAMED, "untagged site engine should bind");
        });
        helper.succeed();
    }

    private static void sealKeyRefusesOrdinarySentinel(GameTestHelper helper) {
        KingdomRecord record = setupTestKingdom(helper, "dominion", "ordinary_key_test");
        QuarterState necro = record.quarter("necropolis#0");
        ItemStack key = attunedKey(record, necro);
        BronzeSentinel sentinel = weakSentinel(helper);
        key.interactLivingEntity(helper.makeMockPlayer(GameType.SURVIVAL), sentinel, InteractionHand.MAIN_HAND);
        assertRefused(helper, key, necro, "ordinary sentinel");
        helper.assertTrue(sentinel.getTags().isEmpty(), "ordinary sentinel picked up tags " + sentinel.getTags());
        sentinel.discard();
        helper.succeed();
    }

    private static void sealKeyRefusesOtherQuartersGuardian(GameTestHelper helper) {
        KingdomRecord neighbour = setupTestKingdom(helper, "dominion", "other_key_neighbour");
        KingdomRecord record = setupTestKingdom(helper, "dominion", "other_key_test");
        QuarterState necro = record.quarter("necropolis#0");
        QuarterState twin = new QuarterState("necropolis#1", "necropolis", necro.anchorPos(), necro.pieceBounds());
        ItemStack key = attunedKey(record, necro);

        assertGuardianRefused(helper, key, necro, record, record.palace(), "palace guardian");
        assertGuardianRefused(helper, key, necro, record, twin, "second necropolis guardian");
        assertGuardianRefused(helper, key, necro, neighbour, neighbour.quarter("necropolis#0"), "other kingdom's guardian");
        helper.succeed();
    }

    private static void assertGuardianRefused(GameTestHelper helper, ItemStack key, QuarterState attuned, KingdomRecord owner, QuarterState home, String what) {
        EngineRegistry.EngineEntry entry = EngineRegistry.INSTANCE.get("dominion", home.districtType()).engines().getFirst();
        LivingEntity guardian = (LivingEntity) KingdomRevival.spawnFallbackGuardian(helper.getLevel(), owner, home, entry);
        guardian.setHealth(guardian.getMaxHealth() * 0.2f);
        Set<String> tags = Set.copyOf(guardian.getTags());
        key.interactLivingEntity(helper.makeMockPlayer(GameType.SURVIVAL), guardian, InteractionHand.MAIN_HAND);
        assertRefused(helper, key, attuned, what);
        helper.assertTrue(guardian.getTags().equals(tags), what + " tags changed to " + guardian.getTags());
        guardian.discard();
    }

    private static void multiBossQuarterRequiresAll(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        KingdomRecord record = setupTestKingdom(helper, "dominion", "multi_test");
        QuarterState necro = record.quarter("necropolis#0");
        withTwinEngines(() -> {
            KingdomRevival.resolveEngine(level, record, necro, "first_twin", EngineStatus.KILLED, null);
            helper.assertFalse(necro.isRevived(), "1/2 engines should not revive quarter");

            KingdomRevival.resolveEngine(level, record, necro, "second_twin", EngineStatus.TAMED, null);
            helper.assertTrue(necro.isRevived(), "2/2 engines should revive quarter");
        });
        helper.assertTrue(necro.resolution() == Resolution.MIXED, "resolution should be MIXED");
        helper.succeed();
    }

    private static void palaceGatingAndFullRestoration(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        KingdomRecord record = setupTestKingdom(helper, "dominion", "palace_test");
        BoundingBox cavern = record.cavernBounds();
        fillBiome(level, new BoundingBox(cavern.minX() + 8, cavern.minY(), cavern.minZ(), cavern.maxX(), cavern.maxY(), cavern.maxZ()), "dominion_kingdom");
        BlockPos palaceAltar = record.palace().anchorPos();
        helper.assertTrue(level.getBlockState(palaceAltar).getValue(OathAltarBlock.SEALED), "palace altar should start sealed");

        KingdomRevival.resolveEngine(level, record, record.quarter("necropolis#0"), "necropolis_guardian", EngineStatus.KILLED, null);
        helper.assertFalse(level.getBlockState(palaceAltar).getValue(OathAltarBlock.SEALED), "palace altar should unseal after outer quarters");

        KingdomRevival.resolveEngine(level, record, record.palace(), "palace_guardian", EngineStatus.KILLED, null);
        helper.assertTrue(record.isRestored(), "kingdom should be restored");

        var biome = level.getNoiseBiome(QuartPos.fromBlock(palaceAltar.getX()), QuartPos.fromBlock(palaceAltar.getY()), QuartPos.fromBlock(palaceAltar.getZ()));
        helper.assertTrue(biome.is(ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "dominion_kingdom_restored")),
                "biome should swap to dominion_kingdom_restored, was " + biome);
        var rock = level.getNoiseBiome(QuartPos.fromBlock(cavern.minX()), QuartPos.fromBlock(palaceAltar.getY()), QuartPos.fromBlock(cavern.minZ()));
        helper.assertTrue(rock.is(Biomes.PLAINS), "rock outside the cavern should keep its biome, was " + rock);
        helper.succeed();
    }

    private static QuarterState guardedQuarter(GameTestHelper helper, String idSuffix) {
        QuarterState necro = setupTestKingdom(helper, "dominion", idSuffix).quarter("necropolis#0");
        helper.getLevel().getEntitiesOfClass(Monster.class, new AABB(necro.anchorPos()).inflate(24)).forEach(Entity::discard);
        return necro;
    }

    private static BronzeSentinel tamedGuardian(GameTestHelper helper, QuarterState quarter, String engineId, BlockPos pos) {
        BronzeSentinel guardian = rooted(helper.spawn(VaelithEntities.BRONZE_SENTINEL.get(), pos));
        guardian.addTag(KingdomRevival.TAG_TAMED);
        quarter.engines().put(engineId, new EngineProgress(EngineStatus.TAMED, guardian.getUUID()));
        return guardian;
    }

    private static <T extends Mob> T rooted(T mob) {
        mob.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0);
        return mob;
    }

    private static Zombie idleZombie(GameTestHelper helper, BlockPos pos) {
        Zombie zombie = helper.spawn(EntityType.ZOMBIE, pos);
        zombie.setNoAi(true);
        return zombie;
    }

    private static void tamedGuardianNeverTargetsItself(GameTestHelper helper) {
        QuarterState necro = guardedQuarter(helper, "self_target_test");
        BronzeSentinel guardian = tamedGuardian(helper, necro, "necropolis_guardian", new BlockPos(1, 2, 3));
        helper.onEachTick(() -> helper.assertTrue(guardian.getTarget() == null, "lone guardian targets " + guardian.getTarget()));
        helper.runAfterDelay(50, () -> {
            guardian.discard();
            helper.succeed();
        });
    }

    private static void tamedGuardianTargetsZombie(GameTestHelper helper) {
        QuarterState necro = guardedQuarter(helper, "zombie_target_test");
        BronzeSentinel guardian = tamedGuardian(helper, necro, "necropolis_guardian", new BlockPos(1, 2, 3));
        Zombie zombie = idleZombie(helper, new BlockPos(6, 2, 3));
        helper.runAfterDelay(50, () -> {
            helper.assertTrue(guardian.getTarget() == zombie, "guardian should target the zombie, targets " + guardian.getTarget());
            guardian.discard();
            zombie.discard();
            helper.succeed();
        });
    }

    private static void tamedGuardianMovesOnAfterAKill(GameTestHelper helper) {
        QuarterState necro = guardedQuarter(helper, "next_target_test");
        BronzeSentinel guardian = tamedGuardian(helper, necro, "necropolis_guardian", new BlockPos(1, 2, 3));
        Zombie first = idleZombie(helper, new BlockPos(6, 2, 3));
        guardian.setTarget(first);
        helper.runAfterDelay(5, first::kill);
        Zombie[] second = new Zombie[1];
        helper.runAfterDelay(30, () -> second[0] = idleZombie(helper, new BlockPos(6, 2, 5)));
        helper.runAfterDelay(80, () -> {
            helper.assertTrue(guardian.getTarget() == second[0], "guardian should move on to the second zombie, targets " + guardian.getTarget());
            guardian.discard();
            second[0].discard();
            helper.succeed();
        });
    }

    private static void tamedGuardiansLeaveEachOtherAlone(GameTestHelper helper) {
        QuarterState necro = guardedQuarter(helper, "paired_target_test");
        BronzeSentinel first = tamedGuardian(helper, necro, "necropolis_guardian", new BlockPos(1, 2, 3));
        BronzeSentinel second = tamedGuardian(helper, necro, "second_guardian", new BlockPos(6, 2, 3));
        helper.onEachTick(() -> helper.assertTrue(first.getTarget() == null && second.getTarget() == null,
                "paired guardians target " + first.getTarget() + " and " + second.getTarget()));
        helper.runAfterDelay(50, () -> {
            first.discard();
            second.discard();
            helper.succeed();
        });
    }

    private static void tamedSentinelStopsTargetingPlayers(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        QuarterState necro = guardedQuarter(helper, "player_target_test");
        KingdomRecord record = KingdomRevivalData.get(level).findById("dominion:player_target_test");
        ServerPlayer player = listener(helper);
        Vec3 stand = helper.absoluteVec(new Vec3(6.5, 2, 7.5));
        player.moveTo(stand.x, stand.y, stand.z);

        BronzeSentinel sentinel = rooted(weakSentinel(helper));
        sentinel.addTag(KingdomRevival.TAG_ENGINE_ID_PREFIX + "necropolis_guardian");
        Vec3 post = helper.absoluteVec(new Vec3(1.5, 2, 1.5));
        sentinel.moveTo(post.x, post.y, post.z);
        helper.runAfterDelay(5, () -> sentinel.hurt(level.damageSources().playerAttack(player), 1));
        helper.runAfterDelay(30, () -> {
            helper.assertTrue(sentinel.getTarget() == player, "untamed sentinel should target the player, targets " + sentinel.getTarget());
            attunedKey(record, necro).interactLivingEntity(player, sentinel, InteractionHand.MAIN_HAND);
            helper.assertTrue(necro.resolution() == Resolution.TAMED, "sentinel should bind");
        });
        helper.onEachTick(() -> helper.assertFalse(necro.isRevived() && sentinel.getTarget() == player, "tamed sentinel still targets the player"));
        helper.runAfterDelay(100, () -> {
            sentinel.discard();
            level.getServer().getPlayerList().remove(player);
            helper.succeed();
        });
    }

    private static BronzeSentinel slammer(GameTestHelper helper, boolean tamed) {
        helper.getLevel().getEntitiesOfClass(Monster.class, new AABB(helper.absolutePos(new BlockPos(3, 2, 3))).inflate(24)).forEach(Entity::discard);
        BronzeSentinel sentinel = helper.spawn(VaelithEntities.BRONZE_SENTINEL.get(), new BlockPos(3, 2, 3));
        sentinel.setNoAi(true);
        sentinel.setHealth(sentinel.getMaxHealth() * 0.4f);
        if (tamed) {
            sentinel.addTag(KingdomRevival.TAG_TAMED);
        }
        return sentinel;
    }

    private static void slamBesidePlayer(GameTestHelper helper, boolean tamed) {
        BronzeSentinel sentinel = slammer(helper, tamed);
        Zombie zombie = idleZombie(helper, new BlockPos(3, 2, 5));
        ServerPlayer player = listener(helper);
        Vec3 stand = helper.absoluteVec(new Vec3(5.5, 2, 3.5));
        player.moveTo(stand.x, stand.y, stand.z);

        // a fresh ServerPlayer ignores damage for its first 60 ticks
        helper.runAfterDelay(70, () -> {
            player.setDeltaMovement(Vec3.ZERO);
            sentinel.startSlam();
        });
        helper.runAfterDelay(70 + BronzeSentinel.SLAM_WINDUP + 2, () -> {
            float health = player.getHealth();
            Vec3 motion = player.getDeltaMovement();
            helper.getLevel().getServer().getPlayerList().remove(player);
            helper.assertTrue(zombie.getLastHurtByMob() == sentinel, "slam should hit the zombie");
            if (tamed) {
                helper.assertTrue(health == player.getMaxHealth(), "tamed slam hurt the player, health " + health);
                helper.assertTrue(motion.equals(Vec3.ZERO), "tamed slam pushed the player " + motion);
            } else {
                helper.assertTrue(health < player.getMaxHealth(), "untamed slam should hurt the player");
                helper.assertTrue(motion.y > 0, "untamed slam should throw the player, motion " + motion);
            }
            sentinel.discard();
            zombie.discard();
            helper.succeed();
        });
    }

    private static void tamedSlamSparesTamedGuardians(GameTestHelper helper) {
        BronzeSentinel sentinel = slammer(helper, true);
        Zombie guardian = idleZombie(helper, new BlockPos(5, 2, 3));
        guardian.addTag(KingdomRevival.TAG_TAMED);
        Zombie hostile = idleZombie(helper, new BlockPos(3, 2, 5));

        sentinel.startSlam();
        helper.runAfterDelay(BronzeSentinel.SLAM_WINDUP + 2, () -> {
            helper.assertTrue(hostile.getLastHurtByMob() == sentinel, "slam should hit the untamed zombie");
            helper.assertTrue(guardian.getLastHurtByMob() == null, "tamed slam hurt a tamed guardian");
            sentinel.discard();
            guardian.discard();
            hostile.discard();
            helper.succeed();
        });
    }

    private static void loadChunks(ServerLevel level, BoundingBox box) {
        ChunkPos.rangeClosed(new ChunkPos(box.minX() >> 4, box.minZ() >> 4), new ChunkPos(box.maxX() >> 4, box.maxZ() >> 4))
                .forEach(pos -> KingdomRevival.onChunkLoad(level, level.getChunk(pos.x, pos.z)));
    }

    private static void fillBiome(ServerLevel level, BoundingBox box, String biome) {
        FillBiomeCommand.fill(level, new BlockPos(box.minX(), box.minY(), box.minZ()), new BlockPos(box.maxX(), box.maxY(), box.maxZ()),
                level.registryAccess().registryOrThrow(Registries.BIOME)
                        .getHolderOrThrow(ResourceKey.create(Registries.BIOME, ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, biome))));
    }

    private static void staleChunkCatchesUpOnce(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        KingdomRecord record = setupTestKingdom(helper, "dominion", "stale_chunk_test");
        QuarterState necro = record.quarter("necropolis#0");
        BoundingBox box = necro.pieceBounds().getFirst();
        BlockPos brazierPos = new BlockPos(5, 2, 5);
        BlockPos sealPos = new BlockPos(6, 2, 3);
        helper.setBlock(brazierPos, VaelithBlocks.PLACEHOLDER_BRAZIER.get().defaultBlockState().setValue(BrazierBlock.LIT, false));
        helper.setBlock(sealPos, VaelithBlocks.PLACEHOLDER_VAULT_SEAL.get().defaultBlockState().setValue(VaultSealBlock.MODE, VaultSealBlock.Mode.KEY).setValue(VaultSealBlock.UNLOCKED, false));

        necro.setRevivalStage(2);
        loadChunks(level, box);
        helper.assertBlockProperty(brazierPos, BrazierBlock.LIT, false);
        helper.assertBlockProperty(sealPos, VaultSealBlock.UNLOCKED, false);

        record.incrementRevision();
        loadChunks(level, box);
        helper.assertBlockProperty(brazierPos, BrazierBlock.LIT, true);
        helper.assertBlockProperty(sealPos, VaultSealBlock.UNLOCKED, true);

        BrazierBlock.douse(level, helper.absolutePos(brazierPos), null);
        loadChunks(level, box);
        helper.assertBlockProperty(brazierPos, BrazierBlock.LIT, false);

        record.incrementRevision();
        loadChunks(level, box);
        helper.assertBlockProperty(brazierPos, BrazierBlock.LIT, true);
        helper.succeed();
    }

    private static void staleChunkSwapsBiomeOnce(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        KingdomRecord record = setupTestKingdom(helper, "dominion", "stale_biome_test");
        BoundingBox box = record.quarter("necropolis#0").pieceBounds().getFirst();
        ResourceLocation dead = ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "dominion_kingdom");
        ResourceLocation restored = ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "dominion_kingdom_restored");
        BlockPos pos = helper.absolutePos(new BlockPos(5, 3, 5));

        fillBiome(level, record.cavernBounds(), "dominion_kingdom");
        record.incrementRevision();
        loadChunks(level, box);
        helper.assertTrue(level.getBiome(pos).is(dead), "unrestored kingdom should keep its biome, was " + level.getBiome(pos));

        record.setRestored(true);
        record.incrementRevision();
        loadChunks(level, box);
        helper.assertTrue(level.getBiome(pos).is(restored), "stale chunk should swap to the restored biome, was " + level.getBiome(pos));

        fillBiome(level, record.cavernBounds(), "dominion_kingdom");
        loadChunks(level, box);
        helper.assertTrue(level.getBiome(pos).is(dead), "chunk at the current revision should be left alone, was " + level.getBiome(pos));
        helper.succeed();
    }

    private static void chunkPastTheCavernSwapsItsBiome(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos anchor = helper.absolutePos(new BlockPos(3, 1, 3));
        ChunkPos beside = new ChunkPos(new ChunkPos(anchor).x + 1, new ChunkPos(anchor).z);
        BlockPos edge = new BlockPos(beside.getMinBlockX(), anchor.getY(), beside.getMinBlockZ());
        int left = KingdomCavern.BIOME_EDGE - KingdomCavern.SHELL - 1;
        BoundingBox cavern = new BoundingBox(edge.getX() - left - 4, edge.getY(), edge.getZ(), edge.getX() - left, edge.getY() + 3, edge.getZ() + 3);
        QuarterState palace = new QuarterState("landmark", "palace", anchor, List.of());
        KingdomRecord record = new KingdomRecord("dominion:edge_test", "dominion", anchor, cavern, palace, Map.of());
        KingdomRevivalData.get(level).put(record);
        BoundingBox rock = BoundingBox.fromCorners(edge, edge.offset(3, 3, 3));
        fillBiome(level, rock, "dominion_kingdom");
        record.setRestored(true);
        record.incrementRevision();
        loadChunks(level, rock);
        ResourceLocation restored = ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "dominion_kingdom_restored");
        var biome = level.getNoiseBiome(QuartPos.fromBlock(edge.getX()), QuartPos.fromBlock(edge.getY()), QuartPos.fromBlock(edge.getZ()));
        FillBiomeCommand.fill(level, edge, edge.offset(3, 3, 3), level.registryAccess().registryOrThrow(Registries.BIOME).getHolderOrThrow(Biomes.PLAINS));
        helper.assertTrue(biome.is(restored), "rock past the cavern should swap too, was " + biome);
        helper.succeed();
    }

    private static void restoredKingdomOffersNoMonsters(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        KingdomRecord record = setupTestKingdom(helper, "dominion", "spawn_test");
        fillBiome(level, record.cavernBounds(), "dominion_kingdom");
        for (BlockPos pos : BlockPos.betweenClosed(new BlockPos(3, 2, 3), new BlockPos(7, 5, 7))) {
            helper.assertFalse(monstersAt(helper, pos).isEmpty(), "dead kingdom should offer monsters at " + pos);
        }

        KingdomRevival.resolveEngine(level, record, record.quarter("necropolis#0"), "necropolis_guardian", EngineStatus.KILLED, null);
        KingdomRevival.resolveEngine(level, record, record.palace(), "palace_guardian", EngineStatus.KILLED, null);
        for (BlockPos pos : BlockPos.betweenClosed(new BlockPos(3, 2, 3), new BlockPos(7, 5, 7))) {
            helper.assertTrue(monstersAt(helper, pos).isEmpty(), "restored kingdom offers " + monstersAt(helper, pos).unwrap() + " at " + pos);
        }

        level.registryAccess().registryOrThrow(Registries.STRUCTURE).stream()
                .filter(structure -> structure.type() == VaelithStructures.KINGDOM.get())
                .forEach(structure -> helper.assertFalse(structure.spawnOverrides().containsKey(MobCategory.MONSTER),
                        "a kingdom spawn override would beat the restored biome"));
        helper.succeed();
    }

    private static WeightedRandomList<MobSpawnSettings.SpawnerData> monstersAt(GameTestHelper helper, BlockPos pos) {
        ServerLevel level = helper.getLevel();
        BlockPos abs = helper.absolutePos(pos);
        return level.getChunkSource().getGenerator().getMobsAt(level.getBiome(abs), level.structureManager(), MobCategory.MONSTER, abs);
    }

    private static void astrolabeMode2TargetsQuarterAnchor(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        KingdomRecord record = setupTestKingdom(helper, "dominion", "astrolabe_test");
        EngineRegistry.DistrictEngines mapping = EngineRegistry.INSTANCE.get("dominion", "necropolis");
        helper.assertTrue(mapping != null, "necropolis engine mapping should be loaded");
        var target = DepthAstrolabeItem.resolveQuarterTarget(level, record.center(), mapping);
        helper.succeedWhen(() -> helper.assertTrue(record.quarter("necropolis#0").anchorPos().equals(target.getNow(null)),
                "astrolabe should resolve to necropolis anchor " + record.quarter("necropolis#0").anchorPos() + ", got " + target));
    }

    private static void quarterLoreTabletSubstitutesEngineName(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        setupTestKingdom(helper, "dominion", "lore_test");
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
