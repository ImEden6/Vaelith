package com.mervyn.vaelith.worldgen.kingdom;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mervyn.vaelith.RoofPack;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Lot;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Property;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HouseStylesTest {

    private static final CitySettings DOMINION = CityCodecTest.city("dominion");
    private static final int TOUCHING = 100;
    private static final int FACING = 30;
    private static final double MOST_FACING_ALIKE = 0.01;

    private static List<Lot> houses(KingdomLayout city) {
        return city.lots().stream().filter(lot -> DOMINION.houses().contains(lot.template())).toList();
    }

    private static Lot plain(Lot lot) {
        return new Lot(lot.district(), lot.template(), Optional.empty(), lot.rect(), lot.turns(), lot.level(), lot.flanks());
    }

    @Test
    void neighboursLookDifferent() {
        int facing = 0;
        int alike = 0;
        long widest = 0;
        for (KingdomLayout city : KingdomPlannerTest.plans("dominion")) {
            List<Lot> houses = houses(city);
            assertTrue(houses.stream().allMatch(house -> DOMINION.houseStyles().contains(house.palette().orElseThrow())), city.describe());
            for (int i = 0; i < houses.size(); i++) {
                for (int j = 0; j < i; j++) {
                    Lot one = houses.get(i);
                    Lot other = houses.get(j);
                    boolean same = one.palette().equals(other.palette());
                    int close = HouseStyles.closeness(one.rect(), other.rect());
                    assertTrue(close != TOUCHING || !same, one + " touches " + other);
                    facing += close == FACING ? 1 : 0;
                    alike += close == FACING && same ? 1 : 0;
                }
            }
            Map<ResourceLocation, Long> used = houses.stream().collect(Collectors.groupingBy(house -> house.palette().orElseThrow(), Collectors.counting()));
            assertEquals(DOMINION.houseStyles().size(), used.size());
            widest = Math.max(widest, Collections.max(used.values()) - Collections.min(used.values()));
        }
        System.out.println("house styles: " + alike + " of " + facing + " facing pairs share one, at most " + widest + " more houses of one style than of another");
        assertTrue(facing > 0 && alike <= facing * MOST_FACING_ALIKE, alike + " of " + facing);
        assertTrue(widest <= 2, "off by " + widest);
    }

    private static Map<String, JsonElement> palette(String root, ResourceLocation style) {
        Map<String, JsonElement> blocks = new HashMap<>();
        FolkCity.json(root + "/data/vaelith/worldgen/processor_list/" + style.getPath() + ".json").getAsJsonArray("processors").get(0).getAsJsonObject().getAsJsonArray("rules")
                .forEach(rule -> blocks.put(rule.getAsJsonObject().get("from").getAsString(), rule.getAsJsonObject().get("to")));
        return blocks;
    }

    @Test
    void theRoofPackOnlyChangesRoofs() {
        Set<String> roofs = Set.of("vaelith:placeholder_roof", "vaelith:placeholder_roof_stairs", "vaelith:placeholder_roof_slab");
        String pack = "/resourcepacks/" + RoofPack.NAME;
        int shingled = 0;
        for (ResourceLocation style : DOMINION.houseStyles()) {
            if (HouseStylesTest.class.getResource(pack + "/data/vaelith/worldgen/processor_list/" + style.getPath() + ".json") == null) {
                continue;
            }
            Map<String, JsonElement> ours = palette("", style);
            Map<String, JsonElement> theirs = palette(pack, style);
            assertEquals(ours.keySet(), theirs.keySet(), style.toString());
            assertEquals(roofs, ours.keySet().stream().filter(from -> !ours.get(from).equals(theirs.get(from))).collect(Collectors.toSet()), style.toString());
            assertTrue(theirs.get("vaelith:placeholder_roof_stairs").toString().contains(RoofPack.MOD + ":"), style.toString());
            shingled++;
        }
        assertEquals(3, shingled);
    }

    @Test
    void theOrderOfTheLotsDoesNotMatter() {
        for (KingdomLayout city : KingdomPlannerTest.plans("dominion").subList(0, 20)) {
            List<Lot> lots = new ArrayList<>(city.lots().stream().map(lot -> houses(city).contains(lot) ? plain(lot) : lot).toList());
            assertEquals(city.lots(), HouseStyles.paint(lots, DOMINION));
            Collections.shuffle(lots, new Random(5));
            assertEquals(new HashSet<>(city.lots()), new HashSet<>(HouseStyles.paint(lots, DOMINION)));
        }
    }

    @Test
    void onlyHousesOfTheDominionHaveOne() {
        KingdomPlannerTest.plans("dominion").forEach(city -> city.lots().stream().filter(lot -> !DOMINION.houses().contains(lot.template()))
                .forEach(lot -> assertTrue(lot.palette().isEmpty(), lot.toString())));
        assertTrue(CityCodecTest.city("celestial").houseStyles().isEmpty());
        KingdomPlannerTest.plans("celestial").forEach(city -> city.lots().forEach(lot -> assertTrue(lot.palette().stream().noneMatch(DOMINION.houseStyles()::contains), lot.toString())));
    }

    @Test
    void blocksKeepTheirShape() {
        CityWorld.start();
        List<JsonElement> before = rules(ResourceLocation.parse("vaelith:palette/dominion_homes"));
        for (ResourceLocation style : DOMINION.houseStyles()) {
            for (JsonElement entry : rules(style).stream().filter(rule -> !before.contains(rule)).toList()) {
                JsonObject rule = entry.getAsJsonObject();
                Block from = block(rule.get("from"));
                for (JsonElement to : rule.getAsJsonArray("to")) {
                    Block block = block(to.getAsJsonObject().get("block"));
                    Set<Property<?>> lost = new HashSet<>(from.defaultBlockState().getProperties());
                    lost.removeAll(block.defaultBlockState().getProperties());
                    boolean isCube = block.defaultBlockState().getProperties().isEmpty();
                    assertTrue(lost.isEmpty() || isCube && lost.equals(Set.of(BlockStateProperties.AXIS)), style + " turns " + from + " into " + block + " without " + lost);
                }
            }
        }
    }

    private static List<JsonElement> rules(ResourceLocation palette) {
        return FolkCity.json("/data/vaelith/worldgen/processor_list/" + palette.getPath() + ".json").getAsJsonArray("processors").get(0).getAsJsonObject().getAsJsonArray("rules").asList();
    }

    private static Block block(JsonElement id) {
        return BuiltInRegistries.BLOCK.getOptional(ResourceLocation.parse(id.getAsString())).orElseThrow(() -> new AssertionError("no block " + id));
    }
}
