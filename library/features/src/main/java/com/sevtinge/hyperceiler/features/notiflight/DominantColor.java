package com.sevtinge.hyperceiler.features.notiflight;

/** Picks the colour of an app icon that best stands for it, as a vivid LED colour. */
public final class DominantColor {
    private static final int BINS = 12;
    private static final float MIN_SATURATION = 0.3f;
    private static final float MIN_VALUE = 0.25f;
    /** Below this share of coloured pixels the icon is treated as grey. */
    private static final float MIN_SHARE = 0.02f;

    private DominantColor() {
    }

    /** @param argb icon pixels; @return a vivid 0xRRGGBB, or 0 when the icon has no clear colour */
    public static int of(int[] argb) {
        double[] weight = new double[BINS];
        double[] hueSum = new double[BINS];
        int counted = 0;
        for (int p : argb) {
            if ((p >>> 24) < 128) {
                continue;
            }
            counted++;
            float s = LedColor.saturation(p);
            float v = LedColor.value(p);
            if (s < MIN_SATURATION || v < MIN_VALUE) {
                continue;
            }
            float h = LedColor.hue(p);
            int bin = Math.min(BINS - 1, (int) (h / (360f / BINS)));
            double w = s * v;
            weight[bin] += w;
            hueSum[bin] += w * h;
        }
        int best = 0;
        double total = 0;
        for (int i = 0; i < BINS; i++) {
            total += weight[i];
            if (weight[i] > weight[best]) {
                best = i;
            }
        }
        if (counted == 0 || total < MIN_SHARE * counted) {
            return 0;
        }
        return LedColor.fromHsv((float) (hueSum[best] / weight[best]), 1f, 1f);
    }
}
