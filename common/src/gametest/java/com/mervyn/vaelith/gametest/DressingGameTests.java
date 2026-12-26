package com.mervyn.vaelith.gametest;

import com.mervyn.vaelith.Constants;
import com.mervyn.vaelith.folk.Commission;
import com.mervyn.vaelith.folk.FolkTheme;
import com.mervyn.vaelith.folk.FolkTheme.Upkeep;
import com.mervyn.vaelith.folk.Mending;
import com.mervyn.vaelith.folk.Sweep;
import com.mervyn.vaelith.folk.Works;
import com.mervyn.vaelith.revival.KingdomRevival;
import com.mervyn.vaelith.revival.KingdomRevivalData;
import com.mervyn.vaelith.revival.KingdomRevivalData.KingdomRecord;
import com.mervyn.vaelith.revival.KingdomRevivalData.QuarterState;
import com.mervyn.vaelith.worldgen.kingdom.Glow;
import com.mervyn.vaelith.worldgen.kingdom.KingdomBuildingPiece;
import com.mervyn.vaelith.worldgen.kingdom.KingdomGlowPiece;
import com.mervyn.vaelith.worldgen.kingdom.KingdomWearPiece;
import com.mervyn.vaelith.worldgen.kingdom.Mendable;
import com.mervyn.vaelith.worldgen.kingdom.WearSet.Part;
import com.mervyn.vaelith.worldgen.kingdom.WearSet.Prop;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestGenerator;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.LightBlock;
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static com.mervyn.vaelith.gametest.GameTestKit.FLOOR;
import static com.mervyn.vaelith.gametest.GameTestKit.test;

public class DressingGameTests {

    private static final String ROOM_FOR_A_HOME = Constants.MOD_ID + ":kingdom/palace";
    private static final String QUARTER = "residential#0";
    private static final int IN_PLACE = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
    private static final int PATIENCE = 2000;

    private static final BlockPos COLD_FIRE = new BlockPos(0, 1, 12);
    private static final BlockPos FIRE = new BlockPos(1, 1, 12);
    private static final BlockPos DARK_WINDOW = new BlockPos(1, 2, 5);
    private static final BlockPos WINDOW = new BlockPos(1, 3, 5);
    private static final BlockPos NEW_ROOF = new BlockPos(4, 12, 7);
    private static final BlockPos CUT_ROOF = new BlockPos(4, 12, 6);
    private static final BlockPos CUT_TWICE = new BlockPos(5, 12, 7);
    private static final BlockPos ROOM = new BlockPos(4, 2, 6);

    @GameTestGenerator
    public static Collection<TestFunction> tests() {
        List<TestFunction> tests = new ArrayList<>();
        for (Rotation rotation : Rotation.values()) {
            tests.add(test("dressed_home_" + rotation.getSerializedName(), ROOM_FOR_A_HOME, 200, helper -> dressedHome(helper, rotation)));
            tests.add(test("props_join_" + rotation.getSerializedName(), FLOOR, 20, helper -> propsJoin(helper, rotation)));
        }
        tests.add(test("one_lamp_never_went_out", ROOM_FOR_A_HOME, 200, DressingGameTests::lastStar));
        tests.add(test("light_under_water_leaves_water", FLOOR, 20, DressingGameTests::wetGlow));
        tests.add(test("glows_follow_the_city_in_a_late_chunk", FLOOR, 20, DressingGameTests::lateChunk));
        tests.add(test("rebuilding_a_quarter_turns_its_glows", ROOM_FOR_A_HOME, 200, DressingGameTests::rebuiltGlows));
        tests.add(test("sweeping_closes_gaps", FLOOR, 100, DressingGameTests::sweepClosesGaps));
        tests.add(test("half_gone_rubble_gets_cleared", FLOOR, 20, DressingGameTests::rubbleGetsCleared));
        tests.add(test("only_the_ground_under_a_span_is_closed", FLOOR, 20, DressingGameTests::footprint));
        return tests;
    }

    private static ResourceLocation list(String name) {
        return ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "gametest/" + name);
    }

    private static KingdomBuildingPiece home(GameTestHelper helper, Rotation rotation, List<ResourceLocation> wounds) {
        return home(helper, rotation, List.of(list("outfit")), wounds);
    }

    private static KingdomBuildingPiece home(GameTestHelper helper, Rotation rotation, List<ResourceLocation> outfits, List<ResourceLocation> wounds) {
        ServerLevel level = helper.getLevel();
        ResourceLocation template = ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "kingdom/home_gabled");
        BlockPos corner = helper.absolutePos(new BlockPos(4, 1, 4));
        BlockPos pos = KingdomBuildingPiece.anchor(level.getStructureManager(), template, rotation, corner.getX(), corner.getY(), corner.getZ());
        return new KingdomBuildingPiece(level.getStructureManager(), level.registryAccess(), template, pos, rotation, Constants.MOD_ID + ":palette/dominion", QUARTER, Set.of(), outfits, wounds);
    }

    private static QuarterState quarter(KingdomBuildingPiece home, List<Glow> glows) {
        return new QuarterState(QUARTER, "residential", home.getBoundingBox().getCenter(), List.of(home.getBoundingBox()), home.deadLights(), home.dryBasins(), Set.copyOf(home.staysDark()), glows, List.of());
    }

    private static void pass(ServerLevel level, QuarterState quarter) {
        quarter.chunks().forEach(chunk -> KingdomRevival.applyQuarterPass(level, level.getChunk(chunk.x, chunk.z), quarter, false));
    }

    private static void clear(ServerLevel level, BoundingBox box) {
        BlockPos.betweenClosedStream(box).forEach(spot -> level.setBlock(spot, Blocks.AIR.defaultBlockState(), IN_PLACE));
    }

    private static Map<BlockPos, BlockState> states(ServerLevel level, BoundingBox box) {
        return BlockPos.betweenClosedStream(box).map(BlockPos::immutable).collect(Collectors.toMap(spot -> spot, level::getBlockState));
    }

    private static Upkeep upkeep() {
        return FolkTheme.Loader.INSTANCE.get("dominion").works().orElseThrow();
    }

    private static void mend(GameTestHelper helper, KingdomBuildingPiece home) {
        Mending mending = new Mending(home, upkeep());
        for (int i = 0; i < PATIENCE && !mending.isDone(1, 1); i++) {
            mending.clean(helper.getLevel(), 1, 1);
        }
        helper.assertTrue(mending.isDone(1, 1), "never mended");
    }

    private static void dressedHome(GameTestHelper helper, Rotation rotation) {
        ServerLevel level = helper.getLevel();
        KingdomBuildingPiece never = home(helper, rotation, List.of());
        BoundingBox box = never.getBoundingBox();
        KingdomGlowPiece glows = new KingdomGlowPiece(QUARTER, never.ownGlows());
        clear(level, box);
        GameTestKit.draw(level, never);
        GameTestKit.draw(level, glows);
        QuarterState quarter = quarter(never, glows.glows());
        quarter.setRevivalStage(2);
        pass(level, quarter);
        mend(helper, never);
        Map<BlockPos, BlockState> wanted = states(level, box);

        KingdomBuildingPiece home = home(helper, rotation, List.of(list("wound_first"), list("wound_second")));
        glows = new KingdomGlowPiece(QUARTER, home.ownGlows());
        StructurePieceSerializationContext context = StructurePieceSerializationContext.fromLevel(level);
        CompoundTag saved = home.createTag(context);
        KingdomBuildingPiece loaded = (KingdomBuildingPiece) home.getType().load(context, saved);
        helper.assertTrue(loaded.createTag(context).equals(saved) && loaded.gaps().equals(home.gaps()) && loaded.staysDark().equals(home.staysDark()) && loaded.ownGlows().equals(home.ownGlows()), "the home changed in a save");
        helper.assertTrue(((KingdomGlowPiece) glows.getType().load(context, glows.createTag(context))).glows().equals(glows.glows()), "the glows changed in a save");
        helper.assertTrue(home.gaps().keySet().equals(Stream.of(DARK_WINDOW, NEW_ROOF, CUT_ROOF, CUT_TWICE).map(home::toWorld).collect(Collectors.toSet())), "gaps at " + home.gaps());

        clear(level, box);
        GameTestKit.draw(level, loaded);
        GameTestKit.draw(level, glows);
        for (BlockPos fire : List.of(COLD_FIRE, FIRE)) {
            BlockState state = level.getBlockState(home.toWorld(fire));
            helper.assertTrue(state.is(Blocks.CAMPFIRE) && !state.getValue(BlockStateProperties.LIT), state + " at " + fire + " in the dead city");
        }
        helper.assertTrue(level.getBlockState(home.toWorld(NEW_ROOF)).is(Blocks.COBWEB), "the second wound's cobweb is " + level.getBlockState(home.toWorld(NEW_ROOF)));
        helper.assertTrue(level.isEmptyBlock(home.toWorld(CUT_ROOF)) && level.isEmptyBlock(home.toWorld(CUT_TWICE)), "the second wound didn't cut");
        assertLight(helper, home.toWorld(DARK_WINDOW), 7);
        helper.assertTrue(level.isEmptyBlock(home.toWorld(ROOM)), "light in a dead room");

        quarter = quarter(loaded, glows.glows());
        quarter.setRevivalStage(2);
        pass(level, quarter);
        helper.assertTrue(level.isEmptyBlock(home.toWorld(DARK_WINDOW)), "the hole still glows");
        assertLight(helper, home.toWorld(ROOM), 15);
        mend(helper, loaded);
        states(level, box).forEach((pos, now) -> helper.assertTrue(now == wanted.get(pos), now + " at " + pos.subtract(home.templatePosition()) + ", wanted " + wanted.get(pos)));
        assertLit(helper, home, COLD_FIRE, false);
        assertLit(helper, home, DARK_WINDOW, false);
        assertLit(helper, home, FIRE, true);
        assertLit(helper, home, WINDOW, true);

        quarter.setRevivalStage(KingdomRevivalData.REBUILT);
        pass(level, quarter);
        assertLit(helper, home, DARK_WINDOW, false);
        assertLight(helper, home.toWorld(ROOM), 9);
        clear(level, box);
        helper.succeed();
    }

    private static void lastStar(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        KingdomBuildingPiece plain = home(helper, Rotation.NONE, List.of(), List.of());
        clear(level, plain.getBoundingBox());
        GameTestKit.draw(level, plain);
        assertLit(helper, plain, WINDOW, false);
        KingdomBuildingPiece home = home(helper, Rotation.NONE, List.of(list("star")), List.of());
        clear(level, home.getBoundingBox());
        GameTestKit.draw(level, home);
        assertLit(helper, home, WINDOW, true);
        assertLit(helper, home, DARK_WINDOW, false);
        QuarterState quarter = quarter(home, List.of());
        quarter.setRevivalStage(2);
        pass(level, quarter);
        mend(helper, home);
        assertLit(helper, home, WINDOW, true);
        assertLit(helper, home, DARK_WINDOW, true);
        clear(level, home.getBoundingBox());
        helper.succeed();
    }

    private static void wetGlow(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos under = helper.absolutePos(new BlockPos(2, 2, 2));
        BlockPos dry = helper.absolutePos(new BlockPos(5, 2, 2));
        level.setBlock(under, Blocks.WATER.defaultBlockState(), IN_PLACE);
        KingdomGlowPiece glows = new KingdomGlowPiece(QUARTER, List.of(new Glow(under, 14, 9, 0, true), new Glow(dry, 14, 9, 0, true)));
        GameTestKit.draw(level, glows);
        assertLight(helper, under, 14);
        helper.assertTrue(level.getFluidState(under).isSource() && level.isEmptyBlock(dry), "a wet light hangs in the air");
        KingdomGlowPiece.turn(level, glows.glows().getFirst(), KingdomWearPiece.REVIVED);
        assertLight(helper, under, 9);
        KingdomGlowPiece.turn(level, glows.glows().getFirst(), KingdomWearPiece.REBUILT);
        helper.assertTrue(level.getBlockState(under).is(Blocks.WATER) && level.getFluidState(under).isSource(), "left " + level.getBlockState(under));
        level.setBlock(under, Blocks.AIR.defaultBlockState(), IN_PLACE);
        helper.succeed();
    }

    private static void assertLit(GameTestHelper helper, KingdomBuildingPiece home, BlockPos inTemplate, boolean lit) {
        BlockState state = helper.getLevel().getBlockState(home.toWorld(inTemplate));
        helper.assertTrue(state.hasProperty(BlockStateProperties.LIT) && state.getValue(BlockStateProperties.LIT) == lit, state + " at " + inTemplate);
    }

    private static void assertLight(GameTestHelper helper, BlockPos pos, int light) {
        BlockState state = helper.getLevel().getBlockState(pos);
        helper.assertTrue(state.is(Blocks.LIGHT) && state.getValue(LightBlock.LEVEL) == light, state + ", wanted light " + light);
    }

    private static void propsJoin(GameTestHelper helper, Rotation rotation) {
        ServerLevel level = helper.getLevel();
        List<Part> rail = List.of(part(0, 0, 0, Blocks.OAK_FENCE), part(1, 0, 0, Blocks.OAK_FENCE));
        List<Part> longer = List.of(part(0, 0, 0, Blocks.OAK_FENCE), part(0, 0, 1, Blocks.OAK_FENCE));
        BlockPos at = helper.absolutePos(new BlockPos(4, 2, 4));
        KingdomWearPiece piece = new KingdomWearPiece(at, rotation, QUARTER, new Prop(rail, longer, rail, Optional.empty(), List.of(), true));
        GameTestKit.draw(level, piece);
        Direction along = rotation.rotate(Direction.EAST);
        Direction across = rotation.rotate(Direction.SOUTH);
        helper.assertTrue(isJoined(level, at, along) && isJoined(level, at.relative(along), along.getOpposite()), "drawn as " + level.getBlockState(at));
        helper.assertTrue(piece.dress(level, KingdomWearPiece.DEAD, KingdomWearPiece.REVIVED) == KingdomWearPiece.REVIVED, "gave up");
        helper.assertTrue(isJoined(level, at, across) && isJoined(level, at.relative(across), across.getOpposite()) && !isJoined(level, at, along), "revived as " + level.getBlockState(at));
        clear(level, piece.getBoundingBox());
        helper.succeed();
    }

    private static boolean isJoined(ServerLevel level, BlockPos pos, Direction side) {
        return level.getBlockState(pos).getValue(PipeBlock.PROPERTY_BY_DIRECTION.get(side));
    }

    private static Part part(int x, int y, int z, Block block) {
        return new Part(new BlockPos(x, y, z), block.defaultBlockState());
    }

    private static void lateChunk(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos always = helper.absolutePos(new BlockPos(1, 3, 1));
        BlockPos hole = helper.absolutePos(new BlockPos(3, 3, 1));
        BlockPos taken = helper.absolutePos(new BlockPos(5, 3, 1));
        BlockPos dark = helper.absolutePos(new BlockPos(1, 2, 5));
        BlockPos lit = helper.absolutePos(new BlockPos(3, 2, 5));
        BlockPos darkInside = helper.absolutePos(new BlockPos(6, 2, 6));
        BlockPos altar = helper.absolutePos(new BlockPos(7, 2, 3));
        KingdomGlowPiece glows = new KingdomGlowPiece(QUARTER, List.of(new Glow(always, 5, 10, 3), new Glow(hole, 4, 0, 6), new Glow(taken, 0, 8, 8)));
        level.setBlockAndUpdate(taken, Blocks.GLASS.defaultBlockState());
        for (BlockPos candle : List.of(dark, lit, darkInside)) {
            level.setBlockAndUpdate(candle, Blocks.CANDLE.defaultBlockState());
        }
        GameTestKit.draw(level, glows);
        assertLight(helper, always, 5);
        assertLight(helper, hole, 4);

        QuarterState quarter = new QuarterState(QUARTER, "residential", altar, List.of(new BoundingBox(darkInside)), List.of(dark, lit), List.of(), Set.of(dark, darkInside), glows.glows(), List.of());
        QuarterState palace = new QuarterState("landmark", "palace", altar, List.of());
        KingdomRecord record = KingdomRecord.load(new KingdomRecord("dominion:late_glow", "dominion", altar, new BoundingBox(altar), palace, Map.of(QUARTER, quarter)).save());
        KingdomRevivalData.get(level).put(record);
        quarter = record.quarter(QUARTER);
        helper.assertTrue(quarter.glows().equals(glows.glows()) && quarter.staysDark().equals(Set.of(dark, darkInside)), "a save lost the lights");

        quarter.setRevivalStage(2);
        load(level, quarter);
        assertLight(helper, always, 5);
        record.incrementRevision();
        load(level, quarter);
        assertLight(helper, always, 10);
        helper.assertTrue(level.isEmptyBlock(hole), "the hole still glows");
        helper.assertTrue(level.getBlockState(taken).is(Blocks.GLASS), "a glow took a player's glass");
        helper.assertTrue(level.getBlockState(lit).getValue(BlockStateProperties.LIT) && !level.getBlockState(dark).getValue(BlockStateProperties.LIT) && !level.getBlockState(darkInside).getValue(BlockStateProperties.LIT),
                "the wrong candles burn");

        level.setBlockAndUpdate(hole, Blocks.OAK_PLANKS.defaultBlockState());
        level.setBlockAndUpdate(taken, Blocks.AIR.defaultBlockState());
        quarter.setRevivalStage(KingdomRevivalData.REBUILT);
        record.incrementRevision();
        load(level, quarter);
        assertLight(helper, always, 3);
        assertLight(helper, taken, 8);
        helper.assertTrue(level.getBlockState(hole).is(Blocks.OAK_PLANKS), "a glow took a player's planks");
        helper.succeed();
    }

    private static void load(ServerLevel level, QuarterState quarter) {
        for (ChunkPos chunk : quarter.chunks()) {
            KingdomRevival.onChunkLoad(level, level.getChunk(chunk.x, chunk.z));
        }
    }

    private static void rebuiltGlows(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        KingdomBuildingPiece home = home(helper, Rotation.NONE, List.of(list("wound_first")));
        KingdomGlowPiece glows = new KingdomGlowPiece(QUARTER, home.ownGlows());
        clear(level, home.getBoundingBox());
        GameTestKit.draw(level, home);
        GameTestKit.draw(level, glows);
        QuarterState quarter = quarter(home, glows.glows());
        quarter.setRevivalStage(KingdomRevivalData.POPULATED);
        pass(level, quarter);
        assertLight(helper, home.toWorld(ROOM), 15);
        KingdomRecord record = new KingdomRecord("dominion:glowing_works", "dominion", home.getBoundingBox().getCenter(), home.getBoundingBox(),
                new QuarterState("landmark", "palace", home.getBoundingBox().getCenter(), List.of()), Map.of(QUARTER, quarter));
        Works works = new Works(level, record, FolkTheme.Loader.INSTANCE.get("dominion"), List.of(home, glows), Commission.Loader.INSTANCE);
        works.handInFree(works.quarters().getFirst().loads());
        for (int i = 0; i < PATIENCE && quarter.revivalStage() < KingdomRevivalData.REBUILT; i++) {
            works.mend(level);
        }
        helper.assertTrue(quarter.revivalStage() == KingdomRevivalData.REBUILT, "never rebuilt");
        assertLight(helper, home.toWorld(ROOM), 9);
        assertLit(helper, home, DARK_WINDOW, false);
        assertLit(helper, home, COLD_FIRE, false);
        clear(level, home.getBoundingBox());
        helper.succeed();
    }

    private record Rail(Map<BlockPos, Gap> gaps) implements Mendable {

        @Override
        public String quarter() {
            return QUARTER;
        }

        @Override
        public Map<BlockPos, Block> placeholders(Set<Block> wanted) {
            return Map.of();
        }

        @Override
        public List<BlockPos> deadLights() {
            return List.of();
        }
    }

    private static void sweepClosesGaps(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        List<BlockPos> rail = Stream.of(1, 2, 3, 4, 5).map(x -> helper.absolutePos(new BlockPos(x, 2, 3))).toList();
        BlockPos stood = helper.absolutePos(new BlockPos(6, 2, 6));
        BlockState fence = Blocks.OAK_FENCE.defaultBlockState();
        Mendable.Gap fallen = new Mendable.Gap(Blocks.AIR.defaultBlockState(), fence);
        Mendable.Gap broken = new Mendable.Gap(Blocks.COBBLESTONE_SLAB.defaultBlockState(), fence);
        level.setBlockAndUpdate(rail.get(0), fence);
        level.setBlockAndUpdate(rail.get(2), Blocks.COBBLESTONE_SLAB.defaultBlockState());
        level.setBlockAndUpdate(rail.get(3), Blocks.LIGHT.defaultBlockState());
        level.setBlockAndUpdate(rail.get(4), Blocks.OAK_PLANKS.defaultBlockState());
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.moveTo(Vec3.atBottomCenterOf(stood));
        Sweep sweep = new Sweep(new Rail(Map.of(rail.get(1), fallen, rail.get(2), broken, rail.get(3), fallen, rail.get(4), fallen, stood, fallen)), upkeep());
        for (int i = 0; i < PATIENCE; i++) {
            sweep.clean(level);
        }
        boolean waited = !sweep.isDone() && level.isEmptyBlock(stood);
        level.getServer().getPlayerList().remove(player);
        helper.assertTrue(waited, "walled the player in");
        for (int i = 0; i < PATIENCE && !sweep.isDone(); i++) {
            sweep.clean(level);
        }
        helper.assertTrue(sweep.isDone() && level.getBlockState(stood).is(Blocks.OAK_FENCE), "still waits after the player left");
        for (int i = 0; i < 4; i++) {
            BlockState state = level.getBlockState(rail.get(i));
            helper.assertTrue(state.is(Blocks.OAK_FENCE) && state.getValue(FenceBlock.EAST), "the rail has " + state + " at " + i);
        }
        helper.assertTrue(level.getBlockState(rail.get(4)).is(Blocks.OAK_PLANKS), "took a player's planks");
        helper.succeed();
    }

    private static void rubbleGetsCleared(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos at = helper.absolutePos(new BlockPos(2, 2, 2));
        List<Part> heap = List.of(part(0, 0, 0, Blocks.COBBLESTONE), part(1, 0, 0, Blocks.COBBLESTONE), part(2, 0, 0, Blocks.COBBLESTONE), part(2, 1, 0, Blocks.COBWEB));
        KingdomWearPiece piece = new KingdomWearPiece(at, Rotation.NONE, QUARTER, new Prop(heap, heap, List.of(), Optional.empty()));
        GameTestKit.draw(level, piece);
        level.setBlockAndUpdate(at, Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(at.east(2), Blocks.CRAFTING_TABLE.defaultBlockState());
        level.setBlockAndUpdate(at.east(2).above(), Blocks.TORCH.defaultBlockState());
        helper.assertTrue(piece.dress(level, KingdomWearPiece.DEAD, KingdomWearPiece.REBUILT) == KingdomWearPiece.REBUILT, "gave up on the heap");
        helper.assertTrue(level.isEmptyBlock(at.east()), "left " + level.getBlockState(at.east()));
        helper.assertTrue(level.getBlockState(at.east(2)).is(Blocks.CRAFTING_TABLE) && level.getBlockState(at.east(2).above()).is(Blocks.TORCH), "took what a player built");
        helper.succeed();
    }

    private static void footprint(GameTestHelper helper) {
        BlockPos at = helper.absolutePos(new BlockPos(2, 2, 2));
        Prop bridge = new Prop(List.of(part(0, 0, 0, Blocks.STONE), part(2, -1, 0, Blocks.STONE)), List.of(part(1, 1, 0, Blocks.STONE)), List.of(part(0, 7, 0, Blocks.STONE), part(3, 2, 0, Blocks.STONE)),
                Optional.empty(), List.of(new Glow(new BlockPos(2, 1, 0), 1, 2, 3)), false);
        KingdomWearPiece piece = new KingdomWearPiece(at, Rotation.CLOCKWISE_90, QUARTER, bridge);
        helper.assertTrue(piece.footprint().equals(Set.of(at, at.south().above())), "closes " + piece.footprint());
        helper.assertTrue(piece.ownGlows().equals(List.of(new Glow(at.south(2).above(), 1, 2, 3))), "glows at " + piece.ownGlows());
        helper.succeed();
    }
}
