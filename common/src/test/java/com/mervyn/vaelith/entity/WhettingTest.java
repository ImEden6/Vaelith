package com.mervyn.vaelith.entity;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WhettingTest {

    @Test
    void nothingJumps() {
        for (int strokes = 3; strokes <= 5; strokes++) {
            Whetting before = Whetting.at(0, strokes);
            for (float time = 0.25f; time <= 2 * Whetting.length(strokes); time += 0.25f) {
                Whetting now = Whetting.at(time, strokes);
                assertTrue(Math.abs(now.slide() - before.slide()) < 0.08f && Math.abs(now.look() - before.look()) < 0.03f && Math.abs(now.turn() - before.turn()) < 0.04f, strokes + " strokes at " + time);
                assertTrue(now.slide() == 0 || now.look() == 0, "sliding while looking at " + time);
                before = now;
            }
        }
    }

    @Test
    void sparksOnEveryPass() {
        for (int strokes = 3; strokes <= 5; strokes++) {
            int sparks = 0;
            for (int time = 0; time < Whetting.length(strokes); time++) {
                sparks += Whetting.isSpark(time, strokes) ? 1 : 0;
            }
            assertEquals(4 * strokes - 1, sparks);
        }
    }
}
