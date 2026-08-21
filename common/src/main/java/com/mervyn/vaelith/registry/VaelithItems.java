package com.mervyn.vaelith.registry;

import com.mervyn.vaelith.Constants;
import com.mervyn.vaelith.platform.Services;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.SmithingTemplateItem;

import java.util.function.Supplier;

public class VaelithItems {

    public static final Supplier<Item> DOMINION_ARMOR_TRIM_SMITHING_TEMPLATE = Services.REGISTRY.registerItem(
            "dominion_armor_trim_smithing_template",
            () -> SmithingTemplateItem.createArmorTrimTemplate(ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "dominion"))
    );

    public static void init() {
    }
}
