package com.mervyn.vaelith.gametest;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mervyn.vaelith.Constants;
import com.mervyn.vaelith.RoofPack;
import com.mervyn.vaelith.folk.FolkTrades;
import com.mervyn.vaelith.platform.Services;
import com.mervyn.vaelith.registry.VaelithBlocks;
import com.mervyn.vaelith.registry.VaelithEntities;
import com.mervyn.vaelith.worldgen.kingdom.KingdomBuildingPiece;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestGenerator;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.level.NaturalSpawner;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorType;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static com.mervyn.vaelith.gametest.GameTestKit.FLOOR;
import static com.mervyn.vaelith.gametest.GameTestKit.test;

public class CompatGameTests {

    private static final Set<String> OURS = Set.of(ResourceLocation.DEFAULT_NAMESPACE, Constants.MOD_ID);
    private static final Map<String, Set<String>> STATES = Map.ofEntries(
            Map.entry("supplementaries:candle_holder", Set.of("candles", "lit", "face", "facing", "waterlogged")),
            Map.entry("supplementaries:candle_holder_white", Set.of("candles", "lit", "face", "facing", "waterlogged")),
            Map.entry("supplementaries:globe", Set.of("facing", "waterlogged")),
            Map.entry("supplementaries:globe_sepia", Set.of("facing", "waterlogged")),
            Map.entry("supplementaries:flax_block", Set.of("facing")),
            Map.entry("create:clipboard", Set.of("face", "facing", "written", "waterlogged")),
            Map.entry("create:bound_cardboard_block", Set.of("axis")),
            Map.entry("mcwfurnitures:spruce_chair", Set.of("facing")),
            Map.entry("mcwfurnitures:spruce_striped_chair", Set.of("facing")),
            Map.entry("mcwfurnitures:spruce_table", Set.of("north", "east", "south", "west")),
            Map.entry("mcwfurnitures:spruce_end_table", Set.of("north", "east", "south", "west")),
            Map.entry("mcwlights:golden_candle_holder", Set.of("lit")),
            Map.entry("mcwlights:golden_low_candle_holder", Set.of("lit")),
            Map.entry("mcwlights:iron_candle_holder", Set.of("lit")),
            Map.entry("mcwlights:iron_low_candle_holder", Set.of("lit")));
    private static final List<String> SHINGLED = List.of("dominion_house_timber", "dominion_house_tuff", "dominion_house_black");
    private static final Set<String> UNDERGROUND_DENIED = Set.of("patch_wild_potatoes", "patch_wild_rice", "patch_wild_tomatoes");
    private static final List<String> OUR_TUFF = List.of("polished_tuff", "tuff_slab", "tuff_bricks", "tuff_brick_stairs", "tuff_brick_slab", "tuff_brick_wall");
    private static final BlockPos SEAT = new BlockPos(3, 2, 3);
    private static final int OVERHEAD = 40;
    private static final int ROOM = 20;
    private static final String ROOF_PACK = Services.PLATFORM.getPlatformName().equals("Fabric") ? Constants.MOD_ID + ":" + RoofPack.NAME : "mod/" + Constants.MOD_ID + ":resourcepacks/" + RoofPack.NAME;

    @GameTestGenerator
    public static Collection<TestFunction> tests() {
        List<TestFunction> tests = new ArrayList<>();
        tests.add(test("compat_ids_exist", FLOOR, 20, CompatGameTests::idsExist));
        tests.add(test("compat_states_exist", FLOOR, 20, CompatGameTests::statesExist));
        tests.add(test("compat_recipes_are_ours_alone", FLOOR, 20, CompatGameTests::ownRecipes));
        tests.add(test("compat_tuff_blocks_can_be_made", FLOOR, 20, CompatGameTests::tuffFromTuff));
        for (String city : GameTestKit.PALETTES) {
            String name = "vaelith.compat_nothing_spawns_in_" + city + "_restored";
            tests.add(new TestFunction(name, name, FLOOR, 400, 0, true, helper -> darkRoom(helper, city)));
        }
        for (String mod : List.of("farmersdelight", "croptopia")) {
            if (Services.PLATFORM.isModLoaded(mod)) {
                tests.add(test("compat_trades_" + mod, FLOOR, 20, helper -> trades(helper, mod)));
            }
        }
        if (Services.PLATFORM.isModLoaded("farmersdelight")) {
            tests.add(test("compat_no_wild_crops_underground", FLOOR, 20, CompatGameTests::wildCrops));
        }
        if (Services.PLATFORM.isModLoaded("create")) {
            tests.add(test("compat_folk_stay_off_seats", FLOOR, 100, CompatGameTests::seats));
        }
        if (Services.PLATFORM.isModLoaded(RoofPack.MOD)) {
            tests.add(test("compat_roof_pack_is_offered", FLOOR, 20, CompatGameTests::roofPackOffered));
            for (String palette : SHINGLED) {
                for (Rotation rotation : Rotation.values()) {
                    tests.add(test("compat_roof_" + palette + "_" + rotation.getSerializedName(), FLOOR, 20, helper -> roof(helper, palette, rotation)));
                }
            }
        }
        return tests;
    }

    private static void idsExist(GameTestHelper helper) {
        Map<String, Registry<?>> kinds = Map.of("tags/blocks", BuiltInRegistries.BLOCK, "tags/items", BuiltInRegistries.ITEM, "tags/entity_types", BuiltInRegistries.ENTITY_TYPE, "vaelith/folk_trades", BuiltInRegistries.ITEM);
        Set<String> found = new TreeSet<>();
        Set<String> missing = new TreeSet<>();
        kinds.forEach((folder, registry) -> named(helper, folder).stream().filter(id -> !OURS.contains(id.getNamespace()) && Services.PLATFORM.isModLoaded(id.getNamespace()))
                .forEach(id -> (registry.containsKey(id) ? found : missing).add(id.toString())));
        Map<String, Long> perMod = found.stream().collect(Collectors.groupingBy(id -> id.substring(0, id.indexOf(':')), Collectors.counting()));
        Constants.LOG.info("COMPAT ids found {} missing {}", perMod, missing);
        helper.assertTrue(missing.isEmpty(), "nobody has " + missing);
        helper.succeed();
    }

    private static void statesExist(GameTestHelper helper) {
        STATES.forEach((name, wanted) -> {
            ResourceLocation id = new ResourceLocation(name);
            if (Services.PLATFORM.isModLoaded(id.getNamespace())) {
                Set<String> has = BuiltInRegistries.BLOCK.get(id).getStateDefinition().getProperties().stream().map(Property::getName).collect(Collectors.toSet());
                helper.assertTrue(has.containsAll(wanted), name + " has " + has + ", wanted " + wanted);
            }
        });
        helper.succeed();
    }

    private static Set<ResourceLocation> named(GameTestHelper helper, String folder) {
        ResourceManager files = helper.getLevel().getServer().getResourceManager();
        Set<ResourceLocation> ids = new TreeSet<>();
        files.listResources(folder, file -> file.getNamespace().equals(Constants.MOD_ID) && file.getPath().endsWith(".json")).forEach((file, resource) -> {
            try (BufferedReader in = resource.openAsReader()) {
                collect(JsonParser.parseReader(in), folder.startsWith("tags"), ids);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        });
        return ids;
    }

    private static void collect(JsonElement json, boolean inTag, Set<ResourceLocation> ids) {
        if (json instanceof JsonObject object) {
            object.asMap().forEach((key, value) -> {
                if (key.equals("id")) {
                    add(value.getAsString(), ids);
                } else {
                    collect(value, inTag, ids);
                }
            });
        } else if (json instanceof JsonArray array) {
            array.forEach(entry -> {
                if (entry.isJsonPrimitive() && inTag) {
                    add(entry.getAsString(), ids);
                } else {
                    collect(entry, inTag, ids);
                }
            });
        }
    }

    private static void add(String id, Set<ResourceLocation> ids) {
        if (!id.startsWith("#")) {
            ids.add(new ResourceLocation(id));
        }
    }

    private static void ownRecipes(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        CraftingMenu menu = new CraftingMenu(0, GameTestKit.survivor(helper).getInventory());
        List<CraftingRecipe> ours = level.getRecipeManager().getAllRecipesFor(RecipeType.CRAFTING).stream().filter(recipe -> recipe.getId().getNamespace().equals(Constants.MOD_ID)).toList();
        helper.assertTrue(ours.size() >= 10, "only " + ours.size() + " crafting recipes");
        for (CraftingRecipe recipe : ours) {
            int width = recipe instanceof ShapedRecipe shaped ? shaped.getWidth() : 3;
            List<Ingredient> wanted = recipe.getIngredients();
            int choices = wanted.stream().mapToInt(ingredient -> ingredient.getItems().length).max().orElseThrow();
            for (int choice = 0; choice < choices; choice++) {
                TransientCraftingContainer table = new TransientCraftingContainer(menu, 3, 3);
                for (int i = 0; i < wanted.size(); i++) {
                    ItemStack[] items = wanted.get(i).getItems();
                    if (items.length > 0) {
                        table.setItem(i / width * 3 + i % width, items[choice % items.length].copyWithCount(1));
                    }
                }
                List<ResourceLocation> matches = level.getRecipeManager().getRecipesFor(RecipeType.CRAFTING, table, level).stream().map(CraftingRecipe::getId).toList();
                helper.assertTrue(matches.equals(List.of(recipe.getId())), recipe.getId() + " shares its place on the table, " + matches);
            }
        }
        helper.succeed();
    }

    private static void tuffFromTuff(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        List<Recipe<?>> ours = Stream.concat(level.getRecipeManager().getAllRecipesFor(RecipeType.CRAFTING).stream(), level.getRecipeManager().getAllRecipesFor(RecipeType.STONECUTTING).stream())
                .filter(recipe -> recipe.getId().getNamespace().equals(Constants.MOD_ID)).collect(Collectors.toList());
        Set<Item> made = new HashSet<>(Set.of(Items.TUFF));
        int before;
        do {
            before = made.size();
            ours.stream().filter(recipe -> recipe.getIngredients().stream().allMatch(ingredient -> ingredient.isEmpty() || made.stream().anyMatch(item -> ingredient.test(new ItemStack(item)))))
                    .forEach(recipe -> made.add(recipe.getResultItem(level.registryAccess()).getItem()));
        } while (made.size() > before);
        for (String name : OUR_TUFF) {
            helper.assertTrue(made.contains(BuiltInRegistries.ITEM.get(new ResourceLocation(Constants.MOD_ID, name))), "tuff doesn't lead to " + name + ", only to " + made);
        }
        helper.succeed();
    }

    private static void trades(GameTestHelper helper, String mod) {
        long offers = FolkTrades.INSTANCE.get("dominion", "provisioner", helper.getLevel().registryAccess()).stream()
                .filter(offer -> Stream.of(offer.getBaseCostA(), offer.getResult()).anyMatch(stack -> BuiltInRegistries.ITEM.getKey(stack.getItem()).getNamespace().equals(mod))).count();
        helper.assertTrue(offers == 2, offers + " trades with food from " + mod);
        helper.succeed();
    }

    private static void wildCrops(GameTestHelper helper) {
        Registry<Biome> biomes = helper.getLevel().registryAccess().registryOrThrow(Registries.BIOME);
        List<Biome> ours = biomes.stream().filter(biome -> biomes.getKey(biome).getNamespace().equals(Constants.MOD_ID)).toList();
        helper.assertTrue(ours.size() == 4, ours.size() + " biomes");
        for (Biome biome : ours) {
            List<Holder<PlacedFeature>> features = biome.getGenerationSettings().features().stream().flatMap(HolderSet::stream).toList();
            List<String> crops = features.stream().flatMap(feature -> feature.unwrapKey().stream()).map(ResourceKey::location)
                    .filter(id -> id.getNamespace().equals("farmersdelight")).map(ResourceLocation::getPath).toList();
            Constants.LOG.info("COMPAT {} grows {}, without a name {}", biomes.getKey(biome), crops,
                    features.stream().filter(feature -> feature.unwrapKey().isEmpty()).map(feature -> feature.value().feature().value().feature().getClass().getName()).toList());
            helper.assertTrue(crops.stream().noneMatch(UNDERGROUND_DENIED::contains), biomes.getKey(biome) + " grows " + crops);
        }
        helper.succeed();
    }

    private static void darkRoom(GameTestHelper helper, String city) {
        ServerLevel level = helper.getLevel();
        BlockPos corner = helper.absolutePos(new BlockPos(0, 1, 0));
        BoundingBox room = BoundingBox.fromCorners(corner, corner.offset(ROOM, 5, ROOM));
        BoundingBox inside = room.inflatedBy(-1);
        BlockPos.betweenClosedStream(room).forEach(pos -> level.setBlock(pos, inside.isInside(pos) ? Blocks.AIR.defaultBlockState() : Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS));
        BlockPos middle = corner.offset(ROOM / 2, 1, ROOM / 2);
        ServerPlayer player = GameTestKit.mockPlayer(helper);
        player.moveTo(middle.getX() + ROOM * 2, middle.getY(), middle.getZ());
        helper.startSequence().thenWaitUntil(() -> helper.assertTrue(level.getRawBrightness(middle, 0) == 0, "still light in there"))
                .thenExecute(() -> {
                    Map<EntityType<?>, Integer> dead = spawns(level, room, middle, city + "_kingdom");
                    Map<EntityType<?>, Integer> restored = spawns(level, room, middle, city + "_kingdom_restored");
                    fillBiome(level, room, Biomes.PLAINS.location());
                    level.getServer().getPlayerList().remove(player);
                    BlockPos.betweenClosedStream(room).forEach(pos -> level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS));
                    Constants.LOG.info("COMPAT {} spawns {} dead and {} restored", city, dead, restored);
                    helper.assertFalse(dead.isEmpty(), "nothing spawns in the dead city either");
                    helper.assertTrue(restored.isEmpty(), "the restored city spawns " + restored);
                }).thenSucceed();
    }

    private static Map<EntityType<?>, Integer> spawns(ServerLevel level, BoundingBox room, BlockPos middle, String biome) {
        fillBiome(level, room, new ResourceLocation(Constants.MOD_ID, biome));
        Map<EntityType<?>, Integer> spawned = new HashMap<>();
        for (int i = 0; i < 500; i++) {
            NaturalSpawner.spawnCategoryForPosition(MobCategory.MONSTER, level, level.getChunk(middle), middle, (type, pos, chunk) -> true, (mob, chunk) -> {
                spawned.merge(mob.getType(), 1, Integer::sum);
                mob.discard();
            });
        }
        return spawned;
    }

    private static void fillBiome(ServerLevel level, BoundingBox box, ResourceLocation biome) {
        level.getServer().getCommands().performPrefixedCommand(level.getServer().createCommandSourceStack().withLevel(level),
                String.format("fillbiome %d %d %d %d %d %d %s", box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ(), biome));
    }

    private static void seats(GameTestHelper helper) {
        List<EntityType<?>> kinds = List.of(EntityType.VILLAGER, VaelithEntities.KINGDOM_FOLK.get());
        List<Entity> landed = new ArrayList<>();
        for (int i = 0; i < kinds.size(); i++) {
            BlockPos seat = SEAT.east(i * 3);
            helper.setBlock(seat, BuiltInRegistries.BLOCK.get(new ResourceLocation("create", "white_seat")));
            landed.add(helper.spawn(kinds.get(i), seat.above(2)));
        }
        helper.startSequence().thenWaitUntil(() -> landed.forEach(one -> helper.assertTrue(one.onGround() || one.isPassenger(), one + " hasn't landed")))
                .thenExecuteAfter(5, () -> {
                    helper.assertTrue(landed.get(0).isPassenger(), "the seat doesn't catch a villager either");
                    helper.assertFalse(landed.get(1).isPassenger(), "folk get caught by a seat");
                }).thenSucceed();
    }

    private static void roofPackOffered(GameTestHelper helper) {
        PackRepository packs = helper.getLevel().getServer().getPackRepository();
        helper.assertTrue(packs.isAvailable(ROOF_PACK), ROOF_PACK + " isn't one of " + packs.getAvailableIds());
        helper.succeed();
    }

    private static void roof(GameTestHelper helper, String palette, Rotation rotation) {
        Map<BlockPos, BlockState> drawn = home(helper, List.of(), rotation);
        Map<BlockPos, BlockState> shingled = home(helper, shingles(helper, palette), rotation);
        List<BlockPos> stairs = drawn.keySet().stream().filter(pos -> drawn.get(pos).is(VaelithBlocks.PLACEHOLDER_ROOF_STAIRS.get())).toList();
        helper.assertTrue(!stairs.isEmpty(), "no roof on the house");
        for (BlockPos pos : stairs) {
            BlockState was = drawn.get(pos);
            BlockState now = shingled.get(pos);
            helper.assertTrue(BuiltInRegistries.BLOCK.getKey(now.getBlock()).getNamespace().equals(RoofPack.MOD), was + " became " + now);
            for (Property<?> property : List.of(StairBlock.FACING, StairBlock.HALF, StairBlock.SHAPE)) {
                helper.assertTrue(now.hasProperty(property) && now.getValue(property) == was.getValue(property), was + " became " + now);
            }
        }
        helper.succeed();
    }

    private static List<StructureProcessor> shingles(GameTestHelper helper, String palette) {
        ServerLevel level = helper.getLevel();
        ResourceLocation file = new ResourceLocation(Constants.MOD_ID, "worldgen/processor_list/palette/" + palette + ".json");
        try (PackResources pack = level.getServer().getPackRepository().getPack(ROOF_PACK).open();
             Reader in = new InputStreamReader(pack.getResource(PackType.SERVER_DATA, file).get(), StandardCharsets.UTF_8)) {
            return StructureProcessorType.DIRECT_CODEC.parse(RegistryOps.create(JsonOps.INSTANCE, level.registryAccess()), JsonParser.parseReader(in)).getOrThrow(false, Constants.LOG::error).list();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static Map<BlockPos, BlockState> home(GameTestHelper helper, List<StructureProcessor> palette, Rotation rotation) {
        ServerLevel level = helper.getLevel();
        BlockPos corner = helper.absolutePos(BlockPos.ZERO).above(OVERHEAD);
        ResourceLocation template = new ResourceLocation(Constants.MOD_ID, "kingdom/home_gabled");
        StructurePlaceSettings settings = new StructurePlaceSettings().setRotation(rotation);
        palette.forEach(settings::addProcessor);
        BlockPos anchor = KingdomBuildingPiece.anchor(level.getStructureManager(), template, rotation, corner.getX(), corner.getY(), corner.getZ());
        StructureTemplate house = level.getStructureManager().getOrCreate(template);
        house.placeInWorld(level, anchor, anchor, settings, level.getRandom(), Block.UPDATE_ALL);
        BoundingBox box = house.getBoundingBox(settings, anchor);
        Map<BlockPos, BlockState> states = BlockPos.betweenClosedStream(box).map(BlockPos::immutable).collect(Collectors.toMap(pos -> pos, level::getBlockState));
        states.keySet().forEach(pos -> level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE));
        return states;
    }
}
