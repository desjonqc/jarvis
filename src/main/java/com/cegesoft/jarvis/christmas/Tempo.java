package com.cegesoft.jarvis.christmas;

import java.util.ArrayList;
import java.util.List;

/**
 * The speed of a show : the fastest one which respects the limits of every relay. The regular patterns are slowed down
 * as a whole ; the rhythms keep their pace, only the rest after each cycle gets longer.
 * <p>
 * These are the shortest times : the show makes them longer at random, to be less predictable.
 *
 * @param stepMs time between two frames
 * @param restMs additional time after the last frame of a cycle
 */
public record Tempo(long stepMs, long restMs) {

    /**
     * Whatever the relays bear, nothing in the house changes faster than this (one flash per second at most) : no strobe
     * effect.
     */
    static final long MIN_STEP_MS = 500;

    public static Tempo of(List<boolean[]> frames, boolean rhythm, List<RelayLimits> limits) {
        int length = frames.size();
        double step = MIN_STEP_MS;
        double cycle = 0;
        for (int lamp = 0; lamp < limits.size(); lamp++) {
            List<Integer> changes = changes(frames, lamp);
            if (changes.isEmpty())
                continue;
            RelayLimits limit = limits.get(lamp);
            step = Math.max(step, (double) limit.minIntervalMs() / shortestSpan(changes, length, 1));
            if (!rhythm)
                step = Math.max(step, (double) RelayWear.MINUTE_MS / shortestSpan(changes, length, limit.maxPerMinute()));
            cycle = Math.max(cycle, (double) RelayWear.MINUTE_MS / limit.maxPerMinute() * changes.size());
        }
        double rest = rhythm ? Math.max(0, cycle - step * length) : 0;
        return new Tempo((long) Math.ceil(step), (long) Math.ceil(rest));
    }

    /**
     * @return the frames where the lamp is not in the same state as in the previous one
     */
    private static List<Integer> changes(List<boolean[]> frames, int lamp) {
        List<Integer> changes = new ArrayList<>();
        for (int i = 0; i < frames.size(); i++) {
            if (frames.get(i)[lamp] != frames.get((i + frames.size() - 1) % frames.size())[lamp])
                changes.add(i);
        }
        return changes;
    }

    /**
     * @return the smallest number of steps between a change and the count-th next one, the cycle being repeated
     */
    private static int shortestSpan(List<Integer> changes, int length, int count) {
        int shortest = Integer.MAX_VALUE;
        for (int i = 0; i < changes.size(); i++) {
            int next = i + count;
            shortest = Math.min(shortest, changes.get(next % changes.size()) + next / changes.size() * length - changes.get(i));
        }
        return shortest;
    }
}
