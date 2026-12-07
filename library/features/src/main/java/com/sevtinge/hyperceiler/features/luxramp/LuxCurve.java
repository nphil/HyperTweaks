/* SPDX-License-Identifier: AGPL-3.0-or-later */
package com.sevtinge.hyperceiler.features.luxramp;

/**
 * LuxRamp's curve on this tablet: Xiaomi's own lux-to-nits table (read from the device's brightness configuration),
 * interpolated the way Android does (monotone cubic in lux), plus the user's taste as a gamma on the brightness fraction.
 * Pure Java, no Android.
 */
public final class LuxCurve {
    /** Panel's brightest level in nits (float 1.0, raw 4095). */
    public static final float NITS_MAX = 800f;
    /** Nits where Xiaomi's sunlight (HBM) band starts (float 0.49975574). */
    public static final float NITS_NORMAL_MAX = 600f;
    /** The gamma preference range: offset -1 (dimmer) .. +1 (brighter). */
    public static final float OFFSET_LIMIT = 1f;

    private static final float[] LUX = {
        0, 1, 2, 4, 6, 8, 10, 15, 20, 25, 30, 35, 40, 45, 50, 55, 60, 65, 70, 75, 80, 85, 90, 95, 100, 120, 140, 160, 180, 200,
        220, 240, 260, 280, 300, 320, 340, 360, 380, 400, 420, 440, 460, 480, 500, 700, 900, 1100, 1300, 1500, 1700, 1900, 2000,
        2500, 3000, 3500, 4000, 4500, 5000, 5500, 6000, 6500, 7000, 7500, 8000, 8500, 9000, 9500, 10000, 10500, 11000, 11500,
        12000, 12500, 13000, 13500, 14000, 14500, 15000, 16000, 17000, 18000, 19000, 20000, 21000, 22000, 23000, 24000, 25000,
        26000, 27000, 28000, 29000, 30000, 35000, 40000, 100000};
    private static final float[] NITS = {
        3.5f, 4.5f, 6, 15, 21, 27, 36, 52, 71, 87, 97, 98, 98, 98, 99, 99, 100, 100, 100, 101, 101, 102, 103, 103, 103, 106, 108,
        110, 112, 114, 116, 118, 119, 122, 123, 125, 128, 130, 131, 134, 136, 137, 140, 142, 144, 169, 196, 222, 248, 270, 300,
        320, 335, 400, 412.5f, 425, 437.5f, 450, 462.5f, 475, 487.5f, 500, 512.5f, 525, 537.5f, 550, 562.5f, 575, 587.5f, 600,
        612.5f, 625, 637.5f, 650, 662.5f, 675, 687.5f, 700, 702.2f, 706.6f, 711, 715.4f, 719.8f, 724.2f, 728.6f, 733, 737.4f,
        741.8f, 746.2f, 750.5f, 755, 759.3f, 763.7f, 768.1f, 790.1f, 800, 800};
    private static final float[] SLOPE = tangents();

    private LuxCurve() {
    }

    /** Xiaomi's stock nits for this ambient light (what the system does with the feature off). */
    public static float stockNits(float lux) {
        int n = LUX.length;
        if (!(lux > LUX[0])) {
            return NITS[0];
        }
        if (lux >= LUX[n - 1]) {
            return NITS[n - 1];
        }
        int hi = 1;
        while (LUX[hi] < lux) {
            hi++;
        }
        int lo = hi - 1;
        float h = LUX[hi] - LUX[lo];
        float t = (lux - LUX[lo]) / h;
        float t2 = t * t;
        float t3 = t2 * t;
        return (2 * t3 - 3 * t2 + 1) * NITS[lo] + (t3 - 2 * t2 + t) * h * SLOPE[lo]
            + (-2 * t3 + 3 * t2) * NITS[hi] + (t3 - t2) * h * SLOPE[hi];
    }

    /** The user's curve in nits: stock shaped by {@code offset} (gamma 3^-offset on the brightness fraction), at least {@code floorNits}. */
    public static float nits(float lux, float offset, float floorNits) {
        float u = stockNits(lux) / NITS_MAX;
        float shaped = NITS_MAX * (float) Math.pow(u, Math.pow(3.0, -clampOffset(offset)));
        return Math.min(NITS_MAX, Math.max(floorNits, shaped));
    }

    /** Whether the user's curve asks for more than the normal maximum, so Xiaomi's sunlight band must open. */
    public static boolean wantsSunlight(float lux, float offset, float floorNits) {
        return nits(lux, offset, floorNits) > NITS_NORMAL_MAX;
    }

    public static float clampOffset(float offset) {
        return Float.isNaN(offset) ? 0f : Math.max(-OFFSET_LIMIT, Math.min(OFFSET_LIMIT, offset));
    }

    /** Monotone cubic (Fritsch-Carlson) tangents, the same family Android's Spline.createSpline uses. */
    private static float[] tangents() {
        int n = LUX.length;
        float[] d = new float[n - 1];
        float[] m = new float[n];
        for (int i = 0; i < n - 1; i++) {
            d[i] = (NITS[i + 1] - NITS[i]) / (LUX[i + 1] - LUX[i]);
        }
        m[0] = d[0];
        for (int i = 1; i < n - 1; i++) {
            m[i] = d[i - 1] * d[i] <= 0 ? 0 : (d[i - 1] + d[i]) / 2;
        }
        m[n - 1] = d[n - 2];
        for (int i = 0; i < n - 1; i++) {
            if (d[i] == 0) {
                m[i] = 0;
                m[i + 1] = 0;
                continue;
            }
            float a = m[i] / d[i];
            float b = m[i + 1] / d[i];
            float s = a * a + b * b;
            if (s > 9) {
                float tau = 3 / (float) Math.sqrt(s);
                m[i] = tau * a * d[i];
                m[i + 1] = tau * b * d[i];
            }
        }
        return m;
    }
}
