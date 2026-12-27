package com.mervyn.vaelith.gametest;

import com.google.gson.JsonParser;
import com.mervyn.vaelith.Constants;
import com.mervyn.vaelith.folk.Belongings;
import com.mervyn.vaelith.folk.Belongings.Choice;
import com.mervyn.vaelith.folk.Commission;
import com.mervyn.vaelith.folk.FolkTheme;
import com.mervyn.vaelith.folk.FolkTheme.Belonging;
import com.mervyn.vaelith.folk.FolkTheme.Fixture;
import com.mervyn.vaelith.folk.FolkTheme.Lodge;
import com.mervyn.vaelith.folk.FolkTheme.Site;
import com.mervyn.vaelith.folk.Hut;
import com.mervyn.vaelith.folk.Mending;
import com.mervyn.vaelith.folk.Works;
import com.mervyn.vaelith.registry.VaelithBlocks;
import com.mervyn.vaelith.registry.VaelithEntities;
import com.mervyn.vaelith.revival.KingdomRevivalData;
import com.mervyn.vaelith.revival.KingdomRevivalData.KingdomRecord;
import com.mervyn.vaelith.revival.KingdomRevivalData.QuarterState;
import com.mervyn.vaelith.worldgen.kingdom.KingdomBuildingPiece;
import com.mervyn.vaelith.worldgen.kingdom.KingdomCavernPiece;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestGenerator;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.jetbrains.annotations.Nullable;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static com.mervyn.vaelith.gametest.GameTestKit.FLOOR;

public class BelongingsGameTests {

    private record Home(String city, String name) {
    }

    private static final List<Home> HOMES = Stream.concat(
            Stream.of("home_gabled", "home_eaves", "home_tall", "home_turret", "home_turret_w").map(name -> new Home("dominion", name)),
            Stream.of("home_domed", "home_loggia", "home_observatory", "home_rotunda", "home_rotunda_w").map(name -> new Home("celestial", name))).toList();
    private static final Map<String, String> STAND_INS = Map.of("seats", "campfires", "tables", "wooden_slabs", "pots", "flower_pots", "candles", "candles", "keepsakes", "wool", "stowage", "planks", "notes", "buttons");
    private static final String RAW = "vaelith:gametest/no_palette";
    private static final int DRAWS = 3000;
    private static final Set<String> OURS = Set.of(ResourceLocation.DEFAULT_NAMESPACE, Constants.MOD_ID);

    @GameTestGenerator
    public static Collection<TestFunction> tests() {
        List<TestFunction> tests = new ArrayList<>();
        add(tests, "tags_load", BelongingsGameTests::tagsLoad);
        add(tests, "draws_are_even", BelongingsGameTests::drawsAreEven);
        add(tests, "spare_the_player", BelongingsGameTests::spareThePlayer);
        for (Home home : HOMES) {
            for (Rotation rotation : Rotation.values()) {
                add(tests, home.name() + "_" + rotation.getSerializedName(), helper -> moveIn(helper, home, rotation));
            }
            add(tests, home.name() + "_outlasts_the_rebuild", helper -> rebuild(helper, home));
        }
        for (String city : GameTestKit.PALETTES) {
            for (Rotation rotation : Rotation.values()) {
                add(tests, "hut_" + city + "_" + rotation.getSerializedName(), helper -> layHut(helper, city, rotation));
            }
        }
        return tests;
    }

    private static void add(List<TestFunction> tests, String name, Consumer<GameTestHelper> body) {
        tests.add(new TestFunction("vaelith_belongings", "vaelith.belongings_" + name, FLOOR, 200, 0, true, body));
    }

    private static void tagsLoad(GameTestHelper helper) {
        for (String city : GameTestKit.PALETTES) {
            FolkTheme theme = FolkTheme.Loader.INSTANCE.get(city);
            Stream.concat(theme.sites().values().stream().flatMap(site -> site.belongings().stream()), hutOf(theme).belongings().stream()).map(Belonging::from).distinct().forEach(tag -> {
                helper.assertTrue(BuiltInRegistries.BLOCK.getTag(tag).isPresent(), tag + " didn't load");
                helper.assertTrue(Belongings.tagged(tag).stream().noneMatch(block -> OURS.contains(BuiltInRegistries.BLOCK.getKey(block).getNamespace())), tag + " has " + Belongings.tagged(tag));
            });
        }
        helper.assertTrue(BuiltInRegistries.BLOCK.getTag(KingdomCavernPiece.SWEPT).isPresent(), KingdomCavernPiece.SWEPT + " didn't load");
        TagKey<EntityType<?>> ignoresSeats = TagKey.create(Registries.ENTITY_TYPE, ResourceLocation.fromNamespaceAndPath("create", "ignore_seat"));
        helper.assertTrue(VaelithEntities.KINGDOM_FOLK.get().is(ignoresSeats), "folk get caught by a seat");
        helper.succeed();
    }

    private static void drawsAreEven(GameTestHelper helper) {
        List<Belonging> spots = site(standIns(helper, "dominion"), HOMES.getFirst()).belongings();
        Map<Integer, Integer> sizes = new HashMap<>();
        Map<Belonging, Integer> used = new HashMap<>();
        for (int i = 0; i < DRAWS; i++) {
            BoundingBox box = new BoundingBox(new BlockPos(i * 37, 30, i * -53));
            List<Choice> choices = Belongings.choose(spots, Belongings::tagged, Belongings.seeded(box), 1, 3);
            helper.assertTrue(choices.equals(Belongings.choose(spots, Belongings::tagged, Belongings.seeded(box), 1, 3)), "another draw at " + box);
            helper.assertTrue(choices.stream().map(Choice::spot).distinct().count() == choices.size(), "a spot drawn twice");
            helper.assertTrue(choices.stream().allMatch(choice -> choice.block().defaultBlockState().is(choice.spot().from())), "a block from the wrong tag");
            sizes.merge(choices.size(), 1, Integer::sum);
            choices.forEach(choice -> used.merge(choice.spot(), 1, Integer::sum));
        }
        helper.assertTrue(sizes.keySet().equals(Set.of(1, 2, 3)) && sizes.values().stream().allMatch(BelongingsGameTests::isAThird), "one to three come up " + sizes);
        helper.assertTrue(used.size() == 6 && used.values().stream().allMatch(BelongingsGameTests::isAThird), "the spots come up " + used.values());

        BoundingBox box = new BoundingBox(BlockPos.ZERO);
        helper.assertTrue(Belongings.choose(spots, Belongings::tagged, Belongings.seeded(box), 1, 0).isEmpty(), "0 a home still brings something");
        helper.assertTrue(Belongings.choose(spots, tag -> List.of(), Belongings.seeded(box), 1, 3).isEmpty(), "something came from empty tags");
        Belonging table = spots.get(1);
        Function<TagKey<Block>, List<Block>> onlyTables = tag -> tag.equals(table.from()) ? List.of(Blocks.OAK_SLAB) : List.of();
        helper.assertTrue(Belongings.choose(spots, onlyTables, Belongings.seeded(box), 1, 3).equals(List.of(new Choice(table, Blocks.OAK_SLAB))), "the only table wasn't drawn");
        helper.succeed();
    }

    private static boolean isAThird(int times) {
        return Math.abs(times - DRAWS / 3) < DRAWS / 20;
    }

    private static void moveIn(GameTestHelper helper, Home home, Rotation rotation) {
        ServerLevel level = helper.getLevel();
        KingdomBuildingPiece piece = piece(helper, home, rotation, RAW);
        FolkTheme bare = bare(helper, home.city());
        FolkTheme real = FolkTheme.Loader.INSTANCE.get(home.city());
        FolkTheme theme = standIns(helper, home.city());
        Site site = site(theme, home);
        BlockPos first = piece.toWorld(site.homes().getFirst().pos());

        Map<BlockPos, BlockState> plain = furnished(level, home, piece, bare, first);
        for (Fixture fixture : site.furniture().getFirst()) {
            BlockState wanted = NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(), fixture.block()).rotate(rotation);
            helper.assertTrue(plain.get(piece.toWorld(fixture.pos())) == wanted, "no " + wanted + " at " + fixture.pos());
        }
        List<Choice> modded = Belongings.choose(site(real, home).belongings(), Belongings::tagged, Belongings.seeded(piece.getBoundingBox()), 1, 3);
        check(helper, modded, piece, plain, furnished(level, home, piece, real, first));

        Map<BlockPos, BlockState> brought = furnished(level, home, piece, theme, first);
        List<Choice> choices = Belongings.choose(site.belongings(), Belongings::tagged, Belongings.seeded(piece.getBoundingBox()), 1, 3);
        helper.assertTrue(!choices.isEmpty() && choices.size() <= 3, choices.size() + " things in a home");
        check(helper, choices, piece, plain, brought);
        helper.assertTrue(furnished(level, home, piece, theme, first).equals(brought), "other things the second time");

        works(level, home, piece, theme).furnish(level, theme, piece.toWorld(site.homes().getLast().pos()));
        Set<BlockPos> second = site.furniture().getLast().stream().map(fixture -> piece.toWorld(fixture.pos())).collect(Collectors.toSet());
        states(level, piece.getBoundingBox()).forEach((pos, state) -> helper.assertTrue(second.contains(pos) != (state == brought.get(pos)), "the second bed left " + state + " for " + brought.get(pos)));

        furnished(level, home, piece, bare, first);
        List<Choice> all = Belongings.choose(site.belongings(), Belongings::tagged, Belongings.seeded(piece.getBoundingBox()), 6, 6);
        helper.assertTrue(all.size() == 6, all.size() + " of six");
        Belongings.put(level, all, piece::toWorld, rotation);
        check(helper, all, piece, plain, states(level, piece.getBoundingBox()));
        clear(level, piece.getBoundingBox());
        helper.succeed();
    }

    private static void check(GameTestHelper helper, List<Choice> choices, KingdomBuildingPiece piece, Map<BlockPos, BlockState> before, Map<BlockPos, BlockState> after) {
        Map<BlockPos, Choice> put = choices.stream().collect(Collectors.toMap(choice -> piece.toWorld(choice.spot().pos()), choice -> choice));
        before.forEach((pos, was) -> {
            BlockState now = after.get(pos);
            Choice choice = put.get(pos);
            helper.assertTrue(choice == null ? now == was : now.is(choice.block()), was + " became " + now + ", wanted " + choice);
            if (choice != null && choice.spot().facing().isPresent() && now.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) {
                Direction facing = piece.getRotation().rotate(choice.spot().facing().get());
                helper.assertTrue(now.getValue(BlockStateProperties.HORIZONTAL_FACING) == facing, now + " doesn't face " + facing);
            }
            if (choice != null && was.hasProperty(BlockStateProperties.CANDLES)) {
                helper.assertTrue(now.getOptionalValue(BlockStateProperties.CANDLES).orElse(2) == 2 && now.getValue(BlockStateProperties.LIT), was + " became " + now);
            }
        });
    }

    private static void rebuild(GameTestHelper helper, Home home) {
        ServerLevel level = helper.getLevel();
        String palette = Constants.MOD_ID + ":palette/" + home.city();
        KingdomBuildingPiece piece = piece(helper, home, Rotation.NONE, palette);
        FolkTheme theme = bare(helper, home.city());
        Site site = site(standIns(helper, home.city()), home);
        lay(level, piece, palette);
        KingdomRecord record = record(home.city(), piece);
        Works works = new Works(level, record, theme, List.of(piece), Commission.Loader.INSTANCE);
        site.homes().forEach(bed -> works.furnish(level, theme, piece.toWorld(bed.pos())));
        List<Choice> all = Belongings.choose(site.belongings(), Belongings::tagged, Belongings.seeded(piece.getBoundingBox()), 6, 6);
        Belongings.put(level, all, piece::toWorld, Rotation.NONE);
        Map<BlockPos, BlockState> brought = new HashMap<>();
        for (Choice choice : all) {
            BlockPos pos = piece.toWorld(choice.spot().pos());
            brought.put(pos, level.getBlockState(pos));
            helper.assertTrue(brought.get(pos).is(choice.block()), brought.get(pos) + " in place of " + choice);
        }

        List<BlockPos> walls = List.copyOf(piece.placeholders(Set.of(VaelithBlocks.PLACEHOLDER_WALL.get(), VaelithBlocks.PLACEHOLDER_WALL_ALT.get(), VaelithBlocks.PLACEHOLDER_TRIM.get(), VaelithBlocks.PLACEHOLDER_ROOF.get())).keySet());
        helper.assertTrue(walls.stream().anyMatch(wall -> level.getBlockState(wall).is(Mending.WEATHERED)), "nothing to mend");
        works.handInFree(100);
        for (int i = 0; i < 2000 && record.palace().revivalStage() < KingdomRevivalData.REBUILT; i++) {
            works.mend(level);
        }
        helper.assertTrue(record.allQuarters().stream().allMatch(quarter -> quarter.revivalStage() == KingdomRevivalData.REBUILT), "the rebuild didn't finish");
        helper.assertTrue(walls.stream().noneMatch(wall -> level.getBlockState(wall).is(Mending.WEATHERED)), "still weathered");
        brought.forEach((pos, state) -> helper.assertTrue(level.getBlockState(pos) == state, state + " became " + level.getBlockState(pos)));
        theme.works().orElseThrow().adds().get(id(home)).stream().flatMap(List::stream).forEach(fixture -> {
            Block wanted = BuiltInRegistries.BLOCK.get(ResourceLocation.parse(fixture.block().getString("Name")));
            helper.assertTrue(level.getBlockState(piece.toWorld(fixture.pos())).is(wanted), "no " + wanted + " at " + fixture.pos());
        });
        clear(level, piece.getBoundingBox());
        helper.succeed();
    }

    private static void spareThePlayer(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Home home = HOMES.getFirst();
        KingdomBuildingPiece piece = piece(helper, home, Rotation.NONE, RAW);
        FolkTheme bare = bare(helper, home.city());
        Site site = site(FolkTheme.Loader.INSTANCE.get(home.city()), home);
        List<Belonging> spots = site.belongings();
        BlockPos bed = piece.toWorld(site.homes().getFirst().pos());
        List<BlockState> own = Stream.of(Blocks.CHEST, Blocks.AIR, Blocks.POTTED_POPPY, Blocks.AIR, Blocks.TORCH, Blocks.WATER).map(Block::defaultBlockState).toList();
        List<Choice> stones = spots.stream().map(spot -> new Choice(spot, Blocks.STONE)).toList();

        furnished(level, home, piece, bare, bed);
        for (int i = 0; i < own.size(); i++) {
            level.setBlock(piece.toWorld(spots.get(i).pos()), own.get(i), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        }
        Belongings.put(level, stones, piece::toWorld, Rotation.NONE);
        for (int i = 0; i < own.size(); i++) {
            BlockState now = level.getBlockState(piece.toWorld(spots.get(i).pos()));
            helper.assertTrue(now == own.get(i), own.get(i) + " became " + now);
        }

        furnished(level, home, piece, bare, bed);
        Belongings.put(level, stones, piece::toWorld, Rotation.NONE);
        spots.forEach(spot -> helper.assertTrue(level.getBlockState(piece.toWorld(spot.pos())).is(Blocks.STONE), "no stone at " + spot));

        furnished(level, home, piece, bare, bed);
        BlockPos seat = piece.toWorld(spots.getFirst().pos());
        Belongings.put(level, List.of(new Choice(spots.getFirst(), Blocks.LILY_PAD)), piece::toWorld, Rotation.NONE);
        helper.assertTrue(level.getBlockState(seat).isAir(), "a lily pad lies on the floor");
        BlockPos candle = piece.toWorld(spots.get(3).pos());
        Belongings.put(level, List.of(new Choice(spots.get(3), Blocks.WHITE_CANDLE)), piece::toWorld, Rotation.NONE);
        helper.assertTrue(level.getBlockState(candle) == Blocks.WHITE_CANDLE.defaultBlockState().setValue(BlockStateProperties.CANDLES, 2).setValue(BlockStateProperties.LIT, true), "the candle is " + level.getBlockState(candle));
        clear(level, piece.getBoundingBox());
        helper.succeed();
    }

    private static void layHut(GameTestHelper helper, String city, Rotation rotation) {
        ServerLevel level = helper.getLevel();
        Lodge lodge = hutOf(FolkTheme.Loader.INSTANCE.get(city));
        boolean turned = rotation == Rotation.CLOCKWISE_90 || rotation == Rotation.COUNTERCLOCKWISE_90;
        BlockPos corner = corner(helper, HOMES.size() * 4 + GameTestKit.PALETTES.indexOf(city) * 4 + rotation.ordinal());
        BlockPos size = new BlockPos(lodge.size()).offset(-1, -1, -1);
        Hut hut = new Hut(BoundingBox.fromCorners(corner, corner.offset(turned ? size.getZ() : size.getX(), size.getY(), turned ? size.getX() : size.getZ())), rotation);
        clear(level, hut.box());
        KingdomBuildingPiece.put(level, lodge.template(), hut.box(), rotation, RAW);
        Map<BlockPos, BlockState> plain = states(level, hut.box());
        helper.assertTrue(plain.values().stream().filter(state -> !state.isAir()).count() > 100, "no hut");

        KingdomRecord record = record(city, null);
        new Works(level, record, bare(helper, city), List.of(), Commission.Loader.INSTANCE).furnish(level, hut);
        helper.assertTrue(states(level, hut.box()).equals(plain), "a hut without belongings isn't what it was");

        new Works(level, record, standIns(helper, city), List.of(), Commission.Loader.INSTANCE).furnish(level, hut);
        BlockPos notes = hut.toWorld(lodge.belongings().getFirst().pos());
        BlockPos candle = hut.toWorld(lodge.belongings().getLast().pos());
        states(level, hut.box()).forEach((pos, now) -> {
            if (pos.equals(notes)) {
                helper.assertTrue(now.is(TagKey.create(Registries.BLOCK, ResourceLocation.withDefaultNamespace("buttons"))) && now.getValue(BlockStateProperties.ATTACH_FACE) == AttachFace.WALL
                        && now.getValue(BlockStateProperties.HORIZONTAL_FACING) == rotation.rotate(Direction.SOUTH), "the notes are " + now);
            } else if (pos.equals(candle)) {
                helper.assertTrue(now.hasProperty(BlockStateProperties.CANDLES) && now.getValue(BlockStateProperties.LIT), "the candle is " + now);
            } else {
                helper.assertTrue(now == plain.get(pos), plain.get(pos) + " became " + now);
            }
        });
        clear(level, hut.box());
        helper.succeed();
    }

    private static Map<BlockPos, BlockState> furnished(ServerLevel level, Home home, KingdomBuildingPiece piece, FolkTheme theme, BlockPos bed) {
        lay(level, piece, RAW);
        works(level, home, piece, theme).furnish(level, theme, bed);
        return states(level, piece.getBoundingBox());
    }

    private static void lay(ServerLevel level, KingdomBuildingPiece piece, String palette) {
        clear(level, piece.getBoundingBox());
        KingdomBuildingPiece.put(level, ResourceLocation.parse(piece.templateName()), piece.getBoundingBox(), piece.getRotation(), palette);
    }

    private static Works works(ServerLevel level, Home home, KingdomBuildingPiece piece, FolkTheme theme) {
        return new Works(level, record(home.city(), piece), theme, List.of(piece), Commission.Loader.INSTANCE);
    }

    private static KingdomRecord record(String city, @Nullable KingdomBuildingPiece home) {
        BlockPos center = home == null ? BlockPos.ZERO : home.getBoundingBox().getCenter();
        List<BoundingBox> bounds = home == null ? List.of() : List.of(home.getBoundingBox());
        return new KingdomRecord(city + ":belongings", city, center, new BoundingBox(center), new QuarterState("landmark", "palace", center, List.of()),
                Map.of("residential#0", new QuarterState("residential#0", "residential", center, bounds)));
    }

    private static KingdomBuildingPiece piece(GameTestHelper helper, Home home, Rotation rotation, String palette) {
        ServerLevel level = helper.getLevel();
        BlockPos corner = corner(helper, HOMES.indexOf(home) * 4 + rotation.ordinal());
        BlockPos pos = KingdomBuildingPiece.anchor(level.getStructureManager(), id(home), rotation, corner.getX(), corner.getY(), corner.getZ());
        return new KingdomBuildingPiece(level.getStructureManager(), level.registryAccess(), id(home), pos, rotation, palette, "residential#0");
    }

    private static BlockPos corner(GameTestHelper helper, int index) {
        return helper.absolutePos(BlockPos.ZERO).atY(0).offset(-1024 - index * 32, 0, 0);
    }

    private static FolkTheme standIns(GameTestHelper helper, String city) {
        return parse(helper, city, json -> {
            for (Map.Entry<String, String> standIn : STAND_INS.entrySet()) {
                json = json.replaceAll("vaelith:belongings/" + standIn.getKey() + "(_" + city + ")?\"", "minecraft:" + standIn.getValue() + "\"");
            }
            return json;
        });
    }

    static FolkTheme bare(GameTestHelper helper, String city) {
        return parse(helper, city, json -> json.replace("\"belongings\"", "\"left_out\""));
    }

    private static FolkTheme parse(GameTestHelper helper, String city, Function<String, String> change) {
        ResourceLocation file = ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "vaelith/kingdom_folk/" + city + ".json");
        try (BufferedReader in = helper.getLevel().getServer().getResourceManager().openAsReader(file)) {
            String json = change.apply(in.lines().collect(Collectors.joining("\n")));
            return FolkTheme.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(json)).getOrThrow();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static Site site(FolkTheme theme, Home home) {
        return theme.sites().get(id(home));
    }

    private static Lodge hutOf(FolkTheme theme) {
        return theme.works().orElseThrow().hut().orElseThrow();
    }

    private static Map<BlockPos, BlockState> states(ServerLevel level, BoundingBox box) {
        return BlockPos.betweenClosedStream(box).map(BlockPos::immutable).collect(Collectors.toMap(pos -> pos, level::getBlockState));
    }

    private static void clear(ServerLevel level, BoundingBox box) {
        BlockPos.betweenClosedStream(box).forEach(pos -> level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE));
    }

    private static ResourceLocation id(Home home) {
        return ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "kingdom/" + home.name());
    }
}
