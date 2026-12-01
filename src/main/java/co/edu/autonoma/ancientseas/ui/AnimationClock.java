package co.edu.autonoma.ancientseas.ui;

import java.util.function.LongSupplier;

final class AnimationClock {

    static final double MAX_STEP_SECONDS = 0.1;

    private final LongSupplier nanoTime;
    private boolean started;
    private long last;

    AnimationClock() {
        this(System::nanoTime);
    }

    AnimationClock(LongSupplier nanoTime) {
        this.nanoTime = nanoTime;
    }

    double tick() {
        long now = nanoTime.getAsLong();
        double step = started ? Math.min(MAX_STEP_SECONDS, Math.max(0, (now - last) / 1e9)) : 0;
        started = true;
        last = now;
        return step;
    }

    void reset() {
        started = false;
    }
}
