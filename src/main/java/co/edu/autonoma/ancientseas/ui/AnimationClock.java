package co.edu.autonoma.ancientseas.ui;

import java.util.function.LongSupplier;

/**
 * Measures the real time between two animation frames, so decorative animations keep the same speed
 * whatever frame rate the runtime reaches. A long pause counts as at most {@value #MAX_STEP_SECONDS} seconds,
 * so nothing jumps after a stall.
 */
final class AnimationClock {

    /** The largest step one frame may advance, in seconds. */
    static final double MAX_STEP_SECONDS = 0.1;

    private final LongSupplier nanoTime;
    // System.nanoTime() may be negative, so no timestamp value can mean "no previous frame".
    private boolean started;
    private long last;

    /** Creates a clock that reads {@link System#nanoTime()}. */
    AnimationClock() {
        this(System::nanoTime);
    }

    /**
     * Creates a clock that reads another time source.
     *
     * @param nanoTime monotonic time in nanoseconds
     */
    AnimationClock(LongSupplier nanoTime) {
        this.nanoTime = nanoTime;
    }

    /**
     * Returns the seconds since the previous call, capped at {@value #MAX_STEP_SECONDS}; the first call after
     * creation or {@link #reset()} returns 0.
     *
     * @return the time step for this frame
     */
    double tick() {
        long now = nanoTime.getAsLong();
        double step = started ? Math.min(MAX_STEP_SECONDS, Math.max(0, (now - last) / 1e9)) : 0;
        started = true;
        last = now;
        return step;
    }

    /** Forgets the previous frame, so the next {@link #tick()} returns 0. */
    void reset() {
        started = false;
    }
}
