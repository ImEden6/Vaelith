package com.mervyn.vaelith.gametest;

import com.mervyn.vaelith.entity.KingdomFolk;
import com.mervyn.vaelith.registry.VaelithEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestGenerator;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.world.level.pathfinder.Path;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

import static com.mervyn.vaelith.gametest.GameTestKit.FLOOR;
import static com.mervyn.vaelith.gametest.GameTestKit.test;

public final class PeopleGameTests {

    private static final int FAR_AWAY = 4000;

    private PeopleGameTests() {
    }

    @GameTestGenerator
    public static Collection<TestFunction> tests() {
        List<TestFunction> tests = new ArrayList<>();
        tests.add(test("folk_dont_load_chunks_to_look_for_a_way", FLOOR, 20, PeopleGameTests::leaveUnloaded));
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
}
