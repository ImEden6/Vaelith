package com.mervyn.vaelith.gametest;

import com.google.common.collect.Lists;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mervyn.vaelith.Constants;
import com.mervyn.vaelith.block.BedrollBlock;
import com.mervyn.vaelith.block.BrazierBlock;
import com.mervyn.vaelith.entity.BronzeSentinel;
import com.mervyn.vaelith.entity.KingdomFolk;
import com.mervyn.vaelith.folk.Chart;
import com.mervyn.vaelith.folk.ChartMarker;
import com.mervyn.vaelith.folk.Commission;
import com.mervyn.vaelith.folk.FolkLife;
import com.mervyn.vaelith.folk.FolkTheme;
import com.mervyn.vaelith.folk.FolkTheme.Fixture;
import com.mervyn.vaelith.folk.Hut;
import com.mervyn.vaelith.folk.Mending;
import com.mervyn.vaelith.folk.Resident;
import com.mervyn.vaelith.folk.Rota;
import com.mervyn.vaelith.folk.Streets;
import com.mervyn.vaelith.folk.Streets.Stop;
import com.mervyn.vaelith.folk.Town.Stall;
import com.mervyn.vaelith.folk.Trip;
import com.mervyn.vaelith.folk.Works;
import com.mervyn.vaelith.registry.VaelithBlocks;
import com.mervyn.vaelith.registry.VaelithEntities;
import com.mervyn.vaelith.registry.VaelithItems;
import com.mervyn.vaelith.revival.KingdomRevival;
import com.mervyn.vaelith.revival.KingdomRevivalData;
import com.mervyn.vaelith.revival.KingdomRevivalData.KingdomRecord;
import com.mervyn.vaelith.worldgen.kingdom.KingdomBuildingPiece;
import com.mervyn.vaelith.worldgen.kingdom.KingdomFixturePiece;
import com.mervyn.vaelith.worldgen.kingdom.KingdomGround;
import com.mervyn.vaelith.worldgen.kingdom.KingdomGround.Kind;
import com.mervyn.vaelith.worldgen.kingdom.KingdomGroundPiece;
import com.mervyn.vaelith.worldgen.kingdom.KingdomGroundPiece.Contents;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Fire;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.HutPlot;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Market;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Point;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Rect;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Side;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Wall;
import com.mervyn.vaelith.worldgen.kingdom.KingdomWallPiece;
import com.mervyn.vaelith.worldgen.kingdom.KingdomWearPiece;
import com.mervyn.vaelith.worldgen.kingdom.Mendable;
import com.mervyn.vaelith.worldgen.kingdom.WearSet.Part;
import com.mervyn.vaelith.worldgen.kingdom.WearSet.Paving;
import com.mervyn.vaelith.worldgen.kingdom.WearSet.Prop;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestGenerator;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CandleBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.WallTorchBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.pieces.PiecesContainer;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.LongStream;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;

import static com.mervyn.vaelith.gametest.GameTestKit.FLOOR;
import static com.mervyn.vaelith.gametest.GameTestKit.listener;

public class FolkLifeGameTests {

    private static final int EVENING_AFTER = 10000;
    private static final int NOON = 6000;
    private static final int NIGHT = 20000;
    private static final int[] TRADERS = {0, 2, 3};
    private static final int PORTAL_LEVEL = 3;
    private static final String COURT = "kingdom/altar_court_";

    @GameTestGenerator
    public static Collection<TestFunction> tests() {
        List<TestFunction> tests = new ArrayList<>();
        add(tests, "folk_settle_once", 200, FolkLifeGameTests::settleOnce);
        add(tests, "folk_appear_near_players", 2400, FolkLifeGameTests::appearNearPlayers);
        add(tests, "folk_sleep_die_and_are_replaced", 3000, FolkLifeGameTests::sleepAndDie);
        add(tests, "lampkeeper_relights_the_palace", 8000, FolkLifeGameTests::relight);
        add(tests, "restored_kingdoms_are_safe", 400, FolkLifeGameTests::safe);
        add(tests, "folk_talk_then_carry_on", 1500, FolkLifeGameTests::talk);
        add(tests, "stalls_go_up", 2400, FolkLifeGameTests::stallsGoUp);
        add(tests, "blocked_stall_is_skipped", 2400, FolkLifeGameTests::blockedStall);
        add(tests, "a_full_barrel_keeps_a_dead_stall", 2400, FolkLifeGameTests::fullBarrel);
        add(tests, "trades_count_and_restock", 2400, FolkLifeGameTests::tradeAtTheStall);
        add(tests, "traders_trade_in_the_street", 3000, FolkLifeGameTests::tradeInTheStreet);
        add(tests, "scholars_move_in", 2400, true, FolkLifeGameTests::scholarsMoveIn);
        add(tests, "archivist_sells_the_chart", 2400, true, FolkLifeGameTests::sellTheChart);
        add(tests, "pale_folk_keep_their_own_hours", 4000, "celestial", false, FolkLifeGameTests::paleHours);
        add(tests, "pale_stalls_go_up", 4000, "celestial", false, FolkLifeGameTests::paleStallsGoUp);
        add(tests, "folk_go_back_to_bed", 8000, FolkLifeGameTests::backToBed);
        add(tests, "pale_traders_leave_their_stalls", 8000, "celestial", false, FolkLifeGameTests::leaveTheStalls);
        add(tests, "guests_are_not_replaced", 2400, "celestial", false, FolkLifeGameTests::guestsStayGone);
        add(tests, "loads_are_handed_in", 3000, true, FolkLifeGameTests::handInLoads);
        add(tests, "loads_go_in_day_and_night", 6000, "celestial", false, FolkLifeGameTests::loadsDayAndNight);
        add(tests, "works_wait_for_the_mason", 200, "celestial", false, FolkLifeGameTests::noMason);
        add(tests, "the_city_gets_rebuilt", 2400, true, FolkLifeGameTests::rebuild);
        add(tests, "works_wait_for_the_stonecutter", 2400, true, FolkLifeGameTests::noStonecutter);
        add(tests, "extra_works_come_after_the_quarter", 400, true, FolkLifeGameTests::extraWorks);
        add(tests, "works_skip_unloaded_buildings", 2400, true, FolkLifeGameTests::unloadedBuildings);
        addWithCrew(tests, "the_hut_goes_up_once", 2400, FolkLifeGameTests::hutGoesUp);
        addWithCrew(tests, "the_hut_waits_for_the_player", 2400, FolkLifeGameTests::hutWaitsForThePlayer);
        addWithCrew(tests, "no_room_for_a_hut", 2400, FolkLifeGameTests::noRoom);
        addWithCrew(tests, "the_hut_waits_for_its_lot", 2400, FolkLifeGameTests::hutWaits);
        addWithCrew(tests, "builders_go_to_the_hut", 16000, FolkLifeGameTests::goToTheHut);
        addWithCrew(tests, "watchers_go_to_their_own_hut", 16000, "celestial", FolkLifeGameTests::goToTheHut);
        addWithCrew(tests, "loads_at_noon_leave_a_wall_for_the_night", 8000, "celestial", FolkLifeGameTests::wallForTheNight);
        addWithCrew(tests, "the_building_is_picked_when_the_shift_starts", 200, "celestial", FolkLifeGameTests::pickAtTheShift);
        addWithCrew(tests, "the_evening_is_planned_again_after_the_pick", 200, "celestial", FolkLifeGameTests::eveningAfterThePick);
        addWithCrew(tests, "the_building_waits_for_the_builders", 4000, FolkLifeGameTests::waitForTheBuilders);
        addWithCrew(tests, "the_building_waits_for_the_watchers", 4000, "celestial", FolkLifeGameTests::waitForTheBuilders);
        addWithCrew(tests, "nobody_waits_for_a_stopped_clock", 200, FolkLifeGameTests::stoppedClock);
        add(tests, "loads_go_in_without_builders", 1000, FolkLifeGameTests::nobodyToWaitFor);
        addWithCrew(tests, "the_piles_go_as_quarters_get_done", 4800, FolkLifeGameTests::pilesGo);
        addWithCrew(tests, "the_piles_leave_what_a_player_put_there", 2400, FolkLifeGameTests::pilesSpareThePlayer);
        addWithCrew(tests, "a_late_hut_has_fewer_piles", 2400, FolkLifeGameTests::lateHut);
        addWithCrew(tests, "the_piles_wait_for_their_chunk", 2400, FolkLifeGameTests::pilesWait);
        add(tests, "lampkeeper_relights_a_quarter", 12000, "dominion", "residential#0", true, FolkLifeGameTests::relightTheQuarter);
        add(tests, "walls_and_streets_get_mended", 200, FolkLifeGameTests::mendWallAndStreet);
        add(tests, "gardens_get_weeded", 200, FolkLifeGameTests::weedTheGarden);
        for (String city : GameTestKit.PALETTES) {
            int index = tests.size();
            tests.add(GameTestKit.test("folk_walk_from_the_market_home_and_to_the_portal_" + city, FLOOR, 6000, helper -> walkTheCity(helper, city, index)));
        }
        add(tests, "the_streets_are_tidied_up", 2400, FolkLifeGameTests::tidyStreets);
        addWithCrew(tests, "the_hut_clears_the_rubble", 2400, FolkLifeGameTests::hutOnRubble);
        addWithCrew(tests, "the_hut_leaves_rubble_with_a_chest", 2400, FolkLifeGameTests::hutByAChest);
        return tests;
    }

    private static void add(List<TestFunction> tests, String name, int ticks, BiConsumer<GameTestHelper, Village> body) {
        add(tests, name, ticks, false, body);
    }

    private static void add(List<TestFunction> tests, String name, int ticks, boolean scholars, BiConsumer<GameTestHelper, Village> body) {
        add(tests, name, ticks, "dominion", scholars, body);
    }

    private static void add(List<TestFunction> tests, String name, int ticks, String city, boolean scholars, BiConsumer<GameTestHelper, Village> body) {
        add(tests, name, ticks, city, scholars ? "scholars#1" : null, false, body);
    }

    private static void add(List<TestFunction> tests, String name, int ticks, String city, @Nullable String archive, boolean crew, BiConsumer<GameTestHelper, Village> body) {
        int index = tests.size();
        tests.add(new TestFunction("vaelith_" + name, "vaelith." + name, FLOOR, ticks, 0, true, helper -> body.accept(helper, new Village(helper, index, city, archive, crew))));
    }

    private static void addWithCrew(List<TestFunction> tests, String name, int ticks, BiConsumer<GameTestHelper, Village> body) {
        addWithCrew(tests, name, ticks, "dominion", body);
    }

    private static void addWithCrew(List<TestFunction> tests, String name, int ticks, String city, BiConsumer<GameTestHelper, Village> body) {
        add(tests, name, ticks, city, null, true, body);
    }

    private static void settleOnce(GameTestHelper helper, Village village) {
        BlockPos spawner = village.palace.getCenter().atY(village.corner.getY() + 2);
        village.level.setBlockAndUpdate(spawner, Blocks.SPAWNER.defaultBlockState());
        helper.assertTrue(village.record.folk() == null, "folk before anyone restored it");
        FolkLife life = village.restore();
        List<Resident> folk = village.record.folk();
        helper.assertTrue(folk.size() == 4, folk.size() + " folk in two dwellings");
        helper.assertTrue(folk.stream().map(Resident::job).toList().equals(List.of("provisioner", "lampkeeper", "chandler", "stonecutter")),
                "jobs are " + folk.stream().map(Resident::job).toList());
        helper.assertTrue(village.record.allQuarters().stream().allMatch(q -> q.revivalStage() == KingdomRevivalData.POPULATED), "a quarter isn't populated");
        helper.assertTrue(village.level.getBlockState(spawner).isAir(), "spawner still there");
        List<String> before = folk.stream().map(Resident::fullName).toList();
        KingdomRecord loaded = KingdomRecord.load(village.record.save());
        FolkLife again = FolkLife.open(village.level, loaded);
        helper.assertTrue(again.rota().legAt(1, NIGHT).to().equals(life.rota().legAt(1, NIGHT).to()), "a reload changed the round");
        helper.assertTrue(loaded.folk().stream().map(Resident::fullName).toList().equals(before), "a reload settled other folk");
        KingdomRecord old = KingdomRecord.load(village.record.save());
        old.settle(null);
        FolkLife.open(village.level, old);
        helper.assertTrue(old.folk().stream().map(Resident::fullName).toList().equals(before), "a 9A save settled other folk");
        helper.succeed();
    }

    private static void appearNearPlayers(GameTestHelper helper, Village village) {
        village.level.setDayTime(NOON);
        FolkLife life = village.restore();
        Stop blocked = village.record.folk().get(0).home();
        village.level.setBlockAndUpdate(blocked.spot(), Blocks.CRAFTING_TABLE.defaultBlockState());
        helper.startSequence()
                .thenExecuteAfter(40, () -> helper.assertTrue(village.bodies().isEmpty(), "folk without a player about"))
                .thenExecute(village::bringPlayer)
                .thenWaitUntil(() -> helper.assertTrue(village.bodies().size() == 4, village.bodies().size() + " folk about"))
                .thenExecute(() -> {
                    helper.assertTrue(village.level.getBlockState(blocked.spot()).is(Blocks.CRAFTING_TABLE), "a bedroll replaced a block");
                    helper.assertTrue(village.barrelBy(blocked).isEmpty(), "a barrel without a bedroll");
                    for (Resident resident : village.record.folk().subList(1, 4)) {
                        var bed = village.level.getBlockState(resident.home().spot());
                        helper.assertTrue(bed.is(VaelithBlocks.BEDROLL.get()) && bed.getValue(BedrollBlock.FACING) == resident.home().facing(), "no bedroll at " + resident.home());
                        BlockPos barrel = village.barrelBy(resident.home()).orElse(null);
                        helper.assertTrue(barrel != null, "no barrel by " + resident.home());
                        var candle = village.level.getBlockState(barrel.above());
                        helper.assertTrue(candle.getBlock() instanceof CandleBlock && candle.getValue(CandleBlock.LIT), candle + " on the barrel by " + resident.home());
                        village.level.removeBlock(barrel.above(), false);
                        village.level.removeBlock(barrel, false);
                        village.level.removeBlock(resident.home().spot(), false);
                    }
                })
                .thenExecuteAfter(100, () -> {
                    helper.assertTrue(village.bodies().size() == 4, village.bodies().size() + " folk after a while");
                    helper.assertTrue(village.level.getBlockState(village.record.folk().get(1).home().spot()).isAir(), "a broken bedroll came back");
                    helper.assertTrue(village.record.folk().stream().allMatch(resident -> village.barrelBy(resident.home()).isEmpty()), "a broken barrel came back");
                    for (int who = 0; who < 4; who++) {
                        helper.assertTrue(life.body(who).getName().getString().equals(village.record.folk().get(who).fullName()), "wrong name on " + who);
                    }
                    village.sendPlayerAway();
                })
                .thenWaitUntil(() -> helper.assertTrue(village.bodies().isEmpty(), "folk stayed behind"))
                .thenExecute(village::bringPlayer)
                .thenWaitUntil(() -> helper.assertTrue(village.bodies().size() == 4, "folk didn't come back"))
                .thenExecute(() -> {
                    village.level.setDayTime(NIGHT);
                    village.level.setBlockAndUpdate(village.record.folk().get(village.record.folk().size() - 1).home().spot(), Blocks.CRAFTING_TABLE.defaultBlockState());
                })
                .thenExecuteAfter(1200, () -> {
                    helper.assertTrue(life.body(3) != null && !life.body(3).isLyingDown(), "lay down inside a crafting table");
                    helper.assertTrue(life.body(3).getHealth() == life.body(3).getMaxHealth(), "got hurt by a blocked bed");
                    village.sendPlayerAway();
                })
                .thenSucceed();
    }

    private static void sleepAndDie(GameTestHelper helper, Village village) {
        village.level.setDayTime(NIGHT);
        FolkLife life = village.restore();
        village.bringPlayer();
        Resident sleeper = village.record.folk().get(village.record.folk().size() - 1);
        String name = sleeper.name();
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(life.body(3) != null && life.body(3).isLyingDown(), "nobody in bed"))
                .thenExecute(() -> {
                    KingdomFolk body = life.body(3);
                    helper.assertTrue(body.blockPosition().equals(sleeper.home().spot()), "asleep at " + body.position());
                    helper.assertTrue(body.getBedOrientation() == sleeper.home().facing().getOpposite(), "lying " + body.getBedOrientation());
                    body.hurt(village.level.damageSources().generic(), 1);
                    helper.assertFalse(body.isLyingDown(), "slept through being hit");
                    body.hurt(village.level.damageSources().generic(), 100);
                    helper.assertTrue(sleeper.isAway(), "dead but not away");
                })
                .thenExecuteAfter(60, () -> {
                    helper.assertTrue(life.body(3) == null, "back already");
                    helper.assertTrue(village.bodies().size() == 3, "left are " + village.bodies().stream().map(b -> b.getName().getString() + " at " + b.position().subtract(village.corner.getX(), 0, village.corner.getZ())).toList());
                    List<ItemEntity> dropped = village.level.getEntitiesOfClass(ItemEntity.class, village.area(), item -> !item.getItem().is(VaelithBlocks.BEDROLL.get().asItem()));
                    helper.assertTrue(dropped.isEmpty(), "dropped " + dropped.stream().map(item -> item.getItem() + " at " + item.position().subtract(village.corner.getX(), 0, village.corner.getZ()) + " aged " + item.getAge()).toList());
                    village.level.setDayTime(NIGHT + 2 * Rota.DAY);
                })
                .thenExecuteAfter(40, () -> {
                    helper.assertTrue(sleeper.isAway() && life.body(3) == null, "back a day early");
                    village.level.setDayTime(NIGHT + 3 * Rota.DAY);
                })
                .thenWaitUntil(() -> helper.assertTrue(life.body(3) != null, "nobody moved in"))
                .thenExecute(() -> {
                    helper.assertFalse(sleeper.name().equals(name), "the same person came back");
                    life.body(3).hurt(village.level.damageSources().generic(), 100);
                    helper.assertTrue(sleeper.awayUntilDay() == 6, "away until " + sleeper.awayUntilDay());
                    village.level.setDayTime(NIGHT);
                })
                .thenExecuteAfter(40, () -> helper.assertTrue(sleeper.awayUntilDay() == 3, "setting the clock back left them away until " + sleeper.awayUntilDay()))
                .thenExecute(village::sendPlayerAway)
                .thenSucceed();
    }

    private static void backToBed(GameTestHelper helper, Village village) {
        village.level.setDayTime(NIGHT);
        FolkLife life = village.restore();
        village.bringPlayer();
        List<Resident> folk = village.record.folk();
        List<Integer> sleepers = IntStream.range(0, folk.size()).filter(who -> !folk.get(who).job().equals("lampkeeper")).boxed().toList();
        var sequence = helper.startSequence()
                .thenWaitUntil(() -> sleepers.forEach(who -> helper.assertTrue(life.body(who) != null && life.body(who).isLyingDown(), "still up")));
        for (int i = 0; i < 10; i++) {
            sequence.thenExecute(() -> {
                        village.level.setDayTime(NIGHT);
                        for (int who : sleepers) {
                            life.body(who).setHealth(20);
                            life.body(who).hurt(village.level.damageSources().cactus(), 1);
                        }
                    })
                    .thenExecuteAfter(500, () -> sleepers.forEach(who -> helper.assertTrue(life.body(who).isLyingDown()
                            && life.body(who).blockPosition().equals(folk.get(who).home().spot()), folk.get(who).job() + " is at " + life.body(who).position() + ", the bed is at " + folk.get(who).home().spot())));
        }
        sequence.thenExecute(village::sendPlayerAway).thenSucceed();
    }

    private static void relight(GameTestHelper helper, Village village) {
        village.level.setDayTime(NOON * 2 + 1200);
        village.restore();
        List<BlockPos> braziers = village.palaceBraziers();
        helper.assertTrue(braziers.size() == 20, braziers.size() + " braziers on the round");
        for (BlockPos pos : braziers) {
            village.level.setBlockAndUpdate(pos, village.level.getBlockState(pos).setValue(BrazierBlock.LIT, false));
        }
        village.bringPlayer();
        helper.succeedWhen(() -> {
            List<BlockPos> out = braziers.stream().filter(pos -> !village.level.getBlockState(pos).getValue(BrazierBlock.LIT))
                    .map(pos -> pos.subtract(village.corner)).toList();
            helper.assertTrue(out.isEmpty(), out.size() + " of " + braziers.size() + " still out: " + out);
            village.sendPlayerAway();
        });
    }

    private static void relightTheQuarter(GameTestHelper helper, Village village) {
        village.level.setDayTime(NOON * 2 + 1200);
        KingdomBuildingPiece archive = village.piece("kingdom/archive");
        FolkLife life = village.restore();
        List<Stop> round = life.town().rounds("lampkeeper").stream().filter(stops -> stops.contains(village.courtStops().get(0))).findFirst().orElse(List.of());
        helper.assertTrue(round.containsAll(village.courtStops()), "the round misses the altar court, " + round);
        List<BlockPos> braziers = BlockPos.betweenClosedStream(archive.getBoundingBox()).filter(pos -> village.level.getBlockState(pos).getBlock() instanceof BrazierBlock).map(BlockPos::immutable).toList();
        helper.assertTrue(braziers.size() == 6, braziers.size() + " braziers in the archive");
        for (BlockPos pos : braziers) {
            helper.assertTrue(village.level.getBlockState(pos).getValue(BrazierBlock.LIT), "the revival left the brazier out at " + pos);
            village.level.setBlockAndUpdate(pos, village.level.getBlockState(pos).setValue(BrazierBlock.LIT, false));
        }
        village.bringPlayer().setPos(village.corner.getX() - 6.5, village.corner.getY() + 1, village.corner.getZ() + 50.5);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(village.bodies().stream().anyMatch(body -> !body.isWalking() && village.courtStops().stream()
                                .anyMatch(stop -> body.blockPosition().closerThan(stop.spot(), 1.5) && body.getDirection() == stop.facing())),
                        "nobody stopped in front of the altar, folk are at " + village.bodies().stream().map(body -> body.blockPosition().subtract(village.corner)).toList()))
                .thenWaitUntil(() -> braziers.forEach(pos -> helper.assertTrue(village.level.getBlockState(pos).getValue(BrazierBlock.LIT), "still out at " + pos.subtract(village.corner))))
                .thenExecute(village::sendPlayerAway)
                .thenSucceed();
    }

    private static void mendWallAndStreet(GameTestHelper helper, Village village) {
        Works works = village.restore().works();
        Set<Block> bricks = Set.of(VaelithBlocks.PLACEHOLDER_WALL.get());
        List<BlockPos> wall = village.wall.placeholders(bricks).keySet().stream().sorted().toList();
        List<BlockPos> street = village.street.placeholders(bricks).keySet().stream().sorted().toList();
        helper.assertTrue(wall.size() > 50 && street.size() == 9, wall.size() + " bricks in the wall, " + street.size() + " along the street");
        Stream.concat(wall.stream(), street.stream()).forEach(pos -> village.level.setBlock(pos, VaelithBlocks.CRACKED_ANCIENT_STONE_BRICKS.get().defaultBlockState(), 2));
        BlockPos hole = wall.get(0);
        BlockPos chest = wall.get(wall.size() - 1);
        BlockPos own = village.wall.getBoundingBox().getCenter().atY(village.wall.getBoundingBox().maxY() + 1);
        village.level.setBlock(hole, Blocks.AIR.defaultBlockState(), 2);
        village.level.setBlockAndUpdate(chest, Blocks.CHEST.defaultBlockState());
        village.level.setBlock(own, VaelithBlocks.MOSSY_ANCIENT_STONE_BRICKS.get().defaultBlockState(), 2);
        helper.assertTrue(works.handInFree(2) == 2 && works.open().id().equals("landmark"), "two loads aren't the houses");
        for (int i = 0; i < 1000; i++) {
            works.mend(village.level);
        }
        helper.assertTrue(village.record.quarter("residential#0").revivalStage() == KingdomRevivalData.REBUILT, "the houses aren't done");
        street.forEach(pos -> helper.assertTrue(village.level.getBlockState(pos).is(VaelithBlocks.ANCIENT_STONE_BRICKS.get()), "the street still has " + village.level.getBlockState(pos)));
        helper.assertTrue(wall.stream().filter(pos -> village.level.getBlockState(pos).is(Mending.WEATHERED)).count() == wall.size() - 2, "mended the wall before the palace was paid for");
        village.finishEverything();
        wall.subList(1, wall.size() - 1).forEach(pos -> helper.assertTrue(village.level.getBlockState(pos).is(VaelithBlocks.ANCIENT_STONE_BRICKS.get()), "the wall still has " + village.level.getBlockState(pos)));
        helper.assertTrue(village.level.getBlockState(hole).isAir() && village.level.getBlockState(chest).is(Blocks.CHEST), "built over a hole or a chest");
        helper.assertTrue(village.level.getBlockState(own).is(Mending.WEATHERED), "cleaned a brick that isn't the city's");
        helper.succeed();
    }

    private static void weedTheGarden(GameTestHelper helper, Village village) {
        BlockPos origin = village.corner.offset(50, 1, 20);
        Rect bed = new Rect(0, 0, 9, 22);
        List<Point> patches = List.of(new Point(11, 4), new Point(11, 12));
        KingdomGround ground = new KingdomGround.Draft(new Rect(-1, -1, 13, 23))
                .paint(bed, Kind.GARDEN, 0, 0)
                .paint(new Rect(10, 0, 12, 22), Kind.STREET, 0, 0)
                .build();
        KingdomGroundPiece garden = GameTestKit.ground(village.level, "celestial", origin, ground, 0, "residential#0", new Contents(List.of(), List.of(), List.of(), Optional.empty(), Optional.empty(), Optional.empty(), List.of(), patches, Optional.empty()));
        GameTestKit.draw(village.level, garden);
        village.pieces.add(garden);
        village.start("dominion");
        Set<BlockPos> bushes = garden.placeholders(Set.of(Blocks.DEAD_BUSH)).keySet();
        Set<BlockPos> soil = garden.placeholders(Set.of(Blocks.COARSE_DIRT, Blocks.ROOTED_DIRT)).keySet();
        Set<BlockPos> lichen = garden.placeholders(Set.of(Blocks.GLOW_LICHEN)).keySet();
        helper.assertTrue(!bushes.isEmpty() && soil.size() == 230 && lichen.size() == 2, bushes.size() + " bushes, " + soil.size() + " soil, " + lichen.size() + " lichen");
        Stream.of(bushes, soil, lichen).flatMap(Set::stream).forEach(pos -> helper.assertTrue(village.level.getBlockState(pos).is(Mending.WEATHERED), village.level.getBlockState(pos) + " isn't there to be cleaned"));

        BlockPos inTheBed = soil.stream().map(BlockPos::above).filter(pos -> village.level.getBlockState(pos).isAir()).sorted().findFirst().orElseThrow();
        Map<BlockPos, BlockState> own = Map.of(
                inTheBed, Blocks.DEAD_BUSH.defaultBlockState(),
                origin.offset(-3, -1, 2), Blocks.COARSE_DIRT.defaultBlockState(),
                origin.offset(-3, -1, 4), Blocks.ROOTED_DIRT.defaultBlockState(),
                origin.offset(11, 0, 8), Blocks.GLOW_LICHEN.defaultBlockState().setValue(BlockStateProperties.DOWN, true));
        own.forEach((pos, state) -> village.level.setBlock(pos, state, 2));
        village.restore();
        village.finishEverything();
        bushes.forEach(pos -> helper.assertTrue(village.level.getBlockState(pos).is(Blocks.FERN), "still " + village.level.getBlockState(pos)));
        soil.forEach(pos -> helper.assertTrue(village.level.getBlockState(pos).is(Blocks.MOSS_BLOCK) || village.level.getBlockState(pos).is(Blocks.GRASS_BLOCK), "still " + village.level.getBlockState(pos)));
        lichen.forEach(pos -> helper.assertTrue(village.level.getBlockState(pos).isAir(), "still " + village.level.getBlockState(pos)));
        own.forEach((pos, state) -> helper.assertTrue(village.level.getBlockState(pos).is(state.getBlock()), "somebody's own " + state + " is now " + village.level.getBlockState(pos)));
        helper.succeed();
    }

    private static void walkTheCity(GameTestHelper helper, String city, int index) {
        ServerLevel level = helper.getLevel();
        BlockPos origin = helper.absolutePos(BlockPos.ZERO).atY(0).offset(2048 + index * 1024, 0, 0);
        String palette = Constants.MOD_ID + ":palette/" + city;
        String template = city.equals("dominion") ? "kingdom/home_gabled" : "kingdom/home_domed";
        Rect lot = new Rect(-14, 15, -2, city.equals("dominion") ? 23 : 25);
        KingdomGround.Draft cells = new KingdomGround.Draft(new Rect(-16, -2, 16, 42))
                .paint(new Rect(-10, 0, 10, 14), Kind.PLAZA, 0, KingdomGround.LANDMARK)
                .paint(new Rect(-1, 15, 1, 28), Kind.STREET, 0, KingdomGround.LANDMARK)
                .paint(new Rect(2, 15, 2, 28), Kind.HIGH_WALL, 0, KingdomGround.LANDMARK)
                .paint(lot, Kind.BUILDING, 0, KingdomGround.LANDMARK)
                .paint(new Rect(-9, 32, 9, 41), Kind.WALL, PORTAL_LEVEL, KingdomGround.LANDMARK)
                .paint(new Rect(-4, 32, 4, 41), Kind.PORTAL, PORTAL_LEVEL, KingdomGround.LANDMARK);
        for (int up = 0; up < PORTAL_LEVEL; up++) {
            cells.paint(new Rect(-1, 29 + up, 1, 29 + up), Kind.STEPS, up, KingdomGround.LANDMARK);
        }
        KingdomGround ground = cells.build();
        KingdomBuildingPiece home = new KingdomBuildingPiece(level.getStructureManager(), level.registryAccess(), id(template),
                KingdomBuildingPiece.anchor(level.getStructureManager(), id(template), Rotation.COUNTERCLOCKWISE_90, origin.getX() + lot.minX(), origin.getY(), origin.getZ() + lot.minZ()),
                Rotation.COUNTERCLOCKWISE_90, palette, "landmark", EnumSet.allOf(Side.class));
        KingdomFixturePiece portal = new KingdomFixturePiece(level.getStructureManager(), level.registryAccess(), id("kingdom/portal"),
                KingdomBuildingPiece.anchor(level.getStructureManager(), id("kingdom/portal"), Rotation.CLOCKWISE_180, origin.getX() - 9, origin.getY() + PORTAL_LEVEL, origin.getZ() + 32),
                Rotation.CLOCKWISE_180, palette, "landmark", false);
        List<ChunkPos> chunks = ChunkPos.rangeClosed(new ChunkPos(origin.offset(-20, 0, -4)), new ChunkPos(origin.offset(20, 0, 48))).toList();
        chunks.forEach(chunk -> level.setChunkForced(chunk.x, chunk.z, true));
        List.of(GameTestKit.ground(level, city, origin, ground, KingdomGround.LANDMARK, "landmark", GameTestKit.lamps()), home, portal).forEach(piece -> GameTestKit.draw(level, piece));

        FolkTheme.Site site = FolkTheme.Loader.INSTANCE.get(city).sites().get(id(template));
        Streets streets = new Streets(ground, origin);
        Stop market = new Stop(origin.offset(0, 0, 4), null);
        Stop bed = new Stop(home.toWorld(site.homes().get(0).pos()), home.toWorld(site.door()));
        Stop arch = new Stop(origin.offset(0, PORTAL_LEVEL, 38), null);
        Deque<Trip> trips = new ArrayDeque<>();
        for (Stop[] way : new Stop[][]{{market, bed}, {bed, arch}, {arch, market}}) {
            Trip trip = streets.trip(way[0], way[1]);
            helper.assertTrue(trip != null, "no way from " + way[0].spot().subtract(origin) + " to " + way[1].spot().subtract(origin));
            trips.add(trip);
        }
        KingdomFolk folk = VaelithEntities.KINGDOM_FOLK.get().create(level);
        folk.moveTo(Vec3.atBottomCenterOf(market.spot()));
        level.addFreshEntity(folk);
        BlockPos[] goal = {market.spot()};
        helper.succeedWhen(() -> {
            helper.assertFalse(folk.isWalking(), "at " + folk.position().subtract(Vec3.atBottomCenterOf(origin)) + " heading for " + goal[0].subtract(origin));
            if (!folk.stuckAt().isEmpty() || folk.distanceToSqr(Vec3.atBottomCenterOf(goal[0])) >= 4) {
                helper.fail("stopped at " + folk.position().subtract(Vec3.atBottomCenterOf(origin)) + " heading for " + goal[0].subtract(origin) + ", stuck at " + folk.stuckAt());
            }
            if (!trips.isEmpty()) {
                goal[0] = trips.peek().points().get(trips.peek().points().size() - 1);
                folk.walk(trips.poll());
            }
            helper.assertTrue(trips.isEmpty() && !folk.isWalking(), trips.size() + " trips to go");
            folk.discard();
            chunks.forEach(chunk -> level.setChunkForced(chunk.x, chunk.z, false));
        });
    }

    private static void safe(GameTestHelper helper, Village village) {
        village.level.setDayTime(NOON);
        BlockPos stand = village.corner.offset(17, 1, 12);
        BronzeSentinel sentinel = VaelithEntities.BRONZE_SENTINEL.get().create(village.level);
        sentinel.moveTo(stand.getX() + 0.5, stand.getY(), stand.getZ() + 0.5);
        sentinel.setNoAi(true);
        village.level.addFreshEntity(sentinel);
        ServerPlayer player = village.bringPlayer();
        helper.assertTrue(sentinel.canAttack(player), "calm before the kingdom is restored");
        village.restore();
        helper.assertFalse(sentinel.canAttack(player), "still hostile in a restored kingdom");
        KingdomFolk folk = VaelithEntities.KINGDOM_FOLK.get().create(village.level);
        folk.moveTo(stand.getX() + 2.5, stand.getY(), stand.getZ() + 0.5);
        village.level.addFreshEntity(folk);
        sentinel.setNoAi(false);
        sentinel.setHealth(20);
        helper.startSequence()
                .thenExecuteAfter(5, sentinel::startSlam)
                .thenWaitUntil(() -> helper.assertTrue(sentinel.slamTicks() == 0 && !sentinel.canSlam(), "no slam yet"))
                .thenExecuteAfter(5, () -> {
                    helper.assertTrue(folk.isAlive() && folk.getHealth() == folk.getMaxHealth(), "the slam hit someone living there");
                    folk.discard();
                    sentinel.discard();
                    village.sendPlayerAway();
                })
                .thenSucceed();
    }

    private static void talk(GameTestHelper helper, Village village) {
        village.level.setDayTime(NIGHT);
        FolkLife life = village.restore();
        ServerPlayer player = village.bringPlayer();
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(life.body(1) != null && life.body(1).onGround(), "nobody to talk to"))
                .thenExecute(() -> {
                    KingdomFolk body = life.body(1);
                    player.setPos(body.getX() + 2, body.getY(), body.getZ());
                    helper.assertTrue(player.interactOn(body, InteractionHand.MAIN_HAND).consumesAction(), "ignored a right click");
                    helper.assertTrue(body.isTalking(), "not talking");
                    village.level.setDayTime(Rota.DAY - 100);
                })
                .thenWaitUntil(() -> helper.assertFalse(life.body(1).isTalking(), "never stops talking"))
                .thenWaitUntil(() -> helper.assertTrue(life.body(1).isLyingDown(), "never went home after a talk"))
                .thenExecute(() -> helper.assertFalse(player.interactOn(life.body(1), InteractionHand.MAIN_HAND).consumesAction(), "talks in their sleep"))
                .thenExecute(village::sendPlayerAway)
                .thenSucceed();
    }

    private static void stallsGoUp(GameTestHelper helper, Village village) {
        village.level.setDayTime(NOON);
        FolkLife life = village.restore();
        List<Stall> stalls = life.town().stalls();
        helper.assertTrue(stalls.stream().map(Stall::job).toList().equals(List.of("provisioner", "chandler", "stonecutter")), "stalls are " + stalls);
        BoundingBox broken = stalls.get(0).box();
        stalls.forEach(stall -> helper.assertTrue(village.remains(stall.box()) > 4 && village.blocksIn(stall.box()) == village.remains(stall.box()), "no remains of the " + stall.job() + "'s old stall"));
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(village.record.stalls().size() == 3, village.record.stalls().size() + " stalls up"))
                .thenExecute(() -> {
                    helper.assertTrue(village.record.stalls().values().stream().allMatch(Optional::isEmpty), "somebody needs a stand-in spot");
                    for (Stall stall : stalls) {
                        Map<BlockPos, BlockState> up = village.states(stall.box());
                        up.keySet().forEach(pos -> village.level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2 | 16));
                        KingdomBuildingPiece.put(village.level, stall.template(), stall.box(), stall.rotation(), village.palette);
                        FolkLife.stock(village.level, stall.box(), FolkLife.produce());
                        helper.assertTrue(up.equals(village.states(stall.box())), "something of the old stall is left at the " + stall.job() + "'s");
                        helper.assertTrue(village.blocksIn(stall.box()) > 10, stall.job() + " only got " + village.blocksIn(stall.box()) + " blocks");
                        for (BlockPos pos : List.of(stall.stand().spot(), stall.stand().door())) {
                            helper.assertTrue(village.level.getBlockState(pos).isAir() && village.level.getBlockState(pos.above()).isAir(), "no room for the trader at " + stall.job());
                        }
                        for (int ahead = 1; ahead <= 3; ahead++) {
                            BlockPos pos = stall.stand().spot().relative(stall.stand().facing(), ahead);
                            helper.assertTrue(village.level.getBlockState(pos.above()).isAir() && (ahead == 1 || village.level.getBlockState(pos).isAir()), "can't reach over the counter of " + stall.job());
                        }
                    }
                    long crates = BlockPos.betweenClosedStream(broken).map(village.level::getBlockState).filter(state -> state.is(FolkLife.PRODUCE))
                            .map(state -> BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath()).distinct().count();
                    helper.assertTrue(crates == Math.min(3, FolkLife.produce().size()), crates + " kinds of crate on the stall");
                    BlockPos.betweenClosedStream(broken).forEach(pos -> village.level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2 | 16));
                    village.bringPlayer();
                })
                .thenWaitUntil(() -> {
                    for (int who : TRADERS) {
                        Stop stand = life.rota().legAt(who, NOON).to();
                        helper.assertTrue(life.body(who) != null && life.body(who).blockPosition().equals(stand.spot()), "nobody at " + stand);
                    }
                })
                .thenExecute(() -> {
                    helper.assertTrue(village.blocksIn(broken) == 0, "a broken stall came back");
                    helper.assertTrue(village.opensTrades(life.body(0)), "no trades without a stall");
                    village.sendPlayerAway();
                })
                .thenSucceed();
    }

    private static void blockedStall(GameTestHelper helper, Village village) {
        village.level.setDayTime(NOON);
        Stall blocked = village.restore().town().stalls().get(1);
        BlockPos table = blocked.stand().spot();
        village.level.setBlockAndUpdate(table, Blocks.CRAFTING_TABLE.defaultBlockState());
        long remains = village.remains(blocked.box());
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(village.record.stalls().size() == 3, village.record.stalls().size() + " stalls seen to"))
                .thenExecute(() -> {
                    helper.assertTrue(village.blocksIn(blocked.box()) == remains + 1 && village.remains(blocked.box()) == remains && village.level.getBlockState(table).is(Blocks.CRAFTING_TABLE), "built over a block");
                    helper.assertTrue(village.record.stalls().get("chandler").isPresent(), "nowhere to stand instead");
                    village.bringPlayer();
                })
                .thenWaitUntil(() -> {
                    FolkLife life = village.life();
                    helper.assertTrue(life != null && life.town().stalls().size() == 2, "still walking round a stall that isn't there");
                    KingdomFolk body = life.body(2);
                    helper.assertTrue(body != null && body.blockPosition().equals(village.record.stalls().get("chandler").get()), "nobody at the stand-in spot");
                })
                .thenExecute(() -> {
                    helper.assertTrue(village.opensTrades(village.life().body(2)), "no trades at the stand-in spot");
                    village.sendPlayerAway();
                })
                .thenSucceed();
    }

    private static void fullBarrel(GameTestHelper helper, Village village) {
        village.level.setDayTime(NOON);
        Stall stall = village.restore().town().stalls().get(1);
        BlockPos barrel = village.square.stallRemains().keySet().stream().filter(pos -> stall.box().isInside(pos) && village.level.getBlockState(pos).is(Blocks.BARREL)).findFirst().orElseThrow();
        ((Container) village.level.getBlockEntity(barrel)).setItem(0, new ItemStack(Items.DIAMOND));
        long remains = village.remains(stall.box());
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(village.record.stalls().size() == 3, village.record.stalls().size() + " stalls seen to"))
                .thenExecute(() -> {
                    helper.assertTrue(village.record.stalls().get(stall.job()).isPresent() && village.remains(stall.box()) == remains, "the old stall was cleared");
                    helper.assertTrue(((Container) village.level.getBlockEntity(barrel)).getItem(0).is(Items.DIAMOND), "the barrel lost what was in it");
                })
                .thenSucceed();
    }

    private static void tradeAtTheStall(GameTestHelper helper, Village village) {
        village.level.setDayTime(NOON);
        FolkLife life = village.restore();
        ServerPlayer player = village.bringPlayer();
        Resident baker = village.record.folk().get(0);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(life.body(0) != null && life.body(0).onGround(), "no provisioner"))
                .thenExecute(() -> {
                    player.getInventory().add(new ItemStack(Items.GOLD_NUGGET, 5));
                    helper.assertTrue(village.opensTrades(life.body(0)), "no trade screen");
                    MerchantMenu menu = (MerchantMenu) player.containerMenu;
                    int bread = menu.getOffers().stream().map(o -> o.getResult().getItem()).toList().indexOf(Items.BREAD);
                    menu.setSelectionHint(bread);
                    menu.tryMoveItems(bread);
                    menu.clicked(2, 0, ClickType.QUICK_MOVE, player);
                    helper.assertTrue(player.getInventory().countItem(Items.BREAD) == 4, player.getInventory().countItem(Items.BREAD) + " bread");
                    helper.assertTrue(menu.getOffers().get(bread).getUses() == 1 && baker.used(bread, 0) == 1, "the trade wasn't counted");
                    player.closeContainer();
                    helper.assertTrue(player.getInventory().countItem(Items.GOLD_NUGGET) == 2, player.getInventory().countItem(Items.GOLD_NUGGET) + " nuggets left");
                    helper.assertTrue(life.body(0).isTalking() && life.body(0).getTradingPlayer() == null, "no word after a trade");
                    helper.assertTrue(KingdomRecord.load(village.record.save()).folk().get(0).used(bread, 0) == 1, "a reload restocks");
                    helper.assertTrue(life.offers(village.level, 0).get(bread).getUses() == 1, "opening it again restocks");
                    village.level.setDayTime(Rota.DAY + NOON);
                    helper.assertTrue(life.offers(village.level, 0).get(bread).getUses() == 0, "no fresh bread the next day");
                    helper.assertTrue(village.opensTrades(life.body(0)), "won't trade twice");
                    player.setPos(player.getX() + 12, player.getY(), player.getZ());
                })
                .thenWaitUntil(() -> helper.assertTrue(life.body(0).getTradingPlayer() == null && player.containerMenu == player.inventoryMenu, "still trading from 12 blocks away"))
                .thenExecute(() -> {
                    helper.assertTrue(village.opensTrades(life.body(0)), "won't trade a third time");
                    life.body(0).hurt(village.level.damageSources().generic(), 1);
                })
                .thenWaitUntil(() -> helper.assertTrue(life.body(0).getTradingPlayer() == null && player.containerMenu == player.inventoryMenu, "trades while running away"))
                .thenExecute(village::sendPlayerAway)
                .thenSucceed();
    }

    private static void tradeInTheStreet(GameTestHelper helper, Village village) {
        village.level.setDayTime(NOON);
        FolkLife life = village.restore();
        ServerPlayer player = village.bringPlayer();
        BlockPos[] stopped = new BlockPos[1];
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(life.body(3) != null && life.body(3).blockPosition().equals(life.rota().legAt(3, NOON).to().spot()), "no stonecutter at work"))
                .thenExecute(() -> village.level.setDayTime(14500))
                .thenWaitUntil(() -> helper.assertTrue(life.body(3).isWalking() && !life.town().stalls().get(life.town().stalls().size() - 1).box().isInside(life.body(3).blockPosition()), "hasn't set off"))
                .thenExecute(() -> {
                    helper.assertTrue(village.opensTrades(life.body(3)), "won't trade in the street");
                    stopped[0] = life.body(3).blockPosition();
                })
                .thenExecuteAfter(300, () -> {
                    helper.assertTrue(life.body(3).blockPosition().closerThan(stopped[0], 1.5), "walked off in the middle of a trade");
                    helper.assertTrue(life.body(3).stuckAt().isEmpty(), "trading counted as being stuck");
                    helper.assertTrue(player.containerMenu instanceof MerchantMenu, "the screen closed by itself");
                    player.closeContainer();
                })
                .thenWaitUntil(() -> helper.assertTrue(life.body(3).isLyingDown(), "never got home after a trade"))
                .thenExecute(() -> {
                    helper.assertTrue(life.body(3).stuckAt().isEmpty(), "got stuck on the way home");
                    helper.assertFalse(village.opensTrades(life.body(3)), "trades in their sleep");
                    village.sendPlayerAway();
                })
                .thenSucceed();
    }

    private static void scholarsMoveIn(GameTestHelper helper, Village village) {
        village.level.setDayTime(NOON);
        FolkLife life = village.restore();
        List<Resident> folk = village.record.folk();
        helper.assertTrue(folk.stream().map(Resident::job).toList().equals(List.of("provisioner", "lampkeeper", "chandler", "stonecutter", "archivist", "copyist")),
                "jobs are " + folk.stream().map(Resident::job).toList());
        KingdomRecord older = KingdomRecord.load(village.record.save());
        older.folk().subList(4, 6).clear();
        FolkLife.open(village.level, older);
        helper.assertTrue(older.folk().stream().map(Resident::fullName).toList().equals(folk.stream().map(Resident::fullName).toList()), "an older save got " + older.folk().size() + " folk");
        village.bringPlayerToTheArchive();
        helper.startSequence()
                .thenWaitUntil(() -> {
                    for (int who = 4; who < 6; who++) {
                        Stop desk = life.rota().legAt(who, village.level.getDayTime()).to();
                        helper.assertTrue(village.record.quarter("scholars#1") != null && !desk.equals(folk.get(who).home()), "no desk for " + folk.get(who).job());
                        helper.assertTrue(life.body(who) != null && life.body(who).blockPosition().equals(desk.spot()), folk.get(who).job() + " isn't at work");
                    }
                })
                .thenExecute(() -> village.level.setDayTime(NIGHT))
                .thenWaitUntil(() -> {
                    for (int who = 4; who < 6; who++) {
                        helper.assertTrue(life.body(who).isLyingDown() && life.body(who).blockPosition().equals(folk.get(who).home().spot()), folk.get(who).job() + " isn't in bed");
                    }
                })
                .thenExecute(() -> {
                    helper.assertTrue(life.body(4).stuckAt().isEmpty() && life.body(5).stuckAt().isEmpty(), "got stuck");
                    village.sendPlayerAway();
                })
                .thenSucceed();
    }

    private static void sellTheChart(GameTestHelper helper, Village village) {
        village.level.setDayTime(NOON);
        FolkLife life = village.restore();
        helper.assertTrue(village.record.isCharted() && village.record.chart() == null, "found a kingdom in a flat world");
        helper.assertTrue(life.offers(village.level, 4).size() == 1, "a chart that leads nowhere is for sale");
        BlockPos target = village.corner.offset(300, 0, -200);
        village.record.setChart(Chart.draw(village.level, target.getX(), target.getZ()));
        ServerPlayer player = village.bringPlayerToTheArchive();
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(life.body(4) != null && life.body(4).onGround(), "no archivist"))
                .thenExecute(() -> {
                    player.getInventory().add(new ItemStack(Items.GOLD_INGOT, 12));
                    helper.assertTrue(village.opensTrades(life.body(4)), "no trade screen");
                    MerchantMenu menu = (MerchantMenu) player.containerMenu;
                    menu.setSelectionHint(1);
                    menu.tryMoveItems(1);
                    menu.clicked(2, 0, ClickType.QUICK_MOVE, player);
                    helper.assertTrue(player.getInventory().countItem(Items.FILLED_MAP) == 1, player.getInventory().countItem(Items.FILLED_MAP) + " charts");
                    player.closeContainer();
                    helper.assertTrue(player.getInventory().countItem(Items.GOLD_INGOT) == 6, player.getInventory().countItem(Items.GOLD_INGOT) + " ingots left");
                    ItemStack chart = player.getInventory().items.stream().filter(stack -> stack.is(Items.FILLED_MAP)).findFirst().orElseThrow();
                    MapItemSavedData map = MapItem.getSavedData(chart, village.level);
                    helper.assertTrue(map != null && map.scale == 2, "nothing on the chart");
                    CompoundTag mark = chart.getTag().getList("Decorations", Tag.TAG_COMPOUND).getCompound(0);
                    map.tickCarriedBy(player, chart);
                    List<ChartMarker> shown = StreamSupport.stream(map.getDecorations().spliterator(), false).map(ChartMarker::of).filter(Objects::nonNull).toList();
                    helper.assertTrue(shown.equals(List.of(ChartMarker.PALE_KINGDOM)) && mark.getDouble("x") == target.getX() && mark.getDouble("z") == target.getZ(), "marked " + mark + ", shows " + shown);
                    helper.assertTrue(life.offers(village.level, 4).get(1).isOutOfStock(), "sells a second one the same day");
                    village.level.setDayTime(Rota.DAY + NOON);
                    MerchantOffer tomorrow = life.offers(village.level, 4).get(1);
                    helper.assertTrue(!tomorrow.isOutOfStock() && ItemStack.isSameItemSameTags(tomorrow.getResult(), chart), "a different chart the next day");
                    KingdomRecord loaded = KingdomRecord.load(village.record.save());
                    helper.assertTrue(loaded.isCharted() && village.record.chart().equals(loaded.chart()), "a reload lost the chart");
                    FolkLife again = FolkLife.open(village.level, loaded);
                    loaded.folk().get(4).moveIn("Edda", 1);
                    helper.assertTrue(ItemStack.isSameItemSameTags(again.offers(village.level, 4).get(1).getResult(), chart), "a new archivist draws a new chart");
                    village.sendPlayerAway();
                })
                .thenSucceed();
    }

    private static void paleHours(GameTestHelper helper, Village village) {
        village.level.setDayTime(NOON);
        FolkLife life = village.restore();
        List<Resident> folk = village.record.folk();
        helper.assertTrue(folk.stream().map(Resident::job).toList().equals(List.of("glassblower", "mason", "gardener", "watcher", "astronomer")),
                "jobs are " + folk.stream().map(Resident::job).toList());
        KingdomRecord older = KingdomRecord.load(village.record.save());
        older.folk().remove(older.folk().size() - 1);
        older.folk().forEach(resident -> resident.takeJob("watcher"));
        FolkLife.open(village.level, older);
        helper.assertTrue(older.folk().stream().map(r -> r.fullName() + r.job()).toList().equals(folk.stream().map(r -> r.fullName() + r.job()).toList()), "an older save got other folk");
        village.bringPlayer();
        helper.startSequence()
                .thenWaitUntil(() -> {
                    helper.assertTrue(life.body(0) != null && life.body(0).blockPosition().closerThan(life.town().work("glassblower").get(0).spot(), 2), "nobody at the furnace");
                    for (int who = 1; who < 5; who++) {
                        helper.assertTrue(life.body(who) != null && life.body(who).isLyingDown(), folk.get(who).job() + " is up at noon");
                    }
                })
                .thenExecute(() -> {
                    for (Resident resident : folk) {
                        helper.assertTrue(village.level.getBlockState(resident.home().spot()).is(VaelithBlocks.PALE_BEDROLL.get()), "wrong bed for " + resident.fullName());
                    }
                    village.level.setDayTime(15000);
                })
                .thenWaitUntil(() -> {
                    helper.assertTrue(life.body(0).isLyingDown(), "the glassblower is still up");
                    helper.assertTrue(village.palace.isInside(life.body(4).blockPosition()) && !life.body(4).isWalking() && !life.body(4).isLyingDown(), "the astronomer isn't at work");
                    for (int who = 1; who < 4; who++) {
                        helper.assertTrue(!life.body(who).isLyingDown() && !life.body(who).isWalking(), folk.get(who).job() + " is still in bed");
                    }
                })
                .thenExecute(village::sendPlayerAway)
                .thenSucceed();
    }

    private static void paleStallsGoUp(GameTestHelper helper, Village village) {
        village.level.setDayTime(NOON);
        List<Stall> stalls = village.restore().town().stalls();
        helper.assertTrue(stalls.stream().map(Stall::job).toList().equals(List.of("glassblower", "mason", "gardener")), "stalls are " + stalls);
        Stall blocked = stalls.get(stalls.size() - 1);
        BlockPos table = blocked.stand().spot();
        village.level.setBlockAndUpdate(table, Blocks.CRAFTING_TABLE.defaultBlockState());
        long remains = village.remains(blocked.box());
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(village.record.stalls().size() == 3, village.record.stalls().size() + " stalls seen to"))
                .thenExecute(() -> {
                    helper.assertTrue(village.blocksIn(blocked.box()) == remains + 1 && village.level.getBlockState(table).is(Blocks.CRAFTING_TABLE), "built over a block");
                    BlockPos instead = village.record.stalls().get("gardener").orElseThrow();
                    helper.assertTrue(!instead.equals(table), "the gardener stands at " + instead);
                    for (Stall stall : stalls.subList(0, 2)) {
                        helper.assertTrue(village.record.stalls().get(stall.job()).isEmpty() && village.blocksIn(stall.box()) > 10, "no stall for the " + stall.job());
                        helper.assertTrue(!village.palace.intersects(stall.box()) && stall.box().isInside(stall.stand().spot()), "the " + stall.job() + " isn't on the market");
                        BlockPos ahead = stall.stand().spot().relative(stall.stand().facing(), 3);
                        helper.assertTrue(village.level.getBlockState(ahead).isAir() && village.level.getBlockState(ahead.above()).isAir(), "no room for customers");
                    }
                    village.bringPlayer();
                })
                .thenWaitUntil(() -> village.isAtWork(0, "glassblower"))
                .thenExecute(() -> {
                    helper.assertTrue(village.opensTrades(village.life().body(0)), "the glassblower won't trade");
                    village.player.closeContainer();
                    village.level.setDayTime(NIGHT);
                })
                .thenWaitUntil(() -> {
                    village.isAtWork(1, "mason");
                    village.isAtWork(2, "gardener");
                })
                .thenExecute(() -> {
                    for (int who : List.of(1, 2, 4)) {
                        helper.assertTrue(village.opensTrades(village.life().body(who)), village.record.folk().get(who).job() + " won't trade");
                        village.player.closeContainer();
                    }
                    village.sendPlayerAway();
                })
                .thenSucceed();
    }

    private static void leaveTheStalls(GameTestHelper helper, Village village) {
        village.level.setDayTime(NIGHT);
        village.restore();
        village.bringPlayer();
        var sequence = helper.startSequence();
        for (int day = 0; day < 4; day++) {
            int night = NIGHT + day * Rota.DAY;
            sequence.thenExecute(() -> village.level.setDayTime(night))
                    .thenWaitUntil(() -> {
                        village.isAtWork(1, "mason");
                        village.isAtWork(2, "gardener");
                    })
                    .thenExecute(() -> village.level.setDayTime(night + 2000))
                    .thenExecuteAfter(300, () -> {
                        for (int who = 0; who < 3; who++) {
                            helper.assertTrue(village.life().body(who).stuckAt().isEmpty(), village.record.folk().get(who).job() + " got stuck at " + village.life().body(who).stuckAt());
                        }
                    });
        }
        sequence.thenExecute(village::sendPlayerAway).thenSucceed();
    }

    private static void guestsStayGone(GameTestHelper helper, Village village) {
        village.level.setDayTime(NOON);
        village.restore();
        List<Resident> folk = village.record.folk();
        int who = folk.size();
        Resident joss = new Resident("Brask", folk.get(0).home(), "Joss", "debtor", 1);
        folk.add(joss);
        KingdomRevivalData.get(village.level).closeLife(village.record);
        village.bringPlayer();
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(village.life() != null && village.life().body(who) != null, "nobody from Vaelith"))
                .thenExecute(() -> {
                    KingdomFolk body = village.life().body(who);
                    helper.assertFalse(village.opensTrades(body), "a guest trades");
                    helper.assertTrue(body.isTalking(), "a guest has nothing to say");
                    body.hurt(village.level.damageSources().generic(), 100);
                    village.level.setDayTime(NOON + 10 * Rota.DAY);
                    village.bringPlayer();
                })
                .thenExecuteAfter(100, () -> {
                    helper.assertTrue(village.life().body(0) != null, "nobody is about");
                    helper.assertTrue(joss.isAway() && joss.name().equals("Joss") && village.life().body(who) == null, "somebody took the guest's place");
                    village.sendPlayerAway();
                })
                .thenSucceed();
    }

    private static void handInLoads(GameTestHelper helper, Village village) {
        village.level.setDayTime(NOON);
        FolkLife life = village.restore();
        ServerPlayer player = village.bringPlayer();
        KingdomRecord record = village.record;
        int who = record.folk().stream().map(Resident::job).toList().indexOf("stonecutter");
        Resident stonecutter = record.folk().get(who);
        int trades = life.offers(village.level, who).size() - 1;
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(life.body(who) != null && life.body(who).onGround(), "no stonecutter"))
                .thenExecute(() -> {
                    player.getInventory().add(new ItemStack(Items.POLISHED_DEEPSLATE, 64));
                    player.getInventory().add(new ItemStack(Items.POLISHED_DEEPSLATE, 64));
                    player.getInventory().add(new ItemStack(Items.SPRUCE_PLANKS, 64));
                    helper.assertTrue(village.opensTrades(life.body(who)), "no trade screen");
                    MerchantMenu menu = (MerchantMenu) player.containerMenu;
                    MerchantOffer row = menu.getOffers().get(0);
                    helper.assertTrue(row.getCostA().is(Items.POLISHED_DEEPSLATE) && row.getCostB().is(Items.SPRUCE_PLANKS) && row.getMaxUses() == 2, "the first row is " + row.getCostA() + " and " + row.getCostB() + " " + row.getMaxUses() + " times");
                    menu.setSelectionHint(0);
                    menu.tryMoveItems(0);
                    menu.clicked(2, 0, ClickType.QUICK_MOVE, player);
                    helper.assertTrue(record.commission("residential#0", "dominion/residential").loads() == 2 && row.isOutOfStock(), "handed in " + record.commissions().size());
                    helper.assertTrue(player.getInventory().countItem(Items.GOLD_NUGGET) == 12, player.getInventory().countItem(Items.GOLD_NUGGET) + " nuggets for two loads");
                    player.closeContainer();
                    helper.assertTrue(player.getInventory().countItem(Items.POLISHED_DEEPSLATE) == 64 && player.getInventory().countItem(Items.SPRUCE_PLANKS) == 48, "took too much");
                    helper.assertTrue(KingdomRecord.load(record.save()).commission("residential#0", "dominion/residential").loads() == 2, "a reload forgets the loads");
                    MerchantOffer next = life.offers(village.level, who).get(0);
                    helper.assertTrue(next.getCostB().is(Items.GLASS) && next.getMaxUses() == 5, "after the houses it's " + next.getCostB() + " " + next.getMaxUses() + " times");
                    helper.assertTrue(life.offers(village.level, who).size() == trades + 1, "wares before the work is done");
                    stonecutter.use(1, Math.floorDiv(village.level.getDayTime(), Rota.DAY));
                    helper.assertTrue(life.offers(village.level, who).get(2).getUses() == 1, "the row counts as a trade");
                })
                .thenWaitUntil(() -> helper.assertTrue(record.quarter("residential#0").revivalStage() == KingdomRevivalData.REBUILT, "the houses aren't done"))
                .thenExecute(() -> {
                    List<MerchantOffer> offers = life.offers(village.level, who);
                    helper.assertTrue(offers.size() == trades + 2 && offers.get(offers.size() - 1).getResult().is(VaelithBlocks.DOMINION_BANNER.get().asItem()), "no banners for sale");
                    helper.assertTrue(offers.get(2).getUses() == 1 && offers.get(offers.size() - 1).getUses() == 0, "the new ware moved the daily uses");
                    helper.assertTrue(record.palace().revivalStage() == KingdomRevivalData.POPULATED, "the palace is done already");
                    helper.assertTrue(village.opensTrades(life.body(who)), "won't trade again");
                    MerchantMenu menu = (MerchantMenu) player.containerMenu;
                    menu.setSelectionHint(0);
                    menu.tryMoveItems(0);
                    menu.clicked(2, 0, ClickType.QUICK_MOVE, player);
                    helper.assertTrue(record.commission("scholars#1", "dominion/scholars") == null, "took planks for glass");
                    player.closeContainer();
                    village.sendPlayerAway();
                })
                .thenSucceed();
    }

    private static void loadsDayAndNight(GameTestHelper helper, Village village) {
        village.level.setDayTime(NOON);
        FolkLife life = village.restore();
        ServerPlayer player = village.bringPlayer();
        KingdomRecord record = village.record;
        List<String> jobs = record.folk().stream().map(Resident::job).toList();
        int glassblower = jobs.indexOf("glassblower");
        int mason = jobs.indexOf("mason");
        long today = Math.floorDiv(village.level.getDayTime(), Rota.DAY);
        helper.startSequence()
                .thenWaitUntil(() -> village.isAtWork(glassblower, "glassblower"))
                .thenExecute(() -> {
                    for (int i = 0; i < 3; i++) {
                        player.getInventory().add(new ItemStack(Items.POLISHED_DIORITE, 32));
                    }
                    player.getInventory().add(new ItemStack(Items.WHITE_WOOL, 16));
                    helper.assertTrue(altarSays(village, "residential#0").equals("message.vaelith.altar.works.mason_glassblower"), "the altar says " + altarSays(village, "residential#0"));
                    helper.assertTrue(village.opensTrades(life.body(glassblower)), "the glassblower won't trade");
                    helper.assertTrue(life.isAtDesk(glassblower) && isLoad(life.body(glassblower).getOffers().get(0), Items.WHITE_WOOL, 2), "the glassblower takes no loads");
                    List<MerchantOffer> beside = life.offers(village.level, mason);
                    helper.assertTrue(!life.isAtDesk(mason) && beside.stream().noneMatch(offer -> offer.getCostA().is(Items.POLISHED_DIORITE)), "the works are open twice");
                    life.sold(village.level, mason, 0);
                    helper.assertTrue(record.commissions().isEmpty() && record.folk().get(mason).used(0, today) == 1, "one of the mason's own trades counts as a load");
                    handInOne(player);
                    helper.assertTrue(record.commission("residential#0", "celestial/residential").loads() == 1, "the glassblower's load is gone");
                    player.closeContainer();
                    helper.assertTrue(isLoad(life.offers(village.level, mason).get(0), Items.WHITE_WOOL, 1), "the works stay closed after the customer left");
                    village.level.setDayTime(NIGHT);
                })
                .thenWaitUntil(() -> village.isAtWork(mason, "mason"))
                .thenExecute(() -> {
                    helper.assertTrue(village.opensTrades(life.body(mason)) && life.isAtDesk(mason), "the mason takes no loads");
                    handInOne(player);
                    helper.assertTrue(record.commission("residential#0", "celestial/residential").loads() == 2, "the mason's load went somewhere else");
                    helper.assertTrue(player.getInventory().countItem(Items.GOLD_NUGGET) == 12, player.getInventory().countItem(Items.GOLD_NUGGET) + " nuggets for two loads");
                    player.closeContainer();
                    helper.assertTrue(isLoad(life.offers(village.level, mason).get(0), Items.GLASS, 8), "the citadel isn't next");
                    helper.assertTrue(life.works().title().getString().equals("Citadel works, 0 of 8"), life.works().title().getString());
                })
                .thenWaitUntil(() -> helper.assertTrue(record.quarter("residential#0").revivalStage() == KingdomRevivalData.REBUILT, "the houses aren't done"))
                .thenExecute(() -> {
                    List<MerchantOffer> masons = life.offers(village.level, mason);
                    helper.assertTrue(masons.get(masons.size() - 1).getResult().is(VaelithBlocks.PALE_STONE_RELIEF.get().asItem()), "the mason sells no reliefs");
                    life.sold(village.level, mason, masons.size() - 1);
                    helper.assertTrue(life.offers(village.level, mason).get(life.offers(village.level, mason).size() - 1).getUses() == 1, "the relief didn't count");
                    MerchantOffer other = life.offers(village.level, glassblower).get(life.offers(village.level, glassblower).size() - 1);
                    helper.assertTrue(other.getResult().is(VaelithBlocks.PALE_STONE_RELIEF.get().asItem()) && other.getUses() == 0, "the glassblower's reliefs are the mason's");
                    village.finishEverything();
                    helper.assertTrue(life.works().title() == null && village.weathered().isEmpty(), village.weathered().size() + " blocks still weathered");
                    helper.assertTrue(record.allQuarters().stream().allMatch(quarter -> quarter.revivalStage() == KingdomRevivalData.REBUILT), "a quarter isn't rebuilt");
                    MerchantOffer trim = life.offers(village.level, mason).get(life.offers(village.level, mason).size() - 1);
                    helper.assertTrue(trim.getResult().is(VaelithItems.CELESTIAL_ARMOR_TRIM_SMITHING_TEMPLATE.get()) && trim.getCostA().is(Items.GOLD_INGOT) && trim.getCostA().getCount() == 16, "the mason's last offer sells " + trim.getResult() + " for " + trim.getCostA());
                    village.sendPlayerAway();
                })
                .thenSucceed();
    }

    private static boolean isLoad(MerchantOffer offer, Item second, int left) {
        return offer.getCostA().is(Items.POLISHED_DIORITE) && offer.getCostB().is(second) && offer.getMaxUses() == left;
    }

    private static void handInOne(ServerPlayer player) {
        MerchantMenu menu = (MerchantMenu) player.containerMenu;
        menu.setSelectionHint(0);
        menu.tryMoveItems(0);
        menu.clicked(2, 0, ClickType.PICKUP, player);
        player.getInventory().add(menu.getCarried());
        menu.setCarried(ItemStack.EMPTY);
    }

    private static String altarSays(Village village, String quarter) {
        return ((TranslatableContents) village.life().works().status(village.record.quarter(quarter), village.record.folk()).getContents()).getKey();
    }

    private static void noMason(GameTestHelper helper, Village village) {
        FolkLife life = village.restore();
        List<Resident> folk = village.record.folk();
        int astronomer = folk.stream().map(Resident::job).toList().indexOf("astronomer");
        helper.assertFalse(life.posts(astronomer), "the astronomer takes loads in a city with a mason");
        folk.stream().filter(resident -> resident.job().equals("mason")).forEach(resident -> resident.takeJob("watcher"));
        helper.assertFalse(life.posts(astronomer), "the astronomer takes loads in a city with a glassblower");
        folk.stream().filter(resident -> resident.job().equals("glassblower")).forEach(resident -> resident.takeJob("watcher"));
        helper.assertTrue(life.posts(astronomer) && isLoad(life.offers(village.level, astronomer).get(0), Items.WHITE_WOOL, 2), "nobody takes loads in a city without homes");
        helper.assertTrue(altarSays(village, "residential#0").equals("message.vaelith.altar.works.astronomer"), "the altar says " + altarSays(village, "residential#0"));
        helper.succeed();
    }

    private static void rebuild(GameTestHelper helper, Village village) {
        FolkLife life = village.restore();
        KingdomRecord record = village.record;
        BlockPos hole = village.weathered().get(0);
        village.level.setBlock(hole, Blocks.AIR.defaultBlockState(), 2);
        helper.assertTrue(life.works().quarters().stream().map(Works.Quarter::id).toList().equals(List.of("residential#0", "scholars#1", "landmark")), "the order is " + life.works().quarters());
        helper.assertTrue(life.works().handInFree(7) == 7, "didn't take seven loads");
        for (int i = 0; i < 30; i++) {
            life.works().mend(village.level);
        }
        int left = village.weathered().size();
        helper.assertTrue(left > 0, "all done after thirty batches");
        KingdomRevivalData data = KingdomRevivalData.get(village.level);
        data.closeLife(record);
        Works works = data.life(village.level, record).works();
        for (int i = 0; i < 2000; i++) {
            works.mend(village.level);
        }
        helper.assertTrue(record.quarter("scholars#1").revivalStage() == KingdomRevivalData.REBUILT, "the scholars' quarter isn't done");
        helper.assertTrue(record.palace().revivalStage() == KingdomRevivalData.POPULATED && village.weathered().stream().anyMatch(village.palace::isInside), "the palace came early");
        helper.assertTrue(works.handInFree(1) == 1, "didn't take one load");
        for (int i = 0; i < 2000; i++) {
            works.mend(village.level);
        }
        KingdomBuildingPiece palace = village.pieces.stream().filter(piece -> piece instanceof KingdomBuildingPiece b && b.templateName().equals("vaelith:kingdom/palace")).map(piece -> (KingdomBuildingPiece) piece).findFirst().orElseThrow();
        List<BlockPos> lights = FolkTheme.Loader.INSTANCE.get("dominion").works().orElseThrow().adds().get(id("kingdom/palace")).stream().map(list -> list.get(0)).map(Fixture::pos).map(palace::toWorld).toList();
        int up = lights.size() / 8;
        helper.assertTrue(up > 0 && lights.stream().limit(up).noneMatch(pos -> village.level.getBlockState(pos).isAir()), "one load didn't hang " + up + " lights");
        helper.assertTrue(lights.stream().skip(up).allMatch(pos -> village.level.getBlockState(pos).isAir()), "the later lights are up after one load");
        helper.assertTrue(record.palace().revivalStage() == KingdomRevivalData.POPULATED, "one load finished the palace");
        helper.assertTrue(works.handInFree(100) == 7 && works.open() == null && works.title() == null, "the palace takes seven more");
        for (int i = 0; i < 2000; i++) {
            works.mend(village.level);
        }
        helper.assertTrue(village.weathered().isEmpty(), village.weathered().size() + " blocks still weathered, the first at " + village.weathered().stream().findFirst());
        helper.assertTrue(record.allQuarters().stream().allMatch(quarter -> quarter.revivalStage() == KingdomRevivalData.REBUILT), "a quarter isn't rebuilt");
        helper.assertTrue(village.level.getBlockState(hole).isAir(), "filled a hole");
        BlockPos wall = hole.above();
        village.level.setBlock(wall, VaelithBlocks.MOSSY_ANCIENT_STONE_BRICKS.get().defaultBlockState(), 2);
        works.mend(village.level);
        helper.assertTrue(village.level.getBlockState(wall).is(Mending.WEATHERED), "still mending a finished city");
        List<String> wares = works.wares().stream().map(ware -> BuiltInRegistries.ITEM.getKey(ware.getResult().getItem()).getPath()).toList();
        helper.assertTrue(wares.equals(List.of("dominion_banner", "dominion_relief", "dominion_armor_trim_smithing_template")), "for sale are " + wares);
        helper.succeed();
    }

    private static void noStonecutter(GameTestHelper helper, Village village) {
        village.level.setDayTime(NOON);
        FolkLife life = village.restore();
        village.bringPlayer();
        List<Resident> folk = village.record.folk();
        int who = folk.stream().map(Resident::job).toList().indexOf("stonecutter");
        int archivist = folk.stream().map(Resident::job).toList().indexOf("archivist");
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(life.body(who) != null, "no stonecutter"))
                .thenExecute(() -> {
                    life.body(who).hurt(village.level.damageSources().generic(), 100);
                    helper.assertTrue(folk.get(who).isAway(), "still here");
                    helper.assertTrue(IntStream.range(0, folk.size()).filter(life::posts).boxed().toList().equals(List.of(who)), "somebody else runs the works");
                    folk.get(who).takeJob("householder");
                    helper.assertTrue(life.posts(archivist), "nobody runs the works in a city without a stonecutter");
                    village.sendPlayerAway();
                })
                .thenSucceed();
    }

    private static void extraWorks(GameTestHelper helper, Village village) {
        FolkLife life = village.restore();
        KingdomRecord record = village.record;
        BlockPos porch = new BlockPos(6, 7, 14);
        BlockPos taken = new BlockPos(5, 7, 14);
        String base = """
                {"wants": [{"item": "minecraft:stick", "count": 1}], "pays": {"id": "minecraft:gold_nugget", "count": 1}}""";
        String extra = """
                {"title": "x", "loads": 2, "wants": [{"tag": "%s", "count": 2}, {"item": "minecraft:iron_ingot", "count": 1}], "pays": {"id": "minecraft:gold_ingot", "count": 1},
                 "wares": [{"buy": {"id": "minecraft:gold_ingot", "count": 1}, "sell": {"id": "minecraft:bell", "count": 1}, "maxUses": 1}],
                 "adds": {"vaelith:kingdom/dwelling_row": [[{"pos": [6, 7, 14], "block": {"Name": "minecraft:spruce_planks"}}], [{"pos": [5, 7, 14], "block": {"Name": "minecraft:spruce_planks"}}]]}}""";
        Map<ResourceLocation, JsonElement> files = new HashMap<>();
        files.put(id("dominion/residential"), JsonParser.parseString(base));
        files.put(id("dominion/scholars"), JsonParser.parseString(base));
        files.put(id("dominion/residential/vaelith"), JsonParser.parseString(extra.formatted("minecraft:stone_crafting_materials")));
        files.put(id("dominion/residential/minecraft"), JsonParser.parseString(extra.formatted("vaelith:nothing_at_all")));
        files.put(id("dominion/residential/not_a_mod"), JsonParser.parseString(extra.formatted("minecraft:planks")));
        Works works = new Works(village.level, record, FolkTheme.Loader.INSTANCE.get("dominion"), village.pieces, new Commission.Loader(files));
        helper.assertTrue(works.post().size() == 1 && works.post().get(0).getMaxUses() == 2, "an extra before its quarter is done");
        works.handInFree(2);
        for (int i = 0; i < 500; i++) {
            works.mend(village.level);
        }
        List<MerchantOffer> rows = works.post();
        helper.assertTrue(rows.size() == 4 && rows.get(0).getMaxUses() == 5, "posted " + rows.size() + " rows");
        helper.assertTrue(rows.stream().skip(1).map(row -> row.getCostA().getItem()).toList().containsAll(List.of(Items.COBBLESTONE, Items.BLACKSTONE, Items.COBBLED_DEEPSLATE)), "wants " + rows.get(1).getCostA());
        KingdomBuildingPiece row = village.pieces.stream().filter(piece -> piece instanceof KingdomBuildingPiece b && b.templateName().endsWith("dwelling_row")).map(piece -> (KingdomBuildingPiece) piece).findFirst().orElseThrow();
        village.level.setBlockAndUpdate(row.toWorld(porch), Blocks.AIR.defaultBlockState());
        village.level.setBlockAndUpdate(row.toWorld(taken), Blocks.GLASS.defaultBlockState());
        helper.assertTrue(works.handIn(2) && rows.get(1).getUses() == 1 && rows.get(3).getUses() == 1 && rows.get(0).getUses() == 0, "the three rows don't share a count");
        works.mend(village.level);
        helper.assertTrue(village.level.getBlockState(row.toWorld(porch)).isAir() && works.post().get(1).getMaxUses() == 1, "went up with a load missing");
        works.handIn(1);
        works.mend(village.level);
        helper.assertTrue(village.level.getBlockState(row.toWorld(porch)).is(Blocks.SPRUCE_PLANKS) && village.level.getBlockState(row.toWorld(taken)).is(Blocks.GLASS), "the extra didn't go up right");
        helper.assertTrue(works.post().size() == 1 && works.wares().size() == 1 && works.wares().get(0).getResult().is(Items.BELL), "sells " + works.wares().size() + " things");
        helper.assertTrue(record.quarter("residential#0").revivalStage() == KingdomRevivalData.REBUILT && works.quarters().get(0).loads() == 2, "an extra counts towards the city");
        helper.succeed();
    }

    private static void unloadedBuildings(GameTestHelper helper, Village village) {
        Works works = village.restore().works();
        KingdomRecord record = village.record;
        BlockPos houses = village.corner.offset(8, 0, 8);
        works.handInFree(7);
        village.forceHouses(false);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertFalse(village.level.hasChunkAt(houses), "the houses are still loaded"))
                .thenExecute(() -> {
                    for (int i = 0; i < 2000; i++) {
                        works.mend(village.level);
                    }
                    helper.assertTrue(record.quarter("scholars#1").revivalStage() == KingdomRevivalData.REBUILT, "the scholars waited for the houses");
                    helper.assertTrue(record.quarter("residential#0").revivalStage() == KingdomRevivalData.POPULATED && !village.level.hasChunkAt(houses), "mended houses that aren't loaded");
                    village.forceHouses(true);
                })
                .thenWaitUntil(() -> helper.assertTrue(village.level.hasChunkAt(houses), "the houses don't load"))
                .thenExecute(() -> {
                    for (int i = 0; i < 2000; i++) {
                        works.mend(village.level);
                    }
                    helper.assertTrue(record.quarter("residential#0").revivalStage() == KingdomRevivalData.REBUILT, "forgot the houses");
                })
                .thenSucceed();
    }

    private static void hutGoesUp(GameTestHelper helper, Village village) {
        Hut plot = village.plot();
        BlockPos bench = plot.toWorld(new BlockPos(3, 0, 2));
        KingdomRevivalData data = KingdomRevivalData.get(village.level);
        helper.assertTrue(village.ruin() > 10 && village.blocksIn(plot.box()) == village.ruin(), village.blocksIn(plot.box()) + " blocks on the plot, " + village.ruin() + " of them the old footings");
        village.restore();
        long crew = village.record.folk().stream().filter(resident -> resident.job().equals("householder")).count();
        helper.assertTrue(crew == 3, crew + " householders");
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(village.record.hut() != null, "no hut yet"))
                .thenExecute(() -> {
                    helper.assertTrue(village.record.hut().equals(Optional.of(plot)), "the hut is at " + village.record.hut() + " and not at " + plot);
                    helper.assertTrue(village.hutBlocks() == 126, "the hut has " + village.hutBlocks() + " blocks");
                    long lanterns = BlockPos.betweenClosedStream(plot.box()).filter(pos -> village.level.getBlockState(pos).is(VaelithBlocks.ANCIENT_METAL_LANTERN.get())).count();
                    helper.assertTrue(lanterns == 2, lanterns + " lanterns");
                    village.level.removeBlock(bench, false);
                    data.closeLife(village.record);
                    data.life(village.level, village.record);
                })
                .thenExecuteAfter(40, () -> helper.assertTrue(village.hutBlocks() == 125 && village.record.hut().equals(Optional.of(plot)), "the hut now has " + village.hutBlocks() + " blocks"))
                .thenSucceed();
    }

    private static void hutWaitsForThePlayer(GameTestHelper helper, Village village) {
        Hut plot = village.plot();
        BlockPos middle = plot.box().getCenter();
        village.bringPlayer().setPos(middle.getX() + 0.5, middle.getY(), middle.getZ() + 0.5);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(village.level.isPositionEntityTicking(middle) && !village.level.getEntitiesOfClass(ServerPlayer.class, AABB.of(plot.box())).isEmpty(), "nobody on the plot"))
                .thenExecute(village::restore)
                .thenExecuteAfter(40, () -> {
                    helper.assertTrue(village.record.hut() == null, "didn't wait for the player, " + village.record.hut());
                    village.sendPlayerAway();
                })
                .thenWaitUntil(() -> helper.assertTrue(village.record.hut() != null, "no hut yet"))
                .thenExecute(() -> {
                    helper.assertTrue(village.record.hut().equals(Optional.of(plot)), "the hut is at " + village.record.hut());
                    helper.assertTrue(village.hutBlocks() == 126, "the hut has " + village.hutBlocks() + " blocks");
                })
                .thenSucceed();
    }

    private static void hutOnRubble(GameTestHelper helper, Village village) {
        Hut plot = village.plot();
        KingdomWearPiece rubble = village.rubbleOnThePlot();
        helper.assertTrue(village.blocksIn(plot.box()) == village.ruin() + rubble().dead().size(), "no rubble on the plot");
        village.restore();
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(village.record.hut() != null, "no hut yet"))
                .thenExecuteAfter(40, () -> {
                    helper.assertTrue(village.record.hut().equals(Optional.of(plot)), "the hut is at " + village.record.hut());
                    helper.assertTrue(village.hutBlocks() == 126, "the hut has " + village.hutBlocks() + " blocks");
                    helper.assertTrue(Objects.equals(village.record.wear().get(rubble.at()), KingdomWearPiece.GONE), "the rubble comes back, " + village.record.wear());
                })
                .thenSucceed();
    }

    private static void hutByAChest(GameTestHelper helper, Village village) {
        BoundingBox plot = village.plot().box();
        KingdomWearPiece rubble = village.rubbleOnThePlot();
        long ruin = village.ruin();
        BlockPos chest = new BlockPos(plot.maxX() - 1, plot.minY(), plot.maxZ() - 1);
        village.level.setBlockAndUpdate(chest, Blocks.CHEST.defaultBlockState());
        village.restore();
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(village.record.hut() != null && village.record.wear().containsKey(rubble.at()), "still looking, or the rubble is untouched"))
                .thenExecute(() -> {
                    helper.assertTrue(village.record.hut().isEmpty(), "a hut at " + village.record.hut());
                    helper.assertTrue(village.level.getBlockState(chest).is(Blocks.CHEST) && village.ruin() == ruin, "the chest or the old footings are gone");
                    helper.assertTrue(village.record.wear().get(rubble.at()) == KingdomWearPiece.REVIVED && village.stands(rubble, rubble().revived()), "the hut took the rubble away");
                })
                .thenSucceed();
    }

    private static void noRoom(GameTestHelper helper, Village village) {
        BoundingBox plot = village.plot().box();
        BlockPos middle = plot.getCenter();
        long ruin = village.ruin();
        village.level.setBlockAndUpdate(middle, Blocks.CRAFTING_TABLE.defaultBlockState());
        KingdomRevivalData data = KingdomRevivalData.get(village.level);
        village.level.setDayTime(NOON);
        FolkLife life = village.restore();
        List<Integer> crew = village.crew();
        life.works().handInFree(1);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(village.record.hut() != null && village.record.doneAt().containsKey(0L), "still looking or still mending"))
                .thenExecute(() -> {
                    List<Stop> wall = life.works().site(0).wall();
                    crew.forEach(who -> helper.assertTrue(life.rota().legAt(who, 10000).to().equals(wall.get(crew.indexOf(who))), "builder " + who + " left for " + life.rota().legAt(who, 10000).to()));
                })
                .thenExecuteAfter(1, () -> {
                    helper.assertTrue(village.record.hut().isEmpty(), "a hut at " + village.record.hut());
                    helper.assertTrue(village.level.getBlockState(middle).is(Blocks.CRAFTING_TABLE), "the table is gone");
                    village.level.removeBlock(middle, false);
                    data.closeLife(village.record);
                    data.life(village.level, village.record);
                })
                .thenExecuteAfter(40, () -> helper.assertTrue(village.record.hut().isEmpty() && village.blocksIn(plot) == ruin && village.ruin() == ruin, "looked again"))
                .thenSucceed();
    }

    private static void wallForTheNight(GameTestHelper helper, Village village) {
        village.level.setDayTime(NOON);
        FolkLife life = village.restore();
        KingdomRecord record = village.record;
        village.bringPlayer();
        helper.assertTrue(life.works().handInFree(1) == 1, "didn't take a load");
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(record.hut() != null && record.commission("residential#0", "celestial/residential").mended().size() == 1, "no hut yet or still mending"))
                .thenExecute(() -> {
                    helper.assertTrue(record.hut().equals(Optional.of(village.plot())), "the hut is at " + record.hut());
                    life.works().lodge().stacks().forEach(stack -> helper.assertTrue(village.left(stack) == stack.size(), "not the watchers' hut, a pile is missing, " + stack));
                    village.level.setDayTime(village.shiftStarts() - 100);
                })
                .thenWaitUntil(() -> village.crew().forEach(who -> helper.assertTrue(life.body(who) != null && life.body(who).isHammering(), "watcher " + who + " isn't at the wall")))
                .thenExecuteAfter(200, () -> {
                    village.crew().forEach(who -> helper.assertTrue(life.body(who).isHammering(), "watcher " + who + " stopped"));
                    helper.assertTrue(record.doneAt().isEmpty(), "the night's building was done before the shift started");
                    village.sendPlayerAway();
                })
                .thenSucceed();
    }

    private static void pickAtTheShift(GameTestHelper helper, Village village) {
        int shift = village.shiftStarts();
        village.level.setDayTime(shift - 1);
        Works works = village.restore().works();
        KingdomRecord record = village.record;
        record.sites().put(0L, "");
        record.doneAt().put(0L, 100L);
        helper.assertTrue(!works.startDay(village.level) && record.sites().isEmpty() && record.doneAt().isEmpty(), "picked " + record.sites() + " before the shift");
        village.level.setDayTime(shift);
        helper.assertTrue(works.startDay(village.level) && record.sites().get(0L).startsWith("residential#0/"), "picked " + record.sites());
        helper.assertFalse(works.startDay(village.level), "picked twice");
        helper.assertTrue(KingdomRecord.load(record.save()).sites().equals(record.sites()), "a reload forgets the wall");
        village.level.setDayTime(Rota.DAY + NOON);
        helper.assertTrue(!works.startDay(village.level) && record.sites().keySet().equals(Set.of(0L)), "picked " + record.sites() + " the next noon");
        helper.succeed();
    }

    private static void waitForTheBuilders(GameTestHelper helper, Village village) {
        int shift = village.shiftStarts();
        village.level.setDayTime(shift - 20);
        FolkLife life = village.restore();
        KingdomRecord record = village.record;
        List<Integer> crew = village.crew();
        village.bringPlayer();
        helper.assertTrue(life.works().handInFree(2) == 2, "didn't take two loads");
        List<BoundingBox> paid = life.works().quarters().get(0).buildings().stream().limit(2).map(Works.Building::box).toList();
        long[] first = new long[1];
        List<Long> worn = new ArrayList<>();
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(record.sites().containsKey(0L), "no building picked"))
                .thenExecute(() -> {
                    helper.assertTrue(record.sites().get(0L).equals("residential#0/" + life.works().quarters().get(0).buildings().get(0).place()), "picked " + record.sites());
                    first[0] = crew.stream().mapToLong(who -> life.rota().legAt(who, shift + Rota.LATEST_START).arrives()).min().orElseThrow();
                    paid.forEach(box -> worn.add(village.wornIn(box)));
                    helper.assertTrue(worn.get(0) > 0 && village.level.getDayTime() < first[0] - 50, "nothing to wait for, " + worn + " blocks, somebody arrives at " + first[0]);
                })
                .thenWaitUntil(() -> helper.assertTrue(village.level.getDayTime() >= first[0] - 10, "still on the way"))
                .thenExecute(() -> {
                    helper.assertTrue(village.wornIn(paid.get(0)) == worn.get(0), "worked on the wall with nobody there, " + village.wornIn(paid.get(0)) + " of " + worn.get(0) + " blocks left");
                    helper.assertTrue(village.wornIn(paid.get(paid.size() - 1)) < worn.get(worn.size() - 1), "the other building waited too");
                    helper.assertTrue(record.doneAt().isEmpty() && record.quarter("residential#0").revivalStage() == KingdomRevivalData.POPULATED, "done with nobody there");
                })
                .thenWaitUntil(() -> helper.assertTrue(crew.stream().anyMatch(who -> life.body(who) != null && life.body(who).isHammering()), "nobody hammers"))
                .thenWaitUntil(() -> helper.assertTrue(record.doneAt().containsKey(0L), "the building isn't done"))
                .thenExecute(() -> {
                    helper.assertTrue(record.doneAt().get(0L) >= first[0], "done at " + record.doneAt().get(0L) + ", the first got there at " + first[0]);
                    helper.assertTrue(village.wornIn(paid.get(0)) == 0, village.wornIn(paid.get(0)) + " blocks still weathered");
                    village.sendPlayerAway();
                })
                .thenSucceed();
    }

    private static void stoppedClock(GameTestHelper helper, Village village) {
        village.level.setDayTime(village.shiftStarts());
        FolkLife life = village.restore();
        KingdomRecord record = village.record;
        GameRules.BooleanValue daylight = village.level.getGameRules().getRule(GameRules.RULE_DAYLIGHT);
        helper.assertTrue(life.works().handInFree(1) == 1, "didn't take a load");
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(record.sites().containsKey(0L) && village.level.getGameTime() % 10 == 0, "no building picked"))
                .thenExecute(() -> {
                    for (int i = 0; i < 100; i++) {
                        FolkLife.onLevelTick(village.level);
                    }
                    helper.assertTrue(record.doneAt().isEmpty(), "done before anybody set off");
                    daylight.set(false, null);
                    try {
                        for (int i = 0; i < 100; i++) {
                            FolkLife.onLevelTick(village.level);
                        }
                    } finally {
                        daylight.set(true, null);
                    }
                    helper.assertTrue(record.doneAt().containsKey(0L), "waits for builders who never get there");
                })
                .thenSucceed();
    }

    private static void nobodyToWaitFor(GameTestHelper helper, Village village) {
        village.level.setDayTime(village.shiftStarts() - 20);
        FolkLife life = village.restore();
        helper.assertTrue(life.rota().isCrewless(), "somebody could build");
        helper.assertTrue(life.works().handInFree(1) == 1, "didn't take a load");
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(village.record.doneAt().containsKey(0L), "the load is still waiting"))
                .thenSucceed();
    }

    private static void eveningAfterThePick(GameTestHelper helper, Village village) {
        int shift = village.shiftStarts();
        FolkLife life = village.restore();
        KingdomRecord record = village.record;
        long day = LongStream.range(0, 60).filter(d -> !evening(village, d, false).equals(evening(village, d, true))).findFirst()
                .orElseThrow(() -> new GameTestAssertException("the pick never moves a watcher's evening"));
        village.level.setDayTime(day * Rota.DAY + shift - 1500);
        life.rota().legAt(record.folk().stream().map(Resident::job).toList().indexOf("glassblower"), village.level.getDayTime());
        village.level.setDayTime(day * Rota.DAY + shift);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(record.sites().containsKey(day), "no building picked"))
                .thenExecute(() -> {
                    List<Stop> goingTo = village.crew().stream().map(who -> life.rota().legAt(who, day * Rota.DAY + shift + EVENING_AFTER).to()).toList();
                    helper.assertTrue(goingTo.equals(evening(village, day, true)), "the watchers kept the evening from before the pick, " + goingTo);
                })
                .thenSucceed();
    }

    private static List<Stop> evening(Village village, long day, boolean picked) {
        village.level.setDayTime(day * Rota.DAY + village.shiftStarts() - (picked ? 0 : 1500));
        FolkLife reopened = FolkLife.open(village.level, KingdomRecord.load(village.record.save()));
        reopened.works().startDay(village.level);
        return village.crew().stream().map(who -> reopened.rota().legAt(who, day * Rota.DAY + village.shiftStarts() + EVENING_AFTER).to()).toList();
    }

    private static void goToTheHut(GameTestHelper helper, Village village) {
        int shift = village.shiftStarts();
        village.level.setDayTime(shift + 1000);
        FolkLife life = village.restore();
        KingdomRecord record = village.record;
        List<Integer> crew = village.crew();
        record.sites().put(0L, "landmark/0");
        helper.assertTrue(life.works().handInFree(5) == 5, "didn't take five loads");
        village.bringPlayer().setPos(village.corner.getX() + 36.5, village.corner.getY() + 1, village.corner.getZ() + 22.5);
        helper.startSequence()
                .thenWaitUntil(() -> {
                    helper.assertTrue(record.quarter("residential#0").revivalStage() == KingdomRevivalData.REBUILT, "the houses aren't done");
                    crew.forEach(who -> helper.assertTrue(life.body(who) != null && life.body(who).isHammering(), "builder " + who + " isn't at the wall"));
                })
                .thenExecuteAfter(1000, () -> {
                    helper.assertTrue(record.doneAt().isEmpty(), "one load finished the palace");
                    crew.forEach(who -> helper.assertTrue(life.body(who).isHammering(), "builder " + who + " went off after one load"));
                    helper.assertTrue(life.works().handInFree(100) == 7, "the palace takes seven more");
                })
                .thenWaitUntil(() -> helper.assertTrue(record.doneAt().containsKey(0L), "the palace isn't done"))
                .thenWaitUntil(() -> crew.forEach(who -> village.isInTheHut(who, crew.indexOf(who))))
                .thenExecute(() -> {
                    long time = village.level.getDayTime();
                    helper.assertTrue(time < shift + 8000, "got there at " + time);
                    FolkLife again = FolkLife.open(village.level, KingdomRecord.load(record.save()));
                    for (long later = time; later < shift + 13000; later += 100) {
                        for (int who : crew) {
                            helper.assertTrue(again.rota().legAt(who, later).to().equals(life.rota().legAt(who, later).to()), "a reload sent builder " + who + " to " + again.rota().legAt(who, later).to());
                        }
                    }
                    life.body(crew.get(1)).hurt(village.level.damageSources().generic(), 1);
                    helper.assertFalse(life.body(crew.get(1)).isSitting(), "sits on after a hit");
                })
                .thenWaitUntil(() -> village.isInTheHut(crew.get(1), 1))
                .thenExecute(() -> village.level.setDayTime(shift + 9400))
                .thenWaitUntil(() -> crew.forEach(who -> helper.assertTrue(village.level.getDayTime() > shift + 9500 && !life.body(who).isSitting() && !life.body(who).isWalking()
                        && life.town().plaza().stream().anyMatch(stop -> stop.spot().closerThan(life.body(who).blockPosition(), 1.5)), "builder " + who + " is at " + life.body(who).position())))
                .thenExecute(() -> village.level.setDayTime(Rota.DAY + shift + 5000))
                .thenWaitUntil(() -> village.isInTheHut(crew.get(1), 0))
                .thenExecute(() -> {
                    for (int who : List.of(crew.get(0), crew.get(crew.size() - 1))) {
                        Stop to = life.rota().legAt(who, Rota.DAY + shift + 5000).to();
                        helper.assertTrue(!record.hut().orElseThrow().box().isInside(to.spot()), "builder " + who + " minds the hut too");
                    }
                    village.sendPlayerAway();
                })
                .thenSucceed();
    }

    private static void hutWaits(GameTestHelper helper, Village village) {
        Hut plot = village.plot();
        BlockPos middle = plot.box().getCenter();
        List.of("provisioner", "chandler", "stonecutter").forEach(job -> village.record.stalls().put(job, Optional.empty()));
        village.force(0, 8, false);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertFalse(village.level.hasChunkAt(middle), "the plot is still loaded"))
                .thenExecute(() -> {
                    village.restore();
                    helper.assertFalse(village.level.hasChunkAt(middle), "restoring loaded the plot");
                })
                .thenExecuteAfter(60, () -> {
                    helper.assertTrue(village.record.hut() == null, "didn't wait for the plot, " + village.record.hut());
                    helper.assertFalse(village.level.hasChunkAt(middle), "loaded the plot");
                    village.force(0, 8, true);
                })
                .thenWaitUntil(() -> helper.assertTrue(village.record.hut() != null, "no hut yet"))
                .thenExecute(() -> helper.assertTrue(village.record.hut().equals(Optional.of(plot)), "the hut is at " + village.record.hut()))
                .thenSucceed();
    }

    private static void pilesGo(GameTestHelper helper, Village village) {
        FolkLife life = village.restore();
        List<List<Fixture>> stacks = life.works().lodge().stacks();
        KingdomRevivalData data = KingdomRevivalData.get(village.level);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(village.record.hut() != null, "no hut yet"))
                .thenExecute(() -> {
                    stacks.forEach(stack -> helper.assertTrue(village.left(stack) == stack.size(), "a pile is missing at the start, " + stack));
                    helper.assertTrue(life.works().handInFree(4) == 4 && life.works().open().id().equals("landmark"), "four loads aren't the houses");
                })
                .thenWaitUntil(() -> helper.assertTrue(village.record.taken() == 2, village.record.taken() + " piles gone"))
                .thenExecute(() -> {
                    helper.assertTrue(village.record.quarter("residential#0").revivalStage() == KingdomRevivalData.REBUILT, "gone before the houses were done");
                    helper.assertTrue(village.left(stacks.get(0)) == 0 && village.left(stacks.get(1)) == 0, "planks or deepslate left");
                    helper.assertTrue(village.hutBlocks() == 119, "more than two piles went, " + village.hutBlocks() + " blocks");
                    Lists.reverse(stacks.get(0)).forEach(village::putBack);
                    data.closeLife(village.record);
                    data.life(village.level, village.record);
                })
                .thenExecuteAfter(40, () -> {
                    helper.assertTrue(village.left(stacks.get(0)) == 3, "took a pile that was put back");
                    village.finishEverything();
                })
                .thenExecuteAfter(40, () -> {
                    BoundingBox box = village.record.hut().orElseThrow().box();
                    helper.assertTrue(village.left(stacks.get(0)) == 3, "took a pile that was put back when the city was done");
                    helper.assertTrue(stacks.stream().skip(1).allMatch(stack -> village.left(stack) == 0) && village.hutBlocks() == 114, village.hutBlocks() + " blocks in a finished city");
                    helper.assertTrue(BlockPos.betweenClosedStream(box).filter(pos -> village.level.getBlockState(pos).is(Blocks.SCAFFOLDING)).count() == 5, "the scaffolding went too");
                    village.nothingFell(box);
                })
                .thenSucceed();
    }

    private static void pilesSpareThePlayer(GameTestHelper helper, Village village) {
        FolkLife life = village.restore();
        List<List<Fixture>> stacks = life.works().lodge().stacks();
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(village.record.hut() != null, "no hut yet"))
                .thenExecute(() -> {
                    Hut hut = village.record.hut().orElseThrow();
                    BlockPos table = hut.toWorld(new BlockPos(8, 1, 2));
                    BlockPos sand = hut.toWorld(new BlockPos(10, 2, 2));
                    BlockPos torch = hut.toWorld(new BlockPos(9, 0, 6));
                    village.level.setBlockAndUpdate(table, Blocks.CRAFTING_TABLE.defaultBlockState());
                    village.level.setBlockAndUpdate(sand, Blocks.SAND.defaultBlockState());
                    village.level.setBlockAndUpdate(torch, Blocks.WALL_TORCH.defaultBlockState().setValue(WallTorchBlock.FACING, hut.rotation().rotate(Direction.EAST)));
                    village.finishEverything();
                    helper.assertTrue(village.record.taken() == 4, village.record.taken() + " piles gone");
                })
                .thenExecuteAfter(40, () -> {
                    Hut hut = village.record.hut().orElseThrow();
                    helper.assertTrue(village.level.getBlockState(hut.toWorld(new BlockPos(8, 1, 2))).is(Blocks.CRAFTING_TABLE), "the table is gone");
                    helper.assertTrue(village.level.getBlockState(hut.toWorld(new BlockPos(10, 2, 2))).is(Blocks.SAND), "the sand fell");
                    helper.assertTrue(village.level.getBlockState(hut.toWorld(new BlockPos(9, 0, 6))).is(Blocks.WALL_TORCH), "the torch fell off");
                    helper.assertTrue(stacks.stream().map(village::left).toList().equals(List.of(1L, 1L, 2L, 0L)), "left of the piles: " + stacks.stream().map(village::left).toList());
                    village.nothingFell(hut.box());
                })
                .thenSucceed();
    }

    private static void lateHut(GameTestHelper helper, Village village) {
        FolkLife life = village.restore();
        village.finishEverything();
        helper.assertTrue(village.record.hut() == null, "the hut was there first");
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(village.record.hut() != null, "no hut yet"))
                .thenExecuteAfter(10, () -> {
                    BoundingBox box = village.record.hut().orElseThrow().box();
                    helper.assertTrue(life.works().lodge().stacks().stream().allMatch(stack -> village.left(stack) == 0) && village.hutBlocks() == 111, village.hutBlocks() + " blocks in a finished city");
                    village.nothingFell(box);
                })
                .thenSucceed();
    }

    private static void pilesWait(GameTestHelper helper, Village village) {
        FolkLife life = village.restore();
        BlockPos middle = village.plot().box().getCenter();
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(village.record.hut() != null, "no hut yet"))
                .thenExecute(() -> village.force(0, 8, false))
                .thenWaitUntil(() -> helper.assertFalse(village.level.hasChunkAt(middle), "the hut is still loaded"))
                .thenExecute(() -> {
                    life.works().handInFree(4);
                    village.record.finish(village.record.commission("residential#0", "dominion/residential"));
                })
                .thenExecuteAfter(60, () -> {
                    helper.assertTrue(village.record.taken() == 0, "counted piles nobody could take");
                    helper.assertFalse(village.level.hasChunkAt(middle), "loaded the hut");
                    village.force(0, 8, true);
                })
                .thenWaitUntil(() -> helper.assertTrue(village.record.taken() == 2, village.record.taken() + " piles gone"))
                .thenExecute(() -> helper.assertTrue(life.works().lodge().stacks().stream().map(village::left).toList().equals(List.of(0L, 0L, 5L, 3L)), "the wrong piles went"))
                .thenSucceed();
    }

    private static void tidyStreets(GameTestHelper helper, Village village) {
        BlockPos verge = village.corner.offset(-28, 1, 20);
        KingdomWearPiece rubble = village.rubble(verge);
        KingdomWearPiece busy = village.rubble(verge.south(8));
        helper.assertTrue(village.stands(rubble, rubble().dead()) && village.stands(busy, rubble().dead()), "no rubble");
        village.bringPlayer().setPos(busy.at().getX() + 4.5, busy.at().getY(), busy.at().getZ() + 2.5);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(village.level.isPositionEntityTicking(verge) && !village.level.getEntitiesOfClass(ServerPlayer.class, AABB.of(busy.getBoundingBox())).isEmpty(), "nobody by the rubble"))
                .thenExecute(village::restore)
                .thenWaitUntil(() -> helper.assertTrue(village.record.wear().containsKey(rubble.at()), "still rubble"))
                .thenExecuteAfter(40, () -> {
                    helper.assertTrue(village.record.wear().equals(Map.of(rubble.at(), KingdomWearPiece.REVIVED)), "tidied up " + village.record.wear());
                    helper.assertTrue(village.stands(rubble, rubble().revived()) && village.stands(busy, rubble().dead()), "didn't wait for the player");
                    helper.assertTrue(KingdomRecord.load(village.record.save()).wear().equals(village.record.wear()), "forgot what's tidied up");
                    village.sendPlayerAway();
                    village.record.quarter("residential#0").setRevivalStage(KingdomRevivalData.REBUILT);
                })
                .thenWaitUntil(() -> helper.assertTrue(village.record.wear().equals(Map.of(rubble.at(), KingdomWearPiece.REBUILT, busy.at(), KingdomWearPiece.REBUILT)), "still at " + village.record.wear()))
                .thenExecute(() -> {
                    helper.assertTrue(village.stands(rubble, rubble().rebuilt()) && village.stands(busy, rubble().rebuilt()), "not all of it stands");
                    helper.assertTrue(village.level.getBlockState(verge.below()).is(rubble().paving().orElseThrow().mended()), "the paving is " + village.level.getBlockState(verge.below()));
                })
                .thenSucceed();
    }

    private static Prop rubble() {
        return new Prop(List.of(part(0, 0, 0, Blocks.COBBLESTONE), part(1, 0, 0, Blocks.COBBLESTONE_SLAB), part(3, 0, 1, Blocks.MOSS_CARPET)),
                List.of(part(0, 0, 0, Blocks.STONE_BRICKS), part(2, 0, 0, Blocks.STONE_BRICKS)),
                List.of(part(1, 0, 0, Blocks.POLISHED_ANDESITE), part(1, 1, 0, Blocks.FLOWER_POT)),
                Optional.of(new Paving(Blocks.CRACKED_STONE_BRICKS, Blocks.SMOOTH_STONE)));
    }

    private static Part part(int x, int y, int z, Block block) {
        return new Part(new BlockPos(x, y, z), block.defaultBlockState());
    }

    private static final class Village {

        private final GameTestHelper helper;
        private final ServerLevel level;
        private final BlockPos corner;
        private final String palette;
        private final BoundingBox palace;
        private final KingdomRecord record;
        private final List<StructurePiece> pieces;
        private final KingdomGroundPiece square;
        private final KingdomGroundPiece street;
        private final KingdomWallPiece wall;
        private ServerPlayer player;

        private Village(GameTestHelper helper, int index, String city, @Nullable String archive, boolean crew) {
            this.helper = helper;
            this.level = helper.getLevel();
            PlayerList online = level.getServer().getPlayerList();
            List.copyOf(online.getPlayers()).forEach(online::remove);
            this.palette = Constants.MOD_ID + ":palette/" + city;
            this.corner = helper.absolutePos(BlockPos.ZERO).atY(0).offset(2048 + index * 1024, 0, 0);
            force(-2, archive != null || crew ? 8 : 5, true);
            BlockPos.betweenClosed(corner.offset(-30, 0, -2), corner.offset(62, 0, 92)).forEach(pos -> level.setBlock(pos, Blocks.STONE.defaultBlockState(), 2));

            BlockPos origin = corner.offset(17, 1, 47);
            KingdomBuildingPiece landmark = building(city.equals("dominion") ? "kingdom/palace" : "kingdom/landmark_citadel", 0, 25, Rotation.CLOCKWISE_180, "landmark");
            this.palace = landmark.getBoundingBox();
            List<KingdomBuildingPiece> homes = new ArrayList<>(List.of(
                    building("kingdom/dwelling_row", 2, 1, Rotation.NONE, "residential#0"),
                    building("kingdom/dwelling_tower", 20, 2, Rotation.NONE, "residential#0")));
            if (crew) {
                homes.add(building("kingdom/dwelling_row", -13, 1, Rotation.NONE, "residential#0"));
                homes.add(building("kingdom/dwelling_row", 35, 1, Rotation.NONE, "residential#0"));
            }
            KingdomBuildingPiece court = building(COURT + city, -25, 3, Rotation.NONE, "residential#0");
            List<KingdomLayout.Stall> stalls = IntStream.of(20, 27, 34).mapToObj(z -> new KingdomLayout.Stall(rect(-13, z, -9, z + 4), 3)).toList();
            HutPlot plot = new HutPlot(0, rect(37, 26, 47, 33), 0, 0);
            Wall wall = new Wall(rect(-28, 44, -26, 60), 0, 6, 1, List.of(), List.of(new Fire(new Point(-42, 5), 2, 3, false)));

            Rect area = new Rect(-90, -80, 90, 80);
            KingdomGround.Draft cells = new KingdomGround.Draft(area)
                    .paint(area, Kind.BARE, 0, KingdomGround.LANDMARK)
                    .paint(rect(-14, 16, 48, 78), Kind.PLAZA, 0, KingdomGround.LANDMARK)
                    .paint(rect(-25, 16, -15, 18), Kind.STREET, 0, KingdomGround.LANDMARK)
                    .paint(rect(palace), Kind.BUILDING, 0, KingdomGround.LANDMARK)
                    .paint(plot.rect(), Kind.PLOT, 0, KingdomGround.LANDMARK)
                    .paint(wall.rect(), Kind.WALL, 0, KingdomGround.LANDMARK)
                    .paint(rect(-24, 40, -22, 42), Kind.STREET, 0, 0)
                    .paint(rect(-24, 40, -24, 42), Kind.HIGH_WALL, 0, 0)
                    .paint(rect(court.getBoundingBox()), Kind.ALTAR, 0, 0);
            homes.forEach(home -> cells.paint(rect(home.getBoundingBox()), Kind.BUILDING, 0, 0));
            stalls.forEach(stall -> BlockPos.betweenClosed(stall.rect().minX(), 0, stall.rect().minZ(), stall.rect().maxX(), 0, stall.rect().maxZ()).forEach(pos -> cells.block(pos.getX(), pos.getZ())));
            KingdomGround ground = cells.build();
            this.square = GameTestKit.ground(level, city, origin, ground, KingdomGround.LANDMARK, "landmark", new Contents(List.of(), List.of(), List.of(), Optional.empty(),
                    Optional.of(new Market(rect(-14, 16, 48, 78), 0, stalls)), Optional.of(plot)));
            this.street = GameTestKit.ground(level, city, origin, ground, 0, "residential#0", GameTestKit.lamps());
            this.wall = new KingdomWallPiece(origin, wall, palette);

            this.pieces = new ArrayList<>(List.of(GameTestKit.cavern(level, city, origin, ground, 100, 90), square, street, this.wall, landmark, court));
            pieces.addAll(homes);
            if (archive != null) {
                pieces.add(building("kingdom/archive", -8, 80, Rotation.CLOCKWISE_180, archive));
                pieces.add(building("kingdom/scriptorium", 26, 80, Rotation.CLOCKWISE_180, archive));
            }
            pieces.subList(1, pieces.size()).forEach(piece -> GameTestKit.draw(level, piece));
            BlockState cracked = street.paintedAs(level.registryAccess(), VaelithBlocks.PLACEHOLDER_WALL.get()).stream().map(Block::defaultBlockState).filter(state -> state.is(Mending.WEATHERED)).findFirst().orElseThrow();
            street.placeholders(Set.of(VaelithBlocks.PLACEHOLDER_WALL.get())).keySet().forEach(pos -> level.setBlock(pos, cracked, 2));
            this.record = KingdomRevival.registerFromStructureStart(level, start(city));
            helper.assertTrue(record != null, "the village isn't a kingdom");
        }

        private Rect rect(int minX, int minZ, int maxX, int maxZ) {
            return new Rect(minX - 17, minZ - 47, maxX - 17, maxZ - 47);
        }

        private Rect rect(BoundingBox box) {
            return rect(box.minX() - corner.getX(), box.minZ() - corner.getZ(), box.maxX() - corner.getX(), box.maxZ() - corner.getZ());
        }

        private StructureStart start(String city) {
            var structure = level.registryAccess().registryOrThrow(Registries.STRUCTURE).getOrThrow(ResourceKey.create(Registries.STRUCTURE, id(city + "_kingdom")));
            ChunkPos chunk = new ChunkPos(corner);
            StructureStart kingdom = new StructureStart(structure, chunk, 0, new PiecesContainer(pieces));
            level.getChunk(chunk.x, chunk.z).setStartForStructure(structure, kingdom);
            return kingdom;
        }

        private KingdomWearPiece rubble(BlockPos at) {
            KingdomWearPiece piece = new KingdomWearPiece(at, Rotation.NONE, "residential#0", FolkLifeGameTests.rubble());
            GameTestKit.draw(level, piece);
            pieces.add(piece);
            start(record.theme());
            return piece;
        }

        private boolean stands(KingdomWearPiece piece, List<Part> parts) {
            return blocksIn(new BoundingBox(piece.at().getX() - 1, piece.at().getY(), piece.at().getZ() - 1, piece.at().getX() + 5, piece.at().getY() + 2, piece.at().getZ() + 3)) == parts.size()
                    && parts.stream().allMatch(part -> level.getBlockState(piece.at().offset(part.pos())).is(part.block().getBlock()));
        }

        private void forceHouses(boolean forced) {
            force(-2, 3, forced);
        }

        private void force(int fromX, int toZ, boolean forced) {
            ChunkPos start = new ChunkPos(corner);
            for (int x = fromX; x <= 4; x++) {
                for (int z = -2; z <= toZ; z++) {
                    level.setChunkForced(start.x + x, start.z + z, forced);
                }
            }
        }

        private KingdomWearPiece rubbleOnThePlot() {
            BoundingBox plot = plot().box();
            return rubble(new BlockPos(plot.minX() + 3, plot.minY(), plot.minZ() + 2));
        }

        private Hut plot() {
            return Hut.on(square.hutPlot().orElseThrow(), theme().works().orElseThrow().hut().orElseThrow().size());
        }

        private long remains(BoundingBox stall) {
            return square.stallRemains().entrySet().stream().filter(left -> stall.isInside(left.getKey()) && level.getBlockState(left.getKey()).is(left.getValue().getBlock())).count();
        }

        private Map<BlockPos, BlockState> states(BoundingBox box) {
            return BlockPos.betweenClosedStream(box).filter(pos -> !level.getBlockState(pos).isAir()).collect(Collectors.toMap(BlockPos::immutable, level::getBlockState));
        }

        private long ruin() {
            BoundingBox plot = plot().box();
            return square.footings().entrySet().stream().filter(stone -> plot.isInside(stone.getKey()) && level.getBlockState(stone.getKey()).is(stone.getValue().getBlock())).count();
        }

        private List<Stop> courtStops() {
            KingdomBuildingPiece court = piece(COURT + record.theme());
            return theme().sites().get(new ResourceLocation(court.templateName())).work().get("lampkeeper").stream()
                    .map(spot -> new Stop(court.toWorld(spot.pos()), null, court.getRotation().rotate(spot.facing()))).toList();
        }

        private KingdomBuildingPiece piece(String template) {
            return pieces.stream().filter(KingdomBuildingPiece.class::isInstance).map(KingdomBuildingPiece.class::cast)
                    .filter(building -> building.templateName().equals(id(template).toString())).findFirst().orElseThrow();
        }

        private FolkTheme theme() {
            return FolkTheme.Loader.INSTANCE.get(record.theme());
        }

        private int shiftStarts() {
            return theme().shiftStarts();
        }

        private KingdomBuildingPiece building(String template, int x, int z, Rotation rotation, String district) {
            BlockPos pos = KingdomBuildingPiece.anchor(level.getStructureManager(), id(template), rotation, corner.getX() + x, corner.getY() + 1, corner.getZ() + z);
            return new KingdomBuildingPiece(level.getStructureManager(), level.registryAccess(), id(template), pos, rotation, palette, district);
        }

        private FolkLife restore() {
            KingdomRevival.triggerFullRestoration(level, record);
            return life();
        }

        private FolkLife life() {
            return KingdomRevivalData.get(level).lifeIfOpen(record);
        }

        private Optional<BlockPos> barrelBy(Stop home) {
            return BlockPos.betweenClosedStream(home.spot().offset(-2, 0, -2), home.spot().offset(2, 0, 2)).filter(pos -> level.getBlockState(pos).is(Blocks.BARREL)).map(BlockPos::immutable).findFirst();
        }

        private long blocksIn(BoundingBox box) {
            return BlockPos.betweenClosedStream(box).filter(pos -> !level.getBlockState(pos).isAir()).count();
        }

        private long hutBlocks() {
            Hut hut = record.hut().orElseThrow();
            long brought = life().works().lodge().belongings().stream().filter(spot -> spot.replaces().isEmpty() && level.getBlockState(hut.toWorld(spot.pos())).is(spot.from())).count();
            return blocksIn(hut.box()) - brought;
        }

        private boolean opensTrades(KingdomFolk body) {
            player.setPos(body.getX() + 2, body.getY(), body.getZ());
            player.interactOn(body, InteractionHand.MAIN_HAND);
            return player.containerMenu instanceof MerchantMenu && body.getTradingPlayer() == player;
        }

        private void isAtWork(int who, String job) {
            helper.assertTrue(life() != null, "nobody is about");
            KingdomFolk body = life().body(who);
            helper.assertTrue(body != null && !body.isWalking() && body.blockPosition().closerThan(life().town().work(job).get(0).spot(), 1.5), "the " + job + " isn't at work");
        }

        private List<BlockPos> weathered() {
            List<BlockPos> worn = new ArrayList<>();
            pieces.forEach(piece -> {
                Set<Block> walls = Set.of(VaelithBlocks.PLACEHOLDER_WALL.get(), VaelithBlocks.PLACEHOLDER_WALL_ALT.get(), VaelithBlocks.PLACEHOLDER_TRIM.get(), VaelithBlocks.PLACEHOLDER_ROOF.get());
                Set<BlockPos> spots = piece instanceof Mendable part ? part.placeholders(walls).keySet() : Set.of();
                spots.stream().filter(pos -> level.getBlockState(pos).is(Mending.WEATHERED)).sorted().forEach(worn::add);
            });
            return worn;
        }

        private long wornIn(BoundingBox box) {
            return weathered().stream().filter(box::isInside).count();
        }

        private void finishEverything() {
            Works works = life().works();
            works.handInFree(100);
            for (int i = 0; i < 5000 && record.palace().revivalStage() < KingdomRevivalData.REBUILT; i++) {
                works.mend(level);
            }
            helper.assertTrue(record.palace().revivalStage() == KingdomRevivalData.REBUILT, "the palace isn't done");
        }

        private long left(List<Fixture> stack) {
            return stack.stream().filter(fixture -> level.getBlockState(record.hut().orElseThrow().toWorld(fixture.pos())) == stateOf(fixture)).count();
        }

        private void putBack(Fixture fixture) {
            level.setBlockAndUpdate(record.hut().orElseThrow().toWorld(fixture.pos()), stateOf(fixture));
        }

        private BlockState stateOf(Fixture fixture) {
            return NbtUtils.readBlockState(level.holderLookup(Registries.BLOCK), fixture.block()).rotate(record.hut().orElseThrow().rotation());
        }

        private void nothingFell(BoundingBox box) {
            List<Entity> fallen = level.getEntitiesOfClass(Entity.class, AABB.of(box).inflate(3), entity -> entity instanceof ItemEntity || entity instanceof FallingBlockEntity);
            helper.assertTrue(fallen.isEmpty(), "on the ground: " + fallen);
        }

        private List<Integer> crew() {
            return IntStream.range(0, record.folk().size()).filter(who -> record.folk().get(who).job().equals(theme().jobs().get(theme().jobs().size() - 1).id())).limit(3).boxed().toList();
        }

        private void isInTheHut(int who, int spot) {
            KingdomFolk body = life().body(who);
            Stop at = life().works().hut().get(spot);
            helper.assertTrue(body != null && !body.isWalking() && body.blockPosition().closerThan(at.spot(), 1.5), "builder " + who + " isn't at " + at.spot() + " but at " + (body == null ? "home" : body.position() + ", walking " + body.isWalking() + ", stuck " + body.stuckAt()) + ", time " + level.getDayTime());
            helper.assertTrue(body.getDirection() == at.facing() && body.hasHammer() == (spot == 0), "builder " + who + " faces " + body.getDirection() + ", hammer " + body.hasHammer());
            helper.assertTrue(spot == 0 ? body.isSharpening() : body.isSitting(), "builder " + who + " just stands at " + body.position());
        }

        private AABB area() {
            return AABB.of(record.cavernBounds());
        }

        private List<KingdomFolk> bodies() {
            return level.getEntitiesOfClass(KingdomFolk.class, area(), KingdomFolk::isAlive);
        }

        private List<BlockPos> palaceBraziers() {
            List<Stop> round = life().town().rounds("lampkeeper").stream().flatMap(List::stream).toList();
            return BlockPos.betweenClosedStream(palace).filter(pos -> level.getBlockState(pos).getBlock() instanceof BrazierBlock)
                    .filter(pos -> round.stream().anyMatch(stop -> stop.spot().closerThan(pos, 4))).map(BlockPos::immutable).toList();
        }

        private ServerPlayer bringPlayerToTheArchive() {
            bringPlayer().setPos(corner.getX() + 17.5, corner.getY() + 1, corner.getZ() + 77.5);
            return player;
        }

        private ServerPlayer bringPlayer() {
            if (player == null) {
                player = listener(helper);
            }
            player.setPos(corner.getX() + 17.5, corner.getY() + 1, corner.getZ() + 20.5);
            return player;
        }

        private void sendPlayerAway() {
            player.setPos(corner.getX() + 17.5, corner.getY() + 1, corner.getZ() + 500.5);
        }
    }

    private static ResourceLocation id(String path) {
        return new ResourceLocation(Constants.MOD_ID, path);
    }
}
