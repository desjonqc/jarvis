package com.cegesoft.jarvis.christmas;

import com.cegesoft.jarvis.module.ModuleType;

/**
 * What an animation may ask to a relay.
 *
 * @param minIntervalMs shortest time between two changes of the same lamp
 * @param maxPerMinute  changes of the same lamp in any 60 s
 * @param maxPerDay     changes of the same lamp made by the animations in 24 h
 */
public record RelayLimits(long minIntervalMs, int maxPerMinute, int maxPerDay) {

    /**
     * The remote switch (télérupteur) of the electrical panel clicks at each change. Schneider Acti9 iTL data sheet :
     * 5 changes per minute and 100 per day at most. We stay below : one change per minute is left to put the lamp back
     * in its initial state, and some per day for the wall buttons.
     */
    public static final RelayLimits PULSE_RELAY = new RelayLimits(500, 4, 80);

    /**
     * Only the relay of the module moves : it bears more, but it isn't a dimmer either.
     */
    public static final RelayLimits STATIC_RELAY = new RelayLimits(500, 12, 300);

    public static RelayLimits of(ModuleType type) {
        return type == ModuleType.STATIC_RELAY_ACTIVATOR ? STATIC_RELAY : PULSE_RELAY;
    }
}
