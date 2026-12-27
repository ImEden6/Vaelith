package com.mervyn.vaelith.gametest;

import com.mervyn.vaelith.Constants;
import com.mervyn.vaelith.folk.FolkTheme;
import com.mervyn.vaelith.folk.Sweep;
import com.mervyn.vaelith.registry.VaelithBlocks;
import com.mervyn.vaelith.worldgen.kingdom.Glow;
import com.mervyn.vaelith.worldgen.kingdom.KingdomGlowPiece;
import com.mervyn.vaelith.worldgen.kingdom.KingdomGround;
import com.mervyn.vaelith.worldgen.kingdom.KingdomGround.Kind;
import com.mervyn.vaelith.worldgen.kingdom.KingdomGroundPiece;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Rect;
import com.mervyn.vaelith.worldgen.kingdom.KingdomWearPiece;
import com.mervyn.vaelith.worldgen.kingdom.Mendable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestGenerator;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.StructureStart;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static com.mervyn.vaelith.gametest.GameTestKit.FLOOR;
import static com.mervyn.vaelith.gametest.GameTestKit.test;

public class GroundGameTests {

    private static final String ROOM_FOR_A_GARDEN = Constants.MOD_ID + ":kingdom/palace";
    private static final int IN_PLACE = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
    private static final int LONG = 20;
    private static final int ROWS = 5;
    private static final int PATIENCE = 4000;

    @GameTestGenerator
    public static Collection<TestFunction> tests() {
        return List.of(
                test("broken_garden_walls_get_mended", ROOM_FOR_A_GARDEN, 200, GroundGameTests::mendGardenWalls),
                test("no_glow_in_a_prop", FLOOR, 200, GroundGameTests::glowsKeepOutOfProps)
        );
    }

    private static void mendGardenWalls(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        KingdomGround.Draft draft = new KingdomGround.Draft(new Rect(-1, -1, LONG + 1, 3 * ROWS + 1)).paint(new Rect(0, 0, LONG, 3 * ROWS), Kind.GARDEN, 0, 0);
        for (int row = 0; row < ROWS; row++) {
            draft.paint(new Rect(0, 3 * row + 1, LONG, 3 * row + 1), Kind.LOW_WALL, 0, 0);
        }
        KingdomGroundPiece garden = GameTestKit.ground(level, "dominion", helper.absolutePos(new BlockPos(2, 2, 2)), draft.build(), 0, "residential#0", GameTestKit.lamps());
        BlockPos.betweenClosedStream(garden.getBoundingBox()).forEach(pos -> level.setBlock(pos, Blocks.AIR.defaultBlockState(), IN_PLACE));
        GameTestKit.draw(level, garden);

        Map<BlockPos, Mendable.Gap> gaps = garden.gaps();
        gaps.forEach((pos, gap) -> helper.assertTrue(level.getBlockState(pos).is(gap.left().getBlock()), level.getBlockState(pos) + " isn't broken at " + pos.toShortString()));
        List<BlockPos> rails = gaps.keySet().stream().filter(pos -> gaps.get(pos).left().isAir()).sorted().toList();
        List<BlockPos> hedges = gaps.keySet().stream().filter(pos -> gaps.get(pos).left().is(Blocks.DARK_OAK_FENCE)).sorted().toList();
        List<BlockPos> feet = gaps.keySet().stream().filter(pos -> gaps.get(pos).left().getBlock() instanceof StairBlock).sorted().toList();
        helper.assertTrue(rails.size() > 4 && !feet.isEmpty(), "only " + rails.size() + " rails and " + feet.size() + " feet are broken");
        Map<BlockPos, Block> own = Map.of(rails.get(0), Blocks.OAK_PLANKS, feet.get(feet.size() - 1), Blocks.CHEST);
        own.forEach((pos, block) -> level.setBlock(pos, block.defaultBlockState(), IN_PLACE));

        Sweep sweep = new Sweep(garden, FolkTheme.Loader.INSTANCE.get("dominion").works().orElseThrow());
        for (int i = 0; i < PATIENCE && !sweep.isDone(); i++) {
            sweep.clean(level);
        }
        helper.assertTrue(sweep.isDone(), "never finished");
        own.forEach((pos, block) -> helper.assertTrue(level.getBlockState(pos).is(block), "took a player's " + block));
        rails.stream().filter(pos -> !own.containsKey(pos)).forEach(pos -> {
            BlockState rail = level.getBlockState(pos);
            helper.assertTrue(rail.is(gaps.get(pos).placeholder().getBlock()), "the rail is " + rail + " at " + pos.toShortString());
            for (Direction side : Direction.Plane.HORIZONTAL) {
                helper.assertTrue(!rail.is(Blocks.DARK_OAK_FENCE) || !level.getBlockState(pos.relative(side)).is(Blocks.DARK_OAK_FENCE) || rail.getValue(PipeBlock.PROPERTY_BY_DIRECTION.get(side)), "the rail is open to the " + side + " at " + pos.toShortString());
            }
        });
        feet.stream().filter(pos -> !own.containsKey(pos)).forEach(pos -> helper.assertTrue(level.getBlockState(pos).is(VaelithBlocks.ANCIENT_STONE_BRICKS.get()), "the foot is " + level.getBlockState(pos)));
        hedges.forEach(pos -> helper.assertTrue(level.getBlockState(pos).is(gaps.get(pos).placeholder().getBlock()), "the hedge is " + level.getBlockState(pos)));
        helper.succeed();
    }

    private static void glowsKeepOutOfProps(GameTestHelper helper) {
        StructureStart start = KingdomGameTests.start(helper.getLevel(), "dominion", new ChunkPos(helper.absolutePos(BlockPos.ZERO)));
        helper.assertTrue(start.isValid(), "no city was planned");
        List<Glow> glows = start.getPieces().stream().filter(KingdomGlowPiece.class::isInstance).flatMap(piece -> ((KingdomGlowPiece) piece).glows().stream()).toList();
        Set<BlockPos> props = start.getPieces().stream().filter(KingdomWearPiece.class::isInstance).flatMap(piece -> ((KingdomWearPiece) piece).cells().stream()).collect(Collectors.toSet());
        helper.assertTrue(glows.size() > 500 && !props.isEmpty(), glows.size() + " glows, " + props.size() + " prop cells");
        glows.forEach(glow -> helper.assertFalse(props.contains(glow.pos()), "a glow in a prop at " + glow.pos().toShortString()));
        helper.succeed();
    }
}
