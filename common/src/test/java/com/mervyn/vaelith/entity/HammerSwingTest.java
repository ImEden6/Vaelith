package com.mervyn.vaelith.entity;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HammerSwingTest {

    @Test
    void theHammerLandsWhenItSounds() {
        for (int strokes = 3; strokes <= 5; strokes++) {
            int count = strokes;
            int length = HammerSwing.length(strokes);
            int[] hits = IntStream.range(0, length).filter(time -> HammerSwing.isHit(time, count)).toArray();
            assertEquals(strokes, hits.length);
            for (int hit : hits) {
                String ctx = strokes + " strokes, hit at " + hit;
                assertEquals(1, HammerSwing.at(hit, strokes).struck(), ctx);
                assertEquals(0, HammerSwing.at(hit - 3, strokes).struck(), ctx);
                for (int top = hit - 5; top <= hit - 3; top++) {
                    assertEquals(1, HammerSwing.at(top, strokes).raised(), ctx);
                }
            }
            assertEquals(16, hits[0]);
            assertEquals(List.of(24, 26, 28).get(strokes - 3), hits[1] - hits[0]);
        }
    }

    @Test
    void theArmNeverJumps() {
        for (int strokes = 3; strokes <= 5; strokes++) {
            for (int time = 0; time < HammerSwing.length(strokes); time++) {
                String ctx = strokes + " strokes, tick " + time;
                HammerSwing now = HammerSwing.at(time, strokes);
                HammerSwing next = HammerSwing.at(time + 1, strokes);
                step(now.raised(), next.raised(), ctx);
                step(now.struck(), next.struck(), ctx);
                step(now.resting(), next.resting(), ctx);
            }
        }
    }

    @Test
    void nobodyStaysInStep() {
        for (int mine = 3; mine <= 5; mine++) {
            for (int theirs = 3; theirs <= 5; theirs++) {
                if (mine == theirs) {
                    continue;
                }
                int hit = -1;
                for (int time = 0; time < HammerSwing.length(mine) * 2; time++) {
                    if (!HammerSwing.isHit(time, mine)) {
                        continue;
                    }
                    for (int start = 0; hit >= 0 && start < HammerSwing.length(theirs); start++) {
                        assertFalse(HammerSwing.isHit(hit + start, theirs) && HammerSwing.isHit(time + start, theirs),
                                mine + " and " + theirs + " strokes hit together at " + hit + " and " + time);
                    }
                    hit = time;
                }
            }
        }
    }

    private static void step(float now, float next, String ctx) {
        assertTrue(now >= 0 && now <= 1, ctx + " is at " + now);
        assertTrue(Math.abs(next - now) <= 0.6f, ctx + " goes from " + now + " to " + next);
    }
}
