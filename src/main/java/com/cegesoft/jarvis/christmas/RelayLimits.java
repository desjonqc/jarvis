package com.cegesoft.jarvis.christmas;

import com.cegesoft.jarvis.module.ModuleType;

/**
 * What an animation may ask to a relay.
 *
 * @param minIntervalMs shortest time between two changes of the same lamp
 * @param maxPerMinute  changes of the same lamp in any 60 s
 */
public record RelayLimits(long minIntervalMs, int maxPerMinute) {

    /**
     * The remote switch (télérupteur) of the electrical panel clicks at each change. Schneider Acti9 iTL data sheet :
     * 5 changes per minute at most. We stay below : one change is left to put the lamp back in its initial state. Its
     * limit of 100 changes per day is not enforced : a show is short ({@link ChristmasManager#MAX_DURATION_MIN}).
     */
    public static final RelayLimits PULSE_RELAY = new RelayLimits(500, 4);

    /**
     * Only the relay of the module moves : it bears more, but it isn't a dimmer either.
     */
    public static final RelayLimits STATIC_RELAY = new RelayLimits(500, 12);

    public static RelayLimits of(ModuleType type) {
        return type == ModuleType.STATIC_RELAY_ACTIVATOR ? STATIC_RELAY : PULSE_RELAY;
    }
}
