package com.mervyn.vaelith.worldgen.kingdom;

import com.mervyn.vaelith.item.OathSealKeyItem;
import com.mervyn.vaelith.registry.VaelithItems;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SealKeyTest {

    @BeforeAll
    static void start() {
        CityWorld.start();
    }

    private static void read(ItemStack key) {
        OathSealKeyItem.isAttuned(key);
        OathSealKeyItem.kingdomId(key);
        OathSealKeyItem.quarterId(key);
        key.hasFoil();
        List<Component> lines = new ArrayList<>();
        key.getItem().appendHoverText(key, null, lines, TooltipFlag.NORMAL);
        assertEquals(1, lines.size());
    }

    @Test
    void keysStillStackAfterBeingRead() {
        ItemStack fresh = new ItemStack(VaelithItems.OATH_SEAL_KEY.get());
        ItemStack read = fresh.copy();
        read(read);
        assertFalse(read.hasTag());
        assertTrue(ItemStack.isSameItemSameTags(fresh, read));

        OathSealKeyItem.attune(fresh, "kingdom", "quarter", "scholars", BlockPos.ZERO);
        ItemStack attuned = fresh.copy();
        read(attuned);
        assertTrue(ItemStack.isSameItemSameTags(fresh, attuned));
        assertFalse(ItemStack.isSameItemSameTags(attuned, read));
    }
}
