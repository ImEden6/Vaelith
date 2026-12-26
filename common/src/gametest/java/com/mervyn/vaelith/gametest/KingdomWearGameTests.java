package com.mervyn.vaelith.gametest;

import com.mervyn.vaelith.Constants;
import com.mervyn.vaelith.block.LampBlock;
import com.mervyn.vaelith.folk.Mending;
import com.mervyn.vaelith.registry.VaelithBlocks;
import com.mervyn.vaelith.revival.EngineRegistry;
import com.mervyn.vaelith.revival.KingdomRevival;
import com.mervyn.vaelith.revival.KingdomRevivalData.EngineStatus;
import com.mervyn.vaelith.revival.KingdomRevivalData.KingdomRecord;
import com.mervyn.vaelith.revival.KingdomRevivalData.QuarterState;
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
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestGenerator;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CarpetBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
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

    @GameTestGenerator
    public static Collection<TestFunction> tests() {
        List<TestFunction> tests = new ArrayList<>();
        for (String city : PALETTES) {
            tests.add(test(city + "_wear_fits_its_place", FLOOR, 20, helper -> fitsItsPlace(helper, city)));
            tests.add(test(city + "_props_stand", FLOOR, 20, helper -> propsStand(helper, city)));
            tests.add(test(city + "_props_change_with_the_city", FLOOR, 20, helper -> propsChange(helper, city)));
        }
        tests.add(test("trees_grow_back_in_every_turn", FLOOR, 20, KingdomWearGameTests::treesGrowBack));
        tests.add(test("street_groups_change_with_the_city", FLOOR, 20, helper -> eachStage(helper, sites(helper.getLevel()))));
        tests.add(test("yard_corners_change_with_the_city", FLOOR, 20, helper -> eachStage(helper, yards(helper.getLevel()).purposes().stream().flatMap(List::stream).toList())));
        tests.add(test("rubble_is_carted_off", FLOOR, 20, KingdomWearGameTests::rubbleGoes));
        tests.add(test("yards_turn_green", FLOOR, 20, KingdomWearGameTests::yardsTurnGreen));
        tests.add(test("spans_are_mended", FLOOR, 20, KingdomWearGameTests::spansAreMended));
        tests.add(test("street_groups_leave_what_a_player_put_there", FLOOR, 20, KingdomWearGameTests::groupsSpareThePlayer));
        tests.add(test("street_lamps_stand_as_drawn", FLOOR, 20, KingdomWearGameTests::streetLampsStand));
        tests.add(test("street_lamps_light_with_their_quarter", FLOOR, 20, KingdomWearGameTests::lampsLightWithTheirQuarter));
        tests.add(test("props_leave_what_a_player_put_there", FLOOR, 20, KingdomWearGameTests::propsSpareThePlayer));
        return tests;
    }

    static KingdomStructure kingdom(ServerLevel level, String city) {
        return (KingdomStructure) level.registryAccess().registryOrThrow(Registries.STRUCTURE)
                .getOrThrow(ResourceKey.create(Registries.STRUCTURE, ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, city + "_kingdom")));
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

    private static void treesGrowBack(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos at = helper.absolutePos(new BlockPos(4, 2, 4));
        for (String city : PALETTES) {
            for (Prop tree : kingdom(level, city).wear().orElseThrow().trees()) {
                for (Rotation rotation : Rotation.values()) {
                    clear(helper);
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
        return kingdom(level, "dominion").wear().orElseThrow().sites().stream().flatMap(spots -> spots.props().stream()).toList();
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
        for (WearSet.Span drawn : kingdom(level, "dominion").wear().orElseThrow().spans()) {
            WearSet.Span span = new WearSet.Span(drawn.from(), drawn.to(), 4, drawn.wide(), drawn.apart(), drawn.share(), drawn.deadEnds(), drawn.ragged(), drawn.end(), drawn.middle(), drawn.fallen());
            for (int far = Math.max(span.from(), 2 * span.deadEnds() + 1); far <= Math.min(span.to(), 6); far++) {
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
                    piece.clear(level, KingdomWearPiece.REBUILT);
                });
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
            helper.assertTrue(there.is(part.block().getBlock()), rotation + " has " + there + " for " + part);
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
