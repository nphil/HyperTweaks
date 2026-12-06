package com.sevtinge.hyperceiler.features.notiflight;

/** Colour mixing in the OKLab space, so a cross-fade keeps its brightness and stays clean (no muddy greys). */
public final class Oklab {
    private Oklab() {
    }

    /** {@code t} 0 gives {@code from}, 1 gives {@code to}; both and the result are 0xRRGGBB. Allocates nothing. */
    public static int mix(int from, int to, float t) {
        t = Easing.clamp01(t);
        if (t == 0f || (from & 0xFFFFFF) == (to & 0xFFFFFF)) {
            return from & 0xFFFFFF;
        }
        if (t == 1f) {
            return to & 0xFFFFFF;
        }
        double r1 = decode(LedColor.red(from)), g1 = decode(LedColor.green(from)), b1 = decode(LedColor.blue(from));
        double r2 = decode(LedColor.red(to)), g2 = decode(LedColor.green(to)), b2 = decode(LedColor.blue(to));
        double l1 = Math.cbrt(0.4122214708 * r1 + 0.5363325363 * g1 + 0.0514459929 * b1);
        double m1 = Math.cbrt(0.2119034982 * r1 + 0.6806995451 * g1 + 0.1073969566 * b1);
        double s1 = Math.cbrt(0.0883024619 * r1 + 0.2817188376 * g1 + 0.6299787005 * b1);
        double l2 = Math.cbrt(0.4122214708 * r2 + 0.5363325363 * g2 + 0.0514459929 * b2);
        double m2 = Math.cbrt(0.2119034982 * r2 + 0.6806995451 * g2 + 0.1073969566 * b2);
        double s2 = Math.cbrt(0.0883024619 * r2 + 0.2817188376 * g2 + 0.6299787005 * b2);
        double lightA = 0.2104542553 * l1 + 0.7936177850 * m1 - 0.0040720468 * s1;
        double a1 = 1.9779984951 * l1 - 2.4285922050 * m1 + 0.4505937099 * s1;
        double bb1 = 0.0259040371 * l1 + 0.7827717662 * m1 - 0.8086757660 * s1;
        double lightB = 0.2104542553 * l2 + 0.7936177850 * m2 - 0.0040720468 * s2;
        double a2 = 1.9779984951 * l2 - 2.4285922050 * m2 + 0.4505937099 * s2;
        double bb2 = 0.0259040371 * l2 + 0.7827717662 * m2 - 0.8086757660 * s2;
        return rgb(lightA + (lightB - lightA) * t, a1 + (a2 - a1) * t, bb1 + (bb2 - bb1) * t);
    }

    private static double decode(int channel) {
        double c = channel / 255.0;
        return c <= 0.04045 ? c / 12.92 : Math.pow((c + 0.055) / 1.055, 2.4);
    }

    private static int encode(double linear) {
        double c = Math.max(0.0, Math.min(1.0, linear));
        double v = c <= 0.0031308 ? c * 12.92 : 1.055 * Math.pow(c, 1 / 2.4) - 0.055;
        return (int) Math.round(v * 255.0);
    }

    private static int rgb(double lightness, double a, double b) {
        double l = Math.pow(lightness + 0.3963377774 * a + 0.2158037573 * b, 3);
        double m = Math.pow(lightness - 0.1055613458 * a - 0.0638541728 * b, 3);
        double s = Math.pow(lightness - 0.0894841775 * a - 1.2914855480 * b, 3);
        int r = encode(4.0767416621 * l - 3.3077115913 * m + 0.2309699292 * s);
        int g = encode(-1.2684380046 * l + 2.6097574011 * m - 0.3413193965 * s);
        int bl = encode(-0.0041960863 * l - 0.7034186147 * m + 1.7076147010 * s);
        return (r << 16) | (g << 8) | bl;
    }
}
