package com.sevtinge.hyperceiler.features.notiflight;

/** Small colour helpers for the three-colour LED. Colours are 0xRRGGBB (alpha ignored). */
public final class LedColor {
    private LedColor() {
    }

    public static int red(int rgb) {
        return (rgb >> 16) & 0xFF;
    }

    public static int green(int rgb) {
        return (rgb >> 8) & 0xFF;
    }

    public static int blue(int rgb) {
        return rgb & 0xFF;
    }

    /** The colour at {@code level} (0..1) of its brightness; the LED has no separate dimmer. */
    public static int scale(int rgb, float level) {
        float l = Math.max(0f, Math.min(1f, level));
        return Math.round(red(rgb) * l) << 16 | Math.round(green(rgb) * l) << 8 | Math.round(blue(rgb) * l);
    }

    /** Hue in degrees (0..360) of a colour; 0 for greys. */
    public static float hue(int rgb) {
        float r = red(rgb) / 255f, g = green(rgb) / 255f, b = blue(rgb) / 255f;
        float max = Math.max(r, Math.max(g, b));
        float d = max - Math.min(r, Math.min(g, b));
        if (d == 0f) {
            return 0f;
        }
        float h;
        if (max == r) {
            h = ((g - b) / d) % 6f;
        } else if (max == g) {
            h = (b - r) / d + 2f;
        } else {
            h = (r - g) / d + 4f;
        }
        h *= 60f;
        return h < 0f ? h + 360f : h;
    }

    public static float saturation(int rgb) {
        int max = Math.max(red(rgb), Math.max(green(rgb), blue(rgb)));
        int min = Math.min(red(rgb), Math.min(green(rgb), blue(rgb)));
        return max == 0 ? 0f : (max - min) / (float) max;
    }

    public static float value(int rgb) {
        return Math.max(red(rgb), Math.max(green(rgb), blue(rgb))) / 255f;
    }

    public static int fromHsv(float hue, float s, float v) {
        float h = ((hue % 360f) + 360f) % 360f / 60f;
        float c = v * s;
        float x = c * (1f - Math.abs(h % 2f - 1f));
        float m = v - c;
        float r, g, b;
        switch ((int) h) {
            case 0 -> { r = c; g = x; b = 0; }
            case 1 -> { r = x; g = c; b = 0; }
            case 2 -> { r = 0; g = c; b = x; }
            case 3 -> { r = 0; g = x; b = c; }
            case 4 -> { r = x; g = 0; b = c; }
            default -> { r = c; g = 0; b = x; }
        }
        return Math.round((r + m) * 255f) << 16 | Math.round((g + m) * 255f) << 8 | Math.round((b + m) * 255f);
    }

    /** The same hue at full strength: an LED behind glass looks washed out otherwise. */
    public static int vivid(int rgb) {
        return fromHsv(hue(rgb), 1f, 1f);
    }
}
