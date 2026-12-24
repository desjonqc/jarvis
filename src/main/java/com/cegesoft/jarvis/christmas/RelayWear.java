package com.cegesoft.jarvis.christmas;

import com.cegesoft.jarvis.utils.JsonFile;
import org.json.simple.JSONArray;
import org.json.simple.JSONObject;

import java.io.IOException;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;

import static com.cegesoft.jarvis.Jarvis.getLogger;

/**
 * Remembers the changes made by the animations in the last 24 h, to keep every relay within its limits even when
 * several animations are started the same day, or when the hub restarts (the history is saved).
 */
public class RelayWear {

    static final long DAY_MS = 24 * 3600 * 1000L;
    static final long MINUTE_MS = 60_000;
    private static final long SAVE_INTERVAL_MS = 60_000;

    private final JsonFile file;
    private final Map<String, Deque<Long>> changes = new HashMap<>();
    private long lastSave;

    public RelayWear(JsonFile file) {
        this.file = file;
    }

    public synchronized void load() {
        for (Object object : file.readArray()) {
            if (!(object instanceof JSONObject json) || !(json.get("id") instanceof String id)
                    || !(json.get("changes") instanceof JSONArray times))
                continue;
            Deque<Long> history = new ArrayDeque<>();
            for (Object time : times) {
                if (time instanceof Long value)
                    history.add(value);
            }
            changes.put(id, history);
        }
    }

    @SuppressWarnings("unchecked")
    public synchronized void save(long now) {
        JSONArray array = new JSONArray();
        changes.forEach((id, history) -> {
            forgetOld(history, now);
            if (history.isEmpty())
                return;
            JSONArray times = new JSONArray();
            times.addAll(history);
            JSONObject json = new JSONObject();
            json.put("id", id);
            json.put("changes", times);
            array.add(json);
        });
        lastSave = now;
        try {
            file.write(array);
        } catch (IOException e) {
            getLogger().error("Can't save " + file.getPath() + " : ", e);
        }
    }

    public synchronized void record(String id, long now) {
        changes.computeIfAbsent(id, key -> new ArrayDeque<>()).add(now);
        // Not at each change : the SD card of the Raspberry Pi wears out too
        if (now - lastSave >= SAVE_INTERVAL_MS)
            save(now);
    }

    /**
     * @return how many changes are left today for this lamp
     */
    public synchronized int remaining(String id, RelayLimits limits, long now) {
        Deque<Long> history = changes.get(id);
        if (history == null)
            return limits.maxPerDay();
        forgetOld(history, now);
        return Math.max(0, limits.maxPerDay() - history.size());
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

    private static void forgetOld(Deque<Long> history, long now) {
        while (!history.isEmpty() && now - history.getFirst() >= DAY_MS)
            history.removeFirst();
    }
}
