package com.mervyn.vaelith.gametest;

import com.mervyn.vaelith.Constants;
import com.mervyn.vaelith.folk.Belongings;
import com.mervyn.vaelith.folk.Commission;
import com.mervyn.vaelith.folk.FolkTheme;
import com.mervyn.vaelith.folk.FolkTheme.Fixture;
import com.mervyn.vaelith.folk.FolkTheme.Upkeep;
import com.mervyn.vaelith.folk.Mending;
import com.mervyn.vaelith.folk.Sweep;
import com.mervyn.vaelith.folk.Works;
import com.mervyn.vaelith.registry.VaelithBlocks;
import com.mervyn.vaelith.revival.KingdomRevival;
import com.mervyn.vaelith.revival.KingdomRevivalData;
import com.mervyn.vaelith.revival.KingdomRevivalData.KingdomRecord;
import com.mervyn.vaelith.revival.KingdomRevivalData.QuarterState;
import com.mervyn.vaelith.worldgen.kingdom.Dressing.ByRank;
import com.mervyn.vaelith.worldgen.kingdom.Dressing.Layer;
import com.mervyn.vaelith.worldgen.kingdom.KingdomBuildingPiece;
import com.mervyn.vaelith.worldgen.kingdom.KingdomFixturePiece;
import com.mervyn.vaelith.worldgen.kingdom.KingdomGlowPiece;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Rect;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Side;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Wall;
import com.mervyn.vaelith.worldgen.kingdom.KingdomWallPiece;
import com.mervyn.vaelith.worldgen.kingdom.Mendable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestGenerator;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static com.mervyn.vaelith.gametest.GameTestKit.FLOOR;

public class WorksGameTests {

    private record Site(String city, String building, int worn) {
        private Site(String city, String building) {
            this(city, building, 50);
        }
    }

    private static final List<Site> SITES = Stream.of(
            Stream.of("kingdom/palace", "kingdom/archive", "kingdom/sanctuary", "kingdom/scriptorium", "kingdom/dwelling_row", "kingdom/dwelling_tower", "kingdom/mausoleum",
                    "kingdom/home_gabled", "kingdom/home_eaves", "kingdom/home_tall", "kingdom/home_turret", "kingdom/home_turret_w",
                    "crypt/tier1_burial_chamber", "shrine/tier1_shrine", "outpost/tier1_subterranean_outpost", "vault/tier1_sealed_vault").map(building -> new Site("dominion", building)),
            Stream.of("kingdom/landmark_citadel", "kingdom/dwelling_row", "kingdom/dwelling_tower",
                    "kingdom/home_domed", "kingdom/home_loggia", "kingdom/home_observatory", "kingdom/home_rotunda", "kingdom/home_rotunda_w",
                    "crypt/tier1_burial_chamber", "shrine/tier1_shrine",
                    "outpost/tier1_subterranean_outpost", "vault/tier1_sealed_vault").map(building -> new Site("celestial", building)),
            Stream.of(new Site("dominion", "kingdom/altar_court_dominion", 20), new Site("celestial", "kingdom/altar_court_celestial", 5))).flatMap(sites -> sites).toList();
    private static final int SHARES = 4;
    private static final int IN_PLACE = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
    private static final Map<String, List<String>> HOMES = Map.of("dominion", List.of("kingdom/home_gabled", "kingdom/home_eaves", "kingdom/home_tall", "kingdom/home_turret", "kingdom/home_turret_w"),
            "celestial", List.of("kingdom/home_domed", "kingdom/home_loggia", "kingdom/home_observatory", "kingdom/home_rotunda", "kingdom/home_rotunda_w"));
    private static final Wall WALL = new Wall(new Rect(-6, 0, 6, 2), 0, 8, 0, List.of(), List.of());
    private static final int PLOT = 32;
    private static final int PLOTS = 64;
    private static final int PATIENCE = 2000;
    private static final int OVER_THE_ROOF = 8;
    private static final Map<String, Block> SHUTTERS = new TreeMap<>(Map.of("dominion_house_brick", Blocks.DARK_OAK_TRAPDOOR, "dominion_house_timber", Blocks.DARK_OAK_TRAPDOOR,
            "dominion_house_tuff", Blocks.DARK_OAK_TRAPDOOR, "dominion_house_black", Blocks.SPRUCE_TRAPDOOR));
    private static final List<String> OLD_PALETTES = List.of("dominion_homes", "dominion_scholars_homes", "dominion_garrison_homes");

    record Torn(String city, String palette, ResourceLocation home, List<ResourceLocation> outfits, List<ResourceLocation> wounds) {
    }

    private interface Built {
        StructurePiece at(ServerLevel level, BlockPos corner, String palette);
    }

    @GameTestGenerator
    public static Collection<TestFunction> tests() {
        List<TestFunction> tests = new ArrayList<>();
        for (Site site : SITES) {
            for (Rotation rotation : Rotation.values()) {
                tests.add(new TestFunction("vaelith_mending", "vaelith.mend_" + site.city() + "_" + site.building().substring(site.building().indexOf('/') + 1) + "_" + rotation.getSerializedName(),
                        FLOOR, 200, 0, true, helper -> mend(helper, site, rotation)));
            }
        }
        for (String city : GameTestKit.PALETTES) {
            for (Rotation rotation : Rotation.values()) {
                add(tests, city + "_homes_are_whole_again_" + rotation.getSerializedName(), helper -> eachTorn(helper, city, (torn, corner) -> wholeAgain(helper, torn, rotation, corner)));
                add(tests, city + "_torn_homes_can_be_lived_in_" + rotation.getSerializedName(), helper -> eachTorn(helper, city, (torn, corner) -> livedIn(helper, torn, rotation, corner)));
            }
            add(tests, city + "_ruins_leave_nothing_behind", helper -> eachTorn(helper, city, (torn, corner) -> nothingLeftBehind(helper, torn, corner)));
            add(tests, city + "_holes_keep_what_a_player_built", helper -> eachTorn(helper, city, (torn, corner) -> spareTheHole(helper, torn, corner)));
            add(tests, city + "_wall_keeps_a_players_plants", helper -> spareThePlants(helper, city, 3, (level, corner, palette) -> new KingdomWallPiece(corner.offset(8, 4, 4), WALL, palette)));
            add(tests, city + "_fixture_keeps_a_players_plants", helper -> spareThePlants(helper, city, 3, (level, corner, palette) ->
                    new KingdomFixturePiece(level.getStructureManager(), level.registryAccess(), id("kingdom/altar_court_" + city), corner, Rotation.NONE, palette, "residential#0", false)));
            add(tests, city + "_bench_loses_its_lichen", helper -> spareThePlants(helper, city, 0, (level, corner, palette) ->
                    new KingdomFixturePiece(level.getStructureManager(), level.registryAccess(), id("kingdom/bench_gardener"), corner, Rotation.NONE, palette, "residential#0", false)));
            add(tests, city + "_home_keeps_a_players_plants", helper -> spareThePlants(helper, city, 3, (level, corner, palette) ->
                    new KingdomBuildingPiece(level.getStructureManager(), level.registryAccess(), id(HOMES.get(city).getFirst()), corner, Rotation.NONE, palette, "residential#0")));
        }
        for (String palette : SHUTTERS.keySet()) {
            add(tests, palette + "_keeps_its_style", helper -> {
                List<BlockState> shutters = new ArrayList<>();
                aSpread(helper, palette, List.copyOf(SHUTTERS.keySet()), (torn, rotation, corner) -> {
                    wholeAgain(helper, torn, rotation, corner);
                    shutters.addAll(inItsStyle(helper, torn, rotation, corner));
                });
                helper.assertTrue(!shutters.isEmpty(), "no house had shutters");
                shutters.forEach(shutter -> helper.assertTrue(shutter.is(SHUTTERS.get(palette)), palette + " has " + shutter));
                helper.succeed();
            });
        }
        for (String palette : OLD_PALETTES) {
            add(tests, palette + "_is_mended_as_before", helper -> {
                aSpread(helper, palette, OLD_PALETTES, (torn, rotation, corner) -> mendedAsBefore(helper, torn, rotation, corner));
                helper.succeed();
            });
        }
        add(tests, "timber_posts_stand_up_again", helper -> {
            wholeAgain(helper, new Torn("dominion", "dominion_house_timber", id("kingdom/home_turret"), List.of(), List.of(id("wound/kingdom/home_turret_shop_lamp"))), Rotation.CLOCKWISE_90,
                    helper.absolutePos(BlockPos.ZERO).atY(0).offset(4096, 0, 0));
            helper.succeed();
        });
        tests.add(new TestFunction("vaelith_mending", "vaelith.mend_waits_for_a_player_in_the_hole", Constants.MOD_ID + ":kingdom/palace", 200, 0, true, WorksGameTests::waitForThePlayer));
        return tests;
    }

    private static void add(List<TestFunction> tests, String name, Consumer<GameTestHelper> body) {
        tests.add(new TestFunction("vaelith_mending", "vaelith.mend_" + name, FLOOR, 200, 0, true, body));
    }

    private interface TornBody {
        void accept(Torn torn, Rotation rotation, BlockPos corner);
    }

    static List<Torn> allTorn(GameTestHelper helper, String city, String palette) {
        Map<ResourceLocation, List<Layer>> wounds = GameTestKit.kingdom(helper.getLevel(), city).wounds() instanceof ByRank ranks ? ranks.templates() : Map.of();
        helper.assertTrue(wounds.keySet().equals(HOMES.get(city).stream().map(WorksGameTests::id).collect(Collectors.toSet())), "wounds for " + wounds.keySet());
        Set<Torn> all = new LinkedHashSet<>();
        wounds.forEach((home, layers) -> layers.forEach(layer -> {
            layer.first().forEach(option -> all.add(new Torn(city, palette, home, GameTestKit.outfit(helper.getLevel(), city, home, 0), option.apply())));
            for (int turn = 0; turn < layer.options().size(); turn++) {
                List<ResourceLocation> outfit = GameTestKit.outfit(helper.getLevel(), city, home, turn);
                layer.options().get(turn).stream().filter(option -> !option.apply().isEmpty()).forEach(option -> all.add(new Torn(city, palette, home, outfit, option.apply())));
            }
        }));
        return List.copyOf(all);
    }

    private static void aSpread(GameTestHelper helper, String palette, List<String> palettes, TornBody body) {
        List<Torn> all = allTorn(helper, "dominion", palette);
        BlockPos start = helper.absolutePos(BlockPos.ZERO).atY(0).offset(4096, 0, 0);
        for (int i = palettes.indexOf(palette); i < all.size(); i += palettes.size()) {
            body.accept(all.get(i), Rotation.values()[i / palettes.size() % 4], start.offset(0, 0, i * PLOT));
        }
    }

    private static void eachTorn(GameTestHelper helper, String city, BiConsumer<Torn, BlockPos> body) {
        List<Torn> all = allTorn(helper, city, city);
        BlockPos start = helper.absolutePos(BlockPos.ZERO).atY(0).offset(4096, 0, GameTestKit.PALETTES.indexOf(city) * PLOTS * PLOT);
        for (int i = 0; i < all.size(); i++) {
            body.accept(all.get(i), start.offset(0, 0, i * PLOT));
        }
        helper.succeed();
    }

    private static KingdomBuildingPiece home(ServerLevel level, Torn torn, Rotation rotation, BlockPos corner, boolean whole) {
        BlockPos pos = KingdomBuildingPiece.anchor(level.getStructureManager(), torn.home(), rotation, corner.getX(), corner.getY(), corner.getZ());
        return new KingdomBuildingPiece(level.getStructureManager(), level.registryAccess(), torn.home(), pos, rotation, Constants.MOD_ID + ":palette/" + torn.palette(), "residential#0",
                EnumSet.allOf(Side.class), torn.outfits(), whole ? List.of() : torn.wounds());
    }

    private static BoundingBox withGarden(StructurePiece piece) {
        BoundingBox box = piece.getBoundingBox();
        return new BoundingBox(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY() + OVER_THE_ROOF, box.maxZ());
    }

    private static void draw(ServerLevel level, StructurePiece piece) {
        BlockPos middle = piece.getBoundingBox().getCenter();
        piece.postProcess(level, level.structureManager(), level.getChunkSource().getGenerator(), level.getRandom(), withGarden(piece), new ChunkPos(middle), middle);
    }

    private static Set<BlockPos> toClose(KingdomBuildingPiece piece) {
        return piece.gaps().entrySet().stream().filter(entry -> !entry.getValue().placeholder().is(entry.getValue().left().getBlock())).map(Map.Entry::getKey).collect(Collectors.toSet());
    }

    private static void drawLit(ServerLevel level, StructurePiece piece) {
        clear(level, withGarden(piece));
        draw(level, piece);
        Set<BlockPos> dark = piece instanceof KingdomBuildingPiece home ? Set.copyOf(home.staysDark()) : Set.of();
        BlockPos.betweenClosedStream(withGarden(piece)).forEach(spot -> {
            BlockState state = level.getBlockState(spot);
            level.setBlock(spot, state.trySetValue(BlockStateProperties.LIT, !dark.contains(spot)), IN_PLACE);
        });
    }

    private static void clear(ServerLevel level, BoundingBox box) {
        BlockPos.betweenClosedStream(box).forEach(spot -> level.setBlock(spot, Blocks.AIR.defaultBlockState(), IN_PLACE));
    }

    private static Map<BlockPos, BlockState> states(ServerLevel level, BoundingBox box) {
        return BlockPos.betweenClosedStream(box).map(BlockPos::immutable).collect(Collectors.toMap(spot -> spot, level::getBlockState));
    }

    private static Upkeep upkeep(String city) {
        return FolkTheme.Loader.INSTANCE.get(city).works().orElseThrow();
    }

    private static void mendAll(GameTestHelper helper, KingdomBuildingPiece piece, String city) {
        mendAll(helper, piece, upkeep(city));
    }

    private static void mendAll(GameTestHelper helper, KingdomBuildingPiece piece, Upkeep upkeep) {
        Mending mending = new Mending(piece, upkeep);
        for (int i = 0; i < PATIENCE && !mending.isDone(1, 1); i++) {
            mending.clean(helper.getLevel(), 1, 1);
        }
        helper.assertTrue(mending.isDone(1, 1), piece.templateName() + " is never mended");
    }

    private static void wholeAgain(GameTestHelper helper, Torn torn, Rotation rotation, BlockPos corner) {
        ServerLevel level = helper.getLevel();
        KingdomBuildingPiece never = home(level, torn, rotation, corner, true);
        BoundingBox box = withGarden(never);
        drawLit(level, never);
        Map<BlockPos, BlockState> built = states(level, box);
        mendAll(helper, never, torn.city());
        Map<BlockPos, BlockState> wanted = states(level, box);

        KingdomBuildingPiece piece = home(level, torn, rotation, corner, false);
        drawLit(level, piece);
        Map<BlockPos, BlockState> open = states(level, box);
        List<BlockPos> holes = toClose(piece).stream().filter(pos -> open.get(pos).isAir()).toList();
        helper.assertTrue(holes.size() > 4 && holes.stream().noneMatch(pos -> built.get(pos).isAir()), torn + " " + rotation + " isn't torn");
        mendAll(helper, piece, torn.city());
        states(level, box).forEach((pos, now) -> helper.assertTrue(now == wanted.get(pos), torn + " " + rotation + " has " + now + " at " + pos.subtract(corner) + ", wanted " + wanted.get(pos)));
        clear(level, box);
    }

    private static void nothingLeftBehind(GameTestHelper helper, Torn torn, BlockPos corner) {
        ServerLevel level = helper.getLevel();
        List<Map<BlockPos, BlockState>> rebuilt = new ArrayList<>();
        Set<BlockPos> dark = Set.copyOf(home(level, torn, Rotation.NONE, corner, true).staysDark());
        Map<BlockPos, BlockState> dead = Map.of();
        for (boolean whole : new boolean[]{true, false}) {
            KingdomBuildingPiece piece = home(level, torn, Rotation.NONE, corner, whole);
            BoundingBox box = withGarden(piece);
            KingdomGlowPiece glows = new KingdomGlowPiece("residential#0", piece.ownGlows());
            clear(level, box);
            draw(level, piece);
            GameTestKit.draw(level, glows);
            dead = states(level, box);
            QuarterState quarter = new QuarterState("residential#0", "residential", box.getCenter(), List.of(box), piece.deadLights(), piece.dryBasins(), Set.copyOf(piece.staysDark()), glows.glows(), List.of());
            for (int stage : new int[]{2, KingdomRevivalData.REBUILT}) {
                quarter.setRevivalStage(stage);
                quarter.chunks().forEach(chunk -> KingdomRevival.applyQuarterPass(level, level.getChunk(chunk.x, chunk.z), quarter, false));
                if (stage != KingdomRevivalData.REBUILT) {
                    mendAll(helper, piece, torn.city());
                    new Mending(piece, upkeep(torn.city())).hang(level, upkeep(torn.city()).adds().getOrDefault(torn.home(), List.of()));
                }
            }
            rebuilt.add(states(level, box));
            clear(level, box);
        }
        Map<BlockPos, BlockState> wanted = rebuilt.getFirst();
        Map<BlockPos, BlockState> mended = rebuilt.getLast();
        long ruined = dead.entrySet().stream().filter(cell -> cell.getValue() != mended.get(cell.getKey())).count();
        helper.assertTrue(ruined > 50, torn + " was hardly broken, only " + ruined);
        mended.forEach((pos, now) -> helper.assertTrue(now == wanted.get(pos) || dark.contains(pos) && now.is(wanted.get(pos).getBlock()), torn + " has " + now + " at " + pos.subtract(corner) + " when it's rebuilt, wanted " + wanted.get(pos)));
        helper.assertTrue(mended.values().stream().noneMatch(now -> now.is(Blocks.DEAD_BUSH) || now.is(BlockTags.WALL_CORALS) || now.is(Mending.WEATHERED)), torn + " still looks dead");
    }

    private static Set<Block> blocks(Collection<ResourceLocation> ids) {
        return ids.stream().map(BuiltInRegistries.BLOCK::get).collect(Collectors.toSet());
    }

    private static List<BlockState> inItsStyle(GameTestHelper helper, Torn torn, Rotation rotation, BlockPos corner) {
        ServerLevel level = helper.getLevel();
        Upkeep upkeep = upkeep(torn.city());
        KingdomBuildingPiece piece = home(level, torn, rotation, corner, false);
        BoundingBox box = withGarden(piece);
        Set<Block> worn = blocks(upkeep.worn().keySet());
        Set<Block> bands = piece.paintedAs(level.registryAccess(), VaelithBlocks.PLACEHOLDER_TRIM_STAIRS.get());
        String ctx = torn + " " + rotation;
        drawLit(level, piece);
        helper.assertTrue(states(level, box).values().stream().filter(state -> worn.contains(state.getBlock())).count() > 50, ctx + " isn't worn");
        List<BlockState> shutters = new ArrayList<>(shutters(level, box));
        mendAll(helper, piece, upkeep);
        new Mending(piece, upkeep).hang(level, upkeep.adds().getOrDefault(torn.home(), List.of()));
        states(level, box).forEach((pos, now) -> helper.assertTrue(!worn.contains(now.getBlock()), ctx + " still has " + now + " at " + pos.subtract(corner)));
        shutters.addAll(shutters(level, box));
        upkeep.adds().getOrDefault(torn.home(), List.of()).stream().flatMap(List::stream).map(fixture -> level.getBlockState(piece.toWorld(fixture.pos()))).filter(now -> now.getBlock() instanceof StairBlock)
                .forEach(now -> helper.assertTrue(bands.contains(now.getBlock()), ctx + " got " + now));
        clear(level, box);
        return shutters;
    }

    private static List<BlockState> shutters(ServerLevel level, BoundingBox box) {
        return states(level, box).values().stream().filter(state -> state.getBlock() instanceof TrapDoorBlock).toList();
    }

    private static void mendedAsBefore(GameTestHelper helper, Torn torn, Rotation rotation, BlockPos corner) {
        ServerLevel level = helper.getLevel();
        Upkeep upkeep = upkeep(torn.city());
        Map<ResourceLocation, ResourceLocation> clean = new HashMap<>(upkeep.clean());
        clean.remove(BuiltInRegistries.BLOCK.getKey(VaelithBlocks.PLACEHOLDER_PILLAR.get()));
        Upkeep before = new Upkeep(upkeep.postedBy(), clean, Map.of(), upkeep.loads(), upkeep.adds(), upkeep.builders(), upkeep.flanks(), upkeep.hut());
        StructurePieceSerializationContext context = StructurePieceSerializationContext.fromLevel(level);
        KingdomBuildingPiece piece = new KingdomBuildingPiece(context, home(level, torn, rotation, corner, false).createTag(context));
        BoundingBox box = withGarden(piece);
        List<Map<BlockPos, BlockState>> mended = new ArrayList<>();
        for (Upkeep each : List.of(before, upkeep)) {
            drawLit(level, piece);
            mendAll(helper, piece, each);
            new Mending(piece, each).hang(level, each.adds().getOrDefault(torn.home(), List.of()));
            mended.add(states(level, box));
        }
        Set<Block> styled = blocks(Stream.concat(upkeep.worn().keySet().stream(), upkeep.worn().values().stream()).filter(id -> id.getNamespace().equals("minecraft")).toList());
        styled.add(Blocks.DARK_OAK_TRAPDOOR);
        mended.getLast().forEach((pos, now) -> helper.assertTrue(now == mended.getFirst().get(pos) && !styled.contains(now.getBlock()),
                torn + " " + rotation + " got " + now + " at " + pos.subtract(corner) + ", it was " + mended.getFirst().get(pos)));
        clear(level, box);
    }

    private static void livedIn(GameTestHelper helper, Torn torn, Rotation rotation, BlockPos corner) {
        ServerLevel level = helper.getLevel();
        FolkTheme.Site site = FolkTheme.Loader.INSTANCE.get(torn.city()).sites().get(torn.home());
        KingdomBuildingPiece piece = home(level, torn, rotation, corner, false);
        BoundingBox box = withGarden(piece);
        drawLit(level, piece);
        KingdomRecord record = new KingdomRecord(torn.city() + ":torn", torn.city(), box.getCenter(), new BoundingBox(box.getCenter()), new QuarterState("landmark", "palace", box.getCenter(), List.of()),
                Map.of("residential#0", new QuarterState("residential#0", "residential", box.getCenter(), List.of(box))));
        FolkTheme bare = BelongingsGameTests.bare(helper, torn.city());
        Works works = new Works(level, record, bare, List.of(piece), Commission.Loader.INSTANCE);
        site.homes().forEach(bed -> works.furnish(level, bare, piece.toWorld(bed.pos())));
        Belongings.put(level, site.belongings().stream().map(spot -> new Belongings.Choice(spot, Blocks.STONE)).toList(), piece::toWorld, rotation);
        Runnable check = () -> {
            site.furniture().stream().flatMap(List::stream).forEach(fixture -> {
                BlockState wanted = NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(), fixture.block());
                BlockState now = level.getBlockState(piece.toWorld(fixture.pos()));
                helper.assertTrue(now.is(wanted.getBlock()) || now.is(Blocks.STONE), torn + " " + rotation + " has " + now + " at " + fixture.pos() + ", wanted " + wanted);
            });
            site.belongings().forEach(spot -> helper.assertTrue(level.getBlockState(piece.toWorld(spot.pos())).is(Blocks.STONE), torn + " " + rotation + " has " + level.getBlockState(piece.toWorld(spot.pos())) + " at " + spot));
        };
        check.run();
        mendAll(helper, piece, torn.city());
        check.run();
        clear(level, box);
    }

    private static void spareTheHole(GameTestHelper helper, Torn torn, BlockPos corner) {
        ServerLevel level = helper.getLevel();
        KingdomBuildingPiece piece = home(level, torn, Rotation.NONE, corner, false);
        drawLit(level, piece);
        List<BlockPos> open = toClose(piece).stream().filter(pos -> level.getBlockState(pos).isAir()).sorted().toList();
        BlockPos planks = open.getFirst();
        BlockPos chest = open.getLast();
        level.setBlock(planks, Blocks.OAK_PLANKS.defaultBlockState(), IN_PLACE);
        level.setBlock(chest, Blocks.CHEST.defaultBlockState(), IN_PLACE);
        ((ChestBlockEntity) level.getBlockEntity(chest)).setItem(3, VaelithBlocks.DOMINION_BANNER.get().asItem().getDefaultInstance());
        Tag inside = level.getBlockEntity(chest).saveWithFullMetadata(level.registryAccess());
        mendAll(helper, piece, torn.city());
        helper.assertTrue(level.getBlockState(planks) == Blocks.OAK_PLANKS.defaultBlockState(), torn + " put " + level.getBlockState(planks) + " over a player's planks");
        helper.assertTrue(level.getBlockState(chest).is(Blocks.CHEST) && inside.equals(level.getBlockEntity(chest).saveWithFullMetadata(level.registryAccess())), torn + " touched a player's chest");
        open.stream().filter(pos -> !pos.equals(planks) && !pos.equals(chest)).forEach(pos ->
                helper.assertTrue(!level.getBlockState(pos).isAir(), torn + " still has a hole at " + pos.subtract(corner)));
        clear(level, withGarden(piece));
    }

    private static void spareThePlants(GameTestHelper helper, String city, int plants, Built built) {
        ServerLevel level = helper.getLevel();
        BlockPos corner = helper.absolutePos(BlockPos.ZERO).atY(0).offset(4096 + PLOT, 0, 0);
        StructurePiece piece = built.at(level, corner, Constants.MOD_ID + ":palette/" + city);
        Mendable part = (Mendable) piece;
        clear(level, piece.getBoundingBox());
        GameTestKit.draw(level, piece);
        Map<Block, Block> clean = new HashMap<>();
        upkeep(city).clean().forEach((from, to) -> clean.put(BuiltInRegistries.BLOCK.get(from), BuiltInRegistries.BLOCK.get(to)));
        Map<BlockPos, Block> spots = part.placeholders(clean.keySet());
        List<BlockPos> worn = spots.keySet().stream().filter(pos -> level.getBlockState(pos).is(Mending.WEATHERED)).sorted().toList();
        helper.assertTrue(worn.size() > plants, "only " + worn.size() + " weathered blocks to begin with");
        helper.assertTrue(plants > 0 || worn.stream().anyMatch(pos -> level.getBlockState(pos).is(Blocks.GLOW_LICHEN)), "no lichen of the city's");
        Map<BlockPos, BlockState> own = new HashMap<>();
        List<Block> brought = List.of(Blocks.GLOW_LICHEN, Blocks.DEAD_BUSH, Blocks.COARSE_DIRT);
        for (int i = 0; i < plants; i++) {
            own.put(worn.get(i), brought.get(i).defaultBlockState());
        }
        own.forEach((pos, state) -> level.setBlock(pos, state, IN_PLACE));

        if (piece instanceof KingdomBuildingPiece building) {
            mendAll(helper, building, city);
        } else {
            Sweep sweep = new Sweep(part, upkeep(city));
            for (int i = 0; i < PATIENCE && !sweep.isDone(); i++) {
                sweep.clean(level);
            }
            helper.assertTrue(sweep.isDone(), "never swept");
        }
        own.forEach((pos, state) -> helper.assertTrue(level.getBlockState(pos) == state, "a player's " + state + " became " + level.getBlockState(pos)));
        worn.stream().filter(pos -> !own.containsKey(pos)).forEach(pos ->
                helper.assertTrue(level.getBlockState(pos).is(clean.get(spots.get(pos))), level.getBlockState(pos) + " in place of " + clean.get(spots.get(pos))));
        clear(level, piece.getBoundingBox());
        helper.succeed();
    }

    private static void waitForThePlayer(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ResourceLocation home = id(HOMES.get("dominion").getFirst());
        List<ResourceLocation> wounds = GameTestKit.kingdom(level, "dominion").wounds().looks().get(home).getFirst().apply();
        KingdomBuildingPiece piece = home(level, new Torn("dominion", "dominion", home, List.of(), wounds), Rotation.NONE, helper.absolutePos(new BlockPos(4, 1, 4)), false);
        drawLit(level, piece);
        List<BlockPos> open = toClose(piece).stream().filter(pos -> level.getBlockState(pos).isAir()).sorted().toList();
        BlockPos stand = open.get(open.size() / 2);
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.moveTo(Vec3.atBottomCenterOf(stand));
        Mending mending = new Mending(piece, upkeep("dominion"));
        for (int i = 0; i < PATIENCE; i++) {
            mending.clean(level, 1, 1);
        }
        boolean waited = !mending.isDone(1, 1) && level.getBlockState(stand).isAir();
        level.getServer().getPlayerList().remove(player);
        helper.assertTrue(waited, "walled the player in");
        for (int i = 0; i < PATIENCE && !mending.isDone(1, 1); i++) {
            mending.clean(level, 1, 1);
        }
        helper.assertTrue(mending.isDone(1, 1), "still waits after the player left");
        open.forEach(pos -> helper.assertTrue(!level.getBlockState(pos).isAir(), "still has a hole at " + helper.relativePos(pos)));
        helper.succeed();
    }

    private static void mend(GameTestHelper helper, Site site, Rotation rotation) {
        ServerLevel level = helper.getLevel();
        ResourceLocation template = id(site.building());
        String palette = Constants.MOD_ID + ":palette/" + site.city();
        BlockPos corner = helper.absolutePos(BlockPos.ZERO).atY(0).offset(0, 0, -512 - (SITES.indexOf(site) * 4 + rotation.ordinal()) * 64);
        BlockPos pos = KingdomBuildingPiece.anchor(level.getStructureManager(), template, rotation, corner.getX(), corner.getY(), corner.getZ());
        KingdomBuildingPiece piece = new KingdomBuildingPiece(level.getStructureManager(), level.registryAccess(), template, pos, rotation, palette, "residential#0");
        BoundingBox box = piece.getBoundingBox();
        KingdomBuildingPiece.put(level, template, box, rotation, palette);

        Upkeep upkeep = FolkTheme.Loader.INSTANCE.get(site.city()).works().orElseThrow();
        Set<Block> weatherable = new HashSet<>();
        upkeep.clean().keySet().forEach(block -> weatherable.add(BuiltInRegistries.BLOCK.get(block)));
        Map<BlockPos, Block> walls = piece.placeholders(weatherable);
        List<BlockPos> worn = walls.keySet().stream().filter(wall -> level.getBlockState(wall).is(Mending.WEATHERED)).sorted().toList();
        helper.assertTrue(worn.size() > site.worn(), "only " + worn.size() + " weathered blocks to begin with");
        List<BlockPos> empty = BlockPos.betweenClosedStream(box).filter(spot -> level.getBlockState(spot).isAir()).map(BlockPos::immutable).toList();

        List<List<Fixture>> groups = upkeep.adds().getOrDefault(template, List.of());
        Set<BlockPos> hangs = groups.stream().flatMap(List::stream).map(fixture -> piece.toWorld(fixture.pos())).collect(Collectors.toSet());
        List<BlockPos> bare = worn.stream().filter(wall -> Direction.stream().noneMatch(side -> hangs.contains(wall.relative(side)))).toList();
        BlockPos hole = bare.getFirst();
        BlockPos door = bare.get(bare.size() / 2);
        BlockPos chest = bare.getLast();
        BlockPos own = empty.getLast();
        level.setBlock(hole, Blocks.AIR.defaultBlockState(), 2);
        level.setBlock(door, Blocks.OAK_PLANKS.defaultBlockState(), 2);
        level.setBlock(chest, Blocks.CHEST.defaultBlockState(), 2);
        ((ChestBlockEntity) level.getBlockEntity(chest)).setItem(3, VaelithBlocks.DOMINION_BANNER.get().asItem().getDefaultInstance());
        level.setBlock(own, VaelithBlocks.CRACKED_ANCIENT_STONE_BRICKS.get().defaultBlockState(), 2);

        BlockPos taken = groups.isEmpty() ? null : piece.toWorld(groups.get(rotation.ordinal() % groups.size()).getFirst().pos());
        if (taken != null) {
            level.setBlock(taken, Blocks.GLASS.defaultBlockState(), 2);
        }
        Map<BlockPos, BlockState> before = new HashMap<>();
        Map<BlockPos, Tag> contents = new HashMap<>();
        BlockPos.betweenClosedStream(box).map(BlockPos::immutable).forEach(spot -> {
            before.put(spot, level.getBlockState(spot));
            if (level.getBlockEntity(spot) != null) {
                contents.put(spot, level.getBlockEntity(spot).saveWithFullMetadata(level.registryAccess()));
            }
        });

        Mending half = new Mending(piece, upkeep);
        for (int share = 1; share <= SHARES / 2; share++) {
            while (!half.isDone(share, SHARES)) {
                half.clean(level, share, SHARES);
            }
        }
        helper.assertTrue(worn.stream().anyMatch(wall -> level.getBlockState(wall).is(Mending.WEATHERED)), "half the loads mended all of it");
        Mending rest = new Mending(piece, upkeep);
        while (!rest.isDone(SHARES, SHARES)) {
            rest.clean(level, SHARES, SHARES);
        }
        rest.hang(level, groups);

        Map<BlockPos, BlockState> hung = new HashMap<>();
        groups.stream().filter(group -> group.stream().noneMatch(fixture -> piece.toWorld(fixture.pos()).equals(taken))).flatMap(List::stream).forEach(fixture ->
                hung.put(piece.toWorld(fixture.pos()), NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(), fixture.block()).rotate(rotation)));
        before.forEach((spot, was) -> {
            BlockState now = level.getBlockState(spot);
            String ctx = site + " " + rotation + " " + spot.subtract(corner) + " was " + was + ", is " + now;
            if (hung.containsKey(spot)) {
                helper.assertTrue(now.is(hung.get(spot).getBlock()), ctx + ", wanted " + hung.get(spot));
            } else if (walls.containsKey(spot) && was.is(Mending.WEATHERED)) {
                helper.assertTrue(BuiltInRegistries.BLOCK.getKey(now.getBlock()).equals(upkeep.clean().get(BuiltInRegistries.BLOCK.getKey(walls.get(spot)))), ctx);
            } else {
                helper.assertTrue(now == was || now.is(was.getBlock()) && hung.keySet().stream().anyMatch(light -> light.distManhattan(spot) == 1), ctx);
            }
        });
        contents.forEach((spot, was) -> helper.assertTrue(was.equals(level.getBlockEntity(spot).saveWithFullMetadata(level.registryAccess())), "touched what's in " + spot.subtract(corner)));
        helper.assertTrue(level.getBlockState(own).is(Mending.WEATHERED), "cleaned a brick that isn't the city's");
        BlockPos.betweenClosedStream(box).forEach(spot -> {
            level.setBlock(spot, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        });
        helper.succeed();
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, path);
    }
}
