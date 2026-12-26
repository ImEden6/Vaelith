package com.mervyn.vaelith.gametest;

import com.mervyn.vaelith.Constants;
import com.mervyn.vaelith.folk.FolkTheme;
import com.mervyn.vaelith.folk.Sweep;
import com.mervyn.vaelith.registry.VaelithBlocks;
import com.mervyn.vaelith.revival.KingdomRevival;
import com.mervyn.vaelith.revival.KingdomRevivalData;
import com.mervyn.vaelith.revival.KingdomRevivalData.QuarterState;
import com.mervyn.vaelith.worldgen.kingdom.KingdomBuildingPiece;
import com.mervyn.vaelith.worldgen.kingdom.KingdomFixturePiece;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.BoatSpot;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Landing;
import com.mervyn.vaelith.worldgen.kingdom.Mooring;
import com.mervyn.vaelith.worldgen.kingdom.WaterSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.gametest.framework.GameTestGenerator;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import static com.mervyn.vaelith.gametest.GameTestKit.FLOOR;
import static com.mervyn.vaelith.gametest.GameTestKit.test;

public class LandingGameTests {

    private static final int IN_PLACE = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
    private static final int PATIENCE = 200;
    private static final int DEEP = 2;
    private static final int CITY_DEEP = 3;
    private static final double AROUND_THE_BOAT = 0.5;
    private static final Vec3i SIZE = new Vec3i(2, 4, 3);
    private static final BlockPos LEG = new BlockPos(0, 0, 1);
    private static final BlockPos DECK = new BlockPos(1, 2, 2);
    private static final BlockPos LANTERN = new BlockPos(0, 3, 2);
    private static final BlockPos RUBBLE = new BlockPos(1, 0, 2);
    private static final BlockPos BERTH = new BlockPos(-1, 1, 1);

    @GameTestGenerator
    public static Collection<TestFunction> tests() {
        List<TestFunction> tests = new ArrayList<>();
        for (Rotation rotation : Rotation.values()) {
            tests.add(test("landing_is_built_back_" + rotation.getSerializedName(), FLOOR, 100, helper -> builtBack(helper, rotation)));
            tests.add(test("landing_of_the_city_is_built_back_" + rotation.getSerializedName(), FLOOR, 100, helper -> cityLanding(helper, rotation)));
        }
        return tests;
    }

    private static ResourceLocation template(GameTestHelper helper, String name, Map<BlockPos, BlockState> blocks) {
        ServerLevel level = helper.getLevel();
        BlockPos corner = helper.absolutePos(new BlockPos(1, 2, 1));
        blocks.forEach((at, state) -> level.setBlock(corner.offset(at), state, IN_PLACE));
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "gametest/" + name);
        level.getStructureManager().getOrCreate(id).fillFromWorld(level, corner, SIZE, false, Blocks.AIR);
        blocks.keySet().forEach(at -> level.setBlock(corner.offset(at), Blocks.AIR.defaultBlockState(), IN_PLACE));
        return id;
    }

    private static void builtBack(GameTestHelper helper, Rotation rotation) {
        ServerLevel level = helper.getLevel();
        BlockState brick = Blocks.STONE_BRICKS.defaultBlockState();
        BlockState lantern = VaelithBlocks.PLACEHOLDER_LANTERN.get().defaultBlockState();
        Map<BlockPos, BlockState> whole = Map.of(LEG, brick, LEG.above(), VaelithBlocks.PLACEHOLDER_WALL.get().defaultBlockState(), DECK, Blocks.STONE_BRICK_SLAB.defaultBlockState(), DECK.above(), lantern, LANTERN.below(), brick, LANTERN, lantern);
        ResourceLocation wholeId = template(helper, "landing_" + rotation.getSerializedName(), whole);
        ResourceLocation deadId = template(helper, "landing_dead_" + rotation.getSerializedName(), Map.of(LEG, brick, RUBBLE, brick, LANTERN.below(), brick, LANTERN, lantern));

        BlockPos corner = helper.absolutePos(new BlockPos(2, 2, 2));
        BlockPos pos = KingdomBuildingPiece.anchor(level.getStructureManager(), wholeId, rotation, corner.getX(), corner.getY(), corner.getZ());
        KingdomFixturePiece piece = new KingdomFixturePiece(level.getStructureManager(), level.registryAccess(), deadId, pos, rotation, Constants.MOD_ID + ":palette/celestial", "residential#0", false,
                Optional.of(new Landing(wholeId, DEEP, Optional.of(new BoatSpot(BERTH, Direction.SOUTH, Boat.Type.BIRCH)))));
        StructurePieceSerializationContext context = StructurePieceSerializationContext.fromLevel(level);
        CompoundTag saved = piece.createTag(context);
        KingdomFixturePiece loaded = (KingdomFixturePiece) piece.getType().load(context, saved);
        helper.assertTrue(loaded.createTag(context).equals(saved) && loaded.gaps().equals(piece.gaps()) && loaded.moorings().equals(piece.moorings()), "the landing changed in a save");

        BoundingBox box = piece.getBoundingBox();
        BoundingBox lake = new BoundingBox(box.minX() - 1, box.minY(), box.minZ() - 1, box.maxX() + 1, box.minY() + DEEP - 1, box.maxZ() + 1);
        BlockPos.betweenClosedStream(lake).forEach(at -> level.setBlock(at, Blocks.WATER.defaultBlockState(), IN_PLACE));
        GameTestKit.draw(level, loaded);
        helper.assertTrue(level.getBlockState(at(piece, DECK)).isAir() && level.getBlockState(at(piece, LEG.above())).is(Blocks.WATER) && level.getBlockState(at(piece, RUBBLE)).is(Blocks.STONE_BRICKS), "the dead landing is whole");
        helper.assertTrue(!level.getBlockState(at(piece, LANTERN)).getValue(BlockStateProperties.LIT), "a dead lantern burns");

        QuarterState quarter = new QuarterState("residential#0", "residential", corner, List.of(), loaded.deadLights(), List.of(), Set.of(), List.of(), loaded.moorings());
        quarter.setRevivalStage(2);
        pass(level, quarter);
        helper.assertTrue(level.getBlockState(at(piece, LANTERN)).getValue(BlockStateProperties.LIT), "the lantern stays dark");
        helper.assertTrue(boats(level, box).isEmpty(), "a boat came too early");

        Sweep sweep = new Sweep(loaded, FolkTheme.Loader.INSTANCE.get("celestial").works().orElseThrow());
        for (int i = 0; i < PATIENCE && !sweep.isDone(); i++) {
            sweep.clean(level);
        }
        Map<BlockPos, Block> now = whole.keySet().stream().collect(Collectors.toMap(at -> at, at -> level.getBlockState(at(piece, at)).getBlock()));
        helper.assertTrue(sweep.isDone() && loaded.paintedAs(level.registryAccess(), VaelithBlocks.PLACEHOLDER_WALL.get()).contains(now.get(LEG.above())) && now.get(DECK) == Blocks.STONE_BRICK_SLAB, "rebuilt as " + now);
        helper.assertTrue(level.getBlockState(at(piece, DECK.above())).getValue(BlockStateProperties.LIT), "the new lantern is " + level.getBlockState(at(piece, DECK.above())));
        helper.assertTrue(level.getBlockState(at(piece, RUBBLE)).is(Blocks.WATER), "left " + level.getBlockState(at(piece, RUBBLE)));

        quarter.setRevivalStage(KingdomRevivalData.REBUILT);
        pass(level, quarter);
        List<Boat> boats = boats(level, box);
        Mooring berth = piece.moorings().getFirst();
        helper.assertTrue(boats.size() == 1 && boats.getFirst().getVariant() == Boat.Type.BIRCH && boats.getFirst().blockPosition().equals(berth.pos()), "boats " + boats + " at " + berth);
        helper.assertTrue(Direction.fromYRot(boats.getFirst().getYRot()) == rotation.rotate(Direction.SOUTH), "the boat points to " + boats.getFirst().getYRot());
        boats.getFirst().discard();
        QuarterState again = QuarterState.load(quarter.save());
        pass(level, again);
        helper.assertTrue(boats(level, box).isEmpty(), "a second boat came");
        BlockPos.betweenClosedStream(box.inflatedBy(1)).filter(at -> at.getY() >= box.minY()).forEach(at -> level.setBlock(at, Blocks.AIR.defaultBlockState(), IN_PLACE));
        helper.succeed();
    }

    private static void cityLanding(GameTestHelper helper, Rotation rotation) {
        ServerLevel level = helper.getLevel();
        WaterSet.Landings set = GameTestKit.kingdom(level, "celestial").city().water().orElseThrow().landings().orElseThrow();
        ResourceLocation deadId = set.dead().orElseThrow();
        BlockPos corner = helper.absolutePos(new BlockPos(2, 2, 2));
        BlockPos pos = KingdomBuildingPiece.anchor(level.getStructureManager(), deadId, rotation, corner.getX(), corner.getY(), corner.getZ());
        KingdomFixturePiece piece = new KingdomFixturePiece(level.getStructureManager(), level.registryAccess(), deadId, pos, rotation, Constants.MOD_ID + ":palette/celestial", "residential#0", false,
                Optional.of(new Landing(set.template(), CITY_DEEP, set.boat())));
        BoundingBox box = piece.getBoundingBox();
        BlockPos.betweenClosedStream(box.inflatedBy(2)).filter(at -> at.getY() >= box.minY()).forEach(at ->
                level.setBlock(at, (at.getY() < box.minY() + CITY_DEEP ? Blocks.WATER : Blocks.AIR).defaultBlockState(), IN_PLACE));
        GameTestKit.draw(level, piece);
        List<BlockState> dead = blocks(level, box);
        helper.assertTrue(dead.stream().noneMatch(state -> state.hasProperty(BlockStateProperties.LIT)), "the dead landing is " + dead);

        QuarterState quarter = new QuarterState("residential#0", "residential", corner, List.of(), piece.deadLights(), List.of(), Set.of(), List.of(), piece.moorings());
        quarter.setRevivalStage(2);
        pass(level, quarter);
        helper.assertTrue(boats(level, box).isEmpty(), "a boat came too early");
        Sweep sweep = new Sweep(piece, FolkTheme.Loader.INSTANCE.get("celestial").works().orElseThrow());
        for (int i = 0; i < PATIENCE && !sweep.isDone(); i++) {
            sweep.clean(level);
        }
        List<BlockState> whole = blocks(level, box);
        List<BlockState> lanterns = whole.stream().filter(state -> state.hasProperty(BlockStateProperties.LIT)).toList();
        long built = level.getStructureManager().getOrCreate(set.template()).save(new CompoundTag()).getList("blocks", Tag.TAG_COMPOUND).size();
        helper.assertTrue(sweep.isDone() && lanterns.size() == 1 && lanterns.getFirst().getValue(BlockStateProperties.LIT), "lanterns " + lanterns + ", done " + sweep.isDone());
        helper.assertTrue(whole.stream().filter(state -> !state.isAir() && !state.is(Blocks.WATER)).count() == built, built + " blocks in the template, stands as " + whole);

        quarter.setRevivalStage(KingdomRevivalData.REBUILT);
        pass(level, quarter);
        List<Boat> boats = boats(level, box);
        helper.assertTrue(boats.size() == 1 && isClear(level, box, boats.getFirst().getBoundingBox().inflate(AROUND_THE_BOAT, 0, AROUND_THE_BOAT)), "boats " + boats);
        QuarterState again = QuarterState.load(quarter.save());
        pass(level, again);
        helper.assertTrue(boats(level, box).equals(boats), "after a reload there are " + boats(level, box));
        boats.getFirst().discard();
        pass(level, QuarterState.load(again.save()));
        helper.assertTrue(boats(level, box).isEmpty(), "a second boat came");
        BlockPos.betweenClosedStream(box.inflatedBy(2)).filter(at -> at.getY() >= box.minY()).forEach(at -> level.setBlock(at, Blocks.AIR.defaultBlockState(), IN_PLACE));
        helper.succeed();
    }

    private static boolean isClear(ServerLevel level, BoundingBox landing, AABB space) {
        return BlockPos.betweenClosedStream(landing).filter(at -> !level.getBlockState(at).getCollisionShape(level, at).isEmpty()).noneMatch(at -> new AABB(at).intersects(space));
    }

    private static List<BlockState> blocks(ServerLevel level, BoundingBox box) {
        return BlockPos.betweenClosedStream(box).map(level::getBlockState).toList();
    }

    private static BlockPos at(KingdomFixturePiece piece, BlockPos inTemplate) {
        return inTemplate.rotate(piece.getRotation()).offset(piece.templatePosition());
    }

    private static List<Boat> boats(ServerLevel level, BoundingBox box) {
        return level.getEntitiesOfClass(Boat.class, AABB.of(box.inflatedBy(2)));
    }

    private static void pass(ServerLevel level, QuarterState quarter) {
        quarter.chunks().forEach(chunk -> KingdomRevival.applyQuarterPass(level, level.getChunk(chunk.x, chunk.z), quarter, false));
    }
}
