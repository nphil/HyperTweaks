package com.sevtinge.hyperceiler.features.notiflight;

/** The slow brightness curve of the "breathe" effect. */
public final class Breath {
    /** Time between two brightness updates: 20 per second at most. */
    public static final int STEP_MS = 50;
    public static final int MIN_PERIOD_MS = 1500;
    public static final int MAX_PERIOD_MS = 8000;
    public static final int DEFAULT_PERIOD_MS = 4000;

    private Breath() {
    }

    /** One full breath for a request that asked for {@code onMs} on and {@code offMs} off. */
    public static int periodFor(int onMs, int offMs) {
        long sum = (long) Math.max(0, onMs) + Math.max(0, offMs);
        if (sum == 0) {
            return DEFAULT_PERIOD_MS;
        }
        return (int) Math.max(MIN_PERIOD_MS, Math.min(MAX_PERIOD_MS, sum));
    }

    /** Brightness (0..1) {@code elapsedMs} into the effect: dark, up, dark, with a soft bottom. */
    public static float level(long elapsedMs, int periodMs) {
        double phase = (Math.floorMod(elapsedMs, (long) periodMs)) / (double) periodMs;
        double x = 0.5 - 0.5 * Math.cos(2 * Math.PI * phase);
        return (float) (x * x);
    }
}
