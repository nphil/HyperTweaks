package com.sevtinge.hyperceiler.features.notiflight;

import java.util.Arrays;
import java.util.Locale;

/**
 * One light effect as the user designs it: what it does, in which colours, how fast, how bright,
 * with which easing and how often. Pure values with a text form for storage; the same object
 * answers "which colour and how bright is it {@code since} ms after it started".
 */
public final class LedEffect {
    public enum Type {
        /** The light stays dark. */
        NONE,
        /** Whatever the app asks for: steady, or blinking with its own timing. */
        APP,
        SOLID,
        BLINK,
        BREATHE,
        FADE_IN,
        FADE_OUT,
        CROSSFADE,
        RAINBOW,
        STROBE;

        public static Type parse(String value, Type fallback) {
            if (value != null) {
                for (Type t : values()) {
                    if (t.name().equalsIgnoreCase(value)) {
                        return t;
                    }
                }
            }
            return fallback;
        }
    }

    public enum Source {
        /** The colour of the notification (what the app asked for, its icon, or the accent). */
        OWN,
        /** The colours picked in {@link #colors}. */
        FIXED,
        /** The live system palette. */
        PALETTE;

        public static Source parse(String value, Source fallback) {
            if (value != null) {
                for (Source s : values()) {
                    if (s.name().equalsIgnoreCase(value)) {
                        return s;
                    }
                }
            }
            return fallback;
        }
    }

    public static final int MIN_PERIOD_MS = 200;
    public static final int MAX_PERIOD_MS = 30000;
    public static final int DEFAULT_PERIOD_MS = 3000;
    public static final int MIN_ON_MS = 40;
    public static final int MAX_ON_MS = 10000;
    public static final int MAX_OFF_MS = 20000;
    public static final int MAX_COLORS = 4;
    public static final int MAX_REPEAT = 99;
    public static final int MAX_STROBE = 8;
    public static final int DEFAULT_COLOR = 0x3F7FFF;

    static final int BLINK_RISE_MS = 90;
    static final int BLINK_FALL_MS = 180;
    static final int STROBE_ON_MS = 40;
    static final int STROBE_STEP_MS = 100;

    public static final LedEffect NONE = new Builder().type(Type.NONE).build();
    public static final LedEffect APP = new Builder().type(Type.APP).build();

    public final Type type;
    public final Source source;
    /** 0xRRGGBB, 1 to {@link #MAX_COLORS} entries. Only used with {@link Source#FIXED}. */
    private final int[] colors;
    public final int periodMs;
    public final int onMs;
    public final int offMs;
    /** 1..255 */
    public final int brightness;
    public final Curve curve;
    /** How many cycles; 0 = for ever. */
    public final int repeat;
    public final int strobeCount;

    private LedEffect(Builder b) {
        this.type = b.type;
        this.source = b.source;
        this.colors = b.colors.clone();
        this.periodMs = b.periodMs;
        this.onMs = b.onMs;
        this.offMs = b.offMs;
        this.brightness = b.brightness;
        this.curve = b.curve;
        this.repeat = b.repeat;
        this.strobeCount = b.strobeCount;
    }

    public static final class Builder {
        Type type = Type.SOLID;
        Source source = Source.OWN;
        int[] colors = {DEFAULT_COLOR};
        int periodMs = DEFAULT_PERIOD_MS;
        int onMs = 500;
        int offMs = 2000;
        int brightness = 255;
        Curve curve = Curve.SMOOTH;
        int repeat = 0;
        int strobeCount = 3;

        public Builder() {
        }

        public Builder(LedEffect from) {
            type = from.type;
            source = from.source;
            colors = from.colors.clone();
            periodMs = from.periodMs;
            onMs = from.onMs;
            offMs = from.offMs;
            brightness = from.brightness;
            curve = from.curve;
            repeat = from.repeat;
            strobeCount = from.strobeCount;
        }

        public Builder type(Type v) {
            type = v;
            return this;
        }

        public Builder source(Source v) {
            source = v;
            return this;
        }

        public Builder colors(int... v) {
            if (v == null || v.length == 0) {
                return this;
            }
            int n = Math.min(v.length, MAX_COLORS);
            colors = new int[n];
            for (int i = 0; i < n; i++) {
                colors[i] = v[i] & 0xFFFFFF;
            }
            return this;
        }

        public Builder period(int v) {
            periodMs = Math.max(MIN_PERIOD_MS, Math.min(MAX_PERIOD_MS, v));
            return this;
        }

        public Builder on(int v) {
            onMs = Math.max(MIN_ON_MS, Math.min(MAX_ON_MS, v));
            return this;
        }

        public Builder off(int v) {
            offMs = Math.max(0, Math.min(MAX_OFF_MS, v));
            return this;
        }

        public Builder brightness(int v) {
            brightness = Math.max(1, Math.min(255, v));
            return this;
        }

        public Builder curve(Curve v) {
            curve = v;
            return this;
        }

        public Builder repeat(int v) {
            repeat = Math.max(0, Math.min(MAX_REPEAT, v));
            return this;
        }

        public Builder strobe(int v) {
            strobeCount = Math.max(1, Math.min(MAX_STROBE, v));
            return this;
        }

        public LedEffect build() {
            return new LedEffect(this);
        }
    }

    public Builder edit() {
        return new Builder(this);
    }

    public static LedEffect solid(int rgb) {
        return new Builder().type(Type.SOLID).source(Source.FIXED).colors(rgb).build();
    }

    public static LedEffect blink(int rgb, int onMs, int offMs) {
        return new Builder().type(Type.BLINK).source(Source.FIXED).colors(rgb).on(onMs).off(offMs).build();
    }

    public static LedEffect breathe(int rgb, int periodMs) {
        return new Builder().type(Type.BREATHE).source(Source.FIXED).colors(rgb).period(periodMs).build();
    }

    public int colorCount() {
        return colors.length;
    }

    /** The picked colour {@code i} (0xRRGGBB); the first one when there are fewer. */
    public int color(int i) {
        return colors[i < colors.length ? i : 0];
    }

    public boolean lights() {
        return type != Type.NONE;
    }

    /** True for effects that keep changing (as long as they run). */
    public boolean animated() {
        switch (type) {
            case BLINK:
            case BREATHE:
            case FADE_IN:
            case FADE_OUT:
            case CROSSFADE:
            case RAINBOW:
            case STROBE:
                return true;
            default:
                return false;
        }
    }

    /** Length of one cycle in ms; 0 for steady effects. */
    public long cycleMs() {
        switch (type) {
            case BLINK:
                return (long) onMs + offMs;
            case BREATHE:
            case FADE_IN:
            case FADE_OUT:
            case CROSSFADE:
            case RAINBOW:
            case STROBE:
                return periodMs;
            default:
                return 0;
        }
    }

    /** Total running time in ms; -1 = for ever (also for steady effects). */
    public long totalMs() {
        return animated() && repeat > 0 ? cycleMs() * repeat : -1;
    }

    /** True while later moments can still look different from this one. */
    public boolean running(long since) {
        if (!animated()) {
            return false;
        }
        long total = totalMs();
        return total < 0 || since < total;
    }

    /** Perceived brightness 0..1 of the effect itself (the brightness setting is applied by the caller). */
    public float level(long since) {
        if (type == Type.NONE) {
            return 0f;
        }
        if (!animated()) {
            return 1f;
        }
        long total = totalMs();
        if (total >= 0 && since >= total) {
            return finalLevel();
        }
        since = Math.max(0, since);
        long cycle = cycleMs();
        long phaseMs = since % cycle;
        float phase = (float) phaseMs / cycle;
        switch (type) {
            case BLINK:
                return blinkLevel(phaseMs);
            case BREATHE:
                return curve.apply(phase < 0.5f ? phase * 2f : 2f - phase * 2f);
            case FADE_IN:
                return curve.apply(phase);
            case FADE_OUT:
                return 1f - curve.apply(phase);
            case STROBE:
                long burst = (long) strobeCount * STROBE_STEP_MS;
                return phaseMs < burst && phaseMs % STROBE_STEP_MS < STROBE_ON_MS ? 1f : 0f;
            default:
                return 1f;
        }
    }

    private float finalLevel() {
        return type == Type.FADE_IN || type == Type.CROSSFADE || type == Type.RAINBOW ? 1f : 0f;
    }

    private float blinkLevel(long phase) {
        if (offMs <= 0) {
            return 1f;
        }
        if (phase >= onMs) {
            return 0f;
        }
        int rise = Math.min(BLINK_RISE_MS, onMs / 3);
        int fall = Math.min(BLINK_FALL_MS, onMs / 2);
        float up = rise > 0 ? curve.apply((float) phase / rise) : 1f;
        float down = fall > 0 ? 1f - curve.apply((float) (phase - (onMs - fall)) / fall) : 1f;
        return Math.min(up, down);
    }

    /** The colour (0xRRGGBB) {@code since} ms after the start. Needs {@link #resolved} effects (FIXED colours). */
    public int rgb(long since) {
        if (type == Type.RAINBOW) {
            long total = totalMs();
            long t = total >= 0 && since >= total ? 0 : Math.max(0, since);
            return LedColor.fromHsv(360f * (t % cycleMs()) / cycleMs(), 1f, 1f);
        }
        int n = colors.length;
        if (type != Type.CROSSFADE || n < 2) {
            return colors[0];
        }
        long total = totalMs();
        long t = total >= 0 && since >= total ? 0 : Math.max(0, since);
        float q = (float) (t % cycleMs()) / cycleMs() * n;
        int i = Math.min(n - 1, (int) q);
        return Oklab.mix(colors[i], colors[(i + 1) % n], curve.apply(q - i));
    }

    /**
     * Milliseconds until the picture can change again; 0 while it moves continuously. Lets the
     * engine sleep through dark and held phases instead of ticking.
     */
    public long nextChangeMs(long since) {
        long total = totalMs();
        if (!animated() || (total >= 0 && since >= total)) {
            return 0;
        }
        long cycle = cycleMs();
        long phase = Math.max(0, since) % cycle;
        if (type == Type.BLINK) {
            if (offMs <= 0) {
                return 0;
            }
            if (phase >= onMs) {
                return cycle - phase;
            }
            int rise = Math.min(BLINK_RISE_MS, onMs / 3);
            int fall = Math.min(BLINK_FALL_MS, onMs / 2);
            long holdFrom = rise;
            long holdTo = onMs - fall;
            return phase >= holdFrom && phase < holdTo ? holdTo - phase : 0;
        }
        if (type == Type.STROBE && phase >= (long) strobeCount * STROBE_STEP_MS) {
            return cycle - phase;
        }
        return 0;
    }

    /** The same effect with concrete colours: the notification's own colour or the palette filled in. */
    public LedEffect resolved(int ownRgb, int[] palette) {
        if (source == Source.FIXED) {
            return this;
        }
        Builder b = edit().source(Source.FIXED);
        if (source == Source.PALETTE && palette != null && palette.length > 0) {
            b.colors(palette);
        } else {
            b.colors(ownRgb);
        }
        return b.build();
    }

    /** The colour the light settles on when a long effect is stopped. */
    public int restRgb() {
        return rgb(0);
    }

    /** The effect's own brightness as a factor 0..1. */
    public float brightnessFactor() {
        return brightness / 255f;
    }

    /** A steady version (used after an effect has run for its time budget). */
    public LedEffect settled() {
        return animated() ? edit().type(Type.SOLID).build() : this;
    }

    // ---- text form -------------------------------------------------------------------------

    public String serialize() {
        StringBuilder sb = new StringBuilder();
        sb.append("type=").append(type.name().toLowerCase(Locale.ROOT));
        sb.append(";src=").append(source.name().toLowerCase(Locale.ROOT));
        sb.append(";c=");
        for (int i = 0; i < colors.length; i++) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append(String.format(Locale.ROOT, "%06X", colors[i]));
        }
        sb.append(";p=").append(periodMs).append(";on=").append(onMs).append(";off=").append(offMs);
        sb.append(";br=").append(brightness).append(";ease=").append(curve.id());
        sb.append(";rep=").append(repeat).append(";n=").append(strobeCount);
        return sb.toString();
    }

    /** Reads a stored effect; anything unreadable falls back to {@code fallback}, parts that are bad to their defaults. */
    public static LedEffect parse(String stored, LedEffect fallback) {
        if (stored == null || stored.trim().isEmpty()) {
            return fallback;
        }
        Builder b = new Builder();
        boolean any = false;
        for (String part : stored.split(";")) {
            int eq = part.indexOf('=');
            if (eq <= 0) {
                continue;
            }
            String k = part.substring(0, eq).trim();
            String v = part.substring(eq + 1).trim();
            try {
                switch (k) {
                    case "type":
                        b.type(Type.parse(v, Type.SOLID));
                        any = true;
                        break;
                    case "src":
                        b.source(Source.parse(v, Source.OWN));
                        break;
                    case "c":
                        b.colors(parseColors(v));
                        break;
                    case "p":
                        b.period(Integer.parseInt(v));
                        break;
                    case "on":
                        b.on(Integer.parseInt(v));
                        break;
                    case "off":
                        b.off(Integer.parseInt(v));
                        break;
                    case "br":
                        b.brightness(Integer.parseInt(v));
                        break;
                    case "ease":
                        b.curve(Curve.parse(v, Curve.SMOOTH));
                        break;
                    case "rep":
                        b.repeat(Integer.parseInt(v));
                        break;
                    case "n":
                        b.strobe(Integer.parseInt(v));
                        break;
                    default:
                        break;
                }
            } catch (NumberFormatException ignored) {
                // this part keeps its default
            }
        }
        return any ? b.build() : fallback;
    }

    private static int[] parseColors(String v) {
        String[] items = v.split(",");
        int[] out = new int[items.length];
        int n = 0;
        for (String item : items) {
            String t = item.trim();
            if (t.length() == 6) {
                try {
                    out[n++] = Integer.parseInt(t, 16);
                } catch (NumberFormatException ignored) {
                    // skipped
                }
            }
        }
        return Arrays.copyOf(out, n);
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof LedEffect e && e.type == type && e.source == source && Arrays.equals(e.colors, colors)
            && e.periodMs == periodMs && e.onMs == onMs && e.offMs == offMs && e.brightness == brightness
            && e.curve == curve && e.repeat == repeat && e.strobeCount == strobeCount;
    }

    @Override
    public int hashCode() {
        return Arrays.hashCode(colors) * 31 + type.hashCode() * 17 + periodMs + onMs * 7 + offMs * 13 + brightness;
    }

    @Override
    public String toString() {
        return serialize();
    }
}
