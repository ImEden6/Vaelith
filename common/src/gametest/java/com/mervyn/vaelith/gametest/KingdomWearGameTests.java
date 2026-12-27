package com.mervyn.vaelith.gametest;

import com.mervyn.vaelith.Constants;
import com.mervyn.vaelith.block.LampBlock;
import com.mervyn.vaelith.folk.FolkTheme;
import com.mervyn.vaelith.folk.Mending;
import com.mervyn.vaelith.registry.VaelithBlocks;
import com.mervyn.vaelith.revival.EngineRegistry;
import com.mervyn.vaelith.revival.KingdomRevival;
import com.mervyn.vaelith.revival.KingdomRevivalData.EngineStatus;
import com.mervyn.vaelith.revival.KingdomRevivalData.KingdomRecord;
import com.mervyn.vaelith.revival.KingdomRevivalData.QuarterState;
import com.mervyn.vaelith.worldgen.kingdom.Crates;
import com.mervyn.vaelith.worldgen.kingdom.KingdomGround;
import com.mervyn.vaelith.worldgen.kingdom.KingdomGroundPiece;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Lamp;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Point;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Rect;
import com.mervyn.vaelith.worldgen.kingdom.KingdomStructure;
import com.mervyn.vaelith.worldgen.kingdom.KingdomWearPiece;
import com.mervyn.vaelith.worldgen.kingdom.SpanPlanner;
import com.mervyn.vaelith.worldgen.kingdom.WearSet;
import com.mervyn.vaelith.worldgen.kingdom.WearSet.Part;
import com.mervyn.vaelith.worldgen.kingdom.WearSet.Paving;
import com.mervyn.vaelith.worldgen.kingdom.WearSet.Prop;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestGenerator;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CarpetBlock;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static com.mervyn.vaelith.gametest.GameTestKit.FLOOR;
import static com.mervyn.vaelith.gametest.GameTestKit.PALETTES;
import static com.mervyn.vaelith.gametest.GameTestKit.test;

public class KingdomWearGameTests {

    private static final Map<Rotation, BlockPos> CORNERS = Map.of(
            Rotation.NONE, new BlockPos(1, 2, 1), Rotation.CLOCKWISE_90, new BlockPos(5, 2, 1),
            Rotation.CLOCKWISE_180, new BlockPos(6, 2, 5), Rotation.COUNTERCLOCKWISE_90, new BlockPos(1, 2, 6));

    private static final TagKey<Block> NO_CRATES = crates("no_crates");
    private static final TagKey<Block> CRATES = crates("crates");
    private static final TagKey<Block> MORE_CRATES = crates("more_crates");

    @GameTestGenerator
    public static Collection<TestFunction> tests() {
        List<TestFunction> tests = new ArrayList<>();
        tests.add(test("beehives_turn_with_their_garden", FLOOR, 20, KingdomWearGameTests::hivesTurn));
        for (String city : PALETTES) {
            tests.add(test(city + "_wear_fits_its_place", FLOOR, 20, helper -> fitsItsPlace(helper, city)));
            tests.add(test(city + "_props_stand", FLOOR, 20, helper -> propsStand(helper, city)));
            tests.add(test(city + "_props_change_with_the_city", FLOOR, 20, helper -> propsChange(helper, city)));
        }
        tests.add(test("trees_grow_back_in_every_turn", FLOOR, 20, KingdomWearGameTests::treesGrowBack));
        tests.add(test("street_groups_change_with_the_city", FLOOR, 20, helper -> eachStage(helper, sites(helper.getLevel()))));
        tests.add(test("yard_corners_change_with_the_city", FLOOR, 20, helper -> eachStage(helper, yards(helper.getLevel()).purposes().stream().flatMap(List::stream).toList())));
        tests.add(test("beds_bloom_in_every_turn", FLOOR, 20, KingdomWearGameTests::bedsBloom));
        tests.add(test("beds_bloom_on_mended_soil", FLOOR, 20, KingdomWearGameTests::mendedSoilBlooms));
        tests.add(test("rubble_is_carted_off", FLOOR, 20, KingdomWearGameTests::rubbleGoes));
        tests.add(test("yards_turn_green", FLOOR, 20, KingdomWearGameTests::yardsTurnGreen));
        tests.add(test("spans_are_mended", FLOOR, 20, KingdomWearGameTests::spansAreMended));
        tests.add(test("street_groups_leave_what_a_player_put_there", FLOOR, 20, KingdomWearGameTests::groupsSpareThePlayer));
        tests.add(test("stalls_without_crates_stay_as_drawn", FLOOR, 20, KingdomWearGameTests::stallsStayAsDrawn));
        tests.add(test("stalls_get_crates", FLOOR, 20, KingdomWearGameTests::stallsGetCrates));
        tests.add(test("crates_come_off_a_list", FLOOR, 20, KingdomWearGameTests::cratesComeOffAList));
        tests.add(test("stalls_outlive_their_mods", FLOOR, 20, KingdomWearGameTests::stallsOutliveTheirMods));
        tests.add(test("stalls_saved_before_crates_stay_plain", FLOOR, 20, KingdomWearGameTests::oldStallsStayPlain));
        tests.add(test("stalls_leave_what_a_player_put_there", FLOOR, 20, KingdomWearGameTests::stallsSpareThePlayer));
        tests.add(test("street_lamps_stand_as_drawn", FLOOR, 20, KingdomWearGameTests::streetLampsStand));
        tests.add(test("street_lamps_light_with_their_quarter", FLOOR, 20, KingdomWearGameTests::lampsLightWithTheirQuarter));
        tests.add(test("props_leave_what_a_player_put_there", FLOOR, 20, KingdomWearGameTests::propsSpareThePlayer));
        return tests;
    }

    static KingdomStructure kingdom(ServerLevel level, String city) {
        return (KingdomStructure) level.registryAccess().registryOrThrow(Registries.STRUCTURE)
                .getOrThrow(ResourceKey.create(Registries.STRUCTURE, new ResourceLocation(Constants.MOD_ID, city + "_kingdom")));
    }

    static List<Prop> roadsides(ServerLevel level, String city) {
        WearSet wear = kingdom(level, city).wear().orElseThrow();
        return wear.roadsides().stream().map(prop -> new Prop(prop.dead(), prop.revived(), prop.rebuilt(), Optional.of(new Paving(wear.paving(), wear.mendedPaving())))).toList();
    }

    private static List<Prop> props(ServerLevel level, String city) {
        WearSet wear = kingdom(level, city).wear().orElseThrow();
        List<Prop> props = new ArrayList<>(roadsides(level, city));
        props.add(wear.fallenLamp());
        wear.litter().forEach(parts -> props.add(new Prop(parts, List.of(), List.of(), Optional.empty())));
        return props;
    }

    private static List<List<Part>> stages(Prop prop) {
        return List.of(prop.dead(), prop.revived(), prop.rebuilt());
    }

    private static void fitsItsPlace(GameTestHelper helper, String city) {
        KingdomStructure kingdom = kingdom(helper.getLevel(), city);
        WearSet wear = kingdom.wear().orElseThrow();
        helper.assertTrue(wear.paving() != wear.mendedPaving(), "the paving never gets mended");
        wear.roadsides().forEach(prop -> {
            helper.assertFalse(prop.revived().isEmpty() || prop.rebuilt().isEmpty(), "a prop goes for good, " + prop);
            stages(prop).forEach(parts -> fits(helper, parts, new BoundingBox(0, 0, 0, 4, 2, 2)));
        });
        Prop lamp = wear.fallenLamp();
        fits(helper, lamp.dead(), new BoundingBox(0, 0, 0, 4, 1, 1));
        int lantern = kingdom.lamp().stream().mapToInt(part -> part.pos().getY()).max().orElseThrow();
        fits(helper, lamp.revived(), new BoundingBox(0, 0, 0, 0, lantern, 0));
        helper.assertTrue(lamp.revived().stream().anyMatch(part -> part.pos().getY() == lantern && part.block().getValue(LampBlock.LIT)), "the lamp put back up has no light at " + lantern);
        helper.assertTrue(lamp.rebuilt().equals(lamp.revived()), "rebuilding changes the lamp");
        wear.litter().forEach(parts -> {
            fits(helper, parts, new BoundingBox(0, 0, 0, 3, 1, 1));
            helper.assertTrue(parts.stream().filter(part -> part.pos().getY() > 0).allMatch(part -> part.pos().getZ() == 0), "a heap is high at the front");
        });
        lamp.dead().stream().filter(part -> part.pos().getZ() == 1)
                .forEach(part -> helper.assertTrue(part.block().getBlock() instanceof CarpetBlock, "the middle lane has " + part));
        props(helper.getLevel(), city).stream().flatMap(prop -> prop.dead().stream()).forEach(part -> helper.assertTrue(part.block().getLightEmission() == 0, "light in the dead city, " + part));
        BlockState worn = wear.paving().defaultBlockState();
        helper.assertTrue(worn.is(Mending.WEATHERED), "nobody mends " + worn);
        helper.succeed();
    }

    private static void fits(GameTestHelper helper, List<Part> parts, BoundingBox room) {
        Set<BlockPos> taken = new HashSet<>();
        for (Part part : parts) {
            helper.assertTrue(room.isInside(part.pos()), part + " is outside " + room);
            helper.assertTrue(taken.add(part.pos()), "two blocks at " + part.pos());
        }
    }

    private static void propsStand(GameTestHelper helper, String city) {
        ServerLevel level = helper.getLevel();
        BlockPos at = helper.absolutePos(new BlockPos(1, 2, 1));
        for (Prop prop : props(level, city)) {
            for (List<Part> parts : stages(prop)) {
                parts.forEach(part -> level.setBlock(at.offset(part.pos()), part.block(), Block.UPDATE_CLIENTS));
                for (Part part : parts) {
                    BlockPos pos = at.offset(part.pos());
                    BlockState state = level.getBlockState(pos);
                    helper.assertTrue(state == part.block() && state.canSurvive(level, pos) && Block.updateFromNeighbourShapes(state, level, pos).is(state.getBlock()), part + " doesn't stand");
                }
                clear(helper);
            }
        }
        helper.succeed();
    }

    private static void clear(GameTestHelper helper) {
        BlockPos.betweenClosed(helper.absolutePos(new BlockPos(0, 2, 0)), helper.absolutePos(new BlockPos(7, 6, 7)))
                .forEach(pos -> helper.getLevel().setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE));
        BlockPos.betweenClosed(helper.absolutePos(new BlockPos(0, 1, 0)), helper.absolutePos(new BlockPos(7, 1, 7)))
                .forEach(pos -> helper.getLevel().setBlock(pos, Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS));
    }

    private static void propsChange(GameTestHelper helper, String city) {
        ServerLevel level = helper.getLevel();
        for (Prop prop : props(level, city)) {
            CORNERS.forEach((rotation, corner) -> {
                clear(helper);
                BlockPos at = helper.absolutePos(corner);
                KingdomWearPiece piece = lay(helper, at, rotation, prop);
                Set<BlockPos> paved = blocks(helper, prop.paving().map(Paving::worn));
                stands(helper, at, rotation, prop.dead());
                helper.assertTrue(piece.dress(level, KingdomWearPiece.DEAD, KingdomWearPiece.REVIVED) == KingdomWearPiece.REVIVED, "didn't get to the second stage, " + prop);
                stands(helper, at, rotation, prop.revived());
                helper.assertTrue(blocks(helper, prop.paving().map(Paving::worn)).equals(paved), "mended the paving too early");
                helper.assertTrue(piece.dress(level, KingdomWearPiece.REVIVED, KingdomWearPiece.REBUILT) == KingdomWearPiece.REBUILT, "didn't get to the third stage, " + prop);
                stands(helper, at, rotation, prop.rebuilt());
                if (prop.paving().isPresent()) {
                    helper.assertTrue(paved.size() >= 15, "only " + paved.size() + " slabs");
                    helper.assertTrue(blocks(helper, prop.paving().map(Paving::mended)).equals(paved), "left some paving");
                }
            });
        }
        clear(helper);
        helper.succeed();
    }

    private static void hivesTurn(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos at = helper.absolutePos(new BlockPos(4, 2, 4));
        List<Part> hive = List.of(new Part(BlockPos.ZERO, Blocks.BEEHIVE.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.SOUTH)));
        for (Rotation rotation : Rotation.values()) {
            clear(helper);
            KingdomWearPiece piece = new KingdomWearPiece(at, rotation, "garrison#0", new Prop(hive, hive, hive, Optional.empty()));
            paint(level, piece, piece.getBoundingBox(), at);
            for (int stage = KingdomWearPiece.DEAD; stage < KingdomWearPiece.REBUILT; stage++) {
                Direction facing = level.getBlockState(at).getValue(BlockStateProperties.HORIZONTAL_FACING);
                helper.assertTrue(facing == rotation.rotate(Direction.SOUTH), "a hive turned by " + rotation + " faces " + facing + " at stage " + stage);
                helper.assertTrue(piece.dress(level, stage, stage + 1) == stage + 1, "the hive stays at " + stage);
            }
            piece.clear(level, KingdomWearPiece.REBUILT);
        }
        clear(helper);
        helper.succeed();
    }

    private static void treesGrowBack(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos at = helper.absolutePos(new BlockPos(4, 2, 4));
        for (String city : PALETTES) {
            WearSet wear = kingdom(level, city).wear().orElseThrow();
            Stream<Prop> planted = wear.sites().stream().filter(spots -> spots.where() == WearSet.Where.GARDEN).flatMap(spots -> spots.props().stream());
            for (Prop tree : Stream.concat(wear.trees().stream(), planted).distinct().toList()) {
                for (Rotation rotation : Rotation.values()) {
                    clear(helper);
                    BlockPos.betweenClosed(at.offset(-1, -1, -1), at.offset(1, -1, 1)).forEach(pos -> level.setBlockAndUpdate(pos, Blocks.MOSS_BLOCK.defaultBlockState()));
                    KingdomWearPiece piece = new KingdomWearPiece(at, rotation, "garrison#0", tree);
                    paint(level, piece, piece.getBoundingBox(), at);
                    helper.assertTrue(piece.standing(level, KingdomWearPiece.DEAD).size() == tree.dead().size(), city + " has half a dead tree, " + rotation);
                    helper.assertTrue(piece.dress(level, KingdomWearPiece.DEAD, KingdomWearPiece.REBUILT) == KingdomWearPiece.REBUILT, city + " tree didn't grow back, " + rotation);
                    helper.assertTrue(piece.standing(level, KingdomWearPiece.REBUILT).size() == tree.rebuilt().size(), city + " has half a tree, " + rotation);
                    piece.clear(level, KingdomWearPiece.REBUILT);
                }
            }
        }
        clear(helper);
        helper.succeed();
    }

    private static List<Prop> sites(ServerLevel level) {
        return PALETTES.stream().flatMap(city -> kingdom(level, city).wear().orElseThrow().sites().stream()).filter(spots -> spots.where() != WearSet.Where.BED && spots.where() != WearSet.Where.GARDEN).flatMap(spots -> spots.props().stream()).toList();
    }

    private static WearSet.Yards yards(ServerLevel level) {
        return kingdom(level, "dominion").wear().orElseThrow().yards().orElseThrow();
    }

    private static void eachStage(GameTestHelper helper, List<Prop> props) {
        helper.assertTrue(props.size() > 10, "only " + props.size() + " props");
        for (Prop prop : props) {
            helper.assertTrue(prop.dead().stream().allMatch(part -> part.block().getLightEmission() == 0), "light in the dead city, " + prop.dead());
            CORNERS.forEach((rotation, corner) -> {
                clear(helper);
                changes(helper, lay(helper, helper.absolutePos(corner), rotation, prop), rotation, prop);
            });
        }
        clear(helper);
        helper.succeed();
    }

    private static void changes(GameTestHelper helper, KingdomWearPiece piece, Rotation rotation, Prop prop) {
        ServerLevel level = helper.getLevel();
        stands(helper, piece.at(), rotation, prop.dead());
        helper.assertTrue(piece.dress(level, KingdomWearPiece.DEAD, KingdomWearPiece.REVIVED) == KingdomWearPiece.REVIVED, rotation + " didn't get to the second stage, " + prop.dead());
        stands(helper, piece.at(), rotation, prop.revived());
        helper.assertTrue(piece.dress(level, KingdomWearPiece.REVIVED, KingdomWearPiece.REBUILT) == KingdomWearPiece.REBUILT, rotation + " didn't get to the third stage, " + prop.revived());
        stands(helper, piece.at(), rotation, prop.rebuilt());
        prop.rebuilt().stream().map(part -> piece.at().offset(part.pos().rotate(rotation)))
                .forEach(pos -> helper.assertTrue(level.getBlockState(pos).canSurvive(level, pos), rotation + " has " + level.getBlockState(pos) + " about to fall"));
    }

    private static List<Prop> beds(ServerLevel level) {
        WearSet wear = kingdom(level, "celestial").wear().orElseThrow();
        return Stream.of(wear.beds(), wear.smallBeds(), wear.sites().stream().filter(spots -> spots.where() == WearSet.Where.BED).flatMap(spots -> spots.props().stream()).toList()).flatMap(List::stream).toList();
    }

    private static void bedsBloom(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        for (Prop bed : beds(level)) {
            CORNERS.forEach((rotation, corner) -> {
                clear(helper);
                BlockPos at = helper.absolutePos(corner);
                KingdomWearPiece piece = new KingdomWearPiece(at, rotation, "garrison#0", bed);
                paint(level, piece, piece.getBoundingBox(), at);
                for (int stage = KingdomWearPiece.DEAD; stage <= KingdomWearPiece.REBUILT; stage++) {
                    helper.assertTrue(stage == KingdomWearPiece.DEAD || piece.dress(level, stage - 1, stage) == stage, rotation + " stops growing before " + stage);
                    helper.assertTrue(piece.standing(level, stage).size() == stages(bed).get(stage).size(), rotation + " misses a part of stage " + stage + ", " + stages(bed).get(stage));
                    stages(bed).get(stage).stream().map(part -> at.offset(part.pos().rotate(rotation)))
                            .forEach(pos -> helper.assertTrue(level.getBlockState(pos).canSurvive(level, pos), rotation + " has " + level.getBlockState(pos) + " about to fall"));
                }
                piece.clear(level, KingdomWearPiece.REBUILT);
            });
        }
        clear(helper);
        helper.succeed();
    }

    private static void rubbleGoes(GameTestHelper helper) {
        BoundingBox room = new BoundingBox(-3, 0, 0, 3, 5, 5);
        List<List<Prop>> heaps = kingdom(helper.getLevel(), "dominion").wear().orElseThrow().rubble();
        helper.assertTrue(heaps.size() == 9, heaps.size() + " kinds of rubble");
        for (Prop whole : heaps.stream().flatMap(List::stream).toList()) {
            Prop heap = new Prop(inside(whole.dead(), room), inside(whole.revived(), room), List.of(), Optional.empty());
            CORNERS.keySet().forEach(rotation -> {
                clear(helper);
                BlockPos middle = new BlockPos(3, 2, 3);
                BlockPos at = helper.absolutePos(middle.offset(new BlockPos(0, 0, -2).rotate(rotation)));
                changes(helper, lay(helper, at, rotation, heap), rotation, heap);
            });
        }
        clear(helper);
        helper.succeed();
    }

    private static List<Part> inside(List<Part> parts, BoundingBox room) {
        return parts.stream().filter(part -> room.isInside(part.pos())).toList();
    }

    private static void yardsTurnGreen(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        WearSet.Yards yards = yards(level);
        BlockPos at = helper.absolutePos(new BlockPos(3, 2, 3));
        List<BlockPos> soil = BlockPos.betweenClosedStream(-2, -1, -2, 2, -1, 2).map(BlockPos::immutable).toList();
        for (WearSet.Cover cover : List.of(yards.bed(), yards.rest(), yards.path())) {
            List<List<Part>> stages = Stream.of(cover.dead(), cover.revived(), cover.rebuilt())
                    .map(mix -> soil.stream().map(pos -> new Part(pos, BuiltInRegistries.BLOCK.get(mix.get(Math.floorMod(pos.hashCode(), mix.size())).block()).defaultBlockState())).toList()).toList();
            for (Prop tuft : Stream.concat(yards.tufts().orElseThrow().props().stream(), yards.hedges().orElseThrow().props().stream()).toList()) {
                clear(helper);
                KingdomWearPiece ground = new KingdomWearPiece(at, Rotation.NONE, "garrison#0", new Prop(stages.get(0), stages.get(1), stages.get(2), Optional.empty()));
                KingdomWearPiece plant = new KingdomWearPiece(at, Rotation.NONE, "garrison#0", tuft);
                paint(level, ground, ground.getBoundingBox(), at);
                soil.forEach(pos -> helper.assertFalse(level.getBlockState(at.offset(pos)).is(Blocks.STONE), "no soil at " + pos));
                if (cover != yards.bed()) {
                    helper.assertTrue(ground.dress(level, KingdomWearPiece.DEAD, KingdomWearPiece.REBUILT) == KingdomWearPiece.REBUILT, "the ground stays dead");
                    continue;
                }
                paint(level, plant, plant.getBoundingBox(), at);
                for (int stage = KingdomWearPiece.DEAD; stage < KingdomWearPiece.REBUILT; stage++) {
                    helper.assertTrue(ground.dress(level, stage, stage + 1) == stage + 1 && plant.dress(level, stage, stage + 1) == stage + 1, "a yard stops growing at " + stage);
                }
                tuft.rebuilt().forEach(part -> helper.assertTrue(level.getBlockState(at.offset(part.pos())).is(part.block().getBlock()), "no " + part));
            }
        }
        clear(helper);
        helper.succeed();
    }

    private static void spansAreMended(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        for (WearSet.Span drawn : PALETTES.stream().flatMap(city -> kingdom(level, city).wear().orElseThrow().spans().stream()).toList()) {
            WearSet.Span span = new WearSet.Span(drawn.from(), drawn.to(), 4, drawn.wide(), drawn.apart(), drawn.share(), drawn.deadEnds(), drawn.ragged(), drawn.end(), drawn.middle(), drawn.fallen(), drawn.centre(), drawn.stubs(), drawn.overGardens(), drawn.rests());
            for (int far = Math.max(Math.min(span.from(), 6), 2 * span.deadEnds() + 1); far <= Math.min(span.to(), 6); far++) {
                Prop prop = SpanPlanner.build(span, far, pos -> 0.5);
                CORNERS.forEach((rotation, corner) -> {
                    clear(helper);
                    BlockPos at = helper.absolutePos(corner);
                    KingdomWearPiece piece = new KingdomWearPiece(at, rotation, "garrison#0", prop);
                    paint(level, piece, piece.getBoundingBox(), at);
                    for (int stage = KingdomWearPiece.DEAD; stage < KingdomWearPiece.REBUILT; stage++) {
                        helper.assertTrue(piece.standing(level, stage).size() == stages(prop).get(stage).size(), rotation + " misses a part of stage " + stage);
                        helper.assertTrue(piece.dress(level, stage, stage + 1) == stage + 1, rotation + " stays at " + stage);
                    }
                    helper.assertTrue(piece.standing(level, KingdomWearPiece.REBUILT).size() == prop.rebuilt().size(), rotation + " has half a span");
                    piece.standing(level, KingdomWearPiece.REBUILT).forEach(pos -> helper.assertTrue(level.getBlockState(pos).canSurvive(level, pos), rotation + " has " + level.getBlockState(pos) + " about to fall"));
                    piece.clear(level, KingdomWearPiece.REBUILT);
                });
            }
        }
        clear(helper);
        helper.succeed();
    }

    private static void mendedSoilBlooms(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos at = helper.absolutePos(CORNERS.get(Rotation.NONE));
        Map<ResourceLocation, ResourceLocation> clean = FolkTheme.Loader.INSTANCE.get("dominion").works().orElseThrow().clean();
        List<Block> soils = clean.keySet().stream().map(BuiltInRegistries.BLOCK::get).filter(soil -> soil.defaultBlockState().is(BlockTags.DIRT)).toList();
        helper.assertTrue(soils.size() > 1, "only " + soils + " gets mended");
        for (Prop bed : beds(level)) {
            for (Block soil : soils) {
                clear(helper);
                List<Part> dead = bed.dead().stream().map(part -> part.block().is(BlockTags.DIRT) ? new Part(part.pos(), soil.defaultBlockState()) : part).toList();
                KingdomWearPiece piece = new KingdomWearPiece(at, Rotation.NONE, "garrison#0", new Prop(dead, bed.revived(), bed.rebuilt(), Optional.empty()));
                paint(level, piece, piece.getBoundingBox(), at);
                Block mended = BuiltInRegistries.BLOCK.get(clean.get(BuiltInRegistries.BLOCK.getKey(soil)));
                dead.stream().filter(part -> part.block().is(soil)).forEach(part -> level.setBlockAndUpdate(at.offset(part.pos()), mended.defaultBlockState()));
                helper.assertTrue(piece.dress(level, KingdomWearPiece.DEAD, KingdomWearPiece.REBUILT) == KingdomWearPiece.REBUILT, "a bed on " + mended + " stays dead, " + bed.dead());
                bed.rebuilt().forEach(part -> helper.assertTrue(level.getBlockState(at.offset(part.pos())).is(part.block().getBlock()), "no " + part + " on " + mended));
                piece.clear(level, KingdomWearPiece.REBUILT);
            }
        }
        clear(helper);
        helper.succeed();
    }

    private static void groupsSpareThePlayer(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos at = helper.absolutePos(CORNERS.get(Rotation.NONE));
        for (Prop prop : sites(level)) {
            Optional<BlockPos> added = prop.rebuilt().stream().map(Part::pos).filter(pos -> Stream.concat(prop.dead().stream(), prop.revived().stream()).noneMatch(part -> part.pos().equals(pos))).findFirst();
            if (added.isEmpty()) {
                continue;
            }
            clear(helper);
            KingdomWearPiece piece = lay(helper, at, Rotation.NONE, prop);
            BlockPos chest = at.offset(added.get());
            level.setBlockAndUpdate(chest, Blocks.CHEST.defaultBlockState());
            helper.assertTrue(piece.dress(level, KingdomWearPiece.DEAD, KingdomWearPiece.REBUILT) == KingdomWearPiece.GONE, "didn't give up on the chest in " + prop.rebuilt());
            helper.assertTrue(level.getBlockState(chest).is(Blocks.CHEST), "the chest is gone");
        }
        clear(helper);
        helper.succeed();
    }

    private static TagKey<Block> crates(String name) {
        return TagKey.create(Registries.BLOCK, new ResourceLocation(Constants.MOD_ID, "gametest/" + name));
    }

    private static List<Prop> stalls(GameTestHelper helper) {
        List<Prop> stalls = sites(helper.getLevel()).stream().filter(prop -> marked(prop.rebuilt()).findAny().isPresent()).distinct().toList();
        helper.assertTrue(stalls.size() == 3, stalls.size() + " stalls take crates");
        return stalls;
    }

    private static Stream<Part> marked(List<Part> parts) {
        return parts.stream().filter(part -> part.from().isPresent());
    }

    private static Prop from(Prop prop, Optional<TagKey<Block>> tag) {
        List<List<Part>> stages = stages(prop).stream().map(parts -> parts.stream().map(part -> new Part(part.pos(), part.block(), part.from().flatMap(old -> tag))).toList()).toList();
        return new Prop(stages.get(0), stages.get(1), stages.get(2), prop.paving(), prop.glows(), prop.joins());
    }

    private static KingdomWearPiece piece(GameTestHelper helper, Rotation rotation, Prop prop, TagKey<Block> tag) {
        return new KingdomWearPiece(helper.absolutePos(CORNERS.get(rotation)), rotation, "garrison#0", from(prop, Optional.of(tag)));
    }

    private static Map<BlockPos, BlockState> snapshot(GameTestHelper helper) {
        return BlockPos.betweenClosedStream(helper.absolutePos(new BlockPos(0, 2, 0)), helper.absolutePos(new BlockPos(7, 6, 7))).filter(pos -> !helper.getLevel().isEmptyBlock(pos))
                .collect(Collectors.toMap(BlockPos::immutable, helper.getLevel()::getBlockState));
    }

    private static List<Map<BlockPos, BlockState>> build(GameTestHelper helper, Rotation rotation, Prop prop) {
        clear(helper);
        KingdomWearPiece piece = lay(helper, helper.absolutePos(CORNERS.get(rotation)), rotation, prop);
        List<Map<BlockPos, BlockState>> stages = new ArrayList<>(List.of(snapshot(helper)));
        for (int stage = KingdomWearPiece.DEAD; stage < KingdomWearPiece.REBUILT; stage++) {
            helper.assertTrue(piece.dress(helper.getLevel(), stage, stage + 1) == stage + 1, rotation + " stays at " + stage + ", " + prop);
            stages.add(snapshot(helper));
        }
        return stages;
    }

    private static List<BlockPos> bins(GameTestHelper helper, Rotation rotation, List<Part> parts) {
        return marked(parts).map(part -> helper.absolutePos(CORNERS.get(rotation)).offset(part.pos().rotate(rotation))).toList();
    }

    private static void stallsStayAsDrawn(GameTestHelper helper) {
        for (Prop prop : sites(helper.getLevel())) {
            for (Rotation rotation : Rotation.values()) {
                List<Map<BlockPos, BlockState>> plain = build(helper, rotation, from(prop, Optional.empty()));
                helper.assertTrue(build(helper, rotation, from(prop, Optional.of(NO_CRATES))).equals(plain), rotation + " changed without a crate, " + prop);
            }
        }
        clear(helper);
        helper.succeed();
    }

    private static void stallsGetCrates(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        for (Prop prop : stalls(helper)) {
            for (Rotation rotation : Rotation.values()) {
                List<Map<BlockPos, BlockState>> plain = build(helper, rotation, from(prop, Optional.empty()));
                List<Map<BlockPos, BlockState>> stocked = build(helper, rotation, from(prop, Optional.of(CRATES)));
                helper.assertTrue(stocked.get(KingdomWearPiece.DEAD).equals(plain.get(KingdomWearPiece.DEAD)), rotation + " has something fresh in the dead city");
                for (int stage = KingdomWearPiece.REVIVED; stage <= KingdomWearPiece.REBUILT; stage++) {
                    Map<BlockPos, BlockState> before = plain.get(stage);
                    Map<BlockPos, BlockState> after = stocked.get(stage);
                    List<BlockPos> bins = bins(helper, rotation, stages(prop).get(stage));
                    helper.assertTrue(!bins.isEmpty() && bins.stream().allMatch(pos -> after.get(pos).is(CRATES)), rotation + " has " + bins.stream().map(after::get).toList());
                    helper.assertTrue(bins.stream().map(pos -> after.get(pos).getBlock()).distinct().count() == bins.size(), rotation + " has the same crate twice, " + bins.stream().map(after::get).toList());
                    helper.assertTrue(after.keySet().equals(before.keySet()), rotation + " fills other cells at " + stage);
                    before.forEach((pos, state) -> helper.assertTrue(bins.contains(pos) || after.get(pos) == state || state.getBlock() instanceof FenceBlock && after.get(pos).is(state.getBlock()),
                            rotation + " turned " + state + " into " + after.get(pos)));
                }
                stocked.get(stocked.size() - 1).forEach((pos, state) -> helper.assertTrue(!(state.getBlock() instanceof FenceBlock) || Block.updateFromNeighbourShapes(state, level, pos) == state, rotation + " has a loose " + state));
                bins(helper, rotation, prop.revived()).forEach(pos -> helper.assertTrue(stocked.get(KingdomWearPiece.REVIVED).get(pos) == stocked.get(stocked.size() - 1).get(pos), rotation + " swaps its crates when it's rebuilt"));
                helper.assertTrue(build(helper, rotation, from(prop, Optional.of(CRATES))).equals(stocked), rotation + " has different crates the second time");
            }
        }
        clear(helper);
        helper.succeed();
    }

    private static void cratesComeOffAList(GameTestHelper helper) {
        List<Block> kinds = List.of(Blocks.DRIED_KELP_BLOCK, Blocks.BONE_BLOCK, Blocks.MUSHROOM_STEM);
        for (Prop prop : stalls(helper)) {
            List<Part> parts = prop.rebuilt();
            int places = (int) marked(parts).count();
            Set<List<Part>> looks = new HashSet<>();
            for (int x = 0; x < 20; x++) {
                BlockPos at = new BlockPos(x, 0, 0);
                for (int many = 0; many <= kinds.size(); many++) {
                    List<Block> some = kinds.subList(0, many);
                    List<Part> stocked = Crates.stocked(parts, at, tag -> some);
                    List<Block> crates = stocked.stream().map(part -> part.block().getBlock()).filter(some::contains).toList();
                    helper.assertTrue(crates.size() == Math.min(places, many) && Set.copyOf(crates).size() == crates.size(), many + " kinds give " + crates);
                    helper.assertTrue(stocked.stream().filter(part -> part.from().isEmpty()).toList().equals(parts.stream().filter(part -> part.from().isEmpty()).toList()), "swapped more than the produce");
                    helper.assertTrue(Crates.stocked(parts, at, tag -> some).equals(stocked), "another draw at " + at);
                }
                looks.add(Crates.stocked(parts, at, tag -> kinds));
            }
            helper.assertTrue(looks.size() > 1, "every stall has the same crates");
        }
        helper.succeed();
    }

    private static void stallsOutliveTheirMods(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        List<TagKey<Block>> mods = List.of(NO_CRATES, CRATES, MORE_CRATES);
        int changed = 0;
        for (Prop prop : stalls(helper)) {
            for (Rotation rotation : Rotation.values()) {
                for (TagKey<Block> first : mods) {
                    for (TagKey<Block> then : mods) {
                        Map<BlockPos, BlockState> wanted = build(helper, rotation, from(prop, Optional.of(then))).get(build(helper, rotation, from(prop, Optional.of(then))).size() - 1);
                        clear(helper);
                        KingdomWearPiece piece = piece(helper, rotation, prop, first);
                        paint(level, piece, piece.getBoundingBox(), piece.at());
                        String mix = rotation + " from " + first.location() + " to " + then.location();
                        helper.assertTrue(piece.dress(level, KingdomWearPiece.DEAD, KingdomWearPiece.REVIVED) == KingdomWearPiece.REVIVED, mix + " doesn't get going");
                        List<BlockPos> bins = bins(helper, rotation, prop.revived());
                        List<BlockState> crates = bins.stream().map(level::getBlockState).toList();
                        uninstall(level, bins, first, then);
                        piece = piece(helper, rotation, prop, then);
                        helper.assertTrue(piece.dress(level, KingdomWearPiece.REVIVED, KingdomWearPiece.REBUILT) == KingdomWearPiece.REBUILT, mix + " gives up");
                        helper.assertTrue(snapshot(helper).equals(wanted), mix + " has " + snapshot(helper) + " instead of " + wanted);
                        changed += first == CRATES && then == MORE_CRATES && !bins.stream().map(level::getBlockState).toList().equals(crates) ? 1 : 0;

                        uninstall(level, bins(helper, rotation, prop.rebuilt()), then, first);
                        piece(helper, rotation, prop, first).clear(level, KingdomWearPiece.REBUILT);
                        helper.assertTrue(snapshot(helper).isEmpty(), mix + " leaves " + snapshot(helper));
                    }
                }
            }
        }
        helper.assertTrue(changed > 0, "another mod never changes a crate");
        clear(helper);
        helper.succeed();
    }

    private static void uninstall(ServerLevel level, List<BlockPos> bins, TagKey<Block> before, TagKey<Block> after) {
        bins.stream().filter(pos -> level.getBlockState(pos).is(before) && !level.getBlockState(pos).is(after))
                .forEach(pos -> level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE));
    }

    private static void oldStallsStayPlain(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        for (Prop prop : stalls(helper)) {
            Map<BlockPos, BlockState> plain = build(helper, Rotation.NONE, from(prop, Optional.empty())).get(build(helper, Rotation.NONE, from(prop, Optional.empty())).size() - 1);
            clear(helper);
            CompoundTag saved = piece(helper, Rotation.NONE, prop, CRATES).createTag(StructurePieceSerializationContext.fromLevel(level));
            for (String stage : List.of("revived", "rebuilt")) {
                List<CompoundTag> marked = saved.getCompound("Prop").getList(stage, Tag.TAG_COMPOUND).stream().map(CompoundTag.class::cast).filter(part -> part.contains("from")).toList();
                helper.assertFalse(marked.isEmpty(), "nothing marked in " + saved);
                marked.forEach(part -> part.remove("from"));
            }
            KingdomWearPiece piece = new KingdomWearPiece(saved);
            paint(level, piece, piece.getBoundingBox(), piece.at());
            helper.assertTrue(piece.dress(level, KingdomWearPiece.DEAD, KingdomWearPiece.REBUILT) == KingdomWearPiece.REBUILT, "an old stall gives up");
            helper.assertTrue(snapshot(helper).equals(plain), "an old stall has " + snapshot(helper));
        }
        clear(helper);
        helper.succeed();
    }

    private static void stallsSpareThePlayer(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        for (Prop prop : stalls(helper)) {
            BlockPos bin = bins(helper, Rotation.NONE, prop.revived()).get(0);
            Prop stall = from(prop, Optional.of(CRATES));
            BlockPos at = helper.absolutePos(CORNERS.get(Rotation.NONE));
            clear(helper);
            KingdomWearPiece piece = lay(helper, at, Rotation.NONE, stall);
            level.setBlockAndUpdate(bin, Blocks.BONE_BLOCK.defaultBlockState());
            helper.assertTrue(piece.dress(level, KingdomWearPiece.DEAD, KingdomWearPiece.REVIVED) == KingdomWearPiece.GONE, "took a crate somebody left on a dead stall");
            helper.assertTrue(level.getBlockState(bin).is(Blocks.BONE_BLOCK), "the crate is gone");

            clear(helper);
            piece = lay(helper, at, Rotation.NONE, stall);
            helper.assertTrue(piece.dress(level, KingdomWearPiece.DEAD, KingdomWearPiece.REVIVED) == KingdomWearPiece.REVIVED, "the stall doesn't get going");
            level.setBlockAndUpdate(bin, Blocks.CHEST.defaultBlockState());
            helper.assertTrue(piece.dress(level, KingdomWearPiece.REVIVED, KingdomWearPiece.REBUILT) == KingdomWearPiece.GONE, "didn't give up on the chest");
            helper.assertTrue(level.getBlockState(bin).is(Blocks.CHEST), "the chest is gone");
        }
        clear(helper);
        helper.succeed();
    }

    private static KingdomWearPiece lay(GameTestHelper helper, BlockPos at, Rotation rotation, Prop prop) {
        ServerLevel level = helper.getLevel();
        StructurePieceSerializationContext context = StructurePieceSerializationContext.fromLevel(level);
        CompoundTag saved = new KingdomWearPiece(at, rotation, "garrison#0", prop).createTag(context);
        KingdomWearPiece piece = new KingdomWearPiece(saved);
        helper.assertTrue(piece.createTag(context).equals(saved) && piece.quarter().equals("garrison#0") && piece.at().equals(at), "didn't survive a save, " + saved);
        BoundingBox box = piece.getBoundingBox();
        if (box.getXSpan() == 1) {
            paint(level, piece, box, at);
            return piece;
        }
        BoundingBox west = new BoundingBox(box.minX(), box.minY(), box.minZ(), box.minX(), box.maxY(), box.maxZ());
        BoundingBox east = new BoundingBox(box.minX() + 1, box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ());
        paint(level, piece, west, at);
        helper.assertTrue(BlockPos.betweenClosedStream(east).allMatch(pos -> pos.getY() < at.getY() ? level.getBlockState(pos).is(Blocks.STONE) : level.isEmptyBlock(pos)), "built past its chunk");
        paint(level, piece, east, at);
        return piece;
    }

    private static void paint(ServerLevel level, KingdomWearPiece piece, BoundingBox box, BlockPos at) {
        piece.postProcess(level, level.structureManager(), level.getChunkSource().getGenerator(), level.getRandom(), box, new ChunkPos(at), at);
    }

    private static Set<BlockPos> blocks(GameTestHelper helper, Optional<Block> paving) {
        return BlockPos.betweenClosedStream(helper.absolutePos(new BlockPos(0, 1, 0)), helper.absolutePos(new BlockPos(7, 1, 7)))
                .filter(pos -> paving.isPresent() && helper.getLevel().getBlockState(pos).is(paving.get())).map(BlockPos::immutable).collect(Collectors.toSet());
    }

    private static void stands(GameTestHelper helper, BlockPos at, Rotation rotation, List<Part> parts) {
        ServerLevel level = helper.getLevel();
        parts.forEach(part -> {
            BlockState there = level.getBlockState(at.offset(part.pos().rotate(rotation)));
            helper.assertTrue(there.is(part.block().getBlock()) || part.from().filter(there::is).isPresent(), rotation + " has " + there + " for " + part);
        });
        long all = BlockPos.betweenClosedStream(helper.absolutePos(new BlockPos(0, 2, 0)), helper.absolutePos(new BlockPos(7, 6, 7))).filter(pos -> !level.isEmptyBlock(pos)).count();
        helper.assertTrue(all == parts.size(), all + " blocks up instead of " + parts.size());
    }

    private static void streetLampsStand(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        for (String city : PALETTES) {
            clear(helper);
            BlockPos origin = helper.absolutePos(new BlockPos(0, 2, 0));
            Rect street = new Rect(0, 2, 7, 4);
            KingdomGround ground = new KingdomGround.Draft(street).paint(street, KingdomGround.Kind.STREET, 0, 1).block(0, 2).block(2, 4).build();
            StructurePieceSerializationContext context = StructurePieceSerializationContext.fromLevel(level);
            CompoundTag saved = GameTestKit.ground(level, city, origin, ground, 1, "garrison#0", GameTestKit.lamps(new Lamp(new Point(0, 2), 0, true), new Lamp(new Point(2, 4), 0, false))).createTag(context);
            KingdomGroundPiece piece = new KingdomGroundPiece(saved);
            helper.assertTrue(piece.createTag(context).equals(saved), "didn't survive a save, " + saved);
            List<Part> lamp = kingdom(level, city).lamp();
            List<BlockPos> lights = lamp.stream().filter(part -> part.block().hasProperty(LampBlock.LIT)).map(Part::pos).toList();
            BlockPos lit = origin.offset(0, 0, 2);
            BlockPos dead = origin.offset(2, 0, 4);
            helper.assertTrue(!lights.isEmpty() && piece.quarter().equals("garrison#0"), city + " lamps have no light, or stand in " + piece.quarter());
            helper.assertTrue(Set.copyOf(piece.deadLights()).equals(lights.stream().map(dead::offset).collect(Collectors.toSet())), piece.quarter() + " has dead lights at " + piece.deadLights());

            GameTestKit.draw(level, piece);
            for (BlockPos foot : List.of(lit, dead)) {
                lamp.forEach(part -> helper.assertTrue(level.getBlockState(foot.offset(part.pos())).is(part.block().getBlock()), city + " lamp has " + level.getBlockState(foot.offset(part.pos())) + " for " + part));
                lights.forEach(light -> helper.assertTrue(level.getBlockState(foot.offset(light)).getValue(LampBlock.LIT) == foot.equals(lit), city + " has the wrong light at " + foot.subtract(origin)));
            }
            BlockPos.betweenClosed(origin.offset(0, -1, 2), origin.offset(7, -1, 4)).forEach(pos -> helper.assertFalse(level.getBlockState(pos).is(Blocks.STONE), "left a hole at " + pos.subtract(origin)));
        }
        clear(helper);
        helper.succeed();
    }

    private static void lampsLightWithTheirQuarter(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos lamp = new BlockPos(3, 2, 3);
        BlockPos other = new BlockPos(5, 2, 3);
        BlockState out = VaelithBlocks.PLACEHOLDER_LANTERN.get().defaultBlockState().setValue(LampBlock.LIT, false);
        helper.setBlock(lamp, out);
        helper.setBlock(other, out);
        QuarterState garrison = quarter(helper, "garrison#0", 64, lamp);
        QuarterState scholars = quarter(helper, "scholars#1", 128, other);
        QuarterState palace = quarter(helper, "landmark", 192, new BlockPos(7, 2, 3));
        BlockPos middle = helper.absolutePos(lamp);
        KingdomRecord record = new KingdomRecord("dominion:street_lamps", "dominion", middle, new BoundingBox(middle).inflatedBy(200), palace, Map.of("garrison#0", garrison, "scholars#1", scholars));
        EngineRegistry.INSTANCE.get("dominion", "garrison").engines().forEach(engine -> KingdomRevival.resolveEngine(level, record, garrison, engine.id(), EngineStatus.KILLED, null));
        helper.assertTrue(garrison.isRevived(), "the garrison is still dead");
        helper.assertBlockProperty(lamp, LampBlock.LIT, true);
        helper.assertBlockProperty(other, LampBlock.LIT, false);
        helper.succeed();
    }

    private static QuarterState quarter(GameTestHelper helper, String id, int away, BlockPos lamp) {
        BlockPos anchor = helper.absolutePos(lamp).offset(away, 0, 0);
        return new QuarterState(id, KingdomRevival.stripDistrictIndex(id), anchor, List.of(new BoundingBox(anchor)), List.of(helper.absolutePos(lamp)));
    }

    private static void propsSpareThePlayer(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Prop cart = roadsides(level, "dominion").stream().filter(prop -> barrel(prop.revived()).isPresent()).findFirst().orElseThrow();
        BlockPos at = helper.absolutePos(CORNERS.get(Rotation.NONE));
        BlockPos chest = at.offset(cart.revived().stream().map(Part::pos).filter(pos -> cart.dead().stream().noneMatch(part -> part.pos().equals(pos))).findFirst().orElseThrow());

        clear(helper);
        KingdomWearPiece piece = lay(helper, at, Rotation.NONE, cart);
        level.setBlockAndUpdate(chest, Blocks.CHEST.defaultBlockState());
        helper.assertTrue(piece.dress(level, KingdomWearPiece.DEAD, KingdomWearPiece.REBUILT) == KingdomWearPiece.GONE, "didn't give up on the chest");
        helper.assertTrue(level.getBlockState(chest).is(Blocks.CHEST), "the chest is gone");
        level.setBlockAndUpdate(chest, Blocks.AIR.defaultBlockState());
        stands(helper, at, Rotation.NONE, cart.dead());

        clear(helper);
        piece = lay(helper, at, Rotation.NONE, cart);
        cart.dead().stream().limit(cart.dead().size() / 2 + 1).forEach(part -> level.removeBlock(at.offset(part.pos()), false));
        helper.assertTrue(piece.dress(level, KingdomWearPiece.DEAD, KingdomWearPiece.REVIVED) == KingdomWearPiece.GONE, "put back what a player took down");

        clear(helper);
        piece = lay(helper, at, Rotation.NONE, cart);
        piece.dress(level, KingdomWearPiece.DEAD, KingdomWearPiece.REVIVED);
        BlockPos barrel = at.offset(barrel(cart.revived()).orElseThrow());
        ((Container) level.getBlockEntity(barrel)).setItem(0, new ItemStack(Items.STICK));
        helper.assertTrue(piece.dress(level, KingdomWearPiece.REVIVED, KingdomWearPiece.REBUILT) == KingdomWearPiece.GONE, "didn't give up on the barrel");
        helper.assertTrue(level.getBlockEntity(barrel) instanceof Container container && container.getItem(0).is(Items.STICK), "the stick is gone");
        stands(helper, at, Rotation.NONE, cart.revived());
        clear(helper);
        helper.succeed();
    }

    private static Optional<BlockPos> barrel(List<Part> parts) {
        return parts.stream().filter(part -> part.block().is(Blocks.BARREL)).map(Part::pos).findFirst();
    }
}
