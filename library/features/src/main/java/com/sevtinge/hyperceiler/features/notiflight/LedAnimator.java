package com.sevtinge.hyperceiler.features.notiflight;

/**
 * Turns a {@link Plan} into the LED levels for one moment in time. Every effect (steady, blink,
 * breathe) is a perceived brightness curve that goes through gamma correction, and a change of
 * plan fades from what is shown now to what is wanted: colours are mixed in OKLab, brightness
 * follows an easing curve, so nothing jumps or flickers. 8-bit output steps are spread over
 * successive frames (error diffusion), so slow fades stay even near black.
 */
public final class LedAnimator {
    /** Display gamma: LED brightness that looks like a straight perceived ramp. */
    public static final float GAMMA = 2.2f;
    public static final long FADE_MS = 220;
    static final int BLINK_RISE_MS = 90;
    static final int BLINK_FALL_MS = 180;

    private Plan plan = Plan.OFF;
    private long planStart;
    private long fadeStart;
    private int fromRgb;
    private float fromLevel;
    private int shownRgb;
    private float shownLevel;
    private boolean snapped;
    private final float[] error = new float[3];

    /** Starts moving towards {@code next}, from whatever is shown right now. */
    public void setPlan(Plan next, long now) {
        fromRgb = shownRgb;
        fromLevel = shownLevel;
        plan = next;
        planStart = now;
        fadeStart = now;
        snapped = false;
    }

    /** Shows {@code rgb} at once, with no fade (the colour test paints every frame itself). */
    public void snap(int rgb, long now) {
        plan = Plan.solid(rgb);
        planStart = now;
        snapped = true;
        shownRgb = rgb & 0xFFFFFF;
        shownLevel = 1f;
    }

    /** Forgets everything: dark, nothing pending. */
    public void clear() {
        plan = Plan.OFF;
        shownRgb = 0;
        shownLevel = 0f;
        fromRgb = 0;
        fromLevel = 0f;
        snapped = false;
        error[0] = error[1] = error[2] = 0f;
    }

    /** True while later frames can still differ from this one. */
    public boolean moving(long now) {
        if (plan.animated()) {
            return true;
        }
        return !snapped && now - fadeStart < FADE_MS;
    }

    /** The levels (0xRRGGBB, 0..255 each) to show at {@code now}. */
    public int frame(long now) {
        long since = now - planStart;
        float w = snapped ? 1f : Easing.emphasizedDecelerate((float) (now - fadeStart) / FADE_MS);
        float target = targetLevel(since);
        float level;
        int rgb;
        if (snapped) {
            level = 1f;
            rgb = shownRgb;
        } else {
            level = fromLevel + (target - fromLevel) * w;
            if (plan.kind == Plan.Kind.OFF) {
                rgb = fromRgb;
            } else if (fromLevel < 0.01f) {
                rgb = plan.rgb; // coming up from dark: no colour to mix from
            } else {
                rgb = Oklab.mix(fromRgb, plan.rgb, w);
            }
        }
        shownRgb = rgb;
        shownLevel = level;
        return quantize(rgb, level);
    }

    private float targetLevel(long since) {
        switch (plan.kind) {
            case SOLID:
                return 1f;
            case BREATHE:
                return Breath.level(since, plan.periodMs());
            case BLINK:
                return blinkLevel(since, plan.onMs, plan.offMs);
            default:
                return 0f;
        }
    }

    /** On for {@code onMs} with soft edges, then dark for {@code offMs}. */
    static float blinkLevel(long since, int onMs, int offMs) {
        if (onMs <= 0) {
            return 0f;
        }
        if (offMs <= 0) {
            return 1f;
        }
        long phase = Math.floorMod(since, (long) onMs + offMs);
        if (phase >= onMs) {
            return 0f;
        }
        int rise = Math.min(BLINK_RISE_MS, onMs / 3);
        int fall = Math.min(BLINK_FALL_MS, onMs / 2);
        float up = rise > 0 ? Easing.smoothstep((float) phase / rise) : 1f;
        float down = fall > 0 ? 1f - Easing.smoothstep((float) (phase - (onMs - fall)) / fall) : 1f;
        return Math.min(up, down);
    }

    private int quantize(int rgb, float level) {
        if (level <= 0.0005f) {
            error[0] = error[1] = error[2] = 0f;
            return 0;
        }
        float duty = (float) Math.pow(Math.min(level, 1f), GAMMA);
        int out = 0;
        for (int c = 0; c < 3; c++) {
            int channel = c == 0 ? LedColor.red(rgb) : c == 1 ? LedColor.green(rgb) : LedColor.blue(rgb);
            float wanted = channel * duty + error[c];
            int q = Math.max(0, Math.min(255, Math.round(wanted)));
            error[c] = Math.max(-1f, Math.min(1f, wanted - q));
            out = (out << 8) | q;
        }
        return out;
    }
}
