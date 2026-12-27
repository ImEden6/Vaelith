package com.mervyn.vaelith.client;

import com.google.gson.JsonParser;
import com.mervyn.vaelith.Constants;
import com.mojang.serialization.JsonOps;
import net.minecraft.util.Mth;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HazeTest {

    private static final Haze COLD = new Haze(-40, 200, 0x304050, 1);
    private static final Haze WARM = new Haze(-20, 300, 0x504030, 1);

    private static float fog(Haze haze, float distance) {
        float t = Mth.clamp((distance - haze.start()) / (haze.end() - haze.start()), 0, 1);
        return t * t * (3 - 2 * t);
    }

    @Test
    void shippedFilesLoad() {
        for (String biome : new String[]{"dominion_kingdom", "dominion_kingdom_restored", "celestial_kingdom", "celestial_kingdom_restored"}) {
            assertNotNull(HazeTest.class.getResource("/data/vaelith/worldgen/biome/" + biome + ".json"), "no biome " + biome);
            var file = new InputStreamReader(HazeTest.class.getResourceAsStream("/assets/vaelith/biome_haze/" + biome + ".json"));
            Haze haze = Haze.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseReader(file)).getOrThrow(false, Constants.LOG::error);
            assertTrue(haze.start() < haze.end() && haze.strength() == 1, biome);
        }
    }

    @Test
    void fullFogAtTheChunkEdge() {
        assertEquals(COLD, COLD.within(200));
        assertEquals(COLD, COLD.within(512));
        for (float distance = 32; distance < 200; distance += 16) {
            Haze near = COLD.within(distance);
            assertEquals(1, fog(near, distance), 1e-4f);
            assertEquals(fog(COLD, 0), fog(near, 0), 1e-4f);
        }
    }

    @Test
    void firstLookDoesNotBlend() {
        HazeBlend blend = new HazeBlend();
        blend.aim(COLD, 50);
        assertEquals(COLD, blend.at(50));
        blend.forget();
        blend.aim(WARM, 60);
        assertEquals(WARM, blend.at(60));
    }

    @Test
    void fadesInAndOutOverVanilla() {
        HazeBlend blend = new HazeBlend();
        blend.aim(Haze.NONE, 0);
        blend.aim(COLD, 100);
        assertEquals(COLD.faded(), blend.at(100));
        assertEquals(new Haze(-40, 200, 0x304050, 0.5f), blend.at(100 + HazeBlend.BLEND_MILLIS / 2));
        assertEquals(COLD, blend.at(100 + HazeBlend.BLEND_MILLIS));
        blend.aim(Haze.NONE, 9000);
        assertEquals(COLD, blend.at(9000));
        assertEquals(0, blend.at(9000 + HazeBlend.BLEND_MILLIS).strength());
    }

    @Test
    void turningBackHalfwayDoesNotJump() {
        HazeBlend blend = new HazeBlend();
        blend.aim(COLD, 0);
        blend.aim(WARM, 1000);
        Haze halfway = blend.at(2000);
        assertEquals(new Haze(-30, 250, 0x404040, 1), halfway);
        blend.aim(Haze.NONE, 2000);
        assertEquals(halfway, blend.at(2000));
        blend.aim(COLD, 3000);
        assertEquals(0.5f, blend.at(3000).strength());
        assertEquals(COLD, blend.at(3000 + HazeBlend.BLEND_MILLIS));
    }
}
