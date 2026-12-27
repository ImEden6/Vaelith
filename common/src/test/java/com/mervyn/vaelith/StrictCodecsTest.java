package com.mervyn.vaelith;

import com.google.gson.JsonParser;
import com.mervyn.vaelith.folk.TradeCodecs;
import com.mojang.serialization.JsonOps;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.MerchantOffer;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StrictCodecsTest {

    @Test
    void aBadTradeOnlyLosesItself() {
        List<String> mistakes = new ArrayList<>();
        List<MerchantOffer> offers = StrictCodecs.list(TradeCodecs.OFFER).parse(JsonOps.INSTANCE, JsonParser.parseString("""
                [
                  {"buy": {"id": "minecraft:emerald"}, "sell": {"id": "minecraft:bread"}},
                  {"buy": {"id": "minecraft:emerald"}, "sell": {"id": "minecraft:breeze_rod"}},
                  {"buy": {"id": "minecraft:emerald"}, "sell": {"id": "minecraft:apple"}}
                ]""")).resultOrPartial(mistakes::add).orElseThrow();
        assertEquals(List.<Item>of(Items.BREAD, Items.APPLE), offers.stream().map(offer -> offer.getResult().getItem()).toList());
        assertTrue(mistakes.size() == 1 && mistakes.get(0).contains("minecraft:breeze_rod"), mistakes.toString());
    }
}
