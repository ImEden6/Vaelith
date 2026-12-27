package com.mervyn.vaelith.client;

import com.google.gson.JsonElement;
import com.google.gson.JsonArray;
import com.google.gson.JsonParser;
import com.mervyn.vaelith.Constants;
import com.mervyn.vaelith.client.Wardrobe.Look;
import com.mojang.serialization.JsonOps;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WardrobeTest {

    private static final String ASSETS = "/assets/vaelith/";
    private static final Wardrobe WARDROBE = wardrobe("dominion");
    private static final Wardrobe PALE = wardrobe("celestial");

    @Test
    void everyPieceSomeoneCanWearHasAPicture() throws IOException {
        Set<String> files = new HashSet<>(Set.of("palette/key"));
        for (Wardrobe wardrobe : List.of(WARDROBE, PALE)) {
            wardrobe.skin().forEach(name -> files.add("palette/skin/" + name));
            wardrobe.hair().forEach(name -> files.add("palette/hair/" + name));
            wardrobe.trim().forEach(name -> files.add("palette/trim/" + name));
            for (String job : wardrobe.jobs().keySet()) {
                wardrobe.jobs().get(job).cloth().forEach(name -> files.add("palette/cloth/" + name));
                for (int seed = 0; seed < 2000; seed++) {
                    files.addAll(wardrobe.pick(job, 0, seed).layers());
                }
            }
        }
        for (String file : files) {
            try (InputStream in = open("textures/entity/kingdom_folk/" + file + ".png")) {
                assertNotNull(in, "no picture for " + file);
            }
        }
    }

    @Test
    void theSeedKeepsAPersonTheSame() {
        Look keeper = WARDROBE.pick("lampkeeper", 5, 1234);
        assertEquals(keeper, WARDROBE.pick("lampkeeper", 5, 1234));
        Look retired = WARDROBE.pick("householder", 5, 1234);
        assertEquals(keeper.skin(), retired.skin());
        assertEquals(keeper.hair(), retired.hair());
        assertEquals(keeper.worn().get("face"), retired.worn().get("face"));
        assertEquals("hald", keeper.trim());
        assertTrue(keeper.wears("extra_lantern") && !retired.wears("extra_lantern"));
    }

    @Test
    void aKingdomIsFullOfDifferentPeople() {
        Set<Look> looks = new HashSet<>();
        for (int seed = 0; seed < 1000; seed++) {
            Look look = WARDROBE.pick("householder", 0, seed * 7919);
            looks.add(look);
            assertEquals("robe".equals(look.worn().get("body")), "hem".equals(look.worn().get("legs")));
        }
        assertTrue(looks.size() > 990, "only " + looks.size() + " different people in 1000");
    }

    @Test
    void everyJobHasItsOwnCitysClothes() {
        assertTrue(Collections.disjoint(WARDROBE.jobs().keySet(), PALE.jobs().keySet()), "two cities dress the same job");
        for (String city : List.of("dominion", "celestial")) {
            for (JsonElement job : JsonParser.parseReader(new InputStreamReader(WardrobeTest.class.getResourceAsStream("/data/vaelith/vaelith/kingdom_folk/" + city + ".json"),
                    StandardCharsets.UTF_8)).getAsJsonObject().getAsJsonArray("jobs")) {
                String id = job.getAsJsonObject().get("id").getAsString();
                assertTrue(wardrobe(id.equals("debtor") ? "dominion" : city).jobs().containsKey(id), city + " has no clothes for the " + id);
            }
        }
        assertEquals(8, PALE.trim().size());
    }

    @Test
    void buildersHaveAHammer() {
        for (String city : List.of("dominion", "celestial")) {
            JsonArray jobs = JsonParser.parseReader(new InputStreamReader(WardrobeTest.class.getResourceAsStream("/data/vaelith/vaelith/kingdom_folk/" + city + ".json"),
                    StandardCharsets.UTF_8)).getAsJsonObject().getAsJsonArray("jobs");
            String builder = jobs.get(jobs.size() - 1).getAsJsonObject().get("id").getAsString();
            assertTrue(wardrobe(city).pick(builder, 0, 1).wears("extra_hammer"), "the " + builder + " hammers with bare hands");
        }
    }

    private static Wardrobe wardrobe(String city) {
        return Wardrobe.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseReader(new InputStreamReader(open("kingdom_folk/" + city + ".json"), StandardCharsets.UTF_8))).getOrThrow(false, Constants.LOG::error);
    }

    private static InputStream open(String file) {
        return WardrobeTest.class.getResourceAsStream(ASSETS + file);
    }
}
