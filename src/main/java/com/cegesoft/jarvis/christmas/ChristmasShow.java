package com.cegesoft.jarvis.christmas;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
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
    private static final int MAX_FAILURES = 3;
    /**
     * How much longer the times of the patterns can get at random : a flash lasts from 0.5 to 2.5 s.
     */
    private static final double RHYTHM_STEP_VARIATION = 4;
    private static final double VARIATION = 0.5;
    /**
     * Without pattern : a quick change now and then, a longer wait otherwise.
     */
    private static final double QUICK_CHANCE = 0.45;
    private static final long QUICK_MAX_MS = 3_000;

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
    private final Random random;
    private final List<boolean[]> frames;
    private final Tempo tempo;
    private final long startedAt;
    private final long endsAt;
    private volatile boolean restoring;

    public ChristmasShow(Animation animation, List<? extends Lamp> lamps, long durationMs, RelayWear wear, Clock clock, Random random) {
        this.animation = animation;
        this.players = lamps.stream().map(Player::new).toList();
        this.wear = wear;
        this.clock = clock;
        this.random = random;
        this.startedAt = clock.now();
        this.endsAt = startedAt + durationMs;
        this.frames = animation.frames(lamps.size(), random);
        this.tempo = Tempo.of(frames, animation.isRhythm(), lamps.stream().map(Lamp::limits).toList());
    }

    /**
     * Play the show until its end, or until it is stopped.
     *
     * @throws InterruptedException if the hub is stopping : the lamps stay as they are
     */
    public void run() throws InterruptedException {
        if (frames.isEmpty())
            this.playAtRandom();
        else
            this.play();
        this.restoring = true;
        this.restore();
    }

    private void play() throws InterruptedException {
        for (int step = 0; clock.now() < endsAt; step++) {
            boolean[] frame = frames.get(step % frames.size());
            boolean first = true;
            for (int i = 0; i < frame.length; i++) {
                Player player = players.get(i);
                if (!isPlaying(player) || player.flipped == frame[i])
                    continue;
                if (!clock.sleep(Math.max(waitTime(player, 0), first ? 0 : STAGGER_MS)))
                    return;
                first = false;
                if (isPlaying(player)) // somebody may have used the lamp during the wait
                    this.change(player, frame[i]);
            }
            if (players.stream().noneMatch(player -> player.playing))
                return;
            boolean cycleOver = (step + 1) % frames.size() == 0;
            long wait = longer(tempo.stepMs(), animation.isRhythm() ? RHYTHM_STEP_VARIATION : VARIATION)
                    + (cycleOver ? longer(tempo.restMs(), VARIATION) : 0);
            if (!clock.sleep(Math.clamp(endsAt - clock.now(), 0, wait)))
                return;
        }
    }

    /**
     * Each lamp is flipped once per round, in an order drawn again at each round, after a random time.
     */
    private void playAtRandom() throws InterruptedException {
        // The average time between two changes when every relay is used at its limit
        double average = (double) RelayWear.MINUTE_MS / players.stream().mapToInt(player -> player.lamp.limits().maxPerMinute()).sum();
        long longest = Math.max(2 * QUICK_MAX_MS, (long) (3.3 * average));
        List<Player> round = new ArrayList<>();
        boolean first = true; // the show starts right away
        while (clock.now() < endsAt) {
            round.removeIf(player -> !isPlaying(player));
            if (round.isEmpty()) {
                players.stream().filter(this::isPlaying).forEach(round::add);
                if (round.isEmpty())
                    return;
                Collections.shuffle(round, random);
            }
            Player next = round.stream().min(Comparator.comparingLong(player -> waitTime(player, 0))).orElseThrow();
            long gap = first || random.nextDouble() < QUICK_CHANCE
                    ? random.nextLong(Tempo.MIN_STEP_MS, QUICK_MAX_MS)
                    : random.nextLong(QUICK_MAX_MS, longest);
            if (!clock.sleep(Math.clamp(endsAt - clock.now(), 0, Math.max(gap, waitTime(next, 0)))))
                return;
            if (clock.now() < endsAt && isPlaying(next))
                this.change(next, !next.flipped);
            round.remove(next);
            first = false;
        }
    }

    private long longer(long ms, double variation) {
        return (long) (ms * (1 + random.nextDouble() * variation));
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
        return endsAt;
    }

    /**
     * @return true when the animation is over and the lamps go back to their initial state
     */
    public boolean isRestoring() {
        return restoring;
    }
}
