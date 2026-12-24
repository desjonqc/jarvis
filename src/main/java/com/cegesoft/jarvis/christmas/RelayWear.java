package com.cegesoft.jarvis.christmas;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;

/**
 * Remembers the last changes made by the animations, to keep every relay within its limits even when a show is started
 * right after another one.
 */
public class RelayWear {

    static final long MINUTE_MS = 60_000;

    private final Map<String, Deque<Long>> changes = new HashMap<>();

    public synchronized void record(String id, long now) {
        Deque<Long> history = changes.computeIfAbsent(id, key -> new ArrayDeque<>());
        while (!history.isEmpty() && now - history.getFirst() >= MINUTE_MS)
            history.removeFirst();
        history.add(now);
    }

    /**
     * @param extra changes allowed above the limit per minute (return to the initial state)
     * @return how long to wait before the next change of this lamp (0 = now)
     */
    public synchronized long waitTime(String id, RelayLimits limits, int extra, long now) {
        Deque<Long> history = changes.get(id);
        if (history == null || history.isEmpty())
            return 0;
        // Bounded : the clock of a Raspberry Pi can jump backwards at boot (no battery backed clock)
        long wait = Math.clamp(history.getLast() + limits.minIntervalMs() - now, 0, limits.minIntervalMs());
        int perMinute = limits.maxPerMinute() + extra;
        if (history.size() >= perMinute) {
            long oldest = history.stream().skip(history.size() - perMinute).findFirst().orElseThrow();
            wait = Math.max(wait, Math.clamp(oldest + MINUTE_MS - now, 0, MINUTE_MS));
        }
        return wait;
    }
}
