package com.mervyn.vaelith.gametest;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mervyn.vaelith.Constants;
import com.mervyn.vaelith.block.BrazierBlock;
import com.mervyn.vaelith.block.OathAltarBlock;
import com.mervyn.vaelith.block.VaultSealBlock;
import com.mervyn.vaelith.entity.BronzeSentinel;
import com.mervyn.vaelith.entity.KingdomFolk;
import com.mervyn.vaelith.platform.Services;
import com.mervyn.vaelith.registry.VaelithBlocks;
import com.mervyn.vaelith.registry.VaelithEntities;
import com.mervyn.vaelith.registry.VaelithItems;
import com.mervyn.vaelith.revival.KingdomRevival;
import com.mervyn.vaelith.revival.KingdomRevivalData;
import com.mervyn.vaelith.revival.KingdomRevivalData.KingdomRecord;
import com.mervyn.vaelith.revival.KingdomRevivalData.QuarterState;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestGenerator;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.tags.TagKey;
import net.minecraft.tags.TagManager;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.IronBarsBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.LecternBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.pools.StructurePoolElement;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;

import java.io.IOException;
import java.io.InputStream;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.UUID;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;

import static com.mervyn.vaelith.gametest.GameTestKit.FLOOR;
import static com.mervyn.vaelith.gametest.GameTestKit.PALETTES;
import static com.mervyn.vaelith.gametest.GameTestKit.hit;
import static com.mervyn.vaelith.gametest.GameTestKit.test;

public class SilentGameTests {

    private static final List<String> CATACOMB = GameTestKit.TEMPLATES.stream().filter(template -> template.startsWith("catacomb/")).toList();
    private static final List<String> RUINS = Stream.concat(CATACOMB.stream(),
            Stream.of("crypt/tier1_burial_chamber", "outpost/tier1_subterranean_outpost", "shrine/tier1_shrine", "vault/tier1_sealed_vault")).toList();
    private static final Set<String> NO_LOOT = Set.of("seal_grate", "ward_flame");
    private static final int ROLLS = 2000;
    private static final BlockPos SPOT = new BlockPos(3, 2, 3);

    @GameTestGenerator
    public static Collection<TestFunction> tests() {
        List<TestFunction> tests = new ArrayList<>();
        tests.add(test("every_loot_table_loads", FLOOR, 20, SilentGameTests::lootTablesLoad));
        tests.add(test("treasure_enchantments_turn_up", FLOOR, 20, SilentGameTests::treasureEnchantments));
        tests.add(test("every_block_drops_something", FLOOR, 20, SilentGameTests::blocksDrop));
        tests.add(test("every_recipe_loads", FLOOR, 20, SilentGameTests::recipesLoad));
        tests.add(test("every_tag_loads", FLOOR, 20, SilentGameTests::tagsLoad));
        tests.add(test("every_template_loads_whole", FLOOR, 20, SilentGameTests::templatesLoad));
        tests.add(test("templates_keep_their_items", FLOOR, 20, SilentGameTests::templatesKeepItems));
        tests.add(test("world_ticks_reach_us_once", FLOOR, 60, SilentGameTests::ticksOnce));
        tests.add(test("one_click_on_a_brazier", FLOOR, 20, SilentGameTests::clickBrazier));
        tests.add(test("one_click_on_an_altar", FLOOR, 20, SilentGameTests::clickAltar));
        tests.add(test("one_click_on_a_vault_seal", FLOOR, 20, SilentGameTests::clickSeal));
        tests.add(test("one_click_on_a_tablet", FLOOR, 20, SilentGameTests::clickTablet));
        tests.add(test("sentinel_cant_hit_through_bars", FLOOR, 100, helper -> sentinelSwings(helper, 0.6, true, false)));
        tests.add(test("sentinel_hits_what_is_close", FLOOR, 100, helper -> sentinelSwings(helper, 0.6, false, true)));
        tests.add(test("sentinel_cant_reach_far", FLOOR, 100, helper -> sentinelSwings(helper, 1.2, false, false)));
        tests.add(test("cactus_scares_folk", FLOOR, 200, helper -> folkRun(helper, helper.getLevel().damageSources().cactus())));
        tests.add(test("magic_scares_folk", FLOOR, 200, helper -> folkRun(helper, helper.getLevel().damageSources().magic())));
        tests.add(test("eyes_are_as_high_as_on_1_21", FLOOR, 20, SilentGameTests::eyes));
        for (String palette : PALETTES) {
            tests.add(test("catacomb_uses_its_own_pools_" + palette, FLOOR, 20, helper -> catacomb(helper, palette)));
            for (String template : RUINS) {
                tests.add(test("ruin_stays_dry_" + palette + "_" + template.replace('/', '_'), Constants.MOD_ID + ":" + template, 20, helper -> staysDry(helper, template, palette)));
            }
        }
        return tests;
    }

    private static Map<ResourceLocation, Resource> files(ServerLevel level, String folder) {
        Map<ResourceLocation, Resource> files = new TreeMap<>();
        level.getServer().getResourceManager().listResources(folder, id -> id.getNamespace().equals(Constants.MOD_ID)).forEach((id, file) ->
                files.put(id.withPath(path -> path.substring(folder.length() + 1, path.lastIndexOf('.'))), file));
        return files;
    }

    private static JsonObject json(Resource file) {
        try (Reader in = file.openAsReader()) {
            return JsonParser.parseReader(in).getAsJsonObject();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static CompoundTag nbt(Resource file) {
        try (InputStream in = file.open()) {
            return NbtIo.readCompressed(in);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static LootParams chest(GameTestHelper helper) {
        return new LootParams.Builder(helper.getLevel()).withParameter(LootContextParams.ORIGIN, helper.absoluteVec(Vec3.ZERO)).create(LootContextParamSets.CHEST);
    }

    private static void lootTablesLoad(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Set<ResourceLocation> written = files(level, "loot_tables").keySet();
        List<ResourceLocation> bad = new ArrayList<>();
        for (ResourceLocation id : written) {
            LootTable table = level.getServer().getLootData().getLootTable(id);
            boolean rolled = !id.getPath().startsWith("chests/") && !id.getPath().startsWith("books/");
            for (int i = 0; i < ROLLS && !rolled; i++) {
                rolled = !table.getRandomItems(chest(helper), i).isEmpty();
            }
            if (table == LootTable.EMPTY || !rolled) {
                bad.add(id);
            }
        }
        helper.assertTrue(bad.isEmpty(), "empty: " + bad);
        helper.assertTrue(written.size() > 100, "only " + written.size() + " tables");
        helper.succeed();
    }

    private static void treasureEnchantments(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        List<ResourceLocation> enchanted = files(level, "loot_tables").entrySet().stream()
                .filter(entry -> json(entry.getValue()).toString().contains("enchant_with_levels")).map(Map.Entry::getKey).toList();
        helper.assertTrue(enchanted.size() == 3, "enchanted loot is in " + enchanted);
        for (ResourceLocation id : enchanted) {
            Set<Enchantment> seen = new HashSet<>();
            for (int i = 0; i < ROLLS; i++) {
                level.getServer().getLootData().getLootTable(id).getRandomItems(chest(helper), i).forEach(stack -> seen.addAll(EnchantmentHelper.getEnchantments(stack).keySet()));
            }
            helper.assertTrue(seen.contains(Enchantments.MENDING), id + " never gives Mending, only " + seen.stream().map(BuiltInRegistries.ENCHANTMENT::getKey).toList());
        }
        helper.succeed();
    }

    private static void blocksDrop(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ItemStack pick = new ItemStack(Items.NETHERITE_PICKAXE);
        pick.enchant(Enchantments.SILK_TOUCH, 1);
        Set<String> none = new TreeSet<>();
        for (Block block : BuiltInRegistries.BLOCK) {
            ResourceLocation id = BuiltInRegistries.BLOCK.getKey(block);
            if (id.getNamespace().equals(Constants.MOD_ID) && !id.getPath().startsWith("placeholder_")
                    && Block.getDrops(block.defaultBlockState(), level, helper.absolutePos(SPOT), null, null, pick).isEmpty()) {
                none.add(id.getPath());
            }
        }
        helper.assertTrue(none.equals(NO_LOOT), "nothing drops from " + none);
        helper.succeed();
    }

    private static void recipesLoad(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Map<ResourceLocation, Resource> written = files(level, "recipes");
        List<String> bad = new ArrayList<>();
        Set<String> conditional = new HashSet<>();
        written.forEach((id, file) -> {
            var recipe = level.getRecipeManager().byKey(id);
            JsonObject wrote = json(file);
            Set<String> others = stepsAsideFor(helper, id, wrote);
            if (!others.isEmpty()) {
                conditional.add(id.getPath());
            }
            if (others.stream().anyMatch(Services.PLATFORM::isModLoaded)) {
                if (recipe.isPresent()) {
                    bad.add(id + " didn't step aside");
                }
                return;
            }
            JsonElement result = wrote.get("result");
            String wanted = result instanceof JsonObject object ? object.get("item").getAsString() : result == null ? null : result.getAsString();
            if (recipe.isEmpty()) {
                bad.add(id + " isn't loaded");
            } else if (wanted != null && !BuiltInRegistries.ITEM.getKey(recipe.get().getResultItem(level.registryAccess()).getItem()).toString().equals(wanted)) {
                bad.add(id + " makes " + recipe.get().getResultItem(level.registryAccess()));
            }
        });
        helper.assertTrue(bad.isEmpty(), bad.toString());
        helper.assertTrue(written.size() == 27, written.size() + " recipes");
        helper.assertTrue(conditional.equals(Set.of("polished_tuff", "tuff_slab")), conditional + " depend on another mod");
        helper.succeed();
    }

    private static Set<String> stepsAsideFor(GameTestHelper helper, ResourceLocation id, JsonObject recipe) {
        Set<String> forge = new HashSet<>();
        Set<String> fabric = new HashSet<>();
        if (recipe.has("conditions")) {
            recipe.getAsJsonArray("conditions").forEach(not -> forge.add(not.getAsJsonObject().getAsJsonObject("value").get("modid").getAsString()));
        }
        if (recipe.has("fabric:load_conditions")) {
            recipe.getAsJsonArray("fabric:load_conditions").forEach(not -> not.getAsJsonObject().getAsJsonObject("value").getAsJsonArray("values").forEach(mod -> fabric.add(mod.getAsString())));
        }
        helper.assertTrue(forge.equals(fabric), id + " steps aside for " + forge + " on Forge and " + fabric + " on Fabric");
        return forge;
    }

    private static void tagsLoad(GameTestHelper helper) {
        int[] seen = new int[1];
        List<String> bad = new ArrayList<>();
        helper.getLevel().registryAccess().registries().forEach(entry -> tagsLoad(helper, entry.value(), seen, bad));
        helper.assertTrue(bad.isEmpty(), bad.toString());
        int written = files(helper.getLevel(), "tags").size();
        helper.assertTrue(seen[0] == written, seen[0] + " tags belong to a registry, " + written + " are written");
        helper.succeed();
    }

    private static <T> void tagsLoad(GameTestHelper helper, Registry<T> registry, int[] seen, List<String> bad) {
        files(helper.getLevel(), TagManager.getTagDir(registry.key())).forEach((id, file) -> {
            seen[0]++;
            Set<Holder<T>> inside = new HashSet<>();
            registry.getTag(TagKey.create(registry.key(), id)).ifPresent(tag -> tag.forEach(inside::add));
            JsonArray values = json(file).getAsJsonArray("values");
            for (JsonElement value : values) {
                boolean optional = value instanceof JsonObject object && object.has("required") && !object.get("required").getAsBoolean();
                String name = value instanceof JsonObject object ? object.get("id").getAsString() : value.getAsString();
                if (!optional && !name.startsWith("#") && inside.stream().noneMatch(holder -> holder.is(new ResourceLocation(name)))) {
                    bad.add(id + " has no " + name);
                } else if (!optional && name.startsWith("#") && registry.getTag(TagKey.create(registry.key(), new ResourceLocation(name.substring(1)))).stream().noneMatch(tag -> tag.size() > 0)) {
                    bad.add(id + " has an empty " + name);
                }
            }
        });
    }

    private static void templatesLoad(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Map<ResourceLocation, Resource> files = files(level, "structures");
        List<String> bad = new ArrayList<>();
        files.forEach((id, file) -> {
            CompoundTag raw = nbt(file);
            CompoundTag loaded = level.getStructureManager().get(id).map(template -> template.save(new CompoundTag())).orElseGet(CompoundTag::new);
            for (String part : List.of("size", "entities")) {
                if (!raw.getList(part, raw.getList(part, Tag.TAG_INT).isEmpty() ? Tag.TAG_COMPOUND : Tag.TAG_INT).equals(loaded.get(part))) {
                    bad.add(id + " lost " + part);
                }
            }
            if (!count(raw).equals(count(loaded))) {
                bad.add(id + " has other blocks than its file");
            }
        });
        helper.assertTrue(bad.isEmpty(), bad.toString());
        helper.assertTrue(files.size() > 50, "only " + files.size() + " templates");
        helper.succeed();
    }

    private static Map<String, Integer> count(CompoundTag template) {
        ListTag palette = template.getList("palette", Tag.TAG_COMPOUND);
        Map<String, Integer> blocks = new HashMap<>();
        for (Tag tag : template.getList("blocks", Tag.TAG_COMPOUND)) {
            CompoundTag block = (CompoundTag) tag;
            blocks.merge(palette.getCompound(block.getInt("state")).getString("Name") + block.get("nbt"), 1, Integer::sum);
        }
        return blocks;
    }

    private static void templatesKeepItems(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        List<String> bad = new ArrayList<>();
        int[] seen = new int[2];
        files(level, "structures").forEach((id, file) -> {
            CompoundTag raw = nbt(file);
            for (Tag tag : raw.getList("entities", Tag.TAG_COMPOUND)) {
                CompoundTag saved = ((CompoundTag) tag).getCompound("nbt");
                long wanted = Stream.of("ArmorItems", "HandItems").flatMap(key -> saved.getList(key, Tag.TAG_COMPOUND).stream()).filter(item -> !((CompoundTag) item).isEmpty()).count();
                Entity entity = EntityType.create(saved.copy(), level).orElseThrow();
                long worn = StreamSupport.stream(entity.getAllSlots().spliterator(), false).filter(item -> !item.isEmpty()).count();
                seen[0] += (int) wanted;
                if (worn != wanted) {
                    bad.add(id + ": " + entity.getType() + " wears " + worn + " of " + wanted);
                }
            }
            for (Tag tag : raw.getList("blocks", Tag.TAG_COMPOUND)) {
                CompoundTag saved = ((CompoundTag) tag).getCompound("nbt");
                if (saved.contains("Book")) {
                    seen[1]++;
                    BlockEntity block = BlockEntity.loadStatic(BlockPos.ZERO, Blocks.LECTERN.defaultBlockState(), saved);
                    if (!(block instanceof LecternBlockEntity lectern) || !lectern.hasBook() || lectern.getBook().getTag() == null || lectern.getBook().getTag().getList("pages", Tag.TAG_STRING).isEmpty()) {
                        bad.add(id + " has an empty lectern");
                    }
                }
            }
        });
        helper.assertTrue(bad.isEmpty(), bad.toString());
        helper.assertTrue(seen[1] > 0, "no lectern has a book");
        helper.succeed();
    }

    private static QuarterState quarter(String id, BlockPos anchor) {
        return new QuarterState(id, KingdomRevival.stripDistrictIndex(id), anchor, List.of(new BoundingBox(anchor)));
    }

    private static KingdomRecord record(GameTestHelper helper, String name) {
        BlockPos pos = helper.absolutePos(SPOT);
        return new KingdomRecord("dominion:" + name, "dominion", pos.above(200), new BoundingBox(pos), quarter("landmark", pos.above(200)), Map.of("garrison#0", quarter("garrison#0", pos)));
    }

    @SuppressWarnings("unchecked")
    private static void ticksOnce(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        try {
            Class<?> type = Class.forName(KingdomRevival.class.getName() + "$RestorationWave");
            Constructor<?> constructor = type.getDeclaredConstructor(ServerLevel.class, KingdomRecord.class);
            Field ticks = type.getDeclaredField("tick");
            Field waves = KingdomRevival.class.getDeclaredField("ACTIVE_WAVES");
            Stream.of(constructor, ticks, waves).forEach(member -> member.setAccessible(true));
            Object wave = constructor.newInstance(level, record(helper, "tick_count"));
            ((List<Object>) waves.get(null)).add(wave);
            long start = level.getGameTime();
            helper.runAfterDelay(15, () -> {
                try {
                    int seen = ticks.getInt(wave);
                    ((List<Object>) waves.get(null)).remove(wave);
                    helper.assertTrue(seen == level.getGameTime() - start, seen + " ticks in " + (level.getGameTime() - start));
                    helper.succeed();
                } catch (IllegalAccessException e) {
                    throw new IllegalStateException(e);
                }
            });
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static final class Clicker extends ServerPlayer {

        private int told;

        private Clicker(ServerLevel level) {
            super(level.getServer(), level, new GameProfile(UUID.randomUUID(), "clicker"));
        }

        @Override
        public void displayClientMessage(Component message, boolean overlay) {
            told++;
        }

        private Clicker holding(ItemStack main, ItemStack off) {
            setItemInHand(InteractionHand.MAIN_HAND, main);
            setItemInHand(InteractionHand.OFF_HAND, off);
            told = 0;
            return this;
        }

        private int click(GameTestHelper helper, BlockPos pos) {
            for (InteractionHand hand : InteractionHand.values()) {
                if (helper.getBlockState(pos).use(level(), this, hand, hit(helper, pos)).consumesAction()) {
                    break;
                }
            }
            return told;
        }

        private void otherHandDoesNothing(GameTestHelper helper, BlockPos pos) {
            for (ItemStack held : List.of(ItemStack.EMPTY, new ItemStack(Items.STICK))) {
                BlockState before = holding(ItemStack.EMPTY, held).level().getBlockState(helper.absolutePos(pos));
                helper.assertFalse(before.use(level(), this, InteractionHand.OFF_HAND, hit(helper, pos)).consumesAction(), "the off hand used " + before + " with " + held);
                helper.assertTrue(told == 0, "the off hand got " + told + " messages");
                helper.assertTrue(helper.getBlockState(pos) == before, "the off hand changed " + before);
            }
        }
    }

    private static void clickBrazier(GameTestHelper helper) {
        Clicker player = new Clicker(helper.getLevel());
        helper.setBlock(SPOT, VaelithBlocks.ANCIENT_METAL_BRAZIER.get());
        player.otherHandDoesNothing(helper, SPOT);
        for (InteractionHand hand : InteractionHand.values()) {
            helper.setBlock(SPOT, VaelithBlocks.ANCIENT_METAL_BRAZIER.get().defaultBlockState().setValue(BrazierBlock.LIT, false));
            ItemStack flint = new ItemStack(Items.FLINT_AND_STEEL);
            ItemStack shovel = new ItemStack(Items.IRON_SHOVEL);
            player.holding(hand == InteractionHand.MAIN_HAND ? flint : shovel, hand == InteractionHand.MAIN_HAND ? shovel : flint).click(helper, SPOT);
            helper.assertBlockProperty(SPOT, BrazierBlock.LIT, true);
            helper.assertTrue(flint.getDamageValue() == 1 && shovel.getDamageValue() == 0, "flint in the " + hand + " took " + flint.getDamageValue() + ", the shovel " + shovel.getDamageValue());
        }
        helper.succeed();
    }

    private static void clickAltar(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        KingdomRecord record = record(helper, "one_click");
        KingdomRevivalData.get(level).put(record);
        QuarterState quarter = record.quarter("garrison#0");
        KingdomRevival.ensureAltar(level, record, quarter);
        helper.assertTrue(helper.getBlockState(SPOT).getBlock() instanceof OathAltarBlock, "no altar but " + helper.getBlockState(SPOT));
        Clicker player = new Clicker(level);
        player.otherHandDoesNothing(helper, SPOT);
        helper.assertTrue(guardians(level, helper).isEmpty(), "the off hand summoned a guardian");
        int told = player.holding(ItemStack.EMPTY, ItemStack.EMPTY).click(helper, SPOT);
        helper.assertTrue(told == 1, told + " messages for one click");
        helper.assertTrue(guardians(level, helper).size() == 1, guardians(level, helper).size() + " guardians for one click");
        told = player.holding(ItemStack.EMPTY, ItemStack.EMPTY).click(helper, SPOT);
        helper.assertTrue(told == 1, told + " messages for a click on the status");
        helper.succeed();
    }

    private static List<? extends BronzeSentinel> guardians(ServerLevel level, GameTestHelper helper) {
        return GameTestKit.entities(helper, VaelithEntities.BRONZE_SENTINEL.get());
    }

    private static void clickSeal(GameTestHelper helper) {
        Clicker player = new Clicker(helper.getLevel());
        for (VaultSealBlock.Mode mode : VaultSealBlock.Mode.values()) {
            helper.setBlock(SPOT, VaelithBlocks.VAULT_SEAL.get().defaultBlockState().setValue(VaultSealBlock.MODE, mode));
            if (mode == VaultSealBlock.Mode.OATH) {
                helper.setBlock(SPOT.east(2), VaelithBlocks.ANCIENT_METAL_BRAZIER.get().defaultBlockState().setValue(BrazierBlock.LIT, false));
            }
            player.otherHandDoesNothing(helper, SPOT);
            int told = player.holding(ItemStack.EMPTY, ItemStack.EMPTY).click(helper, SPOT);
            helper.assertTrue(told == 1, told + " messages for one click on a seal that wants " + mode);
            helper.assertBlockProperty(SPOT, VaultSealBlock.UNLOCKED, false);
        }
        helper.setBlock(SPOT, VaelithBlocks.VAULT_SEAL.get().defaultBlockState().setValue(VaultSealBlock.MODE, VaultSealBlock.Mode.KEY));
        ItemStack keys = new ItemStack(VaelithItems.DOMINION_SEAL_KEY.get(), 1);
        ItemStack spare = keys.copy();
        player.holding(keys, spare).click(helper, SPOT);
        helper.assertBlockProperty(SPOT, VaultSealBlock.UNLOCKED, true);
        helper.assertTrue(keys.isEmpty() && spare.getCount() == 1, "one click took " + (2 - keys.getCount() - spare.getCount()) + " keys");
        helper.succeed();
    }

    private static void clickTablet(GameTestHelper helper) {
        helper.setBlock(SPOT.south(), VaelithBlocks.ANCIENT_STONE_BRICKS.get());
        helper.setBlock(SPOT, VaelithBlocks.INSCRIBED_TABLET.get());
        Clicker player = new Clicker(helper.getLevel());
        player.otherHandDoesNothing(helper, SPOT);
        int told = player.holding(ItemStack.EMPTY, ItemStack.EMPTY).click(helper, SPOT);
        helper.assertTrue(told == 1, told + " messages for one click");
        helper.succeed();
    }

    private static void sentinelSwings(GameTestHelper helper, double gap, boolean bars, boolean hits) {
        ServerLevel level = helper.getLevel();
        BronzeSentinel sentinel = VaelithEntities.BRONZE_SENTINEL.get().create(level);
        Villager target = EntityType.VILLAGER.create(level);
        double middle = 4.5;
        Vec3 stand = helper.absoluteVec(new Vec3(3.5, 2, middle - gap / 2 - sentinel.getBbWidth() / 2));
        Vec3 spot = helper.absoluteVec(new Vec3(3.5, 2, middle + gap / 2 + target.getBbWidth() / 2));
        if (bars) {
            BlockPos.betweenClosed(0, 2, 4, 7, 5, 4).forEach(pos -> helper.setBlock(pos, Blocks.IRON_BARS.defaultBlockState().setValue(IronBarsBlock.EAST, true).setValue(IronBarsBlock.WEST, true)));
        }
        sentinel.moveTo(stand.x, stand.y, stand.z);
        sentinel.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0);
        sentinel.setPersistenceRequired();
        target.moveTo(spot.x, spot.y, spot.z);
        target.setNoAi(true);
        level.addFreshEntity(target);
        level.addFreshEntity(sentinel);
        helper.onEachTick(() -> sentinel.setTarget(target));
        if (hits) {
            helper.succeedWhen(() -> helper.assertTrue(target.getHealth() < target.getMaxHealth(), "not hit from " + gap));
        } else {
            helper.runAfterDelay(80, () -> {
                helper.assertTrue(sentinel.isAlive() && sentinel.getTarget() == target, "the sentinel gave up");
                helper.assertTrue(target.getHealth() == target.getMaxHealth(), "hit from " + gap + (bars ? " through bars" : ""));
                helper.succeed();
            });
        }
    }

    private static void folkRun(GameTestHelper helper, DamageSource source) {
        KingdomFolk folk = helper.spawn(VaelithEntities.KINGDOM_FOLK.get(), SPOT);
        helper.startSequence()
                .thenExecuteAfter(5, () -> {
                    helper.assertTrue(folk.getNavigation().isDone(), "already walks about");
                    folk.hurt(helper.getLevel().damageSources().generic(), 1);
                })
                .thenExecuteAfter(25, () -> {
                    helper.assertTrue(folk.getNavigation().isDone(), "runs from anything");
                    folk.hurt(source, 1);
                    helper.assertTrue(folk.getLastDamageSource() == source, "wasn't hurt by " + source);
                })
                .thenWaitUntil(() -> helper.assertFalse(folk.getNavigation().isDone(), "stands there after " + source))
                .thenSucceed();
    }

    private static void eyes(GameTestHelper helper) {
        LivingEntity folk = VaelithEntities.KINGDOM_FOLK.get().create(helper.getLevel());
        LivingEntity sentinel = VaelithEntities.BRONZE_SENTINEL.get().create(helper.getLevel());
        helper.assertTrue(folk.getEyeHeight(Pose.STANDING) == 1.62f && folk.getEyeHeight() == 1.62f, "folk look from " + folk.getEyeHeight());
        helper.assertTrue(sentinel.getEyeHeight() == 2.35f, "the sentinel looks from " + sentinel.getEyeHeight());
        helper.succeed();
    }

    private static List<StructurePoolElement> elements(ServerLevel level) {
        return level.registryAccess().registryOrThrow(Registries.TEMPLATE_POOL).holders().filter(pool -> pool.key().location().getNamespace().equals(Constants.MOD_ID))
                .flatMap(pool -> pool.value().getShuffledTemplates(level.getRandom()).stream()).distinct().toList();
    }

    private static CompoundTag written(ServerLevel level, StructurePoolElement element) {
        return (CompoundTag) StructurePoolElement.CODEC.encodeStart(RegistryOps.create(NbtOps.INSTANCE, level.registryAccess()), element).getOrThrow(false, Constants.LOG::error);
    }

    private static void catacomb(GameTestHelper helper, String palette) {
        ServerLevel level = helper.getLevel();
        var structure = level.registryAccess().registryOrThrow(Registries.STRUCTURE).getOrThrow(ResourceKey.create(Registries.STRUCTURE, new ResourceLocation(Constants.MOD_ID, palette + "_catacomb")));
        Set<String> used = new TreeSet<>();
        for (int seed = 0; seed < 20; seed++) {
            StructureStart start = structure.generate(level.registryAccess(), level.getChunkSource().getGenerator(), level.getChunkSource().getGenerator().getBiomeSource(), level.getChunkSource().randomState(),
                    level.getStructureManager(), seed, new ChunkPos(helper.absolutePos(BlockPos.ZERO)), 0, level, biome -> true);
            helper.assertTrue(start.getPieces().size() > 5, "only " + start.getPieces().size() + " pieces with seed " + seed);
            for (var piece : start.getPieces()) {
                CompoundTag element = written(level, ((PoolElementStructurePiece) piece).getElement());
                helper.assertTrue(element.getString("processors").equals(Constants.MOD_ID + ":palette/" + palette), palette + " catacomb has a piece with " + element.get("processors"));
                used.add(element.getString("location").substring(Constants.MOD_ID.length() + 1));
            }
        }
        helper.assertTrue(used.equals(new TreeSet<>(CATACOMB)), "only uses " + used);
        helper.succeed();
    }

    private static void staysDry(GameTestHelper helper, String template, String palette) {
        ServerLevel level = helper.getLevel();
        StructurePoolElement element = elements(level).stream().filter(e -> {
            CompoundTag tag = written(level, e);
            return tag.getString("location").equals(Constants.MOD_ID + ":" + template) && tag.getString("processors").equals(Constants.MOD_ID + ":palette/" + palette);
        }).findFirst().orElseThrow();
        BoundingBox box = GameTestKit.box(helper);
        Map<BlockPos, BlockState> dry = placed(level, element, box, Blocks.AIR);
        Map<BlockPos, BlockState> wet = placed(level, element, box, Blocks.WATER);
        CompoundTag file = nbt(files(level, "structures").get(new ResourceLocation(Constants.MOD_ID, template)));
        List<String> flooded = new ArrayList<>();
        for (Tag tag : file.getList("blocks", Tag.TAG_COMPOUND)) {
            ListTag at = ((CompoundTag) tag).getList("pos", Tag.TAG_INT);
            BlockPos pos = new BlockPos(box.minX() + at.getInt(0), box.minY() + at.getInt(1), box.minZ() + at.getInt(2));
            boolean leftAlone = file.getList("palette", Tag.TAG_COMPOUND).getCompound(((CompoundTag) tag).getInt("state")).getString("Name").equals("minecraft:structure_void");
            if (!leftAlone && !wet.get(pos).getFluidState().equals(dry.get(pos).getFluidState())) {
                flooded.add(wet.get(pos) + " at " + at);
            }
        }
        helper.assertTrue(flooded.isEmpty(), flooded.size() + " blocks of the " + template + " are flooded, " + flooded.stream().limit(3).toList());
        helper.succeed();
    }

    private static Map<BlockPos, BlockState> placed(ServerLevel level, StructurePoolElement element, BoundingBox box, Block before) {
        BlockPos.betweenClosedStream(box).forEach(pos -> level.setBlock(pos, before.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE));
        BlockPos origin = new BlockPos(box.minX(), box.minY(), box.minZ());
        element.place(level.getStructureManager(), level, level.structureManager(), level.getChunkSource().getGenerator(), origin, origin, Rotation.NONE, box, level.getRandom(), false);
        Map<BlockPos, BlockState> states = new HashMap<>();
        BlockPos.betweenClosedStream(box).forEach(pos -> states.put(pos.immutable(), level.getBlockState(pos)));
        return states;
    }
}
