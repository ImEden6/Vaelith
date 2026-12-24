package com.mervyn.vaelith.registry;

import com.mervyn.vaelith.platform.Services;
import net.minecraft.core.registries.BuiltInRegistries;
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
                VaelithBlocks.allItems().stream()
                        .map(Supplier::get)
                        .filter(item -> !BuiltInRegistries.ITEM.getKey(item).getPath().startsWith("placeholder_"))
                        .forEach(output::accept);
                output.accept(VaelithItems.DOMINION_ARMOR_TRIM_SMITHING_TEMPLATE.get());
                output.accept(VaelithItems.CELESTIAL_ARMOR_TRIM_SMITHING_TEMPLATE.get());
                output.accept(VaelithItems.DOMINION_SEAL_KEY.get());
                output.accept(VaelithItems.WARDENS_LANTERN.get());
                output.accept(VaelithItems.DEPTH_ASTROLABE.get());
                output.accept(VaelithItems.DOMINION_HALBERD.get());
                output.accept(VaelithItems.OATH_SEAL_KEY.get());
                output.accept(VaelithItems.BELL_CLAPPER_RELIC.get());
                output.accept(VaelithItems.ORRERY_HEART_RELIC.get());
                output.accept(VaelithItems.SENTINEL_CORE_RELIC.get());
                output.accept(VaelithItems.HEARTH_EMBER_RELIC.get());
                output.accept(VaelithItems.FORGE_HEART_RELIC.get());
                output.accept(VaelithItems.BELL_SHARD.get());
                output.accept(VaelithItems.STAR_PRISM.get());
                output.accept(VaelithItems.IRON_INSIGNIA.get());
                output.accept(VaelithItems.HEARTH_TOKEN.get());
                output.accept(VaelithItems.WARDEN_CREST.get());
                output.accept(VaelithItems.BRONZE_SENTINEL_SPAWN_EGG.get());
            }
    );

    public static void init() {
    }
}
