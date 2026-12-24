package com.mervyn.vaelith.entity;

import net.minecraft.util.Mth;

public record Whetting(float slide, float look, float turn) {

    private static final int STROKE = 40;
    private static final int LOOK = 70;

    static int length(int strokes) {
        return strokes * STROKE + LOOK;
    }

    static boolean isSpark(float time, int strokes) {
        int at = (int) time % length(strokes);
        return at < strokes * STROKE && at % STROKE == STROKE / 2;
    }

    public static Whetting at(float time, int strokes) {
        float t = time % length(strokes);
        int end = strokes * STROKE;
        float look = t - end;
        if (look >= 0) {
            float held = smooth(Math.min(look, LOOK - look) / 16);
            return new Whetting(0, held, Mth.sin(look / LOOK * Mth.TWO_PI) * held);
        }
        return new Whetting(Mth.sin(t / STROKE * Mth.TWO_PI) * smooth(Math.min(t, end - t) / 10), 0, 0);
    }

    private static float smooth(float x) {
        float t = Mth.clamp(x, 0, 1);
        return t * t * (3 - 2 * t);
    }
}
