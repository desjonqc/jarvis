package com.cegesoft.jarvis.christmas;

/**
 * A lamp of a show. It is only known as "flipped" or not, compared to its state before the show.
 */
public interface Lamp {

    String id();

    RelayLimits limits();

    /**
     * Change the state of the lamp. Only called when the lamp isn't already so.
     *
     * @return true if the module confirmed
     */
    boolean flip(boolean flipped);

    /**
     * @return true if the lamp isn't in the state left by the last confirmed flip : somebody used it. Always false if
     * the real state can't be read.
     */
    boolean isUsedBySomebody();
}
