package com.mervyn.vaelith.worldgen.kingdom;

import com.google.gson.JsonParser;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OldRoadSetTest {

    private static DataResult<OldRoadSet> read(String json) {
        return OldRoadSet.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(json));
    }

    private static String avenue(String... blocks) {
        String list = List.of(blocks).stream().map(b -> "\"" + b + "\"").collect(Collectors.joining(","));
        return "{\"avenue\": {\"profile\": [" + list + "]}}";
    }

    private static List<String> paths(List<ResourceLocation> ids) {
        return ids.stream().map(ResourceLocation::getPath).toList();
    }

    @Test
    void emptyBlockKeepsTodaysRoads() {
        OldRoadSet roads = read("{}").getOrThrow();
        assertEquals(OldRoadSet.DEFAULT, roads);
        assertEquals(List.of("placeholder_trim", "placeholder_floor", "placeholder_wall_alt", "placeholder_floor", "placeholder_trim"), paths(roads.avenue().profile()));
        assertEquals(List.of("placeholder_wall_alt", "placeholder_floor", "placeholder_wall_alt"), paths(roads.street().profile()));
        assertEquals("placeholder_trim", roads.plaza().border().getPath());
        assertEquals("placeholder_floor", roads.plaza().floor().getPath());
        assertEquals("placeholder_wall_alt", roads.plaza().grid().block().getPath());
        assertEquals(6, roads.plaza().grid().spacing());
        assertEquals(1, roads.plaza().borderWidth());
        assertTrue(roads.plaza().statues());
        assertEquals(8, roads.plaza().lampSpacing());
        assertEquals(false, roads.plaza().innerLamps());
        assertEquals(10, roads.avenue().lampSpacing());
        assertEquals(14, roads.street().lampSpacing());
        assertEquals(2, roads.lampPostHeight());
    }

    @Test
    void fieldsOverrideOneAtATime() {
        OldRoadSet roads = read("{\"plaza\": {\"grid\": {\"spacing\": 0}, \"statues\": false}, \"street\": {\"lamp_spacing\": 20}, \"lamp_post_height\": 3}").getOrThrow();
        assertEquals(0, roads.plaza().grid().spacing());
        assertEquals(OldRoadSet.Grid.DEFAULT.block(), roads.plaza().grid().block());
        assertEquals(false, roads.plaza().statues());
        assertEquals(20, roads.street().lampSpacing());
        assertEquals(OldRoadSet.Strip.STREET.profile(), roads.street().profile());
        assertEquals(3, roads.lampPostHeight());
    }

    @Test
    void badProfilesAreRejected() {
        assertTrue(read(avenue("a", "b", "b", "a")).error().isPresent(), "even length");
        assertTrue(read(avenue("a", "b", "c")).error().isPresent(), "lopsided");
        assertTrue(read(avenue("a")).error().isPresent(), "too narrow");
        assertTrue(read(avenue("a", "b", "b", "b", "b", "b", "b", "b", "b", "b", "b", "b", "b", "b", "b", "b", "a")).error().isPresent(), "17 wide");
        assertTrue(read("{\"street\": {\"profile\": [\"a\",\"b\",\"b\",\"b\",\"b\",\"b\",\"b\",\"b\",\"b\",\"b\",\"a\"]}}").error().isPresent(), "11 wide street");
        assertTrue(read(avenue("a", "b", "c", "b", "a")).error().isEmpty());
    }

    @Test
    void unknownJunctionTypesAreRejected() {
        assertTrue(read("{\"junctions\": {\"roundabout\": \"a:b\"}}").error().isPresent());
        assertEquals(1, read("{\"junctions\": {\"avenue_tee\": \"a:b\"}}").getOrThrow().junctions().size());
    }

    @Test
    void roundTrips() {
        OldRoadSet roads = read("{\"avenue\": {\"profile\": [\"stone\", \"dirt\", \"stone\"]}, \"junctions\": {\"plaza_mouth\": \"a:b\"}}").getOrThrow();
        var saved = OldRoadSet.CODEC.encodeStart(JsonOps.INSTANCE, roads).getOrThrow();
        assertEquals(roads, OldRoadSet.CODEC.parse(JsonOps.INSTANCE, saved).getOrThrow());
    }

    @Test
    void wornBlockIsOptionalAndSurvivesASave() {
        OldRoadSet roads = read("{\"street\": {\"worn\": \"a:b\"}}").getOrThrow();
        assertEquals("a:b", roads.street().worn().orElseThrow().toString());
        assertTrue(roads.avenue().worn().isEmpty() && OldRoadSet.DEFAULT.street().worn().isEmpty());
        assertTrue(roads.blocks().anyMatch(id -> id.toString().equals("a:b")), "nobody checks that the worn block exists");
        assertEquals(roads, OldRoadSet.CODEC.parse(JsonOps.INSTANCE, OldRoadSet.CODEC.encodeStart(JsonOps.INSTANCE, roads).getOrThrow()).getOrThrow());
    }
}
