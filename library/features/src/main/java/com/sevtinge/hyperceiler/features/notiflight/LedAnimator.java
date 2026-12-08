package com.sevtinge.hyperceiler.features.notiflight;

/**
 * Turns a {@link Plan} into the LED levels for one moment in time. Every effect is a perceived
 * brightness curve plus a colour; both go through gamma correction, and a change of plan fades from
 * what is shown now to what is wanted: colours are mixed in OKLab, brightness follows an easing
 * curve, so nothing jumps or flickers. The colour is held as one hue ratio and ONE brightness
 * number (the strongest channel's 8-bit step); every channel is derived from that number, so the
 * hue cannot drift while the light dims. Above {@link #DITHER_FROM} steps that number is dithered
 * over successive frames (all channels move together); below it the light only moves in whole
 * steps, with hysteresis, and goes dark in one clean step. Allocates nothing per frame.
 */
public final class LedAnimator {
    /** Display gamma: LED brightness that looks like a straight perceived ramp. */
    public static final float GAMMA = 2.2f;
    public static final long FADE_MS = 220;
    /** Time between two brightness updates while an effect runs: about 60 per second. */
    public static final int FRAME_MS = 16;
    /** From this many steps of the strongest channel the brightness is dithered; below it, never (flicker). */
    static final float DITHER_FROM = 8f;
    /** Below this many steps (exact value) the light is off; it comes on again from {@link #ON_AT}. */
    static final float OFF_BELOW = 0.3f;
    static final float ON_AT = 0.7f;
    /** A whole step is only left when the exact value is this far past the half way mark. */
    static final float HOLD = 0.2f;
    /** A weaker channel that would round to 0 still shows 1 when its exact value is at least this. */
    static final float WEAK_LIT = 0.3f;

    private Plan plan = Plan.OFF;
    private long planStart;
    private long fadeStart;
    private int fromRgb;
    private float fromLevel;
    private int shownRgb;
    private float shownLevel;
    private float scale = 1f;
    private float error;
    private int steps;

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
        error = 0f;
        steps = 0;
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
        return quantize(rgb, level * effectiveScale(rgb));
    }

    /**
     * The picture at rest: what {@link #frame} last showed, rounded to the nearest step instead of
     * dithered (a steady light must not sit one step off), and never dark while it should be lit.
     */
    public int restingFrame() {
        float exact = exactSteps(shownRgb, shownLevel * effectiveScale(shownRgb));
        if (exact < OFF_BELOW) {
            return 0;
        }
        return pack(shownRgb, Math.max(1, Math.round(exact)));
    }

    /**
     * The brightness factor, lifted so that dimming never takes an effect's brightest moment below one
     * step of the strongest channel: a dim light is dim, not invisible.
     */
    private float effectiveScale(int rgb) {
        int peak = Math.max(LedColor.red(rgb), Math.max(LedColor.green(rgb), LedColor.blue(rgb)));
        return peak == 0 ? scale : Math.max(scale, (float) Math.pow(1.0 / peak, 1.0 / GAMMA));
    }

    /** The strongest channel's step the colour wants at this brightness, as an exact (fractional) number. */
    private static float exactSteps(int rgb, float level) {
        if (level <= 0.0005f) {
            return 0f;
        }
        int peak = Math.max(LedColor.red(rgb), Math.max(LedColor.green(rgb), LedColor.blue(rgb)));
        return peak * (float) Math.pow(Math.min(level, 1f), GAMMA);
    }

    private int quantize(int rgb, float level) {
        float exact = exactSteps(rgb, level);
        int n;
        if (exact >= DITHER_FROM) {
            float wanted = exact + error;
            n = Math.round(wanted);
            error = wanted - n;
        } else {
            error = 0f;
            if (exact < OFF_BELOW || (steps == 0 && exact < ON_AT)) {
                n = 0;
            } else if (steps > 0 && Math.abs(exact - steps) <= 0.5f + HOLD) {
                n = steps;
            } else {
                n = Math.max(1, Math.round(exact));
            }
        }
        steps = n;
        return pack(rgb, n);
    }

    /**
     * The channel levels for {@code n} steps of the strongest channel: the others keep the colour's
     * ratio to it (rounded), and none of them drops to 0 while its exact share is still a visible
     * part of a step. {@code n} = 0 is dark.
     */
    private static int pack(int rgb, int n) {
        int r = LedColor.red(rgb), g = LedColor.green(rgb), b = LedColor.blue(rgb);
        int peak = Math.max(r, Math.max(g, b));
        if (n <= 0 || peak == 0) {
            return 0;
        }
        return (channel(r, peak, n) << 16) | (channel(g, peak, n) << 8) | channel(b, peak, n);
    }

    private static int channel(int value, int peak, int n) {
        if (value == 0) {
            return 0;
        }
        float exact = (float) value * n / peak;
        int q = Math.round(exact);
        if (q == 0 && exact >= WEAK_LIT) {
            q = 1;
        }
        return Math.min(255, q);
    }
}
