package co.edu.autonoma.ancientseas.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class AnimationClockTest {

    private long now;

    @Test
    void theFirstTickIsZeroAndLaterTicksMeasureRealTime() {
        AnimationClock clock = new AnimationClock(() -> now);
        now = 5_000_000_000L;

        assertEquals(0, clock.tick());
        now += 16_000_000L;
        assertEquals(0.016, clock.tick(), 1e-9);
        now += 70_000_000L;
        assertEquals(0.070, clock.tick(), 1e-9);
    }

    @Test
    void negativeReadingsStillMeasureTime() {
        // System.nanoTime() has an arbitrary origin and may be negative.
        AnimationClock clock = new AnimationClock(() -> now);
        now = -5_000_000_000L;

        assertEquals(0, clock.tick());
        now += 16_000_000L;
        assertEquals(0.016, clock.tick(), 1e-9);
        clock.reset();
        assertEquals(0, clock.tick());
    }

    @Test
    void aLongStallAdvancesAtMostTheMaximumStep() {
        AnimationClock clock = new AnimationClock(() -> now);
        clock.tick();
        now += 2_000_000_000L;

        assertEquals(AnimationClock.MAX_STEP_SECONDS, clock.tick(), 1e-9);
    }

    @Test
    void resetMakesTheNextTickZero() {
        AnimationClock clock = new AnimationClock(() -> now);
        clock.tick();
        now += 50_000_000L;
        clock.reset();

        assertEquals(0, clock.tick());
    }

    @Test
    void timeGoingBackwardsNeverGivesANegativeStep() {
        AnimationClock clock = new AnimationClock(() -> now);
        now = 1_000_000_000L;
        clock.tick();
        now -= 10_000_000L;

        assertEquals(0, clock.tick());
    }
}
