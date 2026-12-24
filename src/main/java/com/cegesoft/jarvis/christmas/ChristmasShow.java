package com.cegesoft.jarvis.christmas;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static com.cegesoft.jarvis.Jarvis.getLogger;

/**
 * An animation played on some lamps for a limited time, which are then put back in their initial state.
 * <p>
 * When the module knows its real state, a lamp used by somebody during the show leaves it, and stays as they left it.
 */
public class ChristmasShow {

    /**
     * Lamps changing "together" are switched one after the other : the inrush currents of the LED drivers don't add up.
     */
    static final long STAGGER_MS = 400;
    /**
     * Changes kept for the first frame and for the return to the initial state.
     */
    static final int RESERVE = 2;
    private static final int MAX_FAILURES = 3;

    /**
     * The time, replaced in the tests.
     */
    public interface Clock {
        long now();

        /**
         * @return false if the show was stopped meanwhile
         */
        boolean sleep(long ms) throws InterruptedException;

        /**
         * Same as sleep, but not shortened by the stop of the show (return to the initial state).
         */
        void pause(long ms) throws InterruptedException;
    }

    private static final class Player {
        private final Lamp lamp;
        private boolean flipped;
        private int failures;
        private boolean playing = true;
        private boolean released;

        private Player(Lamp lamp) {
            this.lamp = lamp;
        }
    }

    private final Animation animation;
    private final List<Player> players;
    private final RelayWear wear;
    private final Clock clock;
    private final List<boolean[]> frames;
    private final Tempo tempo;
    private final long startedAt;
    private volatile boolean restoring;

    public ChristmasShow(Animation animation, List<? extends Lamp> lamps, long durationMs, RelayWear wear, Clock clock, Random random) {
        this.animation = animation;
        this.players = lamps.stream().map(Player::new).toList();
        this.wear = wear;
        this.clock = clock;
        this.startedAt = clock.now();
        this.frames = animation.frames(lamps.size(), random);
        int[] budgets = lamps.stream()
                .mapToInt(lamp -> Math.max(1, wear.remaining(lamp.id(), lamp.limits(), startedAt) - RESERVE)).toArray();
        this.tempo = Tempo.of(frames, animation.isRhythm(), lamps.stream().map(Lamp::limits).toList(), budgets, durationMs);
    }

    /**
     * Play the show until its end, or until it is stopped.
     *
     * @throws InterruptedException if the hub is stopping : the lamps stay as they are
     */
    public void run() throws InterruptedException {
        try {
            this.play();
            this.restoring = true;
            this.restore();
        } finally {
            wear.save(clock.now());
        }
    }

    private void play() throws InterruptedException {
        for (int step = 0; clock.now() < getEndsAt(); step++) {
            boolean[] frame = frames.get(step % frames.size());
            boolean first = true;
            for (int i = 0; i < frame.length; i++) {
                Player player = players.get(i);
                if (!isPlaying(player) || player.flipped == frame[i])
                    continue;
                if (wear.remaining(player.lamp.id(), player.lamp.limits(), clock.now()) < RESERVE)
                    return; // the last change is kept to put the lamp back in its initial state
                if (!clock.sleep(Math.max(waitTime(player, 0), first ? 0 : STAGGER_MS)))
                    return;
                first = false;
                if (isPlaying(player)) // somebody may have used the lamp during the wait
                    this.change(player, frame[i]);
            }
            if (players.stream().noneMatch(player -> player.playing))
                return;
            boolean cycleOver = (step + 1) % frames.size() == 0;
            long wait = tempo.stepMs() + (cycleOver ? tempo.restMs() : 0);
            if (!clock.sleep(Math.clamp(getEndsAt() - clock.now(), 0, wait)))
                return;
        }
    }

    private void restore() throws InterruptedException {
        for (Player player : players) {
            checkReleased(player);
            if (player.released || !player.flipped)
                continue;
            clock.pause(waitTime(player, 1));
            checkReleased(player);
            if (!player.released)
                this.change(player, false);
            clock.pause(STAGGER_MS);
        }
    }

    private long waitTime(Player player, int extra) {
        return wear.waitTime(player.lamp.id(), player.lamp.limits(), extra, clock.now());
    }

    private boolean isPlaying(Player player) {
        checkReleased(player);
        return player.playing;
    }

    private void checkReleased(Player player) {
        if (player.released || !player.lamp.isUsedBySomebody())
            return;
        getLogger().info("Christmas : lamp " + player.lamp.id() + " was used by somebody, it leaves the show.");
        player.released = true;
        player.playing = false;
    }

    private void change(Player player, boolean flipped) {
        // Counted even without confirmation : the relay may have moved
        wear.record(player.lamp.id(), clock.now());
        if (player.lamp.flip(flipped)) {
            player.flipped = flipped;
            player.failures = 0;
            return;
        }
        // The radio link already retried several times : most likely the module never got the command
        if (++player.failures >= MAX_FAILURES && player.playing) {
            getLogger().warn("Christmas : lamp " + player.lamp.id() + " doesn't answer, it leaves the show.");
            player.playing = false;
        }
    }

    public Animation getAnimation() {
        return animation;
    }

    public List<String> getLampIds() {
        List<String> ids = new ArrayList<>();
        players.forEach(player -> ids.add(player.lamp.id()));
        return ids;
    }

    public Tempo getTempo() {
        return tempo;
    }

    public long getStartedAt() {
        return startedAt;
    }

    public long getEndsAt() {
        return startedAt + tempo.durationMs();
    }

    /**
     * @return true when the animation is over and the lamps go back to their initial state
     */
    public boolean isRestoring() {
        return restoring;
    }
}
