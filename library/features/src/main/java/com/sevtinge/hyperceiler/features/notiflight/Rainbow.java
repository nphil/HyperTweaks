package com.sevtinge.hyperceiler.features.notiflight;

/** The colour sweep of the test button. */
public final class Rainbow {
    public static final int DURATION_MS = 6000;
    private static final int SWEEP_MS = 3000;

    private Rainbow() {
    }

    /** Two full turns around the colour wheel over {@link #DURATION_MS}. */
    public static int colorAt(long elapsedMs) {
        return LedColor.fromHsv(360f * (elapsedMs % SWEEP_MS) / SWEEP_MS, 1f, 1f);
    }

    public static boolean finished(long elapsedMs) {
        return elapsedMs >= DURATION_MS;
    }
}
