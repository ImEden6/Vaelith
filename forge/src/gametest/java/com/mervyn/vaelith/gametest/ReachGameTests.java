package com.mervyn.vaelith.gametest;

import com.mervyn.vaelith.registry.VaelithItems;
import net.minecraft.gametest.framework.GameTestGenerator;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.ForgeMod;

import java.util.Collection;
import java.util.List;

import static com.mervyn.vaelith.gametest.GameTestKit.FLOOR;
import static com.mervyn.vaelith.gametest.GameTestKit.test;

public class ReachGameTests {

    @GameTestGenerator
    public static Collection<TestFunction> tests() {
        return List.of(test("halberd_reach_gets_to_forge", FLOOR, 20, ReachGameTests::halberdReach));
    }

    private static void halberdReach(GameTestHelper helper) {
        ServerPlayer player = GameTestKit.listener(helper);
        holding(helper, player, ItemStack.EMPTY, 3);
        holding(helper, player, new ItemStack(VaelithItems.DOMINION_HALBERD.get()), 3.75);
        holding(helper, player, ItemStack.EMPTY, 3);
        helper.getLevel().getServer().getPlayerList().remove(player);
        helper.succeed();
    }

    private static void holding(GameTestHelper helper, ServerPlayer player, ItemStack stack, double reach) {
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        player.doTick();
        double reaches = player.getAttributeValue(ForgeMod.ENTITY_REACH.get());
        helper.assertTrue(Math.abs(reaches - reach) < 1e-6, "reaches " + reaches + " with " + stack);
    }
}
