package com.mervyn.vaelith.registry;

import com.mervyn.vaelith.Constants;
import com.mervyn.vaelith.item.DepthAstrolabeItem;
import com.mervyn.vaelith.item.DominionHalberdItem;
import com.mervyn.vaelith.item.WardensLanternItem;
import com.mervyn.vaelith.platform.Services;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.SmithingTemplateItem;

import java.util.function.Supplier;

public class VaelithItems {

    public static final Supplier<Item> DOMINION_ARMOR_TRIM_SMITHING_TEMPLATE = Services.REGISTRY.registerItem(
            "dominion_armor_trim_smithing_template",
            () -> SmithingTemplateItem.createArmorTrimTemplate(ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "dominion"))
    );

    public static final Supplier<Item> DOMINION_SEAL_KEY = Services.REGISTRY.registerItem(
            "dominion_seal_key",
            () -> new Item(new Item.Properties().stacksTo(16).rarity(Rarity.UNCOMMON))
    );

    public static final Supplier<Item> BRONZE_SENTINEL_SPAWN_EGG = Services.REGISTRY.registerSpawnEgg(
            "bronze_sentinel_spawn_egg", VaelithEntities.BRONZE_SENTINEL, 0x4A3826, 0xF4B451
    );

    public static final Supplier<Item> WARDENS_LANTERN = Services.REGISTRY.registerItem(
            "wardens_lantern",
            () -> new WardensLanternItem(new Item.Properties().durability(96).rarity(Rarity.UNCOMMON))
    );

    public static final Supplier<Item> DEPTH_ASTROLABE = Services.REGISTRY.registerItem(
            "depth_astrolabe",
            () -> new DepthAstrolabeItem(new Item.Properties().stacksTo(1).rarity(Rarity.UNCOMMON))
    );

    public static final Supplier<Item> DOMINION_HALBERD = Services.REGISTRY.registerItem(
            "dominion_halberd",
            () -> new DominionHalberdItem(new Item.Properties().rarity(Rarity.RARE))
    );

    public static void init() {
    }
}
