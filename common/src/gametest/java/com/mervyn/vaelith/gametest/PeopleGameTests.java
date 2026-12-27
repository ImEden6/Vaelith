package com.mervyn.vaelith.gametest;

import com.mervyn.vaelith.entity.KingdomFolk;
import com.mervyn.vaelith.registry.VaelithEntities;
import com.mervyn.vaelith.revival.KingdomRevival;
import com.mervyn.vaelith.revival.KingdomRevivalData.QuarterState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestGenerator;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

import static com.mervyn.vaelith.gametest.GameTestKit.FLOOR;
import static com.mervyn.vaelith.gametest.GameTestKit.test;

public final class PeopleGameTests {

    private static final int FAR_AWAY = 4000;
    private static final int STEPS = 4;

    private PeopleGameTests() {
    }

    @GameTestGenerator
    public static Collection<TestFunction> tests() {
        List<TestFunction> tests = new ArrayList<>();
        tests.add(test("folk_dont_load_chunks_to_look_for_a_way", FLOOR, 20, PeopleGameTests::leaveUnloaded));
        Direction.Plane.HORIZONTAL.forEach(way -> tests.add(test("folk_walk_through_the_middle_going_" + way.getName(), FLOOR, 200, helper -> walkThroughTheMiddle(helper, way))));
        tests.add(test("spawners_go_before_their_chunk_ticks", FLOOR, 20, PeopleGameTests::takeSpawnerEarly));
        return tests;
    }

    private static void leaveUnloaded(GameTestHelper helper) {
        KingdomFolk folk = helper.spawn(VaelithEntities.KINGDOM_FOLK.get(), new BlockPos(3, 2, 3));
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(folk.onGround(), "still in the air"))
                .thenExecute(() -> {
                    BlockPos far = folk.blockPosition().offset(FAR_AWAY, 0, 0);
                    helper.assertTrue(folk.getNavigation().createPath(folk.blockPosition().east(2), 0) != null, "no way across the floor");
                    helper.assertFalse(helper.getLevel().hasChunkAt(far), "it's loaded already");
                    Path away = folk.getNavigation().createPath(far, 0);
                    helper.assertFalse(helper.getLevel().hasChunkAt(far), "loaded a chunk to look for a way");
                    helper.assertTrue(away == null, "found a way out of the loaded world");
                })
                .thenSucceed();
    }

    private static void walkThroughTheMiddle(GameTestHelper helper, Direction way) {
        BlockPos start = new BlockPos(3, 2, 3).relative(way, -2);
        KingdomFolk folk = helper.spawn(VaelithEntities.KINGDOM_FOLK.get(), start);
        BlockPos goal = helper.absolutePos(start).relative(way, STEPS);
        PathNavigation navigation = folk.getNavigation();
        Vec3[] before = {folk.position()};
        int[] node = {1};
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(folk.onGround(), "still in the air"))
                .thenExecute(() -> navigation.moveTo(navigation.createPath(goal, 0), 1))
                .thenExecute(() -> helper.onEachTick(() -> {
                    Path path = navigation.getPath();
                    if (path != null && path.getNextNodeIndex() > node[0] && node[0] < STEPS) {
                        double gap = before[0].distanceTo(Vec3.atBottomCenterOf(path.getNodePos(node[0])));
                        helper.assertTrue(gap > 0.3 && gap <= 0.45, "turned to the next block " + gap + " away from the middle of this one");
                        node[0] = path.getNextNodeIndex();
                    }
                    before[0] = folk.position();
                }))
                .thenWaitUntil(() -> helper.assertTrue(node[0] == STEPS, "got to block " + node[0]))
                .thenSucceed();
    }

    private static void takeSpawnerEarly(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos spawner = helper.absolutePos(new BlockPos(3, 2, 3));
        LevelChunk chunk = level.getChunkAt(spawner);
        level.setBlockAndUpdate(spawner, Blocks.SPAWNER.defaultBlockState());
        chunk.removeBlockEntity(spawner);
        CompoundTag fresh = new CompoundTag();
        fresh.putString("id", "DUMMY");
        fresh.putInt("x", spawner.getX());
        fresh.putInt("y", spawner.getY());
        fresh.putInt("z", spawner.getZ());
        chunk.setBlockEntityNbt(fresh);
        KingdomRevival.applyQuarterPass(level, chunk, new QuarterState("garrison#0", "garrison", spawner, List.of(new BoundingBox(spawner))), true);
        helper.assertTrue(level.isEmptyBlock(spawner), "the spawner is still there");
        helper.assertTrue(chunk.getBlockEntityNbt(spawner) == null, "the chunk still waits for the spawner that's gone");
        helper.succeed();
    }
}
