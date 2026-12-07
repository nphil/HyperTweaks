/* SPDX-License-Identifier: AGPL-3.0-or-later */
package com.sevtinge.hyperceiler.features.luxramp;

/**
 * Ambient colour: a partial chromatic adaptation (Bradford) that moves the display's D65 white toward the room's white, as a 4x4 colour
 * matrix in linear light (column-major, the form Android's display colour matrix takes). The room white is clamped to 3000-9000 K and
 * the amount is blended in mired (reciprocal kelvin), the scale in which colour differences look even. Pure Java, no Android.
 */
public final class ToneMath {
    public static final float D65_MIRED = 1e6f / 6504f;
    public static final float MIRED_WARMEST = 1e6f / 3000f;
    public static final float MIRED_COOLEST = 1e6f / 9000f;

    private static final double[][] BRADFORD = {
        {0.8951, 0.2664, -0.1614}, {-0.7502, 1.7135, 0.0367}, {0.0389, -0.0685, 1.0296}};
    private static final double[][] BRADFORD_INV = invert(BRADFORD);
    private static final double[][] RGB_TO_XYZ = {
        {0.4124564, 0.3575761, 0.1804375}, {0.2126729, 0.7151522, 0.0721750}, {0.0193339, 0.1191920, 0.9503041}};
    private static final double[][] XYZ_TO_RGB = invert(RGB_TO_XYZ);

    private ToneMath() {
    }

    public static float clampMired(float mired) {
        return Float.isNaN(mired) ? D65_MIRED : Math.max(MIRED_COOLEST, Math.min(MIRED_WARMEST, mired));
    }

    /** Chromaticity of a black-body-like daylight white at this colour temperature (Kim et al. approximation, 1667-25000 K). */
    public static double[] xy(double kelvin) {
        double k = Math.max(1667, Math.min(25000, kelvin));
        double t = 1e3 / k;
        double x = k <= 4000 ? -0.2661239 * t * t * t - 0.2343589 * t * t + 0.8776956 * t + 0.179910
            : -3.0258469 * t * t * t + 2.1070379 * t * t + 0.2226347 * t + 0.240390;
        double y = k <= 2222 ? -1.1063814 * x * x * x - 1.34811020 * x * x + 2.18555832 * x - 0.20219683
            : k <= 4000 ? -0.9549476 * x * x * x - 1.37418593 * x * x + 2.09137015 * x - 0.16748867
            : 3.0817580 * x * x * x - 5.87338670 * x * x + 3.75112997 * x - 0.37001483;
        return new double[] {x, y};
    }

    /**
     * The colour matrix that moves white from D65 toward the room. {@code roomMired} is the room's white (clamped), {@code strength}
     * 0..1 how far to go (0 = identity). The largest white channel is 1, so the picture is never clipped, only warmer or cooler.
     */
    public static float[] matrix(float roomMired, float strength) {
        float s = Math.max(0f, Math.min(1f, strength));
        float mired = D65_MIRED + s * (clampMired(roomMired) - D65_MIRED);
        double[] dst = xy(1e6 / mired);
        double[] src = xy(1e6 / D65_MIRED);
        double[] srcLms = mul(BRADFORD, xyz(src));
        double[] dstLms = mul(BRADFORD, xyz(dst));
        double[][] gain = {{dstLms[0] / srcLms[0], 0, 0}, {0, dstLms[1] / srcLms[1], 0}, {0, 0, dstLms[2] / srcLms[2]}};
        double[][] m = mul(XYZ_TO_RGB, mul(BRADFORD_INV, mul(gain, mul(BRADFORD, RGB_TO_XYZ))));
        double peak = 0;
        for (double[] row : m) {
            peak = Math.max(peak, row[0] + row[1] + row[2]);
        }
        float[] out = new float[16];
        for (int r = 0; r < 3; r++) {
            for (int c = 0; c < 3; c++) {
                out[c * 4 + r] = (float) (m[r][c] / peak);
            }
        }
        out[15] = 1f;
        return out;
    }

    /** The product of two column-major matrices, a x b. */
    public static float[] multiply(float[] a, float[] b) {
        float[] o = new float[16];
        for (int c = 0; c < 4; c++) {
            for (int r = 0; r < 4; r++) {
                float v = 0;
                for (int k = 0; k < 4; k++) {
                    v += a[k * 4 + r] * b[c * 4 + k];
                }
                o[c * 4 + r] = v;
            }
        }
        return o;
    }

    private static double[] xyz(double[] xy) {
        return new double[] {xy[0] / xy[1], 1.0, (1 - xy[0] - xy[1]) / xy[1]};
    }

    private static double[] mul(double[][] m, double[] v) {
        double[] o = new double[3];
        for (int r = 0; r < 3; r++) {
            o[r] = m[r][0] * v[0] + m[r][1] * v[1] + m[r][2] * v[2];
        }
        return o;
    }

    private static double[][] mul(double[][] a, double[][] b) {
        double[][] o = new double[3][3];
        for (int r = 0; r < 3; r++) {
            for (int c = 0; c < 3; c++) {
                o[r][c] = a[r][0] * b[0][c] + a[r][1] * b[1][c] + a[r][2] * b[2][c];
            }
        }
        return o;
    }

    private static double[][] invert(double[][] m) {
        double a = m[0][0], b = m[0][1], c = m[0][2], d = m[1][0], e = m[1][1], f = m[1][2], g = m[2][0], h = m[2][1], i = m[2][2];
        double det = a * (e * i - f * h) - b * (d * i - f * g) + c * (d * h - e * g);
        return new double[][] {
            {(e * i - f * h) / det, (c * h - b * i) / det, (b * f - c * e) / det},
            {(f * g - d * i) / det, (a * i - c * g) / det, (c * d - a * f) / det},
            {(d * h - e * g) / det, (b * g - a * h) / det, (a * e - b * d) / det}};
    }
}
