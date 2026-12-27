package com.mervyn.vaelith.worldgen.kingdom;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.mervyn.vaelith.client.Haze;
import com.mervyn.vaelith.client.Wardrobe;
import com.mervyn.vaelith.folk.Chart;
import com.mervyn.vaelith.folk.Commission;
import com.mervyn.vaelith.folk.FolkTheme;
import com.mervyn.vaelith.folk.TradeCodecs;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MistakesTest {

    private static final JsonElement TEXT = new JsonPrimitive("No Sense");
    private static final JsonElement UNKNOWN = new JsonPrimitive("minecraft:no_such_thing");

    // Block states some files keep as they are and the city's own data on items, IdsTest checks those
    private static final Set<String> AS_IT_IS = Set.of("Properties", "tag");

    private record File(String name, Codec<?> codec, JsonElement json, boolean strictBlocks) {

        boolean reads(JsonElement changed) {
            return codec.parse(JsonOps.INSTANCE, changed).error().isEmpty();
        }
    }

    private static List<File> files;

    @BeforeAll
    static void start() {
        CityWorld.start();
        files = Stream.of("dominion", "celestial").flatMap(city -> {
            JsonObject structure = FolkCity.json("/data/vaelith/worldgen/structure/" + city + "_kingdom.json");
            JsonObject settings = new JsonObject();
            CitySettings.CODEC.keys(JsonOps.INSTANCE).map(JsonElement::getAsString).filter(structure::has).forEach(key -> settings.add(key, structure.get(key)));
            JsonObject trades = FolkCity.json("/data/vaelith/vaelith/folk_trades/" + city + (city.equals("dominion") ? "/copyist.json" : "/astronomer.json"));
            return Stream.of(
                    new File(city + " city", CitySettings.CODEC.codec(), settings, false),
                    new File(city + " wear", WearSet.CODEC, structure.get("wear"), true),
                    new File(city + " outfits", Dressing.CODEC, structure.get("outfits"), false),
                    new File(city + " wounds", Dressing.CODEC, structure.get("wounds"), false),
                    new File(city + " way up", WayUp.CODEC, structure.get("way_up"), true),
                    new File(city + " folk", FolkTheme.CODEC, FolkCity.json("/data/vaelith/vaelith/kingdom_folk/" + city + ".json"), false),
                    new File(city + " palette", StructureProcessorType.DIRECT_CODEC, FolkCity.json("/data/vaelith/worldgen/processor_list/palette/" + city + ".json"), true),
                    new File(city + " commission", Commission.CODEC, FolkCity.json("/data/vaelith/vaelith/commissions/" + city + "/palace.json"), false),
                    new File(city + " trades", TradeCodecs.OFFER.listOf(), trades.get("offers"), false),
                    new File(city + " chart", Chart.CODEC, trades.get("chart"), false),
                    new File(city + " clothes", Wardrobe.CODEC, FolkCity.json("/assets/vaelith/kingdom_folk/" + city + ".json"), false),
                    new File(city + " haze", Haze.CODEC, FolkCity.json("/assets/vaelith/biome_haze/" + city + "_kingdom.json"), false));
        }).filter(file -> file.json() != null).toList();
    }

    @Test
    void theFilesThemselvesRead() {
        assertEquals(List.of(), files.stream().filter(file -> !file.reads(file.json())).map(File::name).toList());
        assertTrue(files.size() > 18, files.size() + " files");
    }

    @Test
    void aMistakeInAnyFieldIsReported() {
        TreeSet<String> quiet = new TreeSet<>();
        int[] tried = new int[1];
        for (File file : files) {
            places(file.json(), true).forEach((place, path) -> {
                if (path.stream().anyMatch(AS_IT_IS::contains) || at(file.json(), path.subList(0, path.size() - 1)) instanceof JsonObject parent && parent.has("Name")) {
                    return;
                }
                JsonElement value = at(file.json(), path);
                JsonObject object = new JsonObject();
                object.add("nonsense", TEXT);
                tried[0]++;
                if (file.reads(with(file.json(), path, 0, value.isJsonPrimitive() ? object : TEXT))) {
                    quiet.add(file.name() + place);
                }
            });
        }
        assertEquals(new TreeSet<String>(), quiet);
        assertTrue(tried[0] > 500, tried[0] + " fields");
    }

    @Test
    void anUnknownBlockIsReported() {
        TreeSet<String> quiet = new TreeSet<>();
        int[] tried = new int[1];
        for (File file : files.stream().filter(File::strictBlocks).toList()) {
            places(file.json(), false).forEach((place, path) -> {
                JsonElement value = at(file.json(), path);
                if (path.get(path.size() - 1).equals("Name") && value.isJsonPrimitive() && BuiltInRegistries.BLOCK.containsKey(new ResourceLocation(value.getAsString()))) {
                    tried[0]++;
                    if (file.reads(with(file.json(), path, 0, UNKNOWN))) {
                        quiet.add(file.name() + place);
                    }
                }
            });
        }
        assertEquals(new TreeSet<String>(), quiet);
        assertTrue(tried[0] > 20, tried[0] + " blocks");
    }

    private static Map<String, List<Object>> places(JsonElement json, boolean whole) {
        Map<String, List<Object>> places = new LinkedHashMap<>();
        walk(json, "", List.of(), whole, places);
        return places;
    }

    private static void walk(JsonElement json, String place, List<Object> path, boolean whole, Map<String, List<Object>> places) {
        if (!path.isEmpty() && (whole || json.isJsonPrimitive())) {
            places.putIfAbsent(place, path);
        }
        if (json instanceof JsonObject object) {
            object.entrySet().forEach(entry -> walk(entry.getValue(), place + "/" + (entry.getKey().contains(":") ? "*" : entry.getKey()), and(path, entry.getKey()), whole, places));
        } else if (json instanceof JsonArray array) {
            IntStream.range(0, array.size()).forEach(i -> walk(array.get(i), place + "/*", and(path, i), whole, places));
        }
    }

    private static List<Object> and(List<Object> path, Object step) {
        return Stream.concat(path.stream(), Stream.of(step)).toList();
    }

    private static JsonElement at(JsonElement json, List<Object> path) {
        for (Object step : path) {
            json = step instanceof Integer i ? json.getAsJsonArray().get(i) : json.getAsJsonObject().get((String) step);
        }
        return json;
    }

    private static JsonElement with(JsonElement json, List<Object> path, int depth, JsonElement value) {
        if (depth == path.size()) {
            return value;
        }
        if (path.get(depth) instanceof Integer i) {
            JsonArray array = new JsonArray();
            array.addAll(json.getAsJsonArray());
            array.set(i, with(array.get(i), path, depth + 1, value));
            return array;
        }
        String key = (String) path.get(depth);
        JsonObject object = new JsonObject();
        json.getAsJsonObject().entrySet().forEach(entry -> object.add(entry.getKey(), entry.getKey().equals(key) ? with(entry.getValue(), path, depth + 1, value) : entry.getValue()));
        return object;
    }
}
