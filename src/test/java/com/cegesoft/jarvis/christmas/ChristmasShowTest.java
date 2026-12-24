package com.cegesoft.jarvis.christmas;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Whole shows played on a virtual clock.
 */
class ChristmasShowTest {

    private static final long MINUTE = 60_000;

    private RelayWear wear;
    private final FakeClock clock = new FakeClock();

    @BeforeEach
    void createWear() {
        wear = new RelayWear();
    }

    private static class FakeClock implements ChristmasShow.Clock {
        private long now = 1_800_000_000_000L;
        private long stopAt = Long.MAX_VALUE;

        @Override
        public long now() {
            return now;
        }

        @Override
        public boolean sleep(long ms) {
            now = Math.min(now + ms, Math.max(now, stopAt));
            return now < stopAt;
        }

        @Override
        public void pause(long ms) {
            now += ms;
        }
    }

    private class FakeLamp implements Lamp {
        private final String id;
        private final RelayLimits limits;
        private final List<Long> changes = new ArrayList<>();
        private boolean on;
        private boolean reachable = true;
        private int requests;

        private FakeLamp(String id, RelayLimits limits, boolean on) {
            this.id = id;
            this.limits = limits;
            this.on = on;
        }

        @Override
        public String id() {
            return id;
        }

        @Override
        public RelayLimits limits() {
            return limits;
        }

        boolean isOn() {
            return on;
        }

        /**
         * A pulse : toggles whatever is asked, so a wrong count would show in the final state.
         */
        @Override
        public boolean flip(boolean flipped) {
            requests++;
            if (!reachable)
                return false;
            changes.add(clock.now());
            on = !on;
            return true;
        }

        @Override
        public boolean isUsedBySomebody() {
            return false;
        }
    }

    private List<FakeLamp> lamps(int count, RelayLimits limits) {
        List<FakeLamp> lamps = new ArrayList<>();
        for (int i = 0; i < count; i++)
            lamps.add(new FakeLamp(String.valueOf(i + 2), limits, i % 3 == 0));
        return lamps;
    }

    private ChristmasShow show(Animation animation, List<FakeLamp> lamps, long duration) {
        return new ChristmasShow(animation, lamps, duration, wear, clock, new Random(1));
    }

    private static void assertWithinLimits(FakeLamp lamp) {
        for (int i = 1; i < lamp.changes.size(); i++)
            assertTrue(lamp.changes.get(i) - lamp.changes.get(i - 1) >= lamp.limits.minIntervalMs(), "too fast");
        // the animation, plus one change to go back to the initial state
        int perMinute = lamp.limits.maxPerMinute() + 1;
        for (int i = perMinute; i < lamp.changes.size(); i++)
            assertTrue(lamp.changes.get(i) - lamp.changes.get(i - perMinute) >= MINUTE, "too many changes in a minute");
    }

    @ParameterizedTest
    @EnumSource(Animation.class)
    void everyRelayStaysWithinItsLimitsAndGoesBackToItsInitialState(Animation animation) throws Exception {
        for (RelayLimits limits : List.of(RelayLimits.PULSE_RELAY, RelayLimits.STATIC_RELAY)) {
            for (int count = animation.getMinLamps(); count <= ChristmasManager.MAX_LAMPS; count++) {
                for (long minutes : new long[]{5, 10, 20}) {
                    createWear();
                    List<FakeLamp> lamps = lamps(count, limits);
                    List<Boolean> initial = lamps.stream().map(FakeLamp::isOn).toList();
                    long start = clock.now();
                    ChristmasShow show = show(animation, lamps, minutes * MINUTE);
                    show.run();

                    assertEquals(initial, lamps.stream().map(FakeLamp::isOn).toList());
                    lamps.forEach(ChristmasShowTest::assertWithinLimits);
                    assertTrue(lamps.stream().allMatch(lamp -> lamp.changes.size() >= 2), "every lamp plays");
                    long played = clock.now() - start;
                    assertTrue(played >= minutes * MINUTE && played <= minutes * MINUTE + 3 * MINUTE,
                            count + " lamps, " + minutes + " min : lasted " + played / 1000 + " s");
                    assertTrue(show.getTempo().stepMs() >= Tempo.MIN_STEP_MS);
                }
            }
        }
    }

    @Test
    void showsStartedOneAfterTheOtherStillRespectTheLimitPerMinute() throws Exception {
        List<FakeLamp> lamps = lamps(3, RelayLimits.PULSE_RELAY);
        for (int i = 0; i < 6; i++) {
            clock.stopAt = clock.now() + 5_000;
            show(Animation.TWINKLE, lamps, 20 * MINUTE).run();
        }
        lamps.forEach(ChristmasShowTest::assertWithinLimits);
    }

    @Test
    void aSingleLampFlashesThenRests() throws Exception {
        List<FakeLamp> lamps = List.of(new FakeLamp("2", RelayLimits.PULSE_RELAY, false));
        show(Animation.TWINKLE, lamps, 15 * MINUTE).run();
        List<Long> changes = lamps.getFirst().changes;
        for (int i = 1; i < changes.size(); i++) {
            long gap = changes.get(i) - changes.get(i - 1);
            if (i % 4 == 0)
                assertTrue(gap > 50_000 && gap < 90_000, "rest of " + gap + " ms");
            else
                assertTrue(gap >= 500 && gap <= 2_500, "flash of " + gap + " ms");
        }
        assertTrue(changes.size() >= 30, changes.size() + " changes");
    }

    @Test
    void surpriseIsUnpredictable() throws Exception {
        List<FakeLamp> lamps = List.of(new FakeLamp("2", RelayLimits.PULSE_RELAY, false));
        show(Animation.SURPRISE, lamps, 20 * MINUTE).run();
        List<Long> changes = lamps.getFirst().changes;
        List<Long> gaps = new ArrayList<>();
        for (int i = 1; i < changes.size(); i++)
            gaps.add(changes.get(i) - changes.get(i - 1));
        assertTrue(gaps.stream().anyMatch(gap -> gap < 3_000), "some quick changes");
        assertTrue(gaps.stream().anyMatch(gap -> gap > 20_000), "some long ones");
        assertTrue(changes.size() > 40, changes.size() + " changes");
    }

    @Test
    void stoppingPutsTheLampsBackWithoutHurryingTheRelays() throws Exception {
        List<FakeLamp> lamps = lamps(4, RelayLimits.PULSE_RELAY);
        long start = clock.now();
        clock.stopAt = start + 2 * MINUTE;
        show(Animation.GARLAND, lamps, 20 * MINUTE).run();
        assertEquals(List.of(true, false, false, true), lamps.stream().map(FakeLamp::isOn).toList());
        lamps.forEach(ChristmasShowTest::assertWithinLimits);
        assertTrue(clock.now() - start < 3 * MINUTE);
    }

    @Test
    void aLampUsedBySomebodyLeavesTheShow() throws Exception {
        List<FakeLamp> lamps = lamps(3, RelayLimits.PULSE_RELAY);
        FakeLamp used = new FakeLamp("9", RelayLimits.STATIC_RELAY, false) {
            @Override
            public boolean isUsedBySomebody() {
                return super.changes.size() >= 3;
            }
        };
        lamps.add(used);
        show(Animation.WAVE, lamps, 15 * MINUTE).run();
        assertEquals(3, used.changes.size(), "not switched any more, not even at the end");
        assertTrue(lamps.getFirst().changes.size() > 10, "the others go on");
    }

    @Test
    void aSilentLampLeavesTheShow() throws Exception {
        List<FakeLamp> lamps = lamps(3, RelayLimits.PULSE_RELAY);
        lamps.get(1).reachable = false;
        show(Animation.STARS, lamps, 15 * MINUTE).run();
        assertEquals(3, lamps.get(1).requests);
        assertTrue(lamps.getFirst().changes.size() > 10);
    }
}
