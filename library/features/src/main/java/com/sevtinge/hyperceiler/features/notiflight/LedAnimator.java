package com.sevtinge.hyperceiler.features.notiflight;

/**
 * Turns a {@link Plan} into the LED levels for one moment in time. Every effect is a perceived
 * brightness curve plus a colour; both go through gamma correction, and a change of plan fades from
 * what is shown now to what is wanted: colours are mixed in OKLab, brightness follows an easing
 * curve, so nothing jumps or flickers. 8-bit output steps are spread over successive frames
 * (error diffusion), so slow fades stay even near black. Allocates nothing per frame.
 */
public final class LedAnimator {
    /** Display gamma: LED brightness that looks like a straight perceived ramp. */
    public static final float GAMMA = 2.2f;
    public static final long FADE_MS = 220;
    /** Time between two brightness updates while an effect runs: about 60 per second. */
    public static final int FRAME_MS = 16;

    private Plan plan = Plan.OFF;
    private long planStart;
    private long fadeStart;
    private int fromRgb;
    private float fromLevel;
    private int shownRgb;
    private float shownLevel;
    private float scale = 1f;
    private final float[] error = new float[3];

    /** Starts moving towards {@code next}, from whatever is shown right now. */
    public void setPlan(Plan next, long now) {
        fromRgb = shownRgb;
        fromLevel = shownLevel;
        plan = next;
        planStart = now;
        fadeStart = now;
    }

    /** The overall brightness factor (slider, night, room light), 0..1; applied on top of every effect. */
    public void setScale(float s) {
        scale = Math.max(0f, Math.min(1f, s));
    }

    /** Forgets everything: dark, nothing pending. */
    public void clear() {
        plan = Plan.OFF;
        shownRgb = 0;
        shownLevel = 0f;
        fromRgb = 0;
        fromLevel = 0f;
        error[0] = error[1] = error[2] = 0f;
    }

    /** True while later frames can still differ from this one. */
    public boolean moving(long now) {
        return now - fadeStart < FADE_MS || (plan.lit() && plan.effect.running(now - planStart));
    }

    /**
     * Milliseconds the picture stays the same from {@code now} (0 = it changes every frame), so the
     * caller can sleep through dark and held phases.
     */
    public long steadyForMs(long now) {
        if (now - fadeStart < FADE_MS || !plan.lit()) {
            return 0;
        }
        return plan.effect.nextChangeMs(now - planStart);
    }

    /** The levels (0xRRGGBB, 0..255 each) to show at {@code now}. */
    public int frame(long now) {
        LedEffect fx = plan.effect;
        long since = now - planStart;
        float w = Easing.emphasizedDecelerate((float) (now - fadeStart) / FADE_MS);
        float target = fx == null ? 0f : fx.level(since) * fx.brightnessFactor();
        float level = fromLevel + (target - fromLevel) * w;
        int rgb;
        if (fx == null) {
            rgb = fromRgb;
        } else if (fromLevel < 0.01f) {
            rgb = fx.rgb(since); // coming up from dark: no colour to mix from
        } else {
            rgb = Oklab.mix(fromRgb, fx.rgb(since), w);
        }
        shownRgb = rgb;
        shownLevel = level;
        return quantize(rgb, level * scale);
    }

    /**
     * The picture at rest: what {@link #frame} last showed, rounded to the nearest step instead of
     * dithered (a steady light must not sit one step off), and never dark while it should be lit.
     */
    public int restingFrame() {
        float level = shownLevel * scale;
        if (level <= 0.0005f) {
            return 0;
        }
        float duty = (float) Math.pow(Math.min(level, 1f), GAMMA);
        int r = LedColor.red(shownRgb), g = LedColor.green(shownRgb), b = LedColor.blue(shownRgb);
        int qr = Math.round(r * duty), qg = Math.round(g * duty), qb = Math.round(b * duty);
        if (qr == 0 && qg == 0 && qb == 0) {
            int max = Math.max(r, Math.max(g, b));
            if (max > 0) {
                qr = r == max ? 1 : 0;
                qg = g == max && qr == 0 ? 1 : 0;
                qb = b == max && qr == 0 && qg == 0 ? 1 : 0;
            }
        }
        return (qr << 16) | (qg << 8) | qb;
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
