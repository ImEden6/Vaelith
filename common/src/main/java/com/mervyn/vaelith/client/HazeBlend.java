package com.mervyn.vaelith.client;

public class HazeBlend {

    static final long BLEND_MILLIS = 2000;

    private Haze target = Haze.NONE;
    private Haze from = Haze.NONE;
    private Haze to = Haze.NONE;
    private long changedAt;
    private boolean fresh = true;

    public void forget() {
        fresh = true;
    }

    public void aim(Haze haze, long now) {
        if (fresh) {
            from = to = target = haze;
            fresh = false;
        } else if (!haze.equals(target)) {
            Haze current = at(now);
            from = current.strength() == 0 ? haze.faded() : current;
            to = haze.strength() == 0 ? current.faded() : haze;
            target = haze;
            changedAt = now;
        }
    }

    public Haze at(long now) {
        return from.lerp(Math.min(1, (now - changedAt) / (float) BLEND_MILLIS), to);
    }
}
