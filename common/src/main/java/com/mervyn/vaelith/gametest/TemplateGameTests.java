package com.mervyn.vaelith.gametest;

import com.mervyn.vaelith.Constants;
import com.mervyn.vaelith.block.OathAltarBlock;
import com.mervyn.vaelith.entity.BronzeSentinel;
import com.mervyn.vaelith.registry.VaelithBlocks;
import com.mervyn.vaelith.registry.VaelithCreativeTabs;
import com.mervyn.vaelith.registry.VaelithEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestGenerator;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

import static com.mervyn.vaelith.gametest.GameTestKit.FLOOR;
import static com.mervyn.vaelith.gametest.GameTestKit.PALETTES;
import static com.mervyn.vaelith.gametest.GameTestKit.TEMPLATES;
import static com.mervyn.vaelith.gametest.GameTestKit.place;
import static com.mervyn.vaelith.gametest.GameTestKit.test;

public class TemplateGameTests {

    private static final BlockPos ARCHIVE_ALTAR = new BlockPos(12, 2, 15);
    private static final List<Altar> ALTARS = List.of(
            new Altar("kingdom/sanctuary", new BlockPos(13, 2, 16), false),
            new Altar("kingdom/archive", ARCHIVE_ALTAR, false),
            new Altar("kingdom/palace", new BlockPos(17, 2, 17), true),
            new Altar("kingdom/landmark_citadel", new BlockPos(17, 4, 10), true)
    );

    private record Altar(String template, BlockPos pos, boolean sealed) {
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
        tests.add(test("citadel_chests_clear_the_dais", Constants.MOD_ID + ":kingdom/landmark_citadel", 20, TemplateGameTests::citadelChestsClearTheDais));
        tests.add(test("archive_sentinel_leaves_altar", Constants.MOD_ID + ":kingdom/archive", 200, TemplateGameTests::archiveSentinelLeavesAltar));
        tests.add(test("creative_tab_hides_placeholders", FLOOR, 20, TemplateGameTests::creativeTabHidesPlaceholders));
        return tests;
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
