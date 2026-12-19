package me.remag501.adventure.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.Test;

class RotationTrackTest {

    private static final Instant START = Instant.parse("2025-07-27T00:00:00Z");

    /** A clock the test moves by hand. */
    private static final class MutableClock extends Clock {
        private Instant now;

        MutableClock(Instant now) {
            this.now = now;
        }

        void set(Instant instant) {
            this.now = instant;
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }

    private static List<WorldInfo> worlds(String... ids) {
        return java.util.Arrays.stream(ids)
                .map(id -> new WorldInfo(id, null, id, id, null, null))
                .toList();
    }

    private static RotationTrack track(MutableClock clock, int cycleMinutes, String... worldIds) {
        return new RotationTrack("default", worlds(worldIds), cycleMinutes, START, null, clock);
    }

    @Test
    void countsDownToTheNextCycle() {
        MutableClock clock = new MutableClock(START.plusSeconds(30));
        RotationTrack track = track(clock, 2, "a", "b");

        assertEquals(90, track.getSecondsUntilNextCycle());
        assertEquals(1, track.getMinutesUntilNextCycle());
        assertFalse(track.isNewCycle());
    }

    @Test
    void flagsNewCycleExactlyOnceWhenTheBoundarySecondIsHit() {
        MutableClock clock = new MutableClock(START.plusSeconds(119));
        RotationTrack track = track(clock, 2, "a", "b");

        clock.set(START.plusSeconds(120));
        track.tick();
        assertTrue(track.isNewCycle());

        clock.set(START.plusSeconds(121));
        track.tick();
        assertFalse(track.isNewCycle());
    }

    @Test
    void flagsNewCycleEvenWhenTheBoundarySecondIsSkipped() {
        // Ticks land at 119s and 121s: the old "secondsIntoCycle == 0" check never fired.
        MutableClock clock = new MutableClock(START.plusSeconds(119));
        RotationTrack track = track(clock, 2, "a", "b");

        clock.set(START.plusSeconds(121));
        track.tick();

        assertTrue(track.isNewCycle());
        assertEquals("b", track.getCurrentWorld().getId());
    }

    @Test
    void freshTrackIsNotANewCycleEvenOnTheBoundary() {
        MutableClock clock = new MutableClock(START.plusSeconds(240));
        RotationTrack track = track(clock, 2, "a", "b");

        assertFalse(track.isNewCycle());
        assertEquals(120, track.getSecondsUntilNextCycle());
    }

    @Test
    void rotatesThroughWorldsInOrder() {
        MutableClock clock = new MutableClock(START);
        RotationTrack track = track(clock, 2, "a", "b", "c");

        assertEquals("a", track.getCurrentWorld().getId());
        assertEquals("b", track.getNextWorld().getId());

        clock.set(START.plusSeconds(2 * 120));
        assertEquals("c", track.getCurrentWorld().getId());
        assertEquals("a", track.getNextWorld().getId());
    }

    @Test
    void startCycleInTheFutureDoesNotProduceNegativeCountdown() {
        MutableClock clock = new MutableClock(START.minusSeconds(30));
        RotationTrack track = track(clock, 2, "a", "b");

        assertEquals(30, track.getSecondsUntilNextCycle());
        assertEquals("b", track.getCurrentWorld().getId());
    }

    @Test
    void rejectsInvalidConfiguration() {
        MutableClock clock = new MutableClock(START);
        assertThrows(IllegalArgumentException.class, () -> track(clock, 0, "a"));
        assertThrows(IllegalArgumentException.class, () -> track(clock, 2));
    }
}
