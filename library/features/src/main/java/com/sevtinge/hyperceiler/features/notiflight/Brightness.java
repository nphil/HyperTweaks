package com.sevtinge.hyperceiler.features.notiflight;

/** The overall brightness of the light: the user's slider, night dimming and the room's light. */
public final class Brightness {
    public static final int MIN_PERCENT = 5;
    /** Below this many lux the room counts as dark. */
    static final float DARK_LUX = 3f;
    /** From this many lux the room counts as bright. */
    static final float BRIGHT_LUX = 300f;
    static final float DARK_FACTOR = 0.25f;
    private static final int NIGHT_RAMP_MIN = 20;

    private Brightness() {
    }

    public static float percent(int percent) {
        return Math.max(MIN_PERCENT, Math.min(100, percent)) / 100f;
    }

    /**
     * Night dimming: full dimming from {@code startHour} to {@code endHour} (the night may cross
     * midnight), with a 20 minute slope into it and out of it. Returns 1 outside the night.
     */
    public static float night(int minuteOfDay, int startHour, int endHour, int nightPercent) {
        float dim = percent(nightPercent);
        int start = Math.floorMod(startHour, 24) * 60;
        int end = Math.floorMod(endHour, 24) * 60;
        if (start == end) {
            return 1f;
        }
        int sinceStart = Math.floorMod(minuteOfDay - start, 1440);
        int length = Math.floorMod(end - start, 1440);
        if (sinceStart >= length) {
            return 1f;
        }
        int untilEnd = length - sinceStart;
        float in = Math.min(1f, (float) sinceStart / NIGHT_RAMP_MIN);
        float out = Math.min(1f, (float) untilEnd / NIGHT_RAMP_MIN);
        return mix(1f, dim, Math.min(in, out));
    }

    /** The room's light: a dark room dims the LED to a quarter, a bright one leaves it at full; smooth in between. */
    public static float ambient(float lux) {
        if (!(lux > DARK_LUX)) {
            return DARK_FACTOR;
        }
        if (lux >= BRIGHT_LUX) {
            return 1f;
        }
        float t = (float) (Math.log(lux / DARK_LUX) / Math.log(BRIGHT_LUX / DARK_LUX));
        return mix(DARK_FACTOR, 1f, Easing.smoothstep(t));
    }

    private static float mix(float a, float b, float t) {
        return a + (b - a) * t;
    }
}
