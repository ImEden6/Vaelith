package com.mervyn.vaelith.gametest;

import com.google.common.collect.Lists;
import com.mervyn.vaelith.Constants;
import com.mervyn.vaelith.block.BedrollBlock;
import com.mervyn.vaelith.entity.KingdomFolk;
import com.mervyn.vaelith.folk.FolkLife;
import com.mervyn.vaelith.folk.Commission;
import com.mervyn.vaelith.folk.FolkTheme;
import com.mervyn.vaelith.folk.FolkTheme.Fixture;
import com.mervyn.vaelith.folk.FolkTrades;
import com.mervyn.vaelith.folk.Hut;
import com.mervyn.vaelith.folk.Rota.Leg;
import com.mervyn.vaelith.folk.Streets.Stop;
import com.mervyn.vaelith.folk.Streets;
import com.mervyn.vaelith.folk.Trip;
import com.mervyn.vaelith.platform.Services;
import com.mervyn.vaelith.registry.VaelithEntities;
import com.mervyn.vaelith.worldgen.kingdom.KingdomBuildingPiece;
import com.mervyn.vaelith.worldgen.kingdom.KingdomGround;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Rect;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestGenerator;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;

import static com.mervyn.vaelith.gametest.GameTestKit.FLOOR;
import static com.mervyn.vaelith.gametest.GameTestKit.test;

public class FolkGameTests {

    private static final List<String> SITES = List.of(
            "kingdom/dwelling_row", "kingdom/dwelling_tower",
            "kingdom/home_gabled", "kingdom/home_eaves", "kingdom/home_tall", "kingdom/home_turret", "kingdom/home_turret_w",
            "kingdom/archive", "kingdom/scriptorium", "kingdom/palace",
            "kingdom/sanctuary", "kingdom/mausoleum", "outpost/tier1_subterranean_outpost", "shrine/tier1_shrine",
            "kingdom/altar_court_dominion"
    );
    private static final List<String> PALE_SITES = List.of(
            "kingdom/landmark_citadel", "kingdom/home_domed", "kingdom/home_loggia", "kingdom/home_observatory",
            "kingdom/home_rotunda", "kingdom/home_rotunda_w",
            "crypt/tier1_burial_chamber", "vault/tier1_sealed_vault", "kingdom/altar_court_celestial"
    );

    private static final List<String> STALLS = List.of(
            "kingdom/stall_provisioner", "kingdom/stall_chandler", "kingdom/stall_stonecutter",
            "kingdom/stall_glassblower", "kingdom/stall_mason", "kingdom/stall_gardener"
    );

    @GameTestGenerator
    public static Collection<TestFunction> tests() {
        List<TestFunction> tests = new ArrayList<>();
        tests.add(test("folk_sites_are_all_walked", FLOOR, 20, FolkGameTests::everySiteIsWalked));
        tests.add(test("folk_are_never_saved", FLOOR, 20, FolkGameTests::neverSaved));
        tests.add(test("folk_share_a_narrow_doorway", FLOOR, 300, FolkGameTests::shareDoorway));
        tests.add(test("mobs_path_around_our_blocks", FLOOR, 20, FolkGameTests::pathAroundOurBlocks));
        tests.add(test("folk_trades_make_sense", FLOOR, 20, FolkGameTests::tradesMakeSense));
        tests.add(test("folk_trades_need_their_mod", FLOOR, 20, FolkGameTests::tradesNeedTheirMod));
        tests.add(test("crates_go_on_the_stall", FLOOR, 20, FolkGameTests::cratesOnTheStall));
        tests.add(test("folk_hammer", FLOOR, 200, FolkGameTests::hammer));
        tests.add(test("folk_sit_on_the_bench", FLOOR, 800, FolkGameTests::sit));
        tests.add(test("folk_only_sit_on_a_bench", FLOOR, 300, FolkGameTests::noBench));
        tests.add(test("folk_get_up_when_the_floor_goes", FLOOR, 200, FolkGameTests::floorGoes));
        tests.add(test("folk_get_up_to_leave", FLOOR, 200, FolkGameTests::leaveTheBench));
        tests.add(test("folk_sharpen", FLOOR, 400, FolkGameTests::sharpen));
        tests.add(test("folk_talk_about_the_hut_in_the_hut", FLOOR, 200, helper -> hutLines(helper, "householder")));
        tests.add(test("watchers_talk_about_their_own_hut", FLOOR, 200, helper -> hutLines(helper, "watcher")));
        SITES.forEach(site -> tests.addAll(walks("dominion", site)));
        PALE_SITES.forEach(site -> tests.addAll(walks("celestial", site)));
        for (String stall : STALLS) {
            for (Rotation rotation : Rotation.values()) {
                tests.add(new TestFunction("vaelith_folk", "vaelith.folk_walk_round_" + stall.substring(stall.indexOf('/') + 1) + "_" + rotation.getSerializedName(), "vaelith:" + stall, rotation, 2000, 0, true, helper -> walkRoundTheStall(helper, stall)));
            }
        }
        tests.addAll(hut("dominion", "builders_hut"));
        tests.addAll(hut("celestial", "builders_hut_celestial"));
        return tests;
    }

    private static List<TestFunction> hut(String theme, String hut) {
        List<TestFunction> tests = new ArrayList<>();
        for (Rotation rotation : Rotation.values()) {
            tests.add(new TestFunction("vaelith_folk", "vaelith.folk_walk_" + hut + "_" + rotation.getSerializedName(), "vaelith:kingdom/" + hut, rotation, 20000, 0, true, helper -> walkTheHut(helper, theme)));
            tests.add(new TestFunction("vaelith_folk", "vaelith.folk_rest_in_" + hut + "_" + rotation.getSerializedName(), "vaelith:kingdom/" + hut, rotation, 2000, 0, true, helper -> restInTheHut(helper, theme)));
        }
        return tests;
    }

    private static List<TestFunction> walks(String theme, String site) {
        return Arrays.stream(Rotation.values()).map(rotation -> new TestFunction("vaelith_folk",
                "vaelith.folk_walk_" + site.substring(site.indexOf('/') + 1) + "_" + rotation.getSerializedName(), "vaelith:" + site, rotation, 20000, 0, true,
                helper -> walkEverySpot(helper, theme, site))).toList();
    }

    private static void everySiteIsWalked(GameTestHelper helper) {
        Set<ResourceLocation> walked = new HashSet<>();
        SITES.forEach(site -> walked.add(id(site)));
        Map<ResourceLocation, FolkTheme.Site> dominion = FolkTheme.Loader.INSTANCE.get("dominion").sites();
        helper.assertTrue(walked.equals(dominion.keySet()), "sites without a walk test");
        FolkTheme.Loader.INSTANCE.get("celestial").sites().forEach((site, spots) -> helper.assertTrue(
                PALE_SITES.contains(site.getPath()) || dominion.containsKey(site) && places(spots).equals(places(dominion.get(site))), site + " has no walk test"));
        helper.succeed();
    }

    private static List<Object> places(FolkTheme.Site site) {
        return List.of(site.door(), site.homes(), site.work(), site.visit(), site.benches(), site.furniture().stream().map(group -> group.stream().map(Fixture::pos).toList()).toList());
    }

    private static void tradesMakeSense(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Map<Item, Double> costs = new HashMap<>();
        Map<Item, Double> pays = new HashMap<>(Map.of(Items.GOLD_NUGGET, 1.0, Items.GOLD_INGOT, 9.0));
        for (String city : List.of("dominion", "celestial")) {
            FolkTheme theme = FolkTheme.Loader.INSTANCE.get(city);
            Set<String> stands = new HashSet<>();
            theme.market().ifPresent(market -> stands.addAll(market.stalls().keySet()));
            theme.sites().values().forEach(site -> stands.addAll(site.benches().keySet()));
            helper.assertTrue(stands.size() == 3, city + " has places for " + stands);
            for (String job : stands) {
                helper.assertTrue(FolkTrades.INSTANCE.names().contains(city + "/" + job), job + " has a stall and nothing to trade");
            }
        }
        for (String name : FolkTrades.INSTANCE.names().stream().map(name -> name.split("/")[0] + "/" + name.split("/")[1]).distinct().toList()) {
            String city = name.substring(0, name.indexOf('/'));
            String job = name.substring(name.indexOf('/') + 1);
            helper.assertTrue(FolkTheme.Loader.INSTANCE.get(city).job(job).id().equals(job), "nobody works as " + job);
            helper.assertTrue(FolkTrades.INSTANCE.chart(city, job, level.registryAccess()).isPresent() == (job.equals("archivist") || job.equals("astronomer")), job + " has the wrong charts");
            List<MerchantOffer> offers = FolkTrades.INSTANCE.get(city, job, level.registryAccess());
            helper.assertTrue(offers.size() == FolkTrades.INSTANCE.written(city, job), "only " + offers.size() + " trades of the " + job + " load");
            for (MerchantOffer offer : offers) {
                ItemStack buy = offer.getCostA();
                ItemStack sell = offer.getResult();
                int gold = worth(buy);
                if (gold > 0) {
                    costs.merge(sell.getItem(), (double) gold / sell.getCount(), Math::min);
                } else {
                    helper.assertTrue(worth(sell) > 0, job + " swaps " + buy + " for " + sell);
                    pays.merge(buy.getItem(), (double) worth(sell) / buy.getCount(), Math::max);
                }
            }
        }
        Map<Commission, String> works = new HashMap<>();
        for (String quarter : List.of("dominion/residential", "dominion/scholars", "dominion/garrison", "dominion/necropolis", "dominion/palace",
                "celestial/residential", "celestial/garrison", "celestial/necropolis", "celestial/palace")) {
            Commission commission = Commission.Loader.INSTANCE.get(quarter, level.registryAccess()).orElseThrow();
            works.put(commission, quarter);
            helper.assertTrue(commission.wares().size() == 1 && commission.rows(1).size() == 1, quarter + " offers the wrong things");
            commission.wares().forEach(ware -> costs.merge(ware.getResult().getItem(), (double) worth(ware.getCostA()) / ware.getResult().getCount(), Math::min));
        }
        for (int step = 0; step < 4; step++) {
            for (Recipe<?> recipe : level.getRecipeManager().getRecipes()) {
                ItemStack made = recipe.getResultItem(level.registryAccess());
                List<Ingredient> needs = recipe.getIngredients().stream().filter(i -> !i.isEmpty()).toList();
                if (!made.isEmpty() && !needs.isEmpty()) {
                    double cost = needs.stream().mapToDouble(i -> Arrays.stream(i.getItems())
                            .mapToDouble(stack -> costs.getOrDefault(stack.getItem(), Double.POSITIVE_INFINITY)).min().orElse(Double.POSITIVE_INFINITY)).sum();
                    if (cost < Double.POSITIVE_INFINITY) {
                        costs.merge(made.getItem(), cost / made.getCount(), Math::min);
                    }
                }
            }
        }
        pays.forEach((item, pay) -> helper.assertTrue(costs.getOrDefault(item, Double.POSITIVE_INFINITY) >= pay,
                item + " costs " + costs.get(item) + " nuggets to get and sells for " + pay));
        works.forEach((commission, quarter) -> commission.rows(1).forEach(row -> {
            double cost = row.getCostA().getCount() * costs.getOrDefault(row.getCostA().getItem(), Double.POSITIVE_INFINITY)
                    + row.getCostB().getCount() * costs.getOrDefault(row.getCostB().getItem(), Double.POSITIVE_INFINITY);
            helper.assertTrue(worth(row.getResult()) > 0 && cost >= worth(row.getResult()), "a load for the " + quarter + " costs " + cost + " and pays " + row.getResult());
        }));
        helper.succeed();
    }

    private static void tradesNeedTheirMod(GameTestHelper helper) {
        helper.assertTrue(FolkTrades.isWanted("dominion/provisioner"), "the normal trades aren't wanted");
        helper.assertTrue(FolkTrades.isWanted("dominion/provisioner/" + Constants.MOD_ID), "trades of a mod that's here aren't wanted");
        helper.assertFalse(FolkTrades.isWanted("dominion/provisioner/not_a_mod"), "trades of a missing mod are wanted");
        for (String mod : List.of("farmersdelight", "croptopia")) {
            helper.assertTrue(FolkTrades.INSTANCE.names().contains("dominion/provisioner/" + mod) == Services.PLATFORM.isModLoaded(mod), mod + " trades are wrong");
        }
        MerchantOffer first = FolkTrades.INSTANCE.get("dominion", "provisioner", helper.getLevel().registryAccess()).get(0);
        helper.assertTrue(first.getCostA().is(Items.WHEAT), "the normal trades don't come first");
        helper.succeed();
    }

    private static void cratesOnTheStall(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos corner = helper.absolutePos(new BlockPos(1, 2, 1));
        BoundingBox box = BoundingBox.fromCorners(corner, corner.offset(4, 4, 4));
        List<Block> produce = List.of(Blocks.MELON, Blocks.DRIED_KELP_BLOCK, Blocks.BONE_BLOCK, Blocks.MUSHROOM_STEM);
        Map<BlockPos, BlockState> plain = provisionerStall(level, box, List.of());
        List<BlockPos> bins = plain.keySet().stream().filter(pos -> plain.get(pos).is(Blocks.COMPOSTER) || plain.get(pos).is(Blocks.PUMPKIN)).toList();
        helper.assertTrue(bins.size() == 3, bins.size() + " places for a crate");
        Map<BlockPos, BlockState> stocked = provisionerStall(level, box, produce);
        helper.assertTrue(bins.stream().map(pos -> stocked.get(pos).getBlock()).filter(produce::contains).distinct().count() == 3, "crates are " + bins.stream().map(stocked::get).toList());
        plain.forEach((pos, state) -> helper.assertTrue(bins.contains(pos) || stocked.get(pos).is(state.getBlock()), state + " turned into " + stocked.get(pos)));
        helper.assertTrue(provisionerStall(level, box, produce).equals(stocked), "different crates the second time");
        Map<BlockPos, BlockState> one = provisionerStall(level, box, List.of(Blocks.MELON));
        helper.assertTrue(bins.stream().filter(pos -> one.get(pos).is(Blocks.MELON)).count() == 1, "one kind of crate went up more than once");
        helper.succeed();
    }

    private static Map<BlockPos, BlockState> provisionerStall(ServerLevel level, BoundingBox box, List<Block> produce) {
        KingdomBuildingPiece.put(level, id("kingdom/stall_provisioner"), box, Rotation.NONE, Constants.MOD_ID + ":palette/dominion");
        FolkLife.stock(level, box, produce);
        Map<BlockPos, BlockState> blocks = new HashMap<>();
        BlockPos.betweenClosedStream(box).forEach(pos -> blocks.put(pos.immutable(), level.getBlockState(pos)));
        return blocks;
    }

    private static int worth(ItemStack stack) {
        return stack.is(Items.GOLD_INGOT) ? stack.getCount() * 9 : stack.is(Items.GOLD_NUGGET) ? stack.getCount() : 0;
    }

    private static void neverSaved(GameTestHelper helper) {
        KingdomFolk folk = helper.spawn(VaelithEntities.KINGDOM_FOLK.get(), new BlockPos(3, 2, 3));
        helper.assertFalse(folk.save(new CompoundTag()), "folk got written to a save");
        helper.succeed();
    }

    private static void hammer(GameTestHelper helper) {
        BlockPos.betweenClosed(1, 2, 2, 5, 3, 2).forEach(pos -> helper.setBlock(pos, Blocks.STONE));
        Stop stop = new Stop(helper.absolutePos(new BlockPos(3, 2, 3)), null, Direction.NORTH);
        KingdomFolk folk = helper.spawn(VaelithEntities.KINGDOM_FOLK.get(), new BlockPos(3, 2, 4));
        folk.build(stop);
        helper.assertTrue(folk.hasHammer(), "set off without a hammer");
        Runnable atWork = () -> helper.assertTrue(folk.isHammering(), "not at work, stands at " + folk.position());
        Runnable inPlace = () -> {
            double gap = folk.getZ() - stop.spot().getZ();
            helper.assertTrue(Math.abs(gap - 0.7) < 0.12, "stands " + gap + " from the wall");
            helper.assertTrue(folk.getDirection() == Direction.NORTH, "faces " + folk.getDirection());
        };
        helper.startSequence()
                .thenWaitUntil(atWork)
                .thenExecute(() -> {
                    helper.assertTrue(folk.tickCount <= 50, "took " + folk.tickCount + " ticks to step up");
                    inPlace.run();
                    folk.moveTo(folk.getX(), folk.getY(), folk.getZ() + 0.6);
                })
                .thenExecuteAfter(2, () -> helper.assertFalse(folk.isHammering(), "hammers at the air after a shove"))
                .thenWaitUntil(atWork)
                .thenExecute(() -> {
                    inPlace.run();
                    folk.hurt(helper.getLevel().damageSources().generic(), 1);
                })
                .thenExecuteAfter(2, () -> {
                    helper.assertFalse(folk.isHammering(), "works on after a hit");
                    folk.build(null);
                    helper.assertTrue(folk.hasHammer(), "dropped the hammer after a hit");
                })
                .thenExecuteAfter(100, () -> {
                    folk.build(null);
                    helper.assertFalse(folk.hasHammer(), "still has the hammer");
                })
                .thenSucceed();
    }

    private static void sit(GameTestHelper helper) {
        fence(helper);
        Stop seat = bench(helper);
        KingdomFolk folk = helper.spawn(VaelithEntities.KINGDOM_FOLK.get(), new BlockPos(3, 2, 4));
        folk.setYRot(180);
        boolean[] shoved = new boolean[1];
        boolean[] there = new boolean[1];
        float[] yaw = {180};
        int[] sitting = new int[1];
        boolean[] lookedBack = new boolean[1];
        helper.onEachTick(() -> {
            if (!lookedBack[0] && there[0] && Mth.degreesDifferenceAbs(folk.getYRot(), seat.facing().toYRot()) < 25) {
                lookedBack[0] = true;
                folk.setYHeadRot(folk.getYRot() + 170);
            }
            float turned = Mth.degreesDifferenceAbs(folk.getYRot(), yaw[0]);
            helper.assertTrue(!there[0] || folk.tickCount > 60 || turned < 21, "turned by " + turned + " in one tick");
            there[0] = folk.position().distanceTo(Vec3.atBottomCenterOf(seat.spot())) < 0.2;
            yaw[0] = folk.getYRot();
            sitting[0] = folk.isSitting() ? sitting[0] + 1 : 0;
            float off = Mth.degreesDifferenceAbs(folk.getYRot(), seat.facing().toYRot());
            helper.assertTrue(sitting[0] == 0 || off < 1, "sits while turned away by " + off);
            float head = Mth.degreesDifferenceAbs(folk.getYHeadRot(), folk.getYRot());
            helper.assertTrue(sitting[0] < 10 || head < 46, "the head is turned by " + head);
            folk.follow(new Leg(null, seat, 0), null);
            folk.restAt(seat, true);
            folk.build(null);
            if (shoved[0]) {
                folk.push(0.15, 0, 0);
                helper.assertTrue(folk.isSitting(), "shoved off the bench to " + folk.position());
            }
        });
        Runnable seated = () -> {
            helper.assertTrue(folk.isSitting(), "doesn't sit, stands at " + folk.position());
            helper.assertTrue(folk.position().distanceTo(Vec3.atBottomCenterOf(seat.spot())) < 0.01, "sits at " + folk.position());
        };
        helper.startSequence()
                .thenWaitUntil(seated)
                .thenExecute(() -> {
                    helper.assertTrue(folk.tickCount <= 60, "took " + folk.tickCount + " ticks to sit down");
                    helper.assertTrue(folk.getBbWidth() == 0.6f && folk.getBbHeight() == 1.8f, "is " + folk.getBbWidth() + " x " + folk.getBbHeight());
                    helper.assertTrue(folk.getDirection() == Direction.SOUTH && !folk.hasHammer(), "faces " + folk.getDirection() + ", hammer " + folk.hasHammer());
                    helper.assertTrue(folk.getPickRadius() > 0, "can't be clicked from the side");
                    ServerPlayer behind = GameTestKit.listener(helper);
                    behind.moveTo(Vec3.atBottomCenterOf(seat.spot().north(2)));
                    folk.interact(behind, InteractionHand.MAIN_HAND);
                })
                .thenExecuteAfter(5, () -> {
                    seated.run();
                    helper.assertTrue(folk.isTalking() && folk.getDirection() == Direction.SOUTH, "talks " + folk.isTalking() + ", faces " + folk.getDirection());
                })
                .thenExecuteAfter(65, () -> {
                    seated.run();
                    helper.assertFalse(folk.isTalking(), "still talking");
                    shoved[0] = true;
                })
                .thenExecuteAfter(20, () -> shoved[0] = false)
                .thenExecuteAfter(5, () -> {
                    seated.run();
                    folk.hurt(helper.getLevel().damageSources().playerAttack(GameTestKit.survivor(helper)), 1);
                    helper.assertTrue(folk.hasPose(Pose.STANDING), "stays seated after a hit");
                    helper.assertTrue(folk.getPickRadius() == 0, "still picked from " + folk.getPickRadius() + " away");
                })
                .thenExecuteAfter(5, () -> helper.assertTrue(folk.hasPose(Pose.STANDING), "sat down again right after a hit"))
                .thenExecuteAfter(110, () -> folk.walk(new Trip(List.of(seat.spot()))))
                .thenWaitUntil(seated)
                .thenSucceed();
    }

    private static void noBench(GameTestHelper helper) {
        Stop seat = bench(helper);
        BlockPos bench = new BlockPos(3, 2, 2);
        KingdomFolk folk = helper.spawn(VaelithEntities.KINGDOM_FOLK.get(), new BlockPos(3, 2, 3));
        BlockState[] wrong = {Blocks.AIR.defaultBlockState(), Blocks.SPRUCE_PLANKS.defaultBlockState(), Blocks.SPRUCE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP)};
        helper.onEachTick(() -> {
            folk.restAt(seat, true);
            if (folk.tickCount < wrong.length * 40) {
                helper.setBlock(bench, wrong[folk.tickCount / 40]);
                helper.assertFalse(folk.isSitting(), "sits on " + helper.getBlockState(bench));
            }
        });
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(folk.tickCount > wrong.length * 40, "still trying the wrong ones"))
                .thenExecute(() -> helper.setBlock(bench, Blocks.SPRUCE_SLAB))
                .thenWaitUntil(() -> helper.assertTrue(folk.isSitting(), "doesn't sit on a slab"))
                .thenExecuteAfter(20, () -> helper.setBlock(bench, Blocks.AIR))
                .thenExecuteAfter(2, () -> helper.assertTrue(folk.hasPose(Pose.STANDING), "sits on nothing"))
                .thenSucceed();
    }

    private static void floorGoes(GameTestHelper helper) {
        Stop seat = bench(helper);
        KingdomFolk folk = helper.spawn(VaelithEntities.KINGDOM_FOLK.get(), new BlockPos(3, 2, 3));
        boolean[] dug = new boolean[1];
        helper.onEachTick(() -> {
            folk.restAt(seat, true);
            helper.assertFalse(dug[0] && folk.isSitting(), "sits on over a hole, at " + folk.position());
        });
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(folk.isSitting(), "doesn't sit"))
                .thenExecuteAfter(20, () -> helper.setBlock(new BlockPos(3, 1, 3), Blocks.AIR))
                .thenExecuteAfter(3, () -> dug[0] = true)
                .thenExecuteAfter(60, () -> {
                })
                .thenSucceed();
    }

    private static void leaveTheBench(GameTestHelper helper) {
        Stop seat = bench(helper);
        KingdomFolk folk = helper.spawn(VaelithEntities.KINGDOM_FOLK.get(), new BlockPos(3, 2, 3));
        folk.restAt(seat, true);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(folk.isSitting(), "doesn't sit"))
                .thenExecuteAfter(20, () -> {
                    folk.restAt(null, false);
                    folk.walk(new Trip(List.of(seat.spot(), seat.spot().south(3))));
                })
                .thenExecuteAfter(1, () -> helper.assertTrue(folk.hasPose(Pose.STANDING), "walks off sitting"))
                .thenExecuteAfter(5, () -> helper.assertTrue(folk.position().distanceTo(Vec3.atBottomCenterOf(seat.spot())) < 0.01, "left before getting up"))
                .thenExecuteAfter(24, () -> helper.assertTrue(folk.position().distanceTo(Vec3.atBottomCenterOf(seat.spot())) > 0.5, "didn't leave"))
                .thenSucceed();
    }

    private static void sharpen(GameTestHelper helper) {
        helper.setBlock(new BlockPos(3, 2, 4), Blocks.GRINDSTONE.defaultBlockState().setValue(BlockStateProperties.ATTACH_FACE, AttachFace.FLOOR));
        Stop stop = new Stop(helper.absolutePos(new BlockPos(3, 2, 3)), null, Direction.SOUTH);
        KingdomFolk folk = helper.spawn(VaelithEntities.KINGDOM_FOLK.get(), new BlockPos(3, 2, 2));
        helper.onEachTick(() -> {
            folk.restAt(stop, false);
            folk.build(null);
        });
        Runnable atWork = () -> helper.assertTrue(folk.isSharpening(), "not sharpening, stands at " + folk.position());
        helper.startSequence()
                .thenWaitUntil(atWork)
                .thenExecute(() -> {
                    helper.assertTrue(folk.tickCount <= 60, "took " + folk.tickCount + " ticks to step up");
                    helper.assertTrue(folk.position().distanceTo(Vec3.atBottomCenterOf(stop.spot())) < 0.01, "stands at " + folk.position());
                    helper.assertTrue(folk.hasHammer() && folk.getDirection() == Direction.SOUTH && folk.hasPose(Pose.STANDING), "hammer " + folk.hasHammer() + ", faces " + folk.getDirection() + ", " + folk.getPose());
                    folk.interact(GameTestKit.listener(helper), InteractionHand.MAIN_HAND);
                })
                .thenExecuteAfter(2, () -> helper.assertFalse(folk.isSharpening(), "sharpens on while talking"))
                .thenWaitUntil(atWork)
                .thenExecute(() -> {
                    helper.assertFalse(folk.isTalking(), "still talking");
                    helper.setBlock(new BlockPos(3, 2, 4), Blocks.AIR);
                })
                .thenExecuteAfter(2, () -> helper.assertFalse(folk.isSharpening(), "sharpens on thin air"))
                .thenExecute(() -> helper.setBlock(new BlockPos(3, 2, 4), Blocks.GRINDSTONE))
                .thenWaitUntil(atWork)
                .thenExecute(() -> {
                    folk.hurt(helper.getLevel().damageSources().generic(), 1);
                    helper.assertFalse(folk.isSharpening(), "sharpens on after a hit");
                })
                .thenSucceed();
    }

    private static void hutLines(GameTestHelper helper, String job) {
        Stop seat = bench(helper);
        Stop wall = new Stop(helper.absolutePos(new BlockPos(5, 2, 5)), null, Direction.SOUTH);
        KingdomFolk folk = helper.spawn(VaelithEntities.KINGDOM_FOLK.get(), new BlockPos(5, 2, 5));
        folk.dress(job, 0, 0);
        folk.build(wall);
        String usual = "folk.vaelith." + job + ".";
        helper.assertTrue(said(helper, folk).startsWith(usual), "says " + said(helper, folk) + " at the wall");
        folk.build(null);
        folk.restAt(seat, true);
        helper.assertTrue(said(helper, folk).startsWith(usual), "says " + said(helper, folk) + " before setting off");
        folk.moveTo(Vec3.atBottomCenterOf(seat.spot()));
        folk.walk(new Trip(List.of(seat.spot())));
        helper.assertTrue(said(helper, folk).startsWith(usual), "says " + said(helper, folk) + " on the way");
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(folk.isSitting(), "doesn't sit"))
                .thenExecute(() -> {
                    helper.assertTrue(said(helper, folk).startsWith("folk.vaelith.hut." + job + "."), "says " + said(helper, folk) + " on the bench");
                    folk.restAt(null, false);
                    helper.assertTrue(said(helper, folk).startsWith(usual), "says " + said(helper, folk) + " after the hut");
                })
                .thenSucceed();
    }

    private static String said(GameTestHelper helper, KingdomFolk folk) {
        List<Component> heard = new ArrayList<>();
        ServerLevel level = helper.getLevel();
        folk.interact(new ServerPlayer(level.getServer(), level, new GameProfile(UUID.randomUUID(), "ear")) {
            @Override
            public void displayClientMessage(Component message, boolean actionBar) {
                heard.add(message);
            }
        }, InteractionHand.MAIN_HAND);
        Component line = (Component) ((TranslatableContents) heard.get(0).getContents()).getArgs()[1];
        return ((TranslatableContents) line.getContents()).getKey();
    }

    private static Stop bench(GameTestHelper helper) {
        helper.setBlock(new BlockPos(3, 2, 2), Blocks.SPRUCE_SLAB);
        return new Stop(helper.absolutePos(new BlockPos(3, 2, 3)), null, Direction.SOUTH);
    }

    private static void fence(GameTestHelper helper) {
        BlockPos.betweenClosedStream(1, 2, 1, 5, 3, 5).filter(pos -> pos.getX() % 4 == 1 || pos.getZ() % 4 == 1).forEach(pos -> helper.setBlock(pos, Blocks.GLASS));
    }

    private static void shareDoorway(GameTestHelper helper) {
        BlockPos gap = new BlockPos(3, 2, 4);
        for (BlockPos pos : BlockPos.betweenClosed(0, 2, 4, 7, 4, 5)) {
            if (pos.getX() != gap.getX()) {
                helper.setBlock(pos, Blocks.STONE);
            }
        }
        List<KingdomFolk> folk = new ArrayList<>();
        for (BlockPos start : List.of(gap.offset(-1, 0, -1), gap.offset(0, 0, -1), gap.offset(1, 0, -1))) {
            KingdomFolk one = helper.spawn(VaelithEntities.KINGDOM_FOLK.get(), start);
            one.walk(new Trip(List.of(helper.absolutePos(start), helper.absolutePos(gap.south(3)))));
            folk.add(one);
        }
        helper.succeedWhen(() -> {
            for (KingdomFolk one : folk) {
                helper.assertTrue(one.stuckAt().isEmpty(), "stuck at " + one.stuckAt());
                helper.assertFalse(one.isWalking(), "still walking");
            }
        });
    }

    private static void pathAroundOurBlocks(GameTestHelper helper) {
        VoxelShape walker = Block.box(3, 0, 3, 13, 16, 13);
        for (Block block : BuiltInRegistries.BLOCK) {
            if (!BuiltInRegistries.BLOCK.getKey(block).getNamespace().equals(Constants.MOD_ID) || block instanceof WallBlock) {
                continue;
            }
            for (BlockState state : block.getStateDefinition().getPossibleStates()) {
                boolean inTheWay = Shapes.joinIsNotEmpty(state.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO), walker, BooleanOp.AND);
                helper.assertFalse(inTheWay && state.isPathfindable(EmptyBlockGetter.INSTANCE, BlockPos.ZERO, PathComputationType.LAND), "mobs try to walk through " + state);
            }
        }
        helper.succeed();
    }

    private static void walkEverySpot(GameTestHelper helper, String theme, String template) {
        FolkTheme folk = FolkTheme.Loader.INSTANCE.get(theme);
        FolkTheme.Site site = folk.sites().get(id(template));
        Vec3i size = helper.getLevel().getStructureManager().getOrCreate(id(template)).getSize();
        int front = size.getZ();
        BlockPos outside = new BlockPos(site.door().getX(), 0, front + 1);
        for (BlockPos pos : BlockPos.betweenClosed(0, 0, 0, size.getX() - 1, 3, front + 2)) {
            if (pos.getY() == 0 || pos.getZ() >= front) {
                helper.setBlock(pos, pos.getY() == 0 ? Blocks.STONE : Blocks.AIR);
            }
        }
        site.benches().values().forEach(bench -> {
            BoundingBox box = BoundingBox.fromCorners(world(helper, bench.from()), world(helper, bench.to()));
            helper.assertTrue(BlockPos.betweenClosedStream(box).allMatch(pos -> helper.getLevel().getBlockState(pos).isAir()), "no room for " + bench.template());
            KingdomBuildingPiece.put(helper.getLevel(), bench.template(), box, GameTestKit.rotation(helper), Constants.MOD_ID + ":palette/" + theme);
        });
        List<List<Fixture>> put = new ArrayList<>(site.furniture());
        folk.works().ifPresent(works -> put.addAll(works.adds().getOrDefault(id(template), List.of())));
        put.forEach(group -> group.forEach(fixture ->
                helper.getLevel().setBlockAndUpdate(world(helper, fixture.pos()), NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(), fixture.block()).rotate(GameTestKit.rotation(helper)))));
        site.homes().forEach(home -> helper.getLevel().setBlockAndUpdate(world(helper, home.pos()),
                BuiltInRegistries.BLOCK.get(folk.bedroll()).defaultBlockState().setValue(BedrollBlock.FACING, GameTestKit.rotation(helper).rotate(home.facing()))));
        ChunkPos.rangeClosed(new ChunkPos(world(helper, new BlockPos(0, 0, 0))), new ChunkPos(world(helper, new BlockPos(size.getX() - 1, 0, front + 2))))
                .forEach(chunk -> helper.getLevel().setChunkForced(chunk.x, chunk.z, true));
        Deque<Trip> trips = new ArrayDeque<>();
        for (FolkTheme.Spot spot : site.allSpots()) {
            if (spot.outside()) {
                continue;
            }
            List<BlockPos> in = List.of(world(helper, outside), world(helper, site.door()), world(helper, spot.pos()));
            trips.add(new Trip(in));
            trips.add(new Trip(Lists.reverse(in)));
        }
        FolkTheme.Loader.INSTANCE.get(theme).works().ifPresent(works -> works.builders().getOrDefault(id(template), List.of()).forEach(spot -> {
            List<BlockPos> along = List.of(world(helper, outside), world(helper, spot.pos()));
            trips.add(new Trip(along));
            trips.add(new Trip(Lists.reverse(along)));
        }));
        if (!site.homes().isEmpty() && !site.work().isEmpty()) {
            BlockPos bed = world(helper, site.homes().get(0).pos());
            BlockPos work = world(helper, site.work().values().iterator().next().get(site.work().values().iterator().next().size() - 1).pos());
            trips.add(new Trip(List.of(world(helper, outside), world(helper, site.door()), bed)));
            trips.add(new Trip(List.of(bed, work)));
            trips.add(new Trip(List.of(work, bed)));
        }
        if (trips.isEmpty()) {
            Stream.concat(Stream.of(site.door()), site.allSpots().stream().map(FolkTheme.Spot::pos)).forEach(pos -> {
                List<BlockPos> in = List.of(world(helper, outside), world(helper, pos));
                trips.add(new Trip(in));
                trips.add(new Trip(Lists.reverse(in)));
            });
        }
        walkAll(helper, outside, trips);
    }

    private static void walkRoundTheStall(GameTestHelper helper, String template) {
        FolkTheme.Market market = Stream.of("dominion", "celestial").map(theme -> FolkTheme.Loader.INSTANCE.get(theme).market().orElseThrow())
                .filter(stalls -> stalls.stalls().containsValue(id(template))).findFirst().orElseThrow();
        Vec3i size = helper.getLevel().getStructureManager().getOrCreate(id(template)).getSize();
        BoundingBox stall = BoundingBox.fromCorners(world(helper, BlockPos.ZERO), world(helper, new BlockPos(size.getX() - 1, 0, size.getZ() - 1)));
        BoundingBox around = stall.inflatedBy(4);
        BlockPos.betweenClosed(around.minX(), stall.minY() - 1, around.minZ(), around.maxX(), stall.maxY() + 2, around.maxZ()).forEach(pos -> {
            if (pos.getY() < stall.minY() || pos.getX() < stall.minX() || pos.getX() > stall.maxX() || pos.getZ() < stall.minZ() || pos.getZ() > stall.maxZ()) {
                helper.getLevel().setBlockAndUpdate(pos, (pos.getY() < stall.minY() ? Blocks.STONE : Blocks.AIR).defaultBlockState());
            }
        });
        ChunkPos.rangeClosed(new ChunkPos(new BlockPos(around.minX(), 0, around.minZ())), new ChunkPos(new BlockPos(around.maxX(), 0, around.maxZ())))
                .forEach(chunk -> helper.getLevel().setChunkForced(chunk.x, chunk.z, true));
        Rect square = new Rect(0, 0, around.getXSpan() - 1, around.getZSpan() - 1);
        Streets streets = new Streets(new KingdomGround.Draft(square).paint(square, KingdomGround.Kind.PLAZA, 0, 0).build(), new BlockPos(around.minX(), stall.minY(), around.minZ()));
        streets.close(List.of(stall));
        Stop stand = new Stop(world(helper, market.stand().pos()), world(helper, market.door()));
        Stop customer = new Stop(world(helper, new BlockPos(market.door().getX(), 0, size.getZ() + 1)), null);
        KingdomFolk trader = VaelithEntities.KINGDOM_FOLK.get().create(helper.getLevel());
        trader.moveTo(stand.spot(), 0, 0);
        helper.getLevel().addFreshEntity(trader);
        trader.walk(streets.trip(stand, customer));
        boolean[] back = new boolean[1];
        helper.onEachTick(() -> {
            helper.assertTrue(trader.getY() < stall.minY() + 0.5, "climbed to " + trader.position());
            helper.assertTrue(trader.stuckAt().isEmpty(), "stuck at " + trader.stuckAt());
            if (trader.isWalking()) {
                return;
            }
            Stop goal = back[0] ? stand : customer;
            helper.assertTrue(trader.distanceToSqr(Vec3.atBottomCenterOf(goal.spot())) < 4, "stopped short of " + goal.spot());
            if (back[0]) {
                helper.succeed();
                return;
            }
            back[0] = true;
            trader.walk(streets.trip(customer, stand));
        });
    }

    private static void walkTheHut(GameTestHelper helper, String theme) {
        FolkTheme.Lodge lodge = lodge(theme);
        BlockPos outside = lodge.door().south(2);
        Hut hut = putHut(helper, theme, lodge);
        Deque<Trip> trips = new ArrayDeque<>();
        for (FolkTheme.Spot spot : lodge.spots()) {
            List<BlockPos> in = List.of(world(helper, outside), hut.toWorld(lodge.door()), hut.toWorld(spot.pos()));
            trips.add(new Trip(in));
            trips.add(new Trip(Lists.reverse(in)));
        }
        walkAll(helper, outside, trips);
    }

    private static void restInTheHut(GameTestHelper helper, String theme) {
        FolkTheme.Lodge lodge = lodge(theme);
        Hut hut = putHut(helper, theme, lodge);
        List<Stop> spots = lodge.spots().stream().map(spot -> new Stop(hut.toWorld(spot.pos()), hut.toWorld(lodge.door()), hut.rotation().rotate(spot.facing()))).toList();
        helper.assertTrue(KingdomFolk.postureAt(spots.get(1).spot()) != KingdomFolk.postureAt(spots.get(2).spot()), "both sit the same way");
        List<KingdomFolk> crew = new ArrayList<>();
        for (int i = 0; i < spots.size(); i++) {
            KingdomFolk folk = helper.spawn(VaelithEntities.KINGDOM_FOLK.get(), lodge.door().offset(i - 1, 1, 2));
            folk.walk(new Trip(List.of(folk.blockPosition(), hut.toWorld(lodge.door()), spots.get(i).spot())));
            folk.restAt(spots.get(i), i > 0);
            crew.add(folk);
        }
        helper.succeedWhen(() -> {
            for (int i = 0; i < crew.size(); i++) {
                KingdomFolk folk = crew.get(i);
                helper.assertTrue(i == 0 ? folk.isSharpening() : folk.isSitting(), "number " + i + " is at " + folk.position() + ", spot " + spots.get(i));
                helper.assertTrue(folk.getDirection() == spots.get(i).facing(), "number " + i + " faces " + folk.getDirection());
            }
        });
    }

    private static FolkTheme.Lodge lodge(String theme) {
        return FolkTheme.Loader.INSTANCE.get(theme).works().orElseThrow().hut().orElseThrow();
    }

    private static Hut putHut(GameTestHelper helper, String theme, FolkTheme.Lodge lodge) {
        Vec3i size = lodge.size();
        for (BlockPos pos : BlockPos.betweenClosed(-1, 0, -1, size.getX(), size.getY(), size.getZ() + 2)) {
            helper.setBlock(pos, pos.getY() == 0 ? Blocks.STONE : Blocks.AIR);
        }
        Hut hut = new Hut(BoundingBox.fromCorners(world(helper, BlockPos.ZERO), world(helper, new BlockPos(size.getX() - 1, size.getY() - 1, size.getZ() - 1))), GameTestKit.rotation(helper));
        KingdomBuildingPiece.put(helper.getLevel(), lodge.template(), hut.box(), hut.rotation(), Constants.MOD_ID + ":palette/" + theme);
        helper.assertTrue(hut.toWorld(lodge.door()).equals(world(helper, lodge.door())), "the way in is at " + hut.toWorld(lodge.door()));
        helper.assertTrue(helper.getLevel().getBlockState(hut.toWorld(new BlockPos(5, 0, 4))).is(Blocks.GRINDSTONE), "no grindstone");
        long blocks = BlockPos.betweenClosedStream(hut.box()).filter(pos -> !helper.getLevel().getBlockState(pos).isAir()).count();
        CompoundTag template = helper.getLevel().getStructureManager().getOrCreate(lodge.template()).save(new CompoundTag());
        ListTag palette = template.getList("palette", Tag.TAG_COMPOUND);
        long drawn = template.getList("blocks", Tag.TAG_COMPOUND).stream().filter(block -> !palette.getCompound(((CompoundTag) block).getInt("state")).getString("Name").equals("minecraft:air")).count();
        helper.assertTrue(blocks == drawn, "has " + blocks + " blocks of " + drawn);
        ChunkPos.rangeClosed(new ChunkPos(world(helper, new BlockPos(0, 0, 0))), new ChunkPos(world(helper, new BlockPos(size.getX() - 1, 0, size.getZ() + 2))))
                .forEach(chunk -> helper.getLevel().setChunkForced(chunk.x, chunk.z, true));
        return hut;
    }

    private static void walkAll(GameTestHelper helper, BlockPos outside, Deque<Trip> trips) {
        KingdomFolk folk = helper.spawn(VaelithEntities.KINGDOM_FOLK.get(), outside.above());
        BlockPos[] goal = new BlockPos[1];
        int[] started = new int[1];
        helper.startSequence().thenExecuteFor(20000, () -> {
            if (folk.isWalking()) {
                helper.assertTrue(folk.tickCount - started[0] < 2000, "still at " + folk.position() + " heading for " + goal[0]);
                return;
            }
            helper.assertTrue(folk.stuckAt().isEmpty(), "stuck at " + folk.stuckAt() + " heading for " + goal[0]);
            helper.assertTrue(goal[0] == null || folk.distanceToSqr(Vec3.atBottomCenterOf(goal[0])) < 4, "stopped short of " + goal[0]);
            if (trips.isEmpty()) {
                helper.succeed();
                return;
            }
            goal[0] = trips.peek().points().get(trips.peek().points().size() - 1);
            started[0] = folk.tickCount;
            folk.walk(trips.poll());
        });
    }

    private static BlockPos world(GameTestHelper helper, BlockPos inTemplate) {
        return helper.absolutePos(inTemplate.above());
    }

    private static ResourceLocation id(String template) {
        return new ResourceLocation(Constants.MOD_ID, template);
    }
}
