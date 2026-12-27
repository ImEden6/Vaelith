package com.mervyn.vaelith.worldgen.kingdom;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mervyn.vaelith.folk.ChartMarker;
import com.mojang.serialization.JsonOps;
import net.minecraft.SharedConstants;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.nbt.CollectionTag;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.RegistryDataLoader;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.StructureTags;
import net.minecraft.tags.TagKey;
import net.minecraft.tags.TagManager;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.properties.Property;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.BiConsumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class IdsTest {

    private static final Path DATA = Path.of("src/main/resources/data");
    private static final Pattern ID = Pattern.compile("#?(minecraft|vaelith):[a-z0-9_./-]+");
    private static final Pattern IN_CODE = Pattern.compile("new ResourceLocation\\(\"([a-z0-9_:./-]+)\"\\)|\"(minecraft:[a-z0-9_./-]+)\"");
    // Vanilla Backport's block, only there when that mod is
    private static final String THEIRS = "theirs";

    private static final Set<String> JIGSAW_NAMES = Set.of("name", "target");

    private static final Set<String> KNOWN = new HashSet<>();
    private static final Set<String> TAG_FOLDERS = new HashSet<>();
    private static final Set<String> FOLDERS = new HashSet<>(Set.of("loot_tables", "recipes", "structures",
            "vaelith/commissions", "vaelith/folk_trades", "vaelith/kingdom_engines", "vaelith/kingdom_folk"));

    @BeforeAll
    static void start() throws IllegalAccessException {
        CityWorld.start();
        for (Registry<?> registry : BuiltInRegistries.REGISTRY) {
            KNOWN.add(registry.key().location().toString());
            registry.keySet().forEach(id -> KNOWN.add(id.toString()));
            TAG_FOLDERS.add(TagManager.getTagDir(registry.key()));
        }
        var vanilla = VanillaRegistries.createLookup();
        RegistryDataLoader.WORLDGEN_REGISTRIES.forEach(data -> {
            vanilla.lookup(data.key()).ifPresent(lookup -> lookup.listElementIds().forEach(id -> KNOWN.add(id.location().toString())));
            FOLDERS.add(data.key().location().getPath());
            TAG_FOLDERS.add(TagManager.getTagDir(data.key()));
        });
        for (Class<?> tags : List.of(BlockTags.class, ItemTags.class, BiomeTags.class, EntityTypeTags.class, DamageTypeTags.class, StructureTags.class)) {
            for (Field field : tags.getFields()) {
                if (field.getType() == TagKey.class) {
                    KNOWN.add("#" + ((TagKey<?>) field.get(null)).location());
                }
            }
        }
        Stream.of(LayoutType.values()).forEach(type -> KNOWN.add(type.getSerializedName()));
        Stream.of(CavernSet.RimType.values()).forEach(type -> KNOWN.add(type.getSerializedName()));
        Stream.of(ChartMarker.values()).forEach(marker -> KNOWN.add(marker.getSerializedName()));
        files(".json").stream().map(IdsTest::json).forEach(IdsTest::namePools);
        for (Path file : files("")) {
            String path = inside(file);
            Stream.concat(FOLDERS.stream(), TAG_FOLDERS.stream()).filter(folder -> path.startsWith(folder + "/")).forEach(folder ->
                    KNOWN.add((TAG_FOLDERS.contains(folder) ? "#" : "") + namespace(file) + ":" + path.substring(folder.length() + 1, path.lastIndexOf('.'))));
        }
    }

    private static List<Path> files(String end) {
        try (Stream<Path> found = Files.walk(DATA)) {
            return found.filter(Files::isRegularFile).filter(file -> file.toString().endsWith(end)).toList();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static String namespace(Path file) {
        return DATA.relativize(file).getName(0).toString();
    }

    private static String inside(Path file) {
        Path path = DATA.relativize(file);
        return path.subpath(1, path.getNameCount()).toString().replace('\\', '/');
    }

    private static JsonElement json(Path file) {
        try {
            return JsonParser.parseString(Files.readString(file));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static CompoundTag template(Path file) {
        try {
            return NbtIo.readCompressed(file.toFile());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static boolean known(String id) {
        return KNOWN.contains(id) || KNOWN.contains("#" + id);
    }

    private static void namePools(JsonElement json) {
        if (json instanceof JsonObject object) {
            if (object.get("pools") instanceof JsonObject pools) {
                KNOWN.addAll(pools.keySet());
            }
            object.entrySet().forEach(entry -> namePools(entry.getValue()));
        } else if (json instanceof JsonArray array) {
            array.forEach(IdsTest::namePools);
        }
    }

    private static boolean isBlock(String id) {
        return BuiltInRegistries.BLOCK.containsKey(new ResourceLocation(id));
    }

    private static void ids(JsonElement json, String key, BiConsumer<String, String> found) {
        if (json instanceof JsonObject object) {
            if (object.has("required") && !object.get("required").getAsBoolean()) {
                return;
            }
            object.entrySet().stream().filter(entry -> !entry.getKey().equals(THEIRS)).forEach(entry -> {
                if (ID.matcher(entry.getKey()).matches()) {
                    found.accept(key, entry.getKey());
                }
                ids(entry.getValue(), entry.getKey(), found);
            });
        } else if (json instanceof JsonArray array) {
            array.forEach(value -> ids(value, key, found));
        } else if (json.isJsonPrimitive() && ID.matcher(json.getAsString()).matches()) {
            found.accept(key, json.getAsString());
        }
    }

    private static void compounds(Tag tag, BiConsumer<String, CompoundTag> found, String key) {
        if (tag instanceof CompoundTag compound) {
            found.accept(key, compound);
            compound.getAllKeys().forEach(name -> compounds(compound.get(name), found, name));
        } else if (tag instanceof CollectionTag<?> list) {
            list.forEach(value -> compounds(value, found, key));
        }
    }

    @Test
    void everyFolderIsOneTheGameReads() {
        Set<String> strange = files("").stream().map(IdsTest::inside)
                .filter(path -> Stream.concat(FOLDERS.stream(), TAG_FOLDERS.stream()).noneMatch(folder -> path.startsWith(folder + "/")))
                .collect(Collectors.toCollection(TreeSet::new));
        assertEquals(Set.of(), strange);
        for (String folder : List.of("structures", "loot_tables", "recipes", "tags/blocks", "tags/items", "tags/entity_types", "tags/damage_type", "tags/worldgen/biome", "tags/worldgen/structure")) {
            assertTrue(files("").stream().anyMatch(file -> namespace(file).equals("vaelith") && inside(file).startsWith(folder + "/")), "nothing in " + folder);
        }
    }

    @Test
    void everyIdInTheDataExists() {
        TreeSet<String> missing = new TreeSet<>();
        int[] seen = new int[1];
        for (Path file : files(".json")) {
            ids(json(file), "", (key, id) -> {
                seen[0]++;
                if (!known(id) || key.equals("Name") && !isBlock(id)) {
                    missing.add(id + " as " + key + " in " + DATA.relativize(file));
                }
            });
        }
        assertEquals(new TreeSet<String>(), missing);
        assertTrue(seen[0] > 20000, seen[0] + " ids");
    }

    @Test
    void everyIdInTheTemplatesExists() {
        TreeSet<String> missing = new TreeSet<>();
        int[] seen = new int[1];
        for (Path file : files(".nbt")) {
            CompoundTag template = template(file);
            if (template.getInt("DataVersion") != SharedConstants.getCurrentVersion().getDataVersion().getVersion()) {
                missing.add(DATA.relativize(file) + " is version " + template.getInt("DataVersion"));
            }
            for (Tag state : template.getList("palette", Tag.TAG_COMPOUND)) {
                seen[0]++;
                String block = ((CompoundTag) state).getString("Name");
                if (!isBlock(block)) {
                    missing.add(block + " in the palette of " + DATA.relativize(file));
                }
            }
            compounds(template, (key, tag) -> tag.getAllKeys().stream().filter(name -> !JIGSAW_NAMES.contains(name) && tag.get(name) instanceof StringTag).map(tag::getString)
                    .filter(value -> ID.matcher(value).matches() && !known(value))
                    .forEach(value -> missing.add(value + " under " + key + " in " + DATA.relativize(file))), "");
        }
        assertEquals(new TreeSet<String>(), missing);
        assertTrue(seen[0] > 1000, seen[0] + " blocks");
    }

    @Test
    void everyBlockStateIsReal() {
        TreeSet<String> wrong = new TreeSet<>();
        int[] seen = new int[1];
        BiConsumer<Path, CompoundTag> check = (file, tag) -> {
            if (tag.contains("Name", Tag.TAG_STRING) && tag.contains("Properties", Tag.TAG_COMPOUND) && isBlock(tag.getString("Name"))) {
                Block block = BuiltInRegistries.BLOCK.get(new ResourceLocation(tag.getString("Name")));
                CompoundTag properties = tag.getCompound("Properties");
                for (String name : properties.getAllKeys()) {
                    seen[0]++;
                    Property<?> property = block.getStateDefinition().getProperty(name);
                    if (property == null || property.getValue(properties.getString(name)).isEmpty()) {
                        wrong.add(tag.getString("Name") + " " + name + "=" + properties.get(name) + " in " + DATA.relativize(file));
                    }
                }
            }
        };
        files(".json").forEach(file -> compounds(JsonOps.INSTANCE.convertTo(NbtOps.INSTANCE, json(file)), (key, tag) -> check.accept(file, tag), ""));
        files(".nbt").forEach(file -> compounds(template(file), (key, tag) -> check.accept(file, tag), ""));
        assertEquals(new TreeSet<String>(), wrong);
        assertTrue(seen[0] > 10000, seen[0] + " properties");
    }

    @Test
    void itemsInTheTemplatesAreWritten1201sWay() {
        TreeSet<String> wrong = new TreeSet<>();
        int[] items = new int[1];
        for (Path file : files(".nbt")) {
            compounds(template(file), (key, tag) -> {
                boolean item = tag.contains("id", Tag.TAG_STRING) && !key.equals("nbt") && BuiltInRegistries.ITEM.containsKey(new ResourceLocation(tag.getString("id")));
                if (item) {
                    items[0]++;
                }
                if (item && tag.getByte("Count") < 1 || tag.contains("components") || tag.contains("count")) {
                    wrong.add(key + " " + tag + " in " + DATA.relativize(file));
                }
            }, "");
        }
        assertEquals(new TreeSet<String>(), wrong);
        assertTrue(items[0] > 0, "no items in any template");
    }

    @Test
    void everyIdInTheCodeExists() throws IOException {
        TreeSet<String> missing = new TreeSet<>();
        for (String project : List.of("../common", "../forge", "../fabric")) {
            try (Stream<Path> files = Files.walk(Path.of(project, "src/main/java"))) {
                for (Path file : files.filter(path -> path.toString().endsWith(".java")).toList()) {
                    Matcher ids = IN_CODE.matcher(Files.readString(file));
                    while (ids.find()) {
                        String id = new ResourceLocation(ids.group(1) != null ? ids.group(1) : ids.group(2)).toString();
                        if (!known(id)) {
                            missing.add(id + " in " + file.getFileName());
                        }
                    }
                }
            }
        }
        assertEquals(new TreeSet<String>(), missing);
    }

    @Test
    void optionalFieldsAreTheStrictOnes() throws IOException {
        try (Stream<Path> files = Files.walk(Path.of("src/main/java"))) {
            assertEquals(List.of(), files.filter(path -> path.toString().endsWith(".java")).filter(path -> {
                try {
                    return Files.readString(path).contains("optionalFieldOf");
                } catch (IOException e) {
                    throw new UncheckedIOException(e);
                }
            }).map(path -> path.getFileName().toString()).toList());
        }
    }
}
