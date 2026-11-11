package com.mervyn.vaelith.worldgen.kingdom;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RoadStyleTest {

    private static RoadStyle parse(String json) {
        return RoadStyle.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(json)).getOrThrow();
    }

    @Test
    void emptyBlockKeepsTodaysRoads() {
        assertEquals(RoadStyle.DEFAULT, parse("{}"));
        assertEquals(new RoadStyle(8, 10, 14, 2, 2, 6, true, true), RoadStyle.DEFAULT);
    }

    @Test
    void fieldsOverrideOneAtATime() {
        RoadStyle style = parse("{\"plaza_grid\": 0, \"lamp_post_height\": 3, \"plaza_statues\": false}");
        assertEquals(0, style.plazaGrid());
        assertEquals(3, style.lampPostHeight());
        assertEquals(false, style.plazaStatues());
        assertEquals(RoadStyle.DEFAULT.streetLampSpacing(), style.streetLampSpacing());
    }

    @Test
    void outOfRangeIsRejected() {
        assertTrue(RoadStyle.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString("{\"street_lamp_spacing\": 1}")).error().isPresent());
    }
}
