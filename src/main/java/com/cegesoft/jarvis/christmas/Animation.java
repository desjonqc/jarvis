package com.cegesoft.jarvis.christmas;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.stream.IntStream;

/**
 * A Christmas animation : a cycle of frames, each one telling which lamps are flipped (in the opposite of their state
 * before the show : the hub can't always know if a lamp is on). The animations only describe the pattern, never the speed : {@link Tempo} computes it from what the relays can bear.
 */
public enum Animation {

    /**
     * No pattern : the lamps are flipped at random times (see {@link ChristmasShow}).
     */
    SURPRISE(1, false) {
        @Override
        public List<boolean[]> frames(int lamps, Random random) {
            return List.of();
        }
    },

    /**
     * Two flashes, then a rest.
     */
    TWINKLE(1, true) {
        @Override
        public List<boolean[]> frames(int lamps, Random random) {
            return together(lamps, true, false, true, false);
        }
    },

    /**
     * A single flash from time to time.
     */
    WINK(1, true) {
        @Override
        public List<boolean[]> frames(int lamps, Random random) {
            return together(lamps, true, false);
        }
    },

    /**
     * Ding, dong : a long flash, a short one, then a rest.
     */
    BELLS(1, true) {
        @Override
        public List<boolean[]> frames(int lamps, Random random) {
            return together(lamps, true, true, false, true, false);
        }
    },

    /**
     * Every other lamp is flipped, then they swap.
     */
    GARLAND(2, false) {
        @Override
        public List<boolean[]> frames(int lamps, Random random) {
            List<boolean[]> frames = new ArrayList<>();
            for (int step = 0; step < 2; step++) {
                boolean[] frame = new boolean[lamps];
                for (int lamp = 0; lamp < lamps; lamp++)
                    frame[lamp] = (lamp + step) % 2 == 0;
                frames.add(frame);
            }
            return frames;
        }
    },

    /**
     * The lamps are flipped one after the other, then back in the same order.
     */
    WAVE(2, false) {
        @Override
        public List<boolean[]> frames(int lamps, Random random) {
            return toggles(lamps, IntStream.range(0, 2 * lamps).map(step -> step % lamps).toArray(), new boolean[lamps]);
        }
    },

    /**
     * One lamp changes at a time, in a random order.
     */
    STARS(2, false) {
        @Override
        public List<boolean[]> frames(int lamps, Random random) {
            List<Integer> order = new ArrayList<>(IntStream.range(0, lamps).boxed().toList());
            Collections.shuffle(order, random);
            boolean[] start = new boolean[lamps];
            for (int i = 0; i < lamps; i += 2)
                start[order.get(i)] = true;
            // The same order at each turn : a lamp always rests for a whole turn between two changes
            return toggles(lamps, IntStream.range(0, 2 * lamps).map(step -> order.get(step % lamps)).toArray(), start);
        }
    },

    /**
     * The lamps are flipped one by one, stay so, then go back from the last one to the first one.
     */
    TREE(2, false) {
        @Override
        public List<boolean[]> frames(int lamps, Random random) {
            IntStream up = IntStream.range(0, lamps);
            IntStream down = IntStream.range(0, lamps).map(i -> lamps - 1 - i);
            IntStream pause = IntStream.generate(() -> -1).limit(lamps - 1);
            IntStream otherPause = IntStream.generate(() -> -1).limit(lamps - 1);
            int[] steps = IntStream.concat(IntStream.concat(up, pause), IntStream.concat(down, otherPause)).toArray();
            return toggles(lamps, steps, new boolean[lamps]);
        }
    };

    private final int minLamps;
    private final boolean rhythm;

    Animation(int minLamps, boolean rhythm) {
        this.minLamps = minLamps;
        this.rhythm = rhythm;
    }

    /**
     * @return how many lamps are needed for the pattern to be visible
     */
    public int getMinLamps() {
        return minLamps;
    }

    /**
     * @return true for a short pattern followed by a rest, false for a pattern played at a regular pace
     */
    public boolean isRhythm() {
        return rhythm;
    }

    /**
     * @return the frames of one cycle (the last one is followed by the first one), empty if there is no pattern
     */
    public abstract List<boolean[]> frames(int lamps, Random random);

    private static List<boolean[]> together(int lamps, boolean... states) {
        List<boolean[]> frames = new ArrayList<>();
        for (boolean state : states) {
            boolean[] frame = new boolean[lamps];
            Arrays.fill(frame, state);
            frames.add(frame);
        }
        return frames;
    }

    /**
     * @param steps the lamp toggled at each step, or -1 for a pause
     */
    private static List<boolean[]> toggles(int lamps, int[] steps, boolean[] start) {
        List<boolean[]> frames = new ArrayList<>();
        boolean[] current = start.clone();
        for (int lamp : steps) {
            if (lamp >= 0)
                current[lamp] = !current[lamp];
            frames.add(current.clone());
        }
        return frames;
    }
}
