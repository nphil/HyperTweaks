package com.sevtinge.hyperceiler.features.notiflight;

/**
 * HYPERTWEAKS: when and how often the LED engine tries to start. It waits for the system to finish booting (the services it needs,
 * broadcast registration and the settings provider are not usable before), and a start that throws is undone and tried again later:
 * 2 s, 5 s, 15 s, then every 60 s, at most {@link #MAX_TRIES} tries. All calls come from the engine's own thread; this class holds
 * no Android types so the schedule can be tested on the host.
 */
public final class EngineStart {
    public static final long BOOT_POLL_MS = 1000;
    public static final int MAX_TRIES = 20;
    private static final long[] BACKOFF_MS = {2000, 5000, 15000, 60000};
    private static final int MESSAGE_LIMIT = 120;

    /** What the machine needs from the engine. */
    public interface Env {
        boolean bootCompleted();

        /** Registers everything and starts; throws when any step fails. */
        void start() throws Throwable;

        /** Takes back whatever a failed {@link #start()} registered; must not throw. */
        void undo();

        /** Calls {@link EngineStart#run()} again after the delay. */
        void schedule(long delayMs);

        /** The start state for the status file: {@code waiting-boot}, {@code started} or {@code failed: ...}. */
        void status(String text);
    }

    private final Env env;
    private int tries;
    private boolean started;
    private String lastStatus;

    public EngineStart(Env env) {
        this.env = env;
    }

    /** The wait after the n-th failed try (1-based). */
    public static long retryDelayMs(int failedTries) {
        return BACKOFF_MS[Math.min(Math.max(failedTries, 1), BACKOFF_MS.length) - 1];
    }

    /** {@code failed: <exception class>: <message> (try n)}, on one line and not longer than a status row should be. */
    public static String describeFailure(Throwable t, int tryNumber) {
        String message = t.getMessage();
        String text = t.getClass().getName() + (message == null ? "" : ": " + message.replaceAll("\\s+", " ").trim());
        if (text.length() > MESSAGE_LIMIT) {
            text = text.substring(0, MESSAGE_LIMIT) + "...";
        }
        return "failed: " + text + " (try " + tryNumber + ")";
    }

    public boolean started() {
        return started;
    }

    public void run() {
        if (started || tries >= MAX_TRIES) {
            return;
        }
        if (!env.bootCompleted()) {
            report("waiting-boot");
            env.schedule(BOOT_POLL_MS);
            return;
        }
        tries++;
        try {
            env.start();
            started = true;
            report("started");
        } catch (Throwable t) {
            env.undo();
            report(describeFailure(t, tries));
            if (tries < MAX_TRIES) {
                env.schedule(retryDelayMs(tries));
            }
        }
    }

    private void report(String text) {
        if (!text.equals(lastStatus)) {
            lastStatus = text;
            env.status(text);
        }
    }
}
