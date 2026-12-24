package com.mervyn.vaelith.entity;

import net.minecraft.util.Mth;

public record HammerSwing(float raised, float struck, float resting, float rest, float aim) {

    private static final int STROKE = 24;
    private static final int TOP = 11;
    private static final int FALL = 13;
    private static final int HIT = 16;
    private static final int REST = 56;

    static int length(int strokes) {
        return strokes * STROKE + REST;
    }

    static boolean isHit(float time, int strokes) {
        int at = (int) time % length(strokes);
        return at < strokes * STROKE && at % STROKE == HIT;
    }

    public static HammerSwing at(float time, int strokes) {
        float t = time % length(strokes);
        float rest = t - strokes * STROKE;
        if (rest >= 0) {
            return new HammerSwing(0, 0, smooth(Math.min(rest, REST - rest) / 10), rest / REST, 0);
        }
        float s = t % STROKE;
        float fall = Mth.square(Mth.clamp((s - FALL) / (HIT - FALL), 0, 1));
        float aim = (((int) t / STROKE * 2 + strokes) % 3 - 1) * 0.06f;
        return new HammerSwing(smooth(s / TOP) * (1 - fall), fall * (1 - smooth((s - HIT - 1) / 7)), 0, 0, aim);
    }

    private static float smooth(float x) {
        float t = Mth.clamp(x, 0, 1);
        return t * t * (3 - 2 * t);
    }
}
