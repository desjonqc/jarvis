package com.cegesoft.jarvis.christmas;

import com.cegesoft.jarvis.Jarvis;
import com.cegesoft.jarvis.JarvisConfig;
import com.cegesoft.jarvis.module.activator.ActivatorState;
import com.cegesoft.jarvis.module.impl.PulseRelayActivator;
import com.cegesoft.jarvis.module.interfaces.IExternalActivator;
import com.cegesoft.jarvis.module.interfaces.IExternalModule;
import com.cegesoft.jarvis.utils.JsonFile;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * Starts and stops the Christmas animations, one at a time.
 */
public class ChristmasManager {

    public static final int MIN_DURATION_MIN = 5;
    public static final int MAX_DURATION_MIN = 60;
    static final int MAX_LAMPS = 20;
    /**
     * Fewer changes left than this : not worth starting.
     */
    private static final int MIN_CHANGES = 10;

    private final long commandTimeoutMs;
    private final RelayWear wear;
    private volatile ChristmasShow show;
    private CountDownLatch stopSignal;

    /**
     * The show can't start : the message is shown to the user.
     */
    public static class RefusedException extends Exception {
        public RefusedException(String message) {
            super(message);
        }
    }

    public ChristmasManager(JarvisConfig config) {
        this.commandTimeoutMs = config.getCommandTimeoutMs();
        this.wear = new RelayWear(new JsonFile(new File(config.getDataDir(), "Christmas/relays.json").toPath()));
    }

    public void load() {
        wear.load();
    }

    public synchronized void start(Animation animation, List<String> moduleIds, int durationMinutes) throws RefusedException {
        if (show != null)
            throw new RefusedException(show.isRestoring()
                    ? "L'animation précédente se termine, réessaie dans quelques secondes"
                    : "Une animation est déjà en cours");
        List<String> ids = moduleIds.stream().distinct().toList();
        if (ids.isEmpty() || ids.size() > MAX_LAMPS)
            throw new RefusedException("Choisis entre 1 et " + MAX_LAMPS + " lampes");
        if (ids.size() < animation.getMinLamps())
            throw new RefusedException("Il faut au moins " + animation.getMinLamps() + " lampes pour cette animation");
        List<Lamp> lamps = new ArrayList<>();
        for (String id : ids)
            lamps.add(this.getLamp(id));

        CountDownLatch signal = new CountDownLatch(1);
        ChristmasShow started = new ChristmasShow(animation, lamps, TimeUnit.MINUTES.toMillis(durationMinutes), wear,
                new SystemClock(signal), new Random());
        this.stopSignal = signal;
        this.show = started;
        Jarvis.getLogger().info("Christmas : " + animation + " on " + ids + ", one step every " + started.getTempo().stepMs() + " ms.");
        Jarvis.getTaskManager().execute(() -> this.run(started), "CHRISTMAS");
    }

    private void run(ChristmasShow started) {
        try {
            started.run();
            Jarvis.getLogger().info("Christmas : show over.");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } finally {
            this.show = null;
        }
    }

    private Lamp getLamp(String id) throws RefusedException {
        IExternalModule module = Jarvis.getModuleManager().getModule(id);
        if (!(module instanceof IExternalActivator activator))
            throw new RefusedException("Le module " + id + " n'est pas une lampe");
        String name = module.getName() == null ? "Le module " + id : module.getName();
        if (!module.isConnected() || !module.isEnabled())
            throw new RefusedException(name + " ne répond pas ou est désactivé");
        if (getChangesLeft(activator) < MIN_CHANGES)
            throw new RefusedException(name + " a assez clignoté pour aujourd'hui, son relais se repose");
        return activator instanceof PulseRelayActivator relay ? new PulseLamp(relay, commandTimeoutMs) : new StaticLamp(activator, commandTimeoutMs);
    }

    /**
     * End the show : the lamps go back to their initial state in the background.
     */
    public synchronized void stop() {
        if (show != null)
            stopSignal.countDown();
    }

    /**
     * @return the show in progress, or null
     */
    public ChristmasShow getShow() {
        return show;
    }

    /**
     * @return how many times the animations may still switch this lamp today
     */
    public int getChangesLeft(IExternalActivator module) {
        return wear.remaining(module.getId(), RelayLimits.of(module.getType()), System.currentTimeMillis());
    }

    private static boolean confirmed(CompletableFuture<?> command, long timeoutMs) {
        try {
            command.get(timeoutMs, TimeUnit.MILLISECONDS);
            return true;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * Lamp behind a remote switch. The state read by the module is not reliable : it is neither read, nor used through
     * SET_STATE (the module would skip pulses). Each flip is one pulse, and an even number of pulses puts the lamp back
     * in its initial state, whatever it was.
     */
    private record PulseLamp(PulseRelayActivator module, long timeoutMs) implements Lamp {
        @Override
        public String id() {
            return module.getId();
        }

        @Override
        public RelayLimits limits() {
            return RelayLimits.of(module.getType());
        }

        @Override
        public boolean flip(boolean flipped) {
            return confirmed(module.pulse(), timeoutMs);
        }

        @Override
        public boolean isUsedBySomebody() {
            return false;
        }
    }

    /**
     * Lamp wired on the relay of the module, which knows its state.
     */
    private static final class StaticLamp implements Lamp {
        private final IExternalActivator module;
        private final long timeoutMs;
        private final boolean initial;
        private boolean expected;

        private StaticLamp(IExternalActivator module, long timeoutMs) {
            this.module = module;
            this.timeoutMs = timeoutMs;
            this.initial = module.getActivatorState() == ActivatorState.ON;
            this.expected = initial;
        }

        @Override
        public String id() {
            return module.getId();
        }

        @Override
        public RelayLimits limits() {
            return RelayLimits.of(module.getType());
        }

        @Override
        public boolean flip(boolean flipped) {
            boolean on = initial != flipped;
            if (!confirmed(module.write(on ? ActivatorState.ON : ActivatorState.OFF), timeoutMs))
                return false;
            expected = on;
            return true;
        }

        @Override
        public boolean isUsedBySomebody() {
            return (module.getActivatorState() == ActivatorState.ON) != expected;
        }
    }

    private record SystemClock(CountDownLatch stopSignal) implements ChristmasShow.Clock {
        @Override
        public long now() {
            return System.currentTimeMillis();
        }

        @Override
        public boolean sleep(long ms) throws InterruptedException {
            return !stopSignal.await(ms, TimeUnit.MILLISECONDS);
        }

        @Override
        public void pause(long ms) throws InterruptedException {
            Thread.sleep(ms);
        }
    }
}
