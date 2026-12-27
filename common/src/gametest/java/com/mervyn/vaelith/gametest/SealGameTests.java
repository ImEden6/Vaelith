package com.mervyn.vaelith.gametest;

import com.mervyn.vaelith.Constants;
import com.mervyn.vaelith.block.BrazierBlock;
import com.mervyn.vaelith.block.OathAltarBlock;
import com.mervyn.vaelith.block.SealGrateBlock;
import com.mervyn.vaelith.block.VaultSealBlock;
import com.mervyn.vaelith.registry.VaelithBlocks;
import com.mervyn.vaelith.registry.VaelithEntities;
import com.mervyn.vaelith.registry.VaelithItems;
import com.mervyn.vaelith.revival.KingdomRevival;
import com.mervyn.vaelith.revival.KingdomRevivalData.QuarterState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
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
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorList;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

import static com.mervyn.vaelith.gametest.GameTestKit.FLOOR;
import static com.mervyn.vaelith.gametest.GameTestKit.PALACE;
import static com.mervyn.vaelith.gametest.GameTestKit.PALETTES;
import static com.mervyn.vaelith.gametest.GameTestKit.hit;
import static com.mervyn.vaelith.gametest.GameTestKit.listener;
import static com.mervyn.vaelith.gametest.GameTestKit.place;
import static com.mervyn.vaelith.gametest.GameTestKit.survivor;
import static com.mervyn.vaelith.gametest.GameTestKit.test;

public class SealGameTests {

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
        tests.add(test("brazier_lights_and_douses", FLOOR, 20, SealGameTests::brazierLightsAndDouses));
        tests.add(test("palettes_keep_seal_states", FLOOR, 20, SealGameTests::palettesKeepSealStates));
        tests.add(test("key_seal_opens_with_key", FLOOR, 20, SealGameTests::keySealOpens));
        tests.add(test("oath_seal_opens_when_lamps_lit", FLOOR, 20, SealGameTests::oathSealOpens));
        tests.add(test("grate_holds_until_unsealed", FLOOR, 20, SealGameTests::grateHolds));
        tests.add(test("grate_clear_stops_at_limit", FLOOR, 20, SealGameTests::grateClearStopsAtLimit));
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
        tests.add(test("palace_treasury_opens_with_key", Constants.MOD_ID + ":" + PALACE, 20, SealGameTests::palaceOpensWithKey));
        tests.add(test("palace_relight_keeps_altar", Constants.MOD_ID + ":" + PALACE, 20, SealGameTests::palaceRelightKeepsAltar));
        return tests;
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
        helper.getBlockState(pos).use(level, player, InteractionHand.MAIN_HAND, hit(helper, pos));
        helper.assertBlockProperty(pos, BrazierBlock.LIT, false);
        helper.assertTrue(helper.getBlockState(pos).getLightEmission() == 0, "cold brazier gives light " + helper.getBlockState(pos).getLightEmission());
        ItemStack flint = new ItemStack(Items.FLINT_AND_STEEL);
        player.setItemInHand(InteractionHand.MAIN_HAND, flint);
        helper.getBlockState(pos).use(level, player, InteractionHand.MAIN_HAND, hit(helper, pos));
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
                    .getOrThrow(ResourceKey.create(Registries.PROCESSOR_LIST, new ResourceLocation(Constants.MOD_ID, "palette/" + PALETTES.get(i))));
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
        helper.getBlockState(seal).use(level, player, InteractionHand.MAIN_HAND, hit(helper, seal));
        ItemStack stick = new ItemStack(Items.STICK);
        player.setItemInHand(InteractionHand.MAIN_HAND, stick);
        helper.getBlockState(seal).use(level, player, InteractionHand.MAIN_HAND, hit(helper, seal));
        helper.assertBlockProperty(seal, VaultSealBlock.UNLOCKED, false);
        gate.forEach(p -> helper.assertBlockPresent(VaelithBlocks.SEAL_GRATE.get(), p));
        ItemStack key = new ItemStack(VaelithItems.DOMINION_SEAL_KEY.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, key);
        helper.getBlockState(seal).use(level, player, InteractionHand.MAIN_HAND, hit(helper, seal));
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
        helper.getBlockState(seal).use(level, player, InteractionHand.MAIN_HAND, hit(helper, seal));
        helper.assertTrue(VaultSealBlock.coldLamps(level, helper.absolutePos(seal)) == 2, "one cold lamp should leave 2 to light");
        BrazierBlock.light(level, helper.absolutePos(west), player);
        helper.assertBlockProperty(seal, VaultSealBlock.UNLOCKED, false);
        helper.setBlock(east, VaelithBlocks.PALE_STONE_BRAZIER.get().defaultBlockState().setValue(BrazierBlock.LIT, false));
        helper.getBlockState(seal).use(level, player, InteractionHand.MAIN_HAND, hit(helper, seal));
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

    private static void guardSpawns(GameTestHelper helper, Guard guard) {
        place(helper, guard.template(), "dominion");
        helper.assertBlockPresent(Blocks.SPAWNER, guard.spawner());
        ServerPlayer player = GameTestKit.mockPlayer(helper);
        Vec3 stand = helper.absoluteVec(Vec3.atBottomCenterOf(guard.spawner().above()));
        player.moveTo(stand.x, stand.y, stand.z);
        helper.startSequence()
                .thenWaitUntil(() -> {
                    long armoured = GameTestKit.entities(helper, guard.mob()).stream()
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
            } else if (state.getBlock() instanceof BrazierBlock && !state.getValue(BrazierBlock.LIT)) {
                counts[2]++;
            } else if (state.is(VaelithBlocks.VAULT_SEAL.get())) {
                seals.add(state.getValue(VaultSealBlock.MODE) + (state.getValue(VaultSealBlock.UNLOCKED) ? " open" : ""));
            }
        });
        StructureTemplate structure = helper.getLevel().getStructureManager().getOrCreate(new ResourceLocation(Constants.MOD_ID, encounter.template()));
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
        helper.getBlockState(seal).use(level, player, InteractionHand.MAIN_HAND, hit(helper, seal));
        gate.forEach(p -> helper.assertBlockPresent(VaelithBlocks.SEAL_GRATE.get(), p));
        helper.assertTrue(helper.getBlockState(new BlockPos(22, 2, 9)).isSolid(), "east treasury door is still open");
        ItemStack key = new ItemStack(VaelithItems.DOMINION_SEAL_KEY.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, key);
        helper.getBlockState(seal).use(level, player, InteractionHand.MAIN_HAND, hit(helper, seal));
        helper.assertBlockProperty(seal, VaultSealBlock.UNLOCKED, true);
        gate.forEach(p -> helper.assertBlockNotPresent(VaelithBlocks.SEAL_GRATE.get(), p));
        helper.assertTrue(!GameTestKit.entities(helper, VaelithEntities.BRONZE_SENTINEL.get()).isEmpty(), "no sentinel guarding the treasury");
        level.getServer().getPlayerList().remove(player);
        helper.succeed();
    }

    private static void palaceRelightKeepsAltar(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        place(helper, PALACE, "dominion");
        BlockPos brazier = new BlockPos(13, 2, 17);
        BlockPos altar = new BlockPos(17, 2, 17);
        helper.setBlock(brazier, helper.getBlockState(brazier).setValue(BrazierBlock.LIT, false));
        BlockPos origin = helper.absolutePos(new BlockPos(0, 1, 0));
        BoundingBox box = BoundingBox.fromCorners(origin, origin.offset(34, 47, 44));
        QuarterState palace = new QuarterState("landmark", "palace", helper.absolutePos(altar), List.of(box));
        ChunkPos.rangeClosed(new ChunkPos(origin), new ChunkPos(origin.offset(34, 0, 44)))
                .forEach(chunk -> KingdomRevival.applyQuarterPass(level, level.getChunk(chunk.x, chunk.z), palace, false));
        helper.assertBlockProperty(brazier, BrazierBlock.LIT, true);
        helper.assertBlockProperty(new BlockPos(11, 3, 10), VaultSealBlock.UNLOCKED, true);
        for (int y = 2; y <= 4; y++) {
            helper.assertBlockNotPresent(VaelithBlocks.SEAL_GRATE.get(), new BlockPos(12, y, 10));
        }
        helper.assertBlockPresent(Blocks.SPAWNER, new BlockPos(7, 2, 14));
        helper.assertBlockPresent(Blocks.SPAWNER, new BlockPos(27, 2, 14));
        helper.assertBlockPresent(Blocks.CHEST, new BlockPos(17, 2, 4));
        helper.assertBlockPresent(VaelithBlocks.OATH_ALTAR.get(), altar);
        helper.assertBlockProperty(altar, OathAltarBlock.LIT, false);
        helper.assertBlockProperty(altar, OathAltarBlock.SEALED, true);
        helper.succeed();
    }
}
