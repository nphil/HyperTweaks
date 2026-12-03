package com.sevtinge.hyperceiler.features;

import java.util.Locale;

/** Inclusive range of HyperOS major versions (the value of {@code ro.mi.os.version.code}). */
public final class OsRange {
    public static final OsRange ANY = new OsRange(0f, Float.MAX_VALUE);

    private final float min;
    private final float max;

    public OsRange(float min, float max) {
        if (min > max) {
            throw new IllegalArgumentException("os.min " + min + " is above os.max " + max);
        }
        this.min = min;
        this.max = max;
    }

    public boolean contains(float hyperOs) {
        return hyperOs >= min && hyperOs <= max;
    }

    public boolean isAny() {
        return min <= 0f && max == Float.MAX_VALUE;
    }

    public float min() {
        return min;
    }

    public float max() {
        return max;
    }

    /** Short English description, e.g. "HyperOS 4 or newer". */
    public String describe() {
        if (isAny()) {
            return "any HyperOS";
        }
        if (max == Float.MAX_VALUE) {
            return "HyperOS " + format(min) + " or newer";
        }
        if (min <= 0f) {
            return "HyperOS " + format(max) + " or older";
        }
        return min == max ? "HyperOS " + format(min) : "HyperOS " + format(min) + " to " + format(max);
    }

    private static String format(float v) {
        return v == Math.rint(v) ? String.valueOf((int) v) : String.format(Locale.ROOT, "%s", v);
    }
}
