package com.mervyn.vaelith.gametest;

import com.mervyn.vaelith.Constants;
import com.mervyn.vaelith.block.OathAltarBlock;
import com.mervyn.vaelith.entity.BronzeSentinel;
import com.mervyn.vaelith.registry.VaelithBlocks;
import com.mervyn.vaelith.registry.VaelithCreativeTabs;
import com.mervyn.vaelith.registry.VaelithEntities;
import com.mervyn.vaelith.worldgen.kingdom.KingdomBuildingPiece;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestGenerator;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.StainedGlassPaneBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static com.mervyn.vaelith.gametest.GameTestKit.FLOOR;
import static com.mervyn.vaelith.gametest.GameTestKit.PALETTES;
import static com.mervyn.vaelith.gametest.GameTestKit.TEMPLATES;
import static com.mervyn.vaelith.gametest.GameTestKit.place;
import static com.mervyn.vaelith.gametest.GameTestKit.test;

public class TemplateGameTests {

    private static final BlockPos ARCHIVE_ALTAR = new BlockPos(12, 2, 15);
    private static final List<String> STALLS = List.of("provisioner", "chandler", "stonecutter");
    private static final List<Altar> ALTARS = List.of(
            new Altar("kingdom/sanctuary", new BlockPos(13, 2, 16), false),
            new Altar("kingdom/archive", ARCHIVE_ALTAR, false),
            new Altar("kingdom/palace", new BlockPos(17, 2, 17), true),
            new Altar("kingdom/landmark_citadel", new BlockPos(17, 4, 10), true)
    );
    private static final List<Window> CITADEL_WINDOWS = List.of(
            new Window(new BlockPos(15, 14, 28), new BlockPos(19, 18, 28), Direction.NORTH, 13),
            new Window(new BlockPos(16, 19, 6), new BlockPos(18, 21, 6), Direction.SOUTH, 5),
            new Window(new BlockPos(5, 19, 31), new BlockPos(7, 21, 31), Direction.NORTH, 6),
            new Window(new BlockPos(6, 13, 31), new BlockPos(6, 15, 31), Direction.NORTH, 3)
    );

    private record Altar(String template, BlockPos pos, boolean sealed) {
    }

    private record Window(BlockPos from, BlockPos to, Direction behind, int panes) {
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
        for (Altar altar : ALTARS) {
            for (String palette : PALETTES) {
                tests.add(test("oath_altar_" + palette + "_" + altar.template().replace('/', '_'), Constants.MOD_ID + ":" + altar.template(), 20,
                        helper -> altarInPlace(helper, altar, palette)));
            }
        }
        for (String stall : STALLS) {
            for (Rotation rotation : Rotation.values()) {
                tests.add(test("stall_holds_together_" + stall + "_" + rotation.getSerializedName(), FLOOR, 2000, helper -> stallHoldsTogether(helper, stall, rotation)));
            }
        }
        tests.add(test("citadel_chests_clear_the_dais", Constants.MOD_ID + ":kingdom/landmark_citadel", 20, TemplateGameTests::citadelChestsClearTheDais));
        tests.add(test("citadel_windows_have_lamps", Constants.MOD_ID + ":kingdom/landmark_citadel", 20, TemplateGameTests::citadelWindowsHaveLamps));
        tests.add(test("archive_sentinel_leaves_altar", Constants.MOD_ID + ":kingdom/archive", 200, TemplateGameTests::archiveSentinelLeavesAltar));
        tests.add(test("creative_tab_hides_placeholders", FLOOR, 20, TemplateGameTests::creativeTabHidesPlaceholders));
        return tests;
    }

    private static void stallHoldsTogether(GameTestHelper helper, String stall, Rotation rotation) {
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "kingdom/stall_" + stall);
        ServerLevel level = helper.getLevel();
        BlockPos corner = helper.absolutePos(new BlockPos(1, 2, 1));
        BoundingBox box = BoundingBox.fromCorners(corner, corner.offset(4, 4, 4));
        KingdomBuildingPiece.put(level, id, box, rotation, Constants.MOD_ID + ":palette/dominion");
        int written = level.getStructureManager().getOrCreate(id).save(new CompoundTag()).getList("blocks", Tag.TAG_COMPOUND).size();
        Map<BlockPos, BlockState> before = new HashMap<>();
        BlockPos.betweenClosedStream(box).filter(pos -> !level.getBlockState(pos).isAir() && !level.getBlockState(pos).is(Blocks.BARRIER)).forEach(pos -> before.put(pos.immutable(), level.getBlockState(pos)));
        helper.assertTrue(written > 40 && before.size() == written, before.size() + " blocks placed of " + written);
        BlockPos middle = corner.offset(2, 0, 2);
        BlockPos front = middle.relative(rotation.rotate(Direction.SOUTH), 4);
        helper.startSequence().thenIdle(200).thenExecute(() -> {
            before.forEach((pos, state) -> helper.assertTrue(level.getBlockState(pos) == state, state + " turned into " + level.getBlockState(pos)));
            helper.assertTrue(level.getEntitiesOfClass(ItemEntity.class, AABB.of(box).inflate(2)).isEmpty(), "something fell off");
        }).thenWaitUntil(() -> {
            int light = level.getBrightness(LightLayer.BLOCK, front);
            helper.assertTrue(light >= 10, "light in front is " + light);
        }).thenSucceed();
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

    private static void altarInPlace(GameTestHelper helper, Altar altar, String palette) {
        place(helper, altar.template(), palette);
        helper.assertBlockPresent((palette.equals("celestial") ? VaelithBlocks.CELESTIAL_OATH_ALTAR : VaelithBlocks.OATH_ALTAR).get(), altar.pos());
        helper.assertBlockProperty(altar.pos(), OathAltarBlock.LIT, false);
        helper.assertBlockProperty(altar.pos(), OathAltarBlock.SEALED, altar.sealed());
        helper.succeed();
    }

    private static void citadelChestsClearTheDais(GameTestHelper helper) {
        place(helper, "kingdom/landmark_citadel", "celestial");
        helper.assertBlockPresent(Blocks.CHEST, new BlockPos(12, 2, 9));
        helper.assertBlockPresent(Blocks.CHEST, new BlockPos(22, 2, 9));
        helper.assertBlockPresent(Blocks.AIR, new BlockPos(13, 2, 9));
        helper.assertBlockPresent(Blocks.AIR, new BlockPos(21, 2, 9));
        helper.succeed();
    }

    private static void citadelWindowsHaveLamps(GameTestHelper helper) {
        place(helper, "kingdom/landmark_citadel", "celestial");
        for (Window window : CITADEL_WINDOWS) {
            int panes = 0;
            for (BlockPos pos : BlockPos.betweenClosed(window.from(), window.to())) {
                if (helper.getBlockState(pos).getBlock() instanceof StainedGlassPaneBlock) {
                    BlockState behind = helper.getBlockState(pos.relative(window.behind()));
                    helper.assertTrue(behind.getLightEmission() > 0, behind + " behind the pane at " + pos.toShortString());
                    panes++;
                }
            }
            helper.assertTrue(panes == window.panes(), panes + " panes in the window at " + window.from().toShortString() + ", not " + window.panes());
        }
        helper.succeed();
    }

    private static void archiveSentinelLeavesAltar(GameTestHelper helper) {
        place(helper, "kingdom/archive", "dominion");
        BronzeSentinel sentinel = helper.spawnWithNoFreeWill(VaelithEntities.BRONZE_SENTINEL.get(), Vec3.atBottomCenterOf(ARCHIVE_ALTAR.above()));
        Vec3 goal = helper.absoluteVec(Vec3.atBottomCenterOf(new BlockPos(12, 2, 20)));
        helper.onEachTick(() -> {
            if (helper.getTick() % 20 == 0) {
                sentinel.getNavigation().moveTo(goal.x, goal.y, goal.z, 1.0);
            }
        });
        helper.succeedWhen(() -> helper.assertTrue(sentinel.onGround() && Math.abs(sentinel.getY() - goal.y) < 0.01 && sentinel.distanceToSqr(goal) < 4,
                "sentinel is at " + helper.relativeVec(sentinel.position()) + ", not on the floor south of the altar"));
    }

    private static void creativeTabHidesPlaceholders(GameTestHelper helper) {
        CreativeModeTab tab = VaelithCreativeTabs.MAIN.get();
        tab.buildContents(new CreativeModeTab.ItemDisplayParameters(helper.getLevel().enabledFeatures(), false, helper.getLevel().registryAccess()));
        List<String> shown = tab.getDisplayItems().stream().map(s -> BuiltInRegistries.ITEM.getKey(s.getItem()).getPath()).toList();
        helper.assertTrue(shown.stream().noneMatch(name -> name.startsWith("placeholder_")), "placeholders in the creative tab: " + shown.stream().filter(name -> name.startsWith("placeholder_")).limit(5).toList());
        helper.assertTrue(shown.contains("ancient_stone_bricks") && shown.contains("vault_seal") && shown.contains("dominion_halberd"), "creative tab lost real items: " + shown.size() + " shown");
        helper.succeed();
    }
}
