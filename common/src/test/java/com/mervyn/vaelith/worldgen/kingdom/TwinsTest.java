package com.mervyn.vaelith.worldgen.kingdom;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mervyn.vaelith.Constants;
import com.mervyn.vaelith.folk.FolkTheme;
import com.mervyn.vaelith.registry.VaelithBlocks;
import com.mervyn.vaelith.worldgen.TwinProcessor;
import com.mervyn.vaelith.worldgen.TwinProcessor.Twin;
import com.mervyn.vaelith.worldgen.kingdom.KingdomGround.Kind;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Rect;
import com.mervyn.vaelith.worldgen.kingdom.WearSet.Prop;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorList;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TwinsTest {

    private static final Path RESOURCES = Path.of("src/main/resources");
    private static final RandomSource UNUSED = RandomSource.create(0);
    private static Set<Block> tuff;

    @BeforeAll
    static void start() {
        CityWorld.start();
        tuff = Set.of(VaelithBlocks.TUFF_BRICKS.get(), VaelithBlocks.TUFF_BRICK_STAIRS.get(), VaelithBlocks.TUFF_BRICK_SLAB.get(), VaelithBlocks.TUFF_BRICK_WALL.get(), VaelithBlocks.POLISHED_TUFF.get(), VaelithBlocks.TUFF_SLAB.get());
    }

    private static List<Twin> pairs(Block slab) {
        return List.of(twin(VaelithBlocks.TUFF_BRICK_STAIRS.get(), Blocks.PURPUR_STAIRS), twin(VaelithBlocks.TUFF_BRICK_WALL.get(), Blocks.END_STONE_BRICK_WALL), twin(VaelithBlocks.TUFF_SLAB.get(), slab));
    }

    private static Twin twin(Block ours, Block theirs) {
        return new Twin(ours, theirs == null ? new ResourceLocation("nobody_has_this") : BuiltInRegistries.BLOCK.getKey(theirs));
    }

    private static String id(Block block) {
        return BuiltInRegistries.BLOCK.getKey(block).toString();
    }

    @Test
    void theListIsAsleepWithoutTheMod() {
        StructureProcessorList list = StructureProcessorType.DIRECT_CODEC.parse(JsonOps.INSTANCE, FolkCity.json("/data/vaelith/worldgen/processor_list/twins/vanilla_backport.json")).getOrThrow(false, Constants.LOG::error);
        assertEquals(1, list.list().size());
        TwinProcessor twins = (TwinProcessor) list.list().get(0);
        assertEquals(tuff, twins.twins().stream().map(Twin::ours).collect(Collectors.toSet()));
        twins.twins().forEach(twin -> assertEquals(new ResourceLocation(BuiltInRegistries.BLOCK.getKey(twin.ours()).getPath()), twin.theirs()));
        assertFalse(TwinProcessor.areAround(list));
        tuff.forEach(block -> {
            assertSame(block.defaultBlockState(), twins.swap(block.defaultBlockState(), UNUSED));
            assertEquals(Set.of(block), twins.results(block));
        });
    }

    @Test
    void theListIsWrittenAsItWasRead() {
        JsonElement written = TwinProcessor.CODEC.encodeStart(JsonOps.INSTANCE, new TwinProcessor(pairs(null))).getOrThrow(false, Constants.LOG::error);
        assertEquals(pairs(null), TwinProcessor.CODEC.parse(JsonOps.INSTANCE, written).getOrThrow(false, Constants.LOG::error).twins());
        ((JsonObject) written).getAsJsonArray("blocks").get(0).getAsJsonObject().addProperty("ours", "vaelith:no_such_block");
        assertTrue(TwinProcessor.CODEC.parse(JsonOps.INSTANCE, written).error().isPresent());
    }

    @Test
    void aTwinStandsTheSameWay() {
        TwinProcessor twins = new TwinProcessor(pairs(Blocks.PURPUR_SLAB));
        assertTrue(TwinProcessor.areAround(new StructureProcessorList(List.of(twins))));
        int states = 0;
        for (Twin twin : twins.twins()) {
            for (BlockState ours : twin.ours().getStateDefinition().getPossibleStates()) {
                BlockState theirs = twins.swap(ours, UNUSED);
                assertEquals(twin.theirs(), BuiltInRegistries.BLOCK.getKey(theirs.getBlock()));
                assertEquals(ours.getValues(), theirs.getValues());
                states++;
            }
        }
        assertTrue(states > 400, states + " states");
        assertSame(Blocks.TUFF.defaultBlockState(), twins.swap(Blocks.TUFF.defaultBlockState(), UNUSED));
    }

    @Test
    void oneMissingTwinKeepsThemAllAway() {
        TwinProcessor twins = new TwinProcessor(pairs(null));
        assertFalse(TwinProcessor.areAround(new StructureProcessorList(List.of(twins))));
        twins.twins().forEach(twin -> assertSame(twin.ours().defaultBlockState(), twins.swap(twin.ours().defaultBlockState(), UNUSED)));
    }

    private static CompoundTag saved(StructurePiece piece) {
        return piece.createTag(new StructurePieceSerializationContext(null, null, null));
    }

    @Test
    void piecesFromBeforeTheListStayOurs() {
        JsonObject structure = FolkCity.json("/data/vaelith/worldgen/structure/dominion_kingdom.json");
        WearSet wear = WearSet.CODEC.parse(JsonOps.INSTANCE, structure.get("wear")).getOrThrow(false, Constants.LOG::error);
        Prop slabs = wear.rubble().stream().flatMap(List::stream).filter(prop -> prop.dead().stream().anyMatch(part -> part.block().is(VaelithBlocks.TUFF_BRICK_SLAB.get()))).findFirst().orElseThrow();
        CompoundTag heap = saved(new KingdomWearPiece(CityWorld.CENTRE, Rotation.NONE, "residential#0", slabs, "vaelith:twins/vanilla_backport"));
        assertEquals("vaelith:twins/vanilla_backport", new KingdomWearPiece(heap).twins());
        heap.remove("Twins");
        KingdomWearPiece old = new KingdomWearPiece(heap);
        assertEquals("", old.twins());
        CityWorld world = new CityWorld(at -> Blocks.AIR.defaultBlockState()).draw(List.of(old), CityWorld.chunks(List.of(old)));
        slabs.dead().forEach(part -> assertSame(part.block(), world.block(CityWorld.CENTRE.offset(part.pos()))));

        CitySettings city = CityCodecTest.city("dominion");
        KingdomGround ground = new KingdomGround.Draft(new Rect(0, 0, 4, 4)).paint(new Rect(0, 0, 4, 4), Kind.STREET, 0, 0).build();
        KingdomGroundPiece.Style style = new KingdomGroundPiece.Style(city.roads(), city.cavern().ground(), city.layout().bed(), List.of());
        KingdomGroundPiece.Contents nothing = new KingdomGroundPiece.Contents(List.of(), List.of(), List.of(), Optional.empty(), Optional.empty(), Optional.empty());
        CompoundTag street = saved(new KingdomGroundPiece(CityWorld.CENTRE, 0, "residential#0", ground, nothing, style, "vaelith:palette/dominion", "vaelith:twins/vanilla_backport"));
        assertEquals("vaelith:twins/vanilla_backport", new KingdomGroundPiece(street).twins());
        street.remove("Twins");
        assertEquals("", new KingdomGroundPiece(street).twins());
    }

    private static void walk(JsonElement json, String path, int depth, Consumer<String> found) {
        if (json instanceof JsonObject object) {
            object.entrySet().forEach(entry -> {
                String place = depth < 2 ? path + "/" + entry.getKey() : path;
                names(entry.getKey(), place, found);
                walk(entry.getValue(), place, depth + 1, found);
            });
        } else if (json instanceof JsonArray array) {
            array.forEach(value -> walk(value, path, depth, found));
        } else if (json.isJsonPrimitive()) {
            names(json.getAsString(), path, found);
        }
    }

    private static void names(String text, String path, Consumer<String> found) {
        if (tuff.stream().anyMatch(block -> id(block).equals(text))) {
            found.accept(path);
        }
    }

    private static List<Path> files(String end) throws IOException {
        try (Stream<Path> files = Files.walk(RESOURCES)) {
            return files.filter(file -> file.toString().endsWith(end) && !file.startsWith(RESOURCES.resolve("assets"))).toList();
        }
    }

    @Test
    void onlyPiecesThatKnowTwinsUseOurTuff() throws IOException {
        Map<String, Set<String>> places = new TreeMap<>();
        for (Path file : files(".json")) {
            String name = RESOURCES.relativize(file).toString().replace('\\', '/');
            if (!name.contains("/recipes/") && !name.contains("/loot_tables/") && !name.contains("/tags/")) {
                walk(JsonParser.parseString(Files.readString(file)), "", 0, place -> places.computeIfAbsent(name, key -> new TreeSet<>()).add(place));
            }
        }
        String lists = "data/vaelith/worldgen/processor_list/";
        assertEquals(Map.of(
                lists + "twins/vanilla_backport.json", Set.of("/processors/blocks"),
                lists + "palette/dominion_house_brick.json", Set.of("/processors/rules"),
                lists + "palette/dominion_house_tuff.json", Set.of("/processors/rules"),
                "resourcepacks/macaws_roofs/" + lists + "palette/dominion_house_tuff.json", Set.of("/processors/rules"),
                "data/vaelith/worldgen/structure/dominion_kingdom.json", Set.of("/roads/worn", "/wear/litter", "/wear/roadsides", "/wear/rubble", "/wear/sites", "/wear/trees"),
                "data/vaelith/vaelith/kingdom_folk/dominion.json", Set.of("/works/worn")), places);

        List<Path> templates = files(".nbt");
        assertTrue(templates.size() > 40, templates.size() + " templates");
        for (Path file : templates) {
            CompoundTag template = NbtIo.readCompressed(file.toFile());
            template.getList("palette", Tag.TAG_COMPOUND).forEach(state -> names(((CompoundTag) state).getString("Name"), file.toString(), place -> {
                throw new AssertionError("our tuff in " + place);
            }));
        }
    }

    @Test
    void recipesFromPlainTuffStepAside() throws IOException {
        Set<String> crafted = new TreeSet<>();
        for (Path file : files(".json").stream().filter(file -> file.startsWith(RESOURCES.resolve("data/vaelith/recipes"))).toList()) {
            JsonObject recipe = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
            boolean plain = recipe.get("type").getAsString().startsWith("minecraft:crafting") && recipe.toString().contains("\"minecraft:tuff\"");
            if (plain) {
                crafted.add(file.getFileName().toString());
                assertEquals("[{\"type\":\"forge:not\",\"value\":{\"type\":\"forge:mod_loaded\",\"modid\":\"vanillabackport\"}},{\"type\":\"forge:not\",\"value\":{\"type\":\"forge:mod_loaded\",\"modid\":\"quark\"}}]", "" + recipe.get("conditions"), file.toString());
                assertEquals("[{\"condition\":\"fabric:not\",\"value\":{\"condition\":\"fabric:any_mod_loaded\",\"values\":[\"vanillabackport\",\"quark\"]}}]", "" + recipe.get("fabric:load_conditions"), file.toString());
            } else {
                assertFalse(recipe.has("conditions") || recipe.has("fabric:load_conditions"), file + " shouldn't depend on a mod");
            }
        }
        assertEquals(Set.of("polished_tuff.json", "tuff_slab.json"), crafted);
    }

    @Test
    void menderSwapsOnlyRealBlocks() {
        for (String city : List.of("dominion", "celestial")) {
            for (String field : List.of("clean", "worn")) {
                for (boolean from : new boolean[]{true, false}) {
                    JsonObject theme = FolkCity.json("/data/vaelith/vaelith/kingdom_folk/" + city + ".json");
                    assertTrue(FolkTheme.CODEC.parse(JsonOps.INSTANCE, theme).error().isEmpty(), city);
                    JsonObject works = theme.getAsJsonObject("works");
                    if (!works.has(field)) {
                        works.add(field, new JsonObject());
                    }
                    works.getAsJsonObject(field).addProperty(from ? "minecraft:no_such_block" : "minecraft:stone", from ? "minecraft:stone" : "minecraft:no_such_block");
                    String error = FolkTheme.CODEC.parse(JsonOps.INSTANCE, theme).error().orElseThrow(() -> new AssertionError(city + " takes any " + field)).message();
                    assertTrue(error.contains("minecraft:no_such_block"), error);
                }
            }
        }
    }
}
