package com.mervyn.vaelith.registry;

import com.mervyn.vaelith.Constants;
import com.mervyn.vaelith.item.DepthAstrolabeItem;
import com.mervyn.vaelith.item.DominionHalberdItem;
import com.mervyn.vaelith.item.OathSealKeyItem;
import com.mervyn.vaelith.item.WardensLanternItem;
import com.mervyn.vaelith.platform.Services;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.SmithingTemplateItem;
import net.minecraft.world.item.component.ItemLore;

import java.util.List;
import java.util.function.Supplier;

public class VaelithItems {

    public static final Supplier<Item> DOMINION_ARMOR_TRIM_SMITHING_TEMPLATE = Services.REGISTRY.registerItem(
            "dominion_armor_trim_smithing_template",
            () -> SmithingTemplateItem.createArmorTrimTemplate(ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "dominion"))
    );

    public static final Supplier<Item> CELESTIAL_ARMOR_TRIM_SMITHING_TEMPLATE = Services.REGISTRY.registerItem(
            "celestial_armor_trim_smithing_template",
            () -> SmithingTemplateItem.createArmorTrimTemplate(ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "celestial"))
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

    public static final Supplier<Item> OATH_SEAL_KEY = Services.REGISTRY.registerItem(
            "oath_seal_key",
            () -> new OathSealKeyItem(new Item.Properties().stacksTo(16).rarity(Rarity.RARE))
    );

    public static final Supplier<Item> BELL_CLAPPER_RELIC = Services.REGISTRY.registerItem("bell_clapper_relic", () -> new Item(new Item.Properties().stacksTo(1).rarity(Rarity.EPIC)));
    public static final Supplier<Item> ORRERY_HEART_RELIC = Services.REGISTRY.registerItem("orrery_heart_relic", () -> new Item(new Item.Properties().stacksTo(1).rarity(Rarity.EPIC)));
    public static final Supplier<Item> SENTINEL_CORE_RELIC = Services.REGISTRY.registerItem("sentinel_core_relic", () -> new Item(new Item.Properties().stacksTo(1).rarity(Rarity.EPIC)));
    public static final Supplier<Item> HEARTH_EMBER_RELIC = Services.REGISTRY.registerItem("hearth_ember_relic", () -> new Item(new Item.Properties().stacksTo(1).rarity(Rarity.EPIC)));
    public static final Supplier<Item> FORGE_HEART_RELIC = Services.REGISTRY.registerItem("forge_heart_relic", () -> new Item(new Item.Properties().stacksTo(1).rarity(Rarity.EPIC)));

    public static final Supplier<Item> BELL_SHARD = Services.REGISTRY.registerItem("bell_shard", VaelithItems::focus);
    public static final Supplier<Item> STAR_PRISM = Services.REGISTRY.registerItem("star_prism", VaelithItems::focus);
    public static final Supplier<Item> IRON_INSIGNIA = Services.REGISTRY.registerItem("iron_insignia", VaelithItems::focus);
    public static final Supplier<Item> HEARTH_TOKEN = Services.REGISTRY.registerItem("hearth_token", VaelithItems::focus);
    public static final Supplier<Item> WARDEN_CREST = Services.REGISTRY.registerItem("warden_crest", VaelithItems::focus);

    private static Item focus() {
        return new Item(new Item.Properties().rarity(Rarity.UNCOMMON).component(DataComponents.LORE, new ItemLore(List.of(
                Component.translatable("item.vaelith.quarter_focus.hint").withStyle(s -> s.withColor(ChatFormatting.GRAY).withItalic(false))))));
    }

    public static void init() {
    }
}
