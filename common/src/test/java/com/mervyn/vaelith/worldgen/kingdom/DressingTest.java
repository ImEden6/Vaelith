package com.mervyn.vaelith.worldgen.kingdom;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mervyn.vaelith.Constants;
import com.mervyn.vaelith.worldgen.OutfitProcessor;
import com.mervyn.vaelith.worldgen.WoundProcessor;
import com.mervyn.vaelith.worldgen.kingdom.Dressing.Look;
import com.mervyn.vaelith.worldgen.kingdom.Dressing.Rubble;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Lot;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Point;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Side;
import com.mervyn.vaelith.worldgen.kingdom.KingdomPlanner.Template;
import com.mervyn.vaelith.worldgen.kingdom.WearSet.Part;
import com.mervyn.vaelith.worldgen.kingdom.WearSet.Placed;
import com.mervyn.vaelith.worldgen.kingdom.WearSet.Prop;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import it.unimi.dsi.fastutil.shorts.ShortList;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DressingTest {

    private static final String LAMP = """
            {"dead": [{"pos": [0, 0, 0], "block": {"Name": "minecraft:oak_fence"}}], "glows": [{"pos": [0, 1, 0], "revived": 9}], "joins": true}""";
    private static final String COVER = """
            {"dead": [{"block": "minecraft:coarse_dirt", "weight": 65}, {"block": "minecraft:rooted_dirt", "weight": 35}], "revived": [{"block": "minecraft:dirt"}], "rebuilt": [{"block": "minecraft:moss_block"}]}""";
    private static final String RANKS = """
            {"vaelith:kingdom/home_tall": [
              {"options": [
                {"apply": ["vaelith:wound/left"], "open": "left", "rubble": [{"at": [0, 12], "prop": 0}]},
                {"apply": ["vaelith:wound/burnt"]},
                {"apply": []}]},
              {"options": [{"apply": ["vaelith:wound/right"], "open": "right"}]}]}""";

    @BeforeAll
    static void start() {
        CityWorld.start();
    }

    private static <T> T survives(Codec<T> codec, String json) {
        T value = codec.parse(JsonOps.INSTANCE, JsonParser.parseString(json)).getOrThrow(false, Constants.LOG::error);
        assertEquals(value, codec.parse(NbtOps.INSTANCE, codec.encodeStart(NbtOps.INSTANCE, value).getOrThrow(false, Constants.LOG::error)).getOrThrow(false, Constants.LOG::error));
        assertEquals(value, codec.parse(JsonOps.INSTANCE, codec.encodeStart(JsonOps.INSTANCE, value).getOrThrow(false, Constants.LOG::error)).getOrThrow(false, Constants.LOG::error));
        return value;
    }

    @Test
    void theNewFieldsParse() {
        assertEquals(new Glow(new BlockPos(4, 3, 13), 0, 15, 15), survives(Glow.CODEC, "{\"pos\": [4, 3, 13], \"revived\": 15, \"rebuilt\": 15}"));
        assertTrue(Glow.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString("{\"pos\": [0, 0, 0], \"dead\": 16}")).error().isPresent());
        GlowSet glow = survives(GlowSet.CODEC, """
                {"upper_walls": [{"height": 11, "out": 2, "apart": 6}, {"height": 7, "out": 1, "apart": 5}], "yards": [{"height": 12, "apart": 5}],
                 "street_fill": {"steps": 5, "level": 8, "height": 3, "apart": 7}, "lamp_pools": {"rebuilt": 14}}""");
        assertEquals(new GlowSet(List.of(new GlowSet.UpperWalls(11, Optional.empty(), 2, 6), new GlowSet.UpperWalls(7, Optional.empty(), 1, 5)), List.of(new GlowSet.Yard(12, 5)),
                Optional.of(new GlowSet.StreetFill(5, 8, 3, 7)), Optional.of(new GlowSet.LampPools(0, 0, 14, 1, 1)), Optional.empty()), glow);
        assertEquals(new CitySettings.Spaced(13, 8, 8), survives(CitySettings.Lamps.CODEC, "{\"apart\": 13, \"least\": 8, \"avenue_reach\": 8}"));
        assertEquals(List.of(0.2, 0.6, 0.9), survives(RoadSet.Worn.CODEC, "{\"from\": \"minecraft:stone\", \"to\": \"minecraft:tuff\", \"shares\": [0.2, 0.6, 0.9]}").shares());
        survives(RoadSet.GardenWall.CODEC, """
                {"rail": "minecraft:dark_oak_fence", "post": "minecraft:cobblestone_wall", "every": 6, "broken": 0.3,
                 "hedge": {"block": {"Name": "minecraft:azalea_leaves", "Properties": {"persistent": "true"}}, "share": 0.22}}""");
        Prop lamp = survives(Prop.CODEC, LAMP);
        assertTrue(lamp.joins() && lamp.glows().equals(List.of(new Glow(new BlockPos(0, 1, 0), 0, 9, 0))));
        assertEquals(new WearSet.Spots(WearSet.Where.DOORSTEP, new WearSet.Size(3, 2), 0, 0.67, 2, Optional.empty(), List.of(lamp)),
                survives(WearSet.Spots.CODEC, "{\"where\": \"doorstep\", \"size\": [3, 2], \"share\": 0.67, \"props\": [" + LAMP + "]}"));
        WearSet.Span span = survives(WearSet.Span.CODEC, """
                {"from": 4, "to": 8, "height": 7, "wide": 5, "apart": 20, "dead_ends": 2,
                 "end": [{"pos": [0, 0, 0], "block": {"Name": "minecraft:stone"}}], "middle": [[{"pos": [0, 0, 0], "block": {"Name": "minecraft:stone_slab"}}]]}""");
        assertEquals(1.0, span.share());
        assertTrue(WearSet.Span.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString("{\"from\": 5, \"to\": 4, \"height\": 7, \"wide\": 1, \"middle\": [[]]}")).error().isPresent());
        survives(WearSet.Yards.CODEC, "{\"least\": 18, \"reach\": 3, \"bed_radius\": 3.5, \"path\": " + COVER + ", \"bed\": " + COVER + ", \"rest\": " + COVER
                + ", \"tufts\": {\"clumps\": 2, \"reach\": 2, \"thick\": 0.75, \"thinner\": 0.2, \"loose\": 0.08, \"props\": [" + LAMP + "]}, \"purposes\": [[" + LAMP + ", " + LAMP + "]]}");
    }

    @Test
    void processorsParse() {
        OutfitProcessor outfit = OutfitProcessor.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString("""
                {"parts": [{"pos": [1, 26, 8], "block": {"Name": "minecraft:campfire", "Properties": {"lit": "false"}}}], "dark": [[1, 26, 8]], "glows": [{"pos": [4, 3, 13], "revived": 15}]}""")).getOrThrow(false, Constants.LOG::error);
        assertTrue(outfit.worn().get(new BlockPos(1, 26, 8)).is(Blocks.CAMPFIRE) && outfit.dark().equals(List.of(new BlockPos(1, 26, 8))) && outfit.glows().get(0).revived() == 15);
        WoundProcessor old = WoundProcessor.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString("{\"cut\": [[1, 2, 3]], \"parts\": []}")).getOrThrow(false, Constants.LOG::error);
        assertTrue(old.glows().isEmpty());
        assertEquals(7, WoundProcessor.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString("{\"cut\": [[1, 2, 3]], \"parts\": [], \"glows\": [{\"pos\": [1, 2, 3], \"dead\": 7}]}")).getOrThrow(false, Constants.LOG::error).glows().get(0).dead());
    }

    @Test
    void everythingNewIsOffWithoutJson() {
        JsonObject plain = structure();
        List.of("lamps", "glow", "water").forEach(plain::remove);
        List.of("worn", "garden_wall").forEach(plain.getAsJsonObject("roads")::remove);
        CitySettings city = CityCodecTest.parse(plain);
        assertEquals(Optional.empty(), city.lamps());
        assertEquals(GlowSet.NONE, city.glow());
        assertEquals(Optional.empty(), city.water());
        assertTrue(city.roads().worn().isEmpty() && city.roads().gardenWall().isEmpty());
        WearSet wear = bareWear();
        assertTrue(wear.rubble().isEmpty() && wear.sites().isEmpty() && wear.spans().isEmpty() && wear.yards().isEmpty());
        Prop prop = survives(Prop.CODEC, "{\"dead\": []}");
        assertTrue(!prop.joins() && prop.glows().isEmpty());
    }

    private static JsonObject structure() {
        return FolkCity.json("/data/vaelith/worldgen/structure/celestial_kingdom.json");
    }

    private static WearSet bareWear() {
        JsonObject wear = structure().getAsJsonObject("wear");
        List.of("rubble", "sites", "spans", "yards").forEach(wear::remove);
        return WearSet.CODEC.parse(JsonOps.INSTANCE, wear).getOrThrow(false, Constants.LOG::error);
    }

    @Test
    void homesTakeTurnsWithinTheirQuarter() {
        Dressing ranks = survives(Dressing.CODEC, RANKS);
        ResourceLocation tall = new ResourceLocation("vaelith:kingdom/home_tall");
        assertEquals(List.of(1, 1, 0, 1), ranks.looks().get(tall).stream().map(look -> look.apply().size()).toList());
        Set<Look> seen = new HashSet<>();
        for (KingdomLayout layout : KingdomPlannerTest.plans("dominion").subList(0, 8)) {
            Map<Lot, Look> chosen = ranks.choose(layout);
            assertEquals(chosen, ranks.choose(layout));
            Map<Integer, Integer> rank = new HashMap<>();
            rank.put(layout.landmark().district(), 1);
            for (Lot lot : layout.lots()) {
                int at = rank.merge(lot.district(), 1, Integer::sum) - 1;
                if (!lot.template().equals(tall)) {
                    assertFalse(chosen.containsKey(lot));
                    continue;
                }
                boolean left = lot.flanks().contains(Side.LEFT);
                String first = at % 3 == 0 ? left ? "left" : "burnt" : at % 3 == 1 ? "burnt" : "";
                List<String> wanted = Stream.of(first, lot.flanks().contains(Side.RIGHT) ? "right" : "").filter(name -> !name.isEmpty()).map(name -> "vaelith:wound/" + name).toList();
                Look look = chosen.get(lot);
                assertEquals(wanted, look.apply().stream().map(ResourceLocation::toString).toList(), lot + " is " + at);
                assertEquals(first.equals("left") ? List.of(new Rubble(new Point(0, 12), 0)) : List.of(), look.rubble());
                seen.add(look);
            }
        }
        assertTrue(seen.size() >= 4, "only " + seen);
    }

    @Test
    void aTurnFallsBackWithinItself() {
        Dressing ranks = survives(Dressing.CODEC, """
                {"vaelith:kingdom/home_tall": [{"options": [
                  [{"apply": ["vaelith:wound/right"], "open": "right"}, {"apply": ["vaelith:wound/left"], "open": "left"}, {"apply": ["vaelith:wound/closed"]}]]}]}""");
        Set<String> seen = new HashSet<>();
        for (KingdomLayout layout : KingdomPlannerTest.plans("dominion").subList(0, 8)) {
            ranks.choose(layout).forEach((lot, look) -> {
                String wanted = lot.flanks().contains(Side.RIGHT) ? "right" : lot.flanks().contains(Side.LEFT) ? "left" : "closed";
                assertEquals(List.of("vaelith:wound/" + wanted), look.apply().stream().map(ResourceLocation::toString).toList(), lot.toString());
                seen.add(wanted);
            });
        }
        assertTrue(seen.size() >= 2, "only " + seen);
    }

    @Test
    void theFirstOfItsKindInEveryQuarterIsPutAside() {
        Dressing ranks = survives(Dressing.CODEC, """
                {"vaelith:kingdom/home_domed": [{"first": {"apply": ["vaelith:outfit/star"]}, "options": [{"apply": ["vaelith:outfit/one"]}, {"apply": ["vaelith:outfit/two"]}]}]}""");
        ResourceLocation domed = new ResourceLocation("vaelith:kingdom/home_domed");
        assertEquals(3, ranks.looks().get(domed).size());
        for (KingdomLayout layout : KingdomPlannerTest.plans("celestial").subList(0, 8)) {
            Map<Lot, Look> chosen = ranks.choose(layout);
            Set<Integer> seen = new HashSet<>();
            layout.lots().stream().filter(lot -> lot.template().equals(domed))
                    .forEach(lot -> assertEquals(seen.add(lot.district()), chosen.get(lot).apply().equals(List.of(new ResourceLocation("vaelith:outfit/star"))), lot.toString()));
            assertFalse(seen.isEmpty());
        }
    }

    @Test
    void rubbleStaysOnTheStreetAndOutOfOtherProps() {
        WearSet bare = bareWear();
        Prop heap = new Prop(Stream.of(-1, 0, 1, 2, 3).flatMap(x -> Stream.of(0, 1, 2, 3).map(z -> new Part(new BlockPos(x, 0, z), Blocks.COBBLESTONE.defaultBlockState()))).toList(), List.of(), List.of(), Optional.empty());
        WearSet wear = new WearSet(bare.paving(), bare.mendedPaving(), bare.roadsides(), bare.fallenLamp(), bare.litter(), bare.beds(), bare.smallBeds(), bare.trees(), List.of(List.of(heap)), List.of(), List.of(), Optional.empty());
        int heaps = 0;
        int clipped = 0;
        for (KingdomLayout layout : KingdomPlannerTest.plans("celestial").subList(0, 8)) {
            KingdomGround ground = layout.ground();
            List<Placed> today = KingdomPlanner.furnish(layout, Map.of(), bare, List.of());
            assertEquals(KingdomWear.plan(layout, bare.choices()).sites().stream().map(site -> new BlockPos(site.at().x(), site.level(), site.at().z())).toList(), today.stream().map(Placed::at).toList());
            Map<Lot, Look> looks = layout.lots().stream().collect(Collectors.toMap(lot -> lot, lot -> new Look(List.of(), List.of(new Rubble(new Point(2, 12), 0)))));
            List<Placed> placed = KingdomPlanner.furnish(layout, Map.of(), wear, List.of(looks));
            List<Placed> rubble = placed.stream().filter(one -> one.prop().dead().stream().allMatch(part -> part.block().is(Blocks.COBBLESTONE)) && heap.dead().containsAll(one.prop().dead())).toList();
            Set<Point> under = rubble.stream().flatMap(one -> one.ground().stream()).collect(Collectors.toSet());
            for (Point at : under) {
                assertTrue(ground.walkable(at.x(), at.z()) || layout.lots().stream().anyMatch(lot -> lot.rect().contains(at.x(), at.z())), "rubble at " + at + " on " + ground.kind(at.x(), at.z()));
            }
            placed.stream().skip(rubble.size()).filter(one -> bare.trees().stream().noneMatch(one.prop()::equals))
                    .forEach(one -> assertTrue(one.ground().stream().noneMatch(under::contains), one + " stands in rubble"));
            heaps += rubble.size();
            clipped += (int) rubble.stream().filter(one -> one.prop().dead().size() < heap.dead().size()).count();
        }
        assertTrue(heaps > 100 && clipped > 0 && clipped < heaps, heaps + " heaps, " + clipped + " clipped");
    }

    @Test
    void onlyPropsThatJoinAreJoinedInANewChunk() {
        List<Part> rail = List.of(new Part(new BlockPos(0, 0, 0), Blocks.OAK_FENCE.defaultBlockState()), new Part(new BlockPos(1, 0, 0), Blocks.OAK_FENCE.defaultBlockState()));
        for (boolean joins : new boolean[]{false, true}) {
            CityWorld world = new CityWorld(at -> Blocks.CAVE_AIR.defaultBlockState());
            KingdomWearPiece piece = new KingdomWearPiece(CityWorld.CENTRE, Rotation.NONE, "vaelith:quarter/test", new Prop(rail, rail, rail, Optional.empty(), List.of(), joins));
            world.draw(List.of(piece), CityWorld.chunks(List.of(piece)));
            assertTrue(world.block(CityWorld.CENTRE.east()).is(Blocks.OAK_FENCE));
            int marked = Stream.of(world.level.getChunk(CityWorld.CENTRE).getPostProcessing()).filter(Objects::nonNull).mapToInt(ShortList::size).sum();
            assertEquals(joins ? 2 : 0, marked);
        }
    }

    @Test
    void templatesKnowWhatIsSolidAtAHeight() {
        CompoundTag saved = CityWorld.template(new ResourceLocation("vaelith:kingdom/home_gabled"));
        Template template = Template.of(saved, Set.of(7));
        assertEquals(Set.of(7), template.solid().keySet());
        assertTrue(template.solid().get(7).contains(new Point(0, 2)) && !template.solid().get(7).contains(new Point(4, 6)));
        assertEquals(Template.of(saved).blocked(), template.blocked());
        assertTrue(Template.of(saved).solid().isEmpty());
    }
}
