package com.mervyn.vaelith.worldgen.kingdom;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mervyn.vaelith.folk.FolkTheme;
import com.mervyn.vaelith.folk.FolkTheme.Fixture;
import com.mervyn.vaelith.folk.Works;
import com.mervyn.vaelith.folk.Works.Building;
import com.mervyn.vaelith.folk.Works.Quarter;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Lot;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.LongStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WorksTest {

    private static final FolkTheme THEME = FolkTheme.CODEC.parse(JsonOps.INSTANCE, json("/data/vaelith/vaelith/kingdom_folk/dominion.json")).getOrThrow();
    private static final String COMMISSIONS = "/data/vaelith/vaelith/commissions/dominion/";

    @Test
    void theOrderIsSmallestFirstAndThePalaceLast() {
        int[] loads = LongStream.range(0, 400).parallel().mapToInt(seed -> {
            List<Quarter> plan = plan(seed);
            assertEquals(plan, plan(seed), "seed " + seed);
            assertEquals("landmark", plan.getLast().id(), "seed " + seed);
            assertEquals(8, plan.getLast().loads(), "seed " + seed);
            BlockPos plaza = BlockPos.ZERO;
            for (int i = 0; i + 1 < plan.size(); i++) {
                Quarter quarter = plan.get(i);
                assertTrue(i == 0 || quarter.loads() >= plan.get(i - 1).loads(), "seed " + seed);
                for (int j = 1; j < quarter.buildings().size(); j++) {
                    assertTrue(quarter.buildings().get(j).box().getCenter().atY(0).distSqr(plaza) >= quarter.buildings().get(j - 1).box().getCenter().atY(0).distSqr(plaza), "seed " + seed);
                }
            }
            return plan.stream().mapToInt(Quarter::loads).sum();
        }).sorted().toArray();
        System.out.println("loads per city " + loads[0] + " to " + loads[399] + ", median " + loads[200]);
        assertTrue(loads[0] >= 15 && loads[399] <= 60, loads[0] + " to " + loads[399]);
    }

    @Test
    void everyQuarterHasItsCommission() {
        JsonObject lang = json("/assets/vaelith/lang/en_us.json");
        Set<String> quarters = new HashSet<>(Set.of("palace"));
        json("/data/vaelith/worldgen/structure/dominion_kingdom.json").getAsJsonArray("districts").forEach(d -> quarters.add(d.getAsJsonObject().get("name").getAsString()));
        String palette = json("/data/vaelith/worldgen/processor_list/palette/dominion.json").toString();
        for (String quarter : quarters) {
            JsonObject commission = json(COMMISSIONS + quarter + ".json");
            assertTrue(lang.has("commission.vaelith." + quarter), quarter);
            for (JsonElement want : commission.getAsJsonArray("wants")) {
                assertTrue(want.getAsJsonObject().get("count").getAsInt() <= 64, quarter);
                String goods = want.getAsJsonObject().has("item") ? want.getAsJsonObject().get("item").getAsString() : null;
                assertFalse(goods != null && palette.contains('"' + goods + '"'), "the city is built from " + goods);
            }
            assertTrue(commission.getAsJsonObject("pays").get("count").getAsInt() <= 64, quarter);
        }
        for (String poster : THEME.works().orElseThrow().postedBy()) {
            assertTrue(lang.has("message.vaelith.altar.works." + poster), poster);
        }
        for (String key : List.of("container.vaelith.works", "folk.vaelith.works.one", "folk.vaelith.works.two", "message.vaelith.altar.later", "message.vaelith.altar.mending",
                "message.vaelith.altar.mended", "message.vaelith.works.mended", "message.vaelith.works.rebuilt.dominion")) {
            assertTrue(lang.has(key), key);
        }
    }

    @Test
    void lightsStayOutOfTheWay() throws IOException {
        for (Map.Entry<ResourceLocation, List<List<Fixture>>> adds : THEME.works().orElseThrow().adds().entrySet()) {
            var size = NbtIo.readCompressed(WorksTest.class.getResourceAsStream("/data/vaelith/structure/" + adds.getKey().getPath() + ".nbt"), NbtAccounter.unlimitedHeap()).getList("size", 3);
            List<BlockPos> spots = adds.getValue().stream().flatMap(List::stream).map(Fixture::pos).toList();
            assertTrue(spots.size() <= (adds.getKey().getPath().endsWith("/palace") ? 50 : 12), adds.getKey() + " has " + spots.size());
            assertEquals(spots.size(), new HashSet<>(spots).size(), adds.getKey() + " uses a spot twice");
            for (BlockPos pos : spots) {
                assertTrue(pos.getX() >= 0 && pos.getY() >= 0 && pos.getZ() >= 0 && pos.getX() < size.getInt(0) && pos.getY() < size.getInt(1) && pos.getZ() < size.getInt(2), adds.getKey() + " " + pos);
            }
            FolkTheme.Site site = THEME.sites().get(adds.getKey());
            if (site != null) {
                List<BlockPos> walked = new ArrayList<>(site.allSpots().stream().map(FolkTheme.Spot::pos).toList());
                walked.add(site.door());
                walked.addAll(walked.stream().map(BlockPos::above).toList());
                assertTrue(Collections.disjoint(walked, spots), adds.getKey() + " has something where people stand");
            }
        }
    }

    private static List<Quarter> plan(long seed) {
        KingdomLayout layout = KingdomPlannerTest.plan(seed);
        Map<String, List<Building>> quarters = new TreeMap<>();
        for (Lot lot : layout.lots()) {
            List<Building> buildings = quarters.computeIfAbsent("quarter#" + lot.district(), id -> new ArrayList<>());
            buildings.add(building(lot, buildings.size()));
        }
        return Works.plan(quarters.entrySet().stream().map(q -> new Quarter(q.getKey(), q.getValue())).toList(),
                new Quarter("landmark", List.of(building(layout.landmark(), 0))), BlockPos.ZERO);
    }

    private static Building building(Lot lot, int place) {
        String name = KingdomPlannerTest.NAMES.get(lot.template());
        int loads = THEME.works().orElseThrow().loads().entrySet().stream().filter(e -> e.getKey().getPath().endsWith("/" + name) || e.getKey().getPath().endsWith("_" + name))
                .map(Map.Entry::getValue).findFirst().orElse(1);
        return new Building(ResourceLocation.withDefaultNamespace(name), StreetsTest.box(lot.rect()), place, loads);
    }

    private static JsonObject json(String path) {
        return JsonParser.parseReader(new InputStreamReader(WorksTest.class.getResourceAsStream(path), StandardCharsets.UTF_8)).getAsJsonObject();
    }
}
