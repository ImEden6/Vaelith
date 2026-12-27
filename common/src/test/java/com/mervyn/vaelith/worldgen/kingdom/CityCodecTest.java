package com.mervyn.vaelith.worldgen.kingdom;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import com.mervyn.vaelith.Constants;
import com.mervyn.vaelith.worldgen.kingdom.CitySettings.BuildingEntry;
import com.mervyn.vaelith.worldgen.kingdom.CitySettings.DistrictEntry;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import net.minecraft.Util;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.function.Consumer;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CityCodecTest {

    private static final List<String> CITIES = List.of("dominion", "celestial");

    private static final String PLANNED_BASTION = """
            {"cavern": {
              "radius": [100, 104], "squash": [0.96, 1.0], "corners": 4, "dome": 66,
              "vault": {"layers": [{"from": -64, "block": "minecraft:tuff"}], "facet": 8, "step": 3, "swell": 3, "swell_size": 26, "drop": 2, "drop_chance": 0.25},
              "rim": {"type": "vaelith:columns", "start": 0.945, "size": 4, "height": 24, "body": "minecraft:basalt", "top": "minecraft:smooth_basalt"},
              "ground": {"block": "minecraft:mud", "border": "vaelith:ancient_stone_tiles"},
              "glow": {"block": "minecraft:glow_lichen", "from": 0.55, "field": 0.3, "density": 0.06, "behind_landmark": 60},
              "crowns": {"height": 17}
            },
            "layout": {
              "type": "vaelith:bastion",
              "town_level": -3, "rise": 11,
              "moat": {"width": 7, "depth": 7, "bed": ["minecraft:smooth_basalt", "minecraft:blackstone", "minecraft:magma_block", "minecraft:lava"]},
              "wall": {"limit": 0.925, "thickness": 4, "height": 10, "piece": [24, 32], "step": 7, "tower": "vaelith:kingdom/wall_tower", "gate": "vaelith:kingdom/gatehouse"},
              "block": {"longest": 42, "deepest": 33, "least": 13, "narrow_street_chance": 0.45},
              "market": {"half_width": 16, "depth": [24, 27], "fountain": "vaelith:kingdom/market_fountain"},
              "arches": {"apart": 20, "wide": "vaelith:kingdom/street_arch", "narrow": "vaelith:kingdom/street_arch_narrow"},
              "portal": "vaelith:kingdom/portal"
            }}
            """;

    private static final String PLANNED_TERRACES = """
            {"rim": {"type": "vaelith:tiers", "start": 0.965, "tiers": [1, 3, 6], "body": "minecraft:tuff", "lip": "minecraft:calcite"},
            "stars": {"cell": 17, "chance": 0.6, "dead": 0.07, "cross": 0.12, "block": "vaelith:pale_stone_lamp"},
            "layout": {
              "type": "vaelith:terraces",
              "town_level": -6, "low_level": -11, "shore": 0.83,
              "forum": {"lengths": [36, 40, 44], "arcade": "vaelith:kingdom/arcade_bay"},
              "bastion": {"size": 25, "north_chance": 0.7, "south_chance": 0.7},
              "side_quarter_chance": 0.62,
              "lower_reach": [44, 52, 60],
              "setback": {"forum": 1, "elsewhere": 2},
              "portal": "vaelith:kingdom/portal"
            }}
            """;

    @Test
    void theBlocksOfThePlanParse() {
        JsonObject bastion = JsonParser.parseString(PLANNED_BASTION).getAsJsonObject();
        CavernSet cavern = survives(CavernSet.CODEC, bastion.get("cavern"));
        assertEquals(17, cavern.crowns().orElseThrow().height());
        BastionConfig layout = assertInstanceOf(BastionConfig.class, survives(LayoutConfig.CODEC, bastion.get("layout")));
        assertEquals(-3, layout.lowestStreet());
        assertEquals(4, layout.bed().size());
        JsonObject terraces = JsonParser.parseString(PLANNED_TERRACES).getAsJsonObject();
        assertInstanceOf(CavernSet.Tiers.class, survives(CavernSet.Rim.CODEC, terraces.get("rim")));
        survives(CavernSet.Stars.CODEC, terraces.get("stars"));
        assertEquals(-11, assertInstanceOf(TerracesConfig.class, survives(LayoutConfig.CODEC, terraces.get("layout"))).lowestStreet());
    }

    @Test
    void bothCitiesParse() {
        for (String name : CITIES) {
            CitySettings city = city(name);
            assertEquals(city, CitySettings.CODEC.codec().parse(NbtOps.INSTANCE, CitySettings.CODEC.codec().encodeStart(NbtOps.INSTANCE, city).getOrThrow(false, Constants.LOG::error)).getOrThrow(false, Constants.LOG::error));
            assertEquals(4, city.layout().orders().size());
            assertTrue(city.districts().stream().anyMatch(DistrictEntry::required));
            assertTrue(city.templates().toList().containsAll(List.of(city.landmark(), city.altarCourt())));
        }
        assertInstanceOf(BastionConfig.class, city("dominion").layout());
        assertInstanceOf(TerracesConfig.class, city("celestial").layout());
    }

    @Test
    void wrongNumbersAreRefused() {
        refuses(city -> city.getAsJsonObject("cavern").add("radius", ints(100, 160)));
        refuses(city -> city.getAsJsonObject("cavern").add("radius", ints(104, 100)));
        refuses(city -> city.getAsJsonObject("cavern").getAsJsonObject("rim").addProperty("start", 1.5));
        refuses(city -> city.getAsJsonObject("layout").addProperty("town_level", 3));
        refuses(city -> city.getAsJsonObject("layout").addProperty("type", "vaelith:village"));
        refuses(city -> city.getAsJsonObject("layout").getAsJsonArray("orders").get(0).getAsJsonArray().set(0, new JsonPrimitive("harbour")));
        refuses(city -> city.getAsJsonObject("roads").getAsJsonObject("avenue").getAsJsonArray("profile").remove(0));
        refuses(city -> city.add("hut_plot", ints(11)));
    }

    @Test
    void theAvenueKeepsItsMiddleAtEveryWidth() {
        RoadSet.Avenue avenue = city("celestial").roads().avenue();
        ResourceLocation middle = avenue.profile().get(avenue.profile().size() / 2);
        for (int width = 5; width <= 11; width += 2) {
            for (int across = 0; across < width; across++) {
                if (across > 0 && across < width - 1) {
                    assertEquals(across == width / 2, avenue.block(across, width).equals(middle), "cell " + across + " of " + width);
                }
                assertEquals(avenue.block(across, width), avenue.block(width - 1 - across, width));
            }
            assertEquals(avenue.profile().get(0), avenue.block(0, width));
        }
    }

    @Test
    void aStreetMixesByWeight() {
        List<RoadSet.Slab> street = city("dominion").roads().street();
        assertEquals(street.get(0).block(), RoadSet.pick(street, 0));
        assertEquals(street.get(0).block(), RoadSet.pick(street, 0.81));
        assertEquals(street.get(1).block(), RoadSet.pick(street, 0.83));
        assertEquals(street.get(1).block(), RoadSet.pick(street, 0.999));
    }

    @Test
    void homesHaveTheirDoorWhereTheFolkLookForIt() throws IOException {
        for (String name : CITIES) {
            CitySettings city = city(name);
            JsonObject sites = json("/data/vaelith/vaelith/kingdom_folk/" + name + ".json").getAsJsonObject("sites");
            Stream<BuildingEntry> entries = Stream.of(city.homes().stream(), Stream.of(city.cornerHomes().east(), city.cornerHomes().west()),
                    city.districts().stream().flatMap(DistrictEntry::buildings)).flatMap(all -> all);
            for (BuildingEntry entry : entries.filter(entry -> entry.door().isPresent()).toList()) {
                int door = sites.getAsJsonObject(entry.template().toString()).getAsJsonArray("door").get(0).getAsInt();
                KingdomPlanner.Template size = template(entry.template());
                assertEquals(door, entry.doorAt(size), entry.template() + " in the " + name + " city");
                assertTrue(door < size.sizeX());
            }
        }
    }

    @Test
    void aCavernIsDrawnInsideItsRanges() {
        for (String name : CITIES) {
            CavernSet shape = city(name).cavern();
            RandomSource random = RandomSource.create(5);
            for (int i = 0; i < 50; i++) {
                KingdomCavern cavern = KingdomCavern.draw(shape, 4, random);
                assertTrue(cavern.radiusX() >= shape.radius().minInclusive() && cavern.radiusX() <= shape.radius().maxInclusive());
                assertTrue(cavern.radiusZ() <= cavern.radiusX() && cavern.radiusZ() >= cavern.radiusX() * shape.squash().minInclusive() - 1);
                assertEquals(cavern, KingdomCavern.CODEC.parse(NbtOps.INSTANCE, KingdomCavern.CODEC.encodeStart(NbtOps.INSTANCE, cavern).getOrThrow(false, Constants.LOG::error)).getOrThrow(false, Constants.LOG::error));
            }
        }
    }

    static CitySettings city(String name) {
        return parse(json("/data/vaelith/worldgen/structure/" + name + "_kingdom.json"));
    }

    static CitySettings city(String name, String more) {
        JsonObject city = json("/data/vaelith/worldgen/structure/" + name + "_kingdom.json");
        JsonParser.parseString(more).getAsJsonObject().asMap().forEach(city::add);
        return parse(city);
    }

    static KingdomPlanner.Template template(ResourceLocation id) throws IOException {
        try (InputStream in = CityCodecTest.class.getResourceAsStream("/data/" + id.getNamespace() + "/structures/" + id.getPath() + ".nbt")) {
            CompoundTag saved = NbtIo.readCompressed(in);
            return KingdomPlanner.Template.of(saved);
        }
    }

    static CitySettings cityWithout(String name, String... keys) {
        JsonObject city = json("/data/vaelith/worldgen/structure/" + name + "_kingdom.json");
        List.of(keys).forEach(city::remove);
        return parse(city);
    }

    static CitySettings parse(JsonObject json) {
        CityWorld.start();
        return Util.getOrThrow(CitySettings.CODEC.codec().parse(JsonOps.INSTANCE, json), IllegalStateException::new);
    }

    private static <T> T survives(Codec<T> codec, JsonElement json) {
        T value = codec.parse(JsonOps.INSTANCE, json).getOrThrow(false, Constants.LOG::error);
        assertEquals(value, codec.parse(NbtOps.INSTANCE, codec.encodeStart(NbtOps.INSTANCE, value).getOrThrow(false, Constants.LOG::error)).getOrThrow(false, Constants.LOG::error));
        return value;
    }

    private static void refuses(Consumer<JsonObject> change) {
        JsonObject city = json("/data/vaelith/worldgen/structure/dominion_kingdom.json");
        change.accept(city);
        assertThrows(IllegalStateException.class, () -> parse(city));
    }

    private static JsonArray ints(int... values) {
        JsonArray array = new JsonArray();
        for (int value : values) {
            array.add(value);
        }
        return array;
    }

    private static JsonObject json(String path) {
        try (InputStreamReader in = new InputStreamReader(CityCodecTest.class.getResourceAsStream(path), StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(in).getAsJsonObject();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
