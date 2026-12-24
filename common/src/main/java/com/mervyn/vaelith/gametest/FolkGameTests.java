package com.mervyn.vaelith.gametest;

import com.mervyn.vaelith.Constants;
import com.mervyn.vaelith.entity.KingdomFolk;
import com.mervyn.vaelith.folk.FolkLife;
import com.mervyn.vaelith.folk.Commission;
import com.mervyn.vaelith.folk.FolkTheme;
import com.mervyn.vaelith.folk.FolkTrades;
import com.mervyn.vaelith.folk.Hut;
import com.mervyn.vaelith.folk.Streets.Stop;
import com.mervyn.vaelith.folk.Trip;
import com.mervyn.vaelith.platform.Services;
import com.mervyn.vaelith.registry.VaelithEntities;
import com.mervyn.vaelith.worldgen.kingdom.KingdomBuildingPiece;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestGenerator;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.server.level.ServerLevel;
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
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.pathfinder.PathComputationType;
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

import static com.mervyn.vaelith.gametest.GameTestKit.FLOOR;
import static com.mervyn.vaelith.gametest.GameTestKit.test;

public class FolkGameTests {

    private static final List<String> SITES = List.of(
            "kingdom/dwelling_row", "kingdom/dwelling_tower", "kingdom/archive", "kingdom/scriptorium", "kingdom/palace",
            "kingdom/sanctuary", "kingdom/mausoleum", "outpost/tier1_subterranean_outpost", "shrine/tier1_shrine"
    );
    private static final List<String> PALE_SITES = List.of("kingdom/landmark_citadel", "crypt/tier1_burial_chamber", "vault/tier1_sealed_vault");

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
        SITES.forEach(site -> tests.addAll(walks("dominion", site)));
        PALE_SITES.forEach(site -> tests.addAll(walks("celestial", site)));
        Arrays.stream(Rotation.values()).forEach(rotation -> tests.add(new TestFunction("vaelith_folk", "vaelith.folk_walk_builders_hut_" + rotation.getSerializedName(),
                "vaelith:kingdom/builders_hut", rotation, 20000, 0, true, FolkGameTests::walkTheHut)));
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
                spots.equals(dominion.get(site)) || PALE_SITES.contains(site.getPath()), site + " has no walk test"));
        helper.succeed();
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
        for (String quarter : List.of("residential", "scholars", "garrison", "necropolis", "palace")) {
            Commission commission = Commission.Loader.INSTANCE.get("dominion/" + quarter, level.registryAccess()).orElseThrow();
            works.put(commission, quarter);
            helper.assertTrue(commission.wares().size() == 1 && commission.rows(1).size() == 1, quarter + " offers the wrong things");
            commission.wares().forEach(ware -> costs.merge(ware.getResult().getItem(), (double) worth(ware.getCostA()) / ware.getResult().getCount(), Math::min));
        }
        for (int step = 0; step < 4; step++) {
            for (var holder : level.getRecipeManager().getRecipes()) {
                Recipe<?> recipe = holder.value();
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
        MerchantOffer first = FolkTrades.INSTANCE.get("dominion", "provisioner", helper.getLevel().registryAccess()).getFirst();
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
                helper.assertFalse(inTheWay && state.isPathfindable(PathComputationType.LAND), "mobs try to walk through " + state);
            }
        }
        helper.succeed();
    }

    private static void walkEverySpot(GameTestHelper helper, String theme, String template) {
        FolkTheme.Site site = FolkTheme.Loader.INSTANCE.get(theme).sites().get(id(template));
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
            KingdomBuildingPiece.put(helper.getLevel(), bench.template(), box, helper.getTestRotation(), Constants.MOD_ID + ":palette/" + theme);
        });
        FolkTheme.Loader.INSTANCE.get(theme).works().ifPresent(works -> works.adds().getOrDefault(id(template), List.of()).forEach(group -> group.forEach(fixture ->
                helper.getLevel().setBlockAndUpdate(world(helper, fixture.pos()), NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(), fixture.block()).rotate(helper.getTestRotation())))));
        ChunkPos.rangeClosed(new ChunkPos(world(helper, new BlockPos(0, 0, 0))), new ChunkPos(world(helper, new BlockPos(size.getX() - 1, 0, front + 2))))
                .forEach(chunk -> helper.getLevel().setChunkForced(chunk.x, chunk.z, true));
        Deque<Trip> trips = new ArrayDeque<>();
        for (FolkTheme.Spot spot : site.allSpots()) {
            if (spot.outside()) {
                continue;
            }
            List<BlockPos> in = List.of(world(helper, outside), world(helper, site.door()), world(helper, spot.pos()));
            trips.add(new Trip(in));
            trips.add(new Trip(in.reversed()));
        }
        FolkTheme.Loader.INSTANCE.get(theme).works().ifPresent(works -> works.builders().getOrDefault(id(template), List.of()).forEach(spot -> {
            List<BlockPos> along = List.of(world(helper, outside), world(helper, spot.pos()));
            trips.add(new Trip(along));
            trips.add(new Trip(along.reversed()));
        }));
        if (!site.homes().isEmpty() && !site.work().isEmpty()) {
            BlockPos bed = world(helper, site.homes().getFirst().pos());
            BlockPos work = world(helper, site.work().values().iterator().next().getLast().pos());
            trips.add(new Trip(List.of(world(helper, outside), world(helper, site.door()), bed)));
            trips.add(new Trip(List.of(bed, work)));
            trips.add(new Trip(List.of(work, bed)));
        }
        walkAll(helper, outside, trips);
    }

    private static void walkTheHut(GameTestHelper helper) {
        FolkTheme.Lodge lodge = FolkTheme.Loader.INSTANCE.get("dominion").works().orElseThrow().hut().orElseThrow();
        Vec3i size = lodge.size();
        BlockPos outside = lodge.door().south(2);
        for (BlockPos pos : BlockPos.betweenClosed(-1, 0, -1, size.getX(), size.getY(), size.getZ() + 2)) {
            helper.setBlock(pos, pos.getY() == 0 ? Blocks.STONE : Blocks.AIR);
        }
        Hut hut = new Hut(BoundingBox.fromCorners(world(helper, BlockPos.ZERO), world(helper, new BlockPos(size.getX() - 1, size.getY() - 1, size.getZ() - 1))), helper.getTestRotation());
        KingdomBuildingPiece.put(helper.getLevel(), lodge.template(), hut.box(), hut.rotation(), Constants.MOD_ID + ":palette/dominion");
        helper.assertTrue(hut.toWorld(lodge.door()).equals(world(helper, lodge.door())), "the way in is at " + hut.toWorld(lodge.door()));
        helper.assertTrue(helper.getLevel().getBlockState(hut.toWorld(new BlockPos(5, 0, 4))).is(Blocks.GRINDSTONE), "no grindstone");
        long blocks = BlockPos.betweenClosedStream(hut.box()).filter(pos -> !helper.getLevel().getBlockState(pos).isAir()).count();
        helper.assertTrue(blocks == 126, "has " + blocks + " blocks");
        ChunkPos.rangeClosed(new ChunkPos(world(helper, new BlockPos(0, 0, 0))), new ChunkPos(world(helper, new BlockPos(size.getX() - 1, 0, size.getZ() + 2))))
                .forEach(chunk -> helper.getLevel().setChunkForced(chunk.x, chunk.z, true));
        Deque<Trip> trips = new ArrayDeque<>();
        for (FolkTheme.Spot spot : lodge.spots()) {
            List<BlockPos> in = List.of(world(helper, outside), hut.toWorld(lodge.door()), hut.toWorld(spot.pos()));
            trips.add(new Trip(in));
            trips.add(new Trip(in.reversed()));
        }
        walkAll(helper, outside, trips);
    }

    private static void walkAll(GameTestHelper helper, BlockPos outside, Deque<Trip> trips) {
        KingdomFolk folk = helper.spawn(VaelithEntities.KINGDOM_FOLK.get(), outside.above());
        BlockPos[] goal = new BlockPos[1];
        int[] started = new int[1];
        helper.onEachTick(() -> {
            if (folk.isWalking()) {
                helper.assertTrue(folk.tickCount - started[0] < 2000, "still at " + folk.position() + " heading for " + goal[0]);
                return;
            }
            helper.assertTrue(folk.stuckAt().isEmpty(), "stuck at " + folk.stuckAt() + " heading for " + goal[0]);
            helper.assertTrue(goal[0] == null || folk.distanceToSqr(goal[0].getBottomCenter()) < 4, "stopped short of " + goal[0]);
            if (trips.isEmpty()) {
                helper.succeed();
                return;
            }
            goal[0] = trips.peek().points().getLast();
            started[0] = folk.tickCount;
            folk.walk(trips.poll());
        });
    }

    private static BlockPos world(GameTestHelper helper, BlockPos inTemplate) {
        return helper.absolutePos(inTemplate.above());
    }

    private static ResourceLocation id(String template) {
        return ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, template);
    }
}
