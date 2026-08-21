package com.mervyn.vaelith.registry;

import com.mervyn.vaelith.platform.Services;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;

import java.util.function.Supplier;

public class VaelithCreativeTabs {

    public static final Supplier<CreativeModeTab> MAIN = Services.REGISTRY.registerCreativeTab(
            "vaelith",
            Component.translatable("itemGroup.vaelith"),
            () -> new ItemStack(VaelithBlocks.ANCIENT_STONE_BRICKS.get()),
            (params, output) -> {
                VaelithBlocks.allItems().forEach(item -> output.accept(item.get()));
                output.accept(VaelithItems.DOMINION_ARMOR_TRIM_SMITHING_TEMPLATE.get());
            }
    );

    public static void init() {
    }
}
