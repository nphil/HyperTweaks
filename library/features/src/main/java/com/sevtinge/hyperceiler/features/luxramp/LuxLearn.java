/* SPDX-License-Identifier: AGPL-3.0-or-later */
package com.sevtinge.hyperceiler.features.luxramp;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Smart auto-brightness: learns the user's own brightness for each ambient light from the moments they move the slider.
 * Pure Java, no Android, shared by the engine (system_server) and the app.
 *
 * <p>A <em>sample</em> is one settled slider move: the ambient light, the light the curve gave, the light the user chose.
 * Samples are the only thing stored. The learned curve is always rebuilt from them in time order, so undo, reset and the
 * "learn it after all" rule are plain edits of the list.
 *
 * <p>Maths: the ambient range is cut into bins that are equal in log10(lux + 1). Each bin keeps an exponentially weighted
 * average of {@code ln(user nits / base nits)} (base = the curve before learning), shrunk towards 0 by a small prior so a
 * single sample moves the curve most of the way but not all of it. A sample also updates the neighbouring bins, with a
 * weight that falls off with distance; every update ages the bins it touches, so newer samples count more. The bin values
 * then go through isotonic regression (the closest curve that never falls with rising light) and a monotone cubic
 * (Fritsch-Carlson) spline, which keeps the curve smooth and non-decreasing.
 */
public final class LuxLearn {
    /** Stored states of a sample. A recurring ignored sample is learned after all at build time; that is not a stored state. */
    public static final int LEARNED = 0;
    /** Further from the curve than {@link #LARGE_LN}: treated as temporary. */
    public static final int LARGE = 1;
    /** The user moved it back within {@link #REVERSE_WINDOW_S}: the first move was temporary. */
    public static final int REVERSED = 2;
    /** The ambient light was changing fast while the slider moved. */
    public static final int FAST = 3;
    /** Removed by the user (undo); kept out of the list shown and of the maths. */
    public static final int UNDONE = 4;

    /** Largest change from the curve that counts as a preference, in natural-log nits (e^1.0 is about 3x). */
    public static final float LARGE_LN = 1.0f;
    public static final long REVERSE_WINDOW_S = 60;
    /** Largest ambient-light swing (in ln of lux + 3) during a move that still counts as steady. */
    public static final float FAST_LN = 0.5f;
    public static final int RECUR_COUNT = 3;
    public static final long RECUR_WINDOW_S = 7L * 24 * 3600;
    /** Two ignored moves are "the same condition" when their light differs by less than this (ln lux). */
    public static final float RECUR_LUX_LN = 0.35f;
    /** ...and when the changes they asked for differ by less than this (ln nits). */
    public static final float RECUR_DEV_SPREAD = 0.5f;
    public static final int MAX_SAMPLES = 160;
    /** The learned correction never goes beyond this, even for recurring large changes. */
    public static final float DEV_CLAMP = 1.6f;

    /** Bin width in log10(lux + 1). */
    public static final float BIN = 0.12f;
    public static final float LUX_TOP = 60000f;
    private static final float X_TOP = (float) Math.log10(LUX_TOP + 1);
    public static final int NODES = (int) Math.ceil(X_TOP / BIN) + 1;
    /** Neighbour kernel width in bins: a neighbour one bin away gets about 0.46 of the update, two bins away about 0.04. */
    private static final float KERNEL = 0.8f;
    /** How much one update ages the bins it touches (per unit of kernel weight). */
    private static final float AGE = 0.8f;
    /** Weight of "no change" before any sample: one sample at the centre of a bin moves it by 1 / (1 + PRIOR) of the way. */
    private static final float PRIOR = 0.25f;
    /** Bins with less confidence than this are not described in words. */
    private static final float SPEAK_CONF = 0.45f;

    private LuxLearn() {
    }

    /** One settled slider move. Times in seconds since the epoch. */
    public static final class Sample {
        public final long timeSec;
        public final float lux;
        /** The curve before learning (taste and floor only) at that light. */
        public final float baseNits;
        /** The curve the user saw, learning included. */
        public final float curveNits;
        public final float userNits;
        public final int status;

        public Sample(long timeSec, float lux, float baseNits, float curveNits, float userNits, int status) {
            this.timeSec = timeSec;
            this.lux = lux;
            this.baseNits = baseNits;
            this.curveNits = curveNits;
            this.userNits = userNits;
            this.status = status;
        }

        public Sample withStatus(int s) {
            return new Sample(timeSec, lux, baseNits, curveNits, userNits, s);
        }

        /** The change from the curve the user saw, in natural-log nits (positive = brighter). */
        public float dev() {
            return ln(userNits / Math.max(curveNits, 1e-3f));
        }
    }

    // ---- classification -------------------------------------------------------------------------------------------------

    /** How a freshly settled move is filed: steadiness first, then size. */
    public static int classify(float devLn, boolean luxFast) {
        if (luxFast) {
            return FAST;
        }
        return Math.abs(devLn) > LARGE_LN ? LARGE : LEARNED;
    }

    /** Whether the ambient light moved too much between the lowest and highest reading of the window. */
    public static boolean luxFast(float minLux, float maxLux) {
        return ln((Math.max(maxLux, 0f) + 3f) / (Math.max(minLux, 0f) + 3f)) > FAST_LN;
    }

    /**
     * Whether a new move undoes an earlier one: the earlier settled move is at most a minute old, at about the same light, and the
     * new value is back at least half of the way to the curve the earlier move started from.
     */
    public static boolean isReversal(Sample earlier, long nowSec, float lux, float userNits) {
        if (earlier == null || earlier.status != LEARNED && earlier.status != LARGE) {
            return false;
        }
        if (nowSec - earlier.timeSec > REVERSE_WINDOW_S || nowSec < earlier.timeSec) {
            return false;
        }
        if (Math.abs(ln((lux + 3f) / (earlier.lux + 3f))) > FAST_LN) {
            return false;
        }
        float first = earlier.dev();
        if (Math.abs(first) < 0.12f) {
            return false;
        }
        float back = ln(userNits / Math.max(earlier.curveNits, 1e-3f));
        return back * first <= 0f || Math.abs(back) < 0.5f * Math.abs(first);
    }

    /**
     * Which samples the maths uses: the learned ones, plus ignored large ones that keep coming back (at least {@link #RECUR_COUNT}
     * within {@link #RECUR_WINDOW_S}, at about the same light, asking for about the same change in the same direction).
     */
    public static boolean[] used(List<Sample> samples) {
        int n = samples.size();
        boolean[] used = new boolean[n];
        for (int i = 0; i < n; i++) {
            used[i] = samples.get(i).status == LEARNED;
        }
        for (int i = 0; i < n; i++) {
            Sample a = samples.get(i);
            if (a.status != LARGE || used[i]) {
                continue;
            }
            List<Integer> group = new ArrayList<>();
            for (int j = 0; j < n; j++) {
                Sample b = samples.get(j);
                if (b.status == LARGE && Math.abs(b.timeSec - a.timeSec) <= RECUR_WINDOW_S
                    && Math.abs(ln((b.lux + 3f) / (a.lux + 3f))) <= RECUR_LUX_LN
                    && a.dev() * b.dev() > 0f && Math.abs(a.dev() - b.dev()) <= RECUR_DEV_SPREAD) {
                    group.add(j);
                }
            }
            if (group.size() >= RECUR_COUNT) {
                for (int j : group) {
                    used[j] = true;
                }
            }
        }
        return used;
    }

    // ---- the learned curve ----------------------------------------------------------------------------------------------

    /** The bin centre, as log10(lux + 1). */
    public static float nodeX(int j) {
        return j * BIN;
    }

    /** The ambient light at a bin centre. */
    public static float nodeLux(int j) {
        return (float) Math.pow(10.0, nodeX(j)) - 1f;
    }

    /** The result of replaying the samples: per-bin learned values and the smooth curve through them. */
    public static final class Table {
        /** ln of the final nits at each bin centre. */
        final float[] lnNits = new float[NODES];
        final float[] slope = new float[NODES];
        /** Learned change from the base curve at each bin centre, in ln nits, after the monotone fix. */
        public final float[] corr = new float[NODES];
        /** How sure the bin is, 0..1. */
        public final float[] conf = new float[NODES];
        /** Number of samples used. */
        public int used;

        /** The user's nits at this ambient light. */
        public float nits(float lux) {
            float x = (float) Math.log10(Math.max(lux, 0f) + 1f);
            if (x <= 0f) {
                return (float) Math.exp(lnNits[0]);
            }
            if (x >= nodeX(NODES - 1)) {
                return (float) Math.exp(lnNits[NODES - 1]);
            }
            int lo = (int) (x / BIN);
            if (lo >= NODES - 1) {
                lo = NODES - 2;
            }
            float h = BIN;
            float t = (x - nodeX(lo)) / h;
            float t2 = t * t;
            float t3 = t2 * t;
            float y = (2 * t3 - 3 * t2 + 1) * lnNits[lo] + (t3 - 2 * t2 + t) * h * slope[lo]
                + (-2 * t3 + 3 * t2) * lnNits[lo + 1] + (t3 - t2) * h * slope[lo + 1];
            return (float) Math.exp(y);
        }
    }

    /** What the person did, in words the UI shows. */
    public static final class Summary {
        public final float lux;
        /** Rounded percent: positive = brighter than the curve would be. */
        public final int percent;

        Summary(float lux, int percent) {
            this.lux = lux;
            this.percent = percent;
        }
    }

    /** Replays the samples in time order against the base curve for this taste and floor. Returns null when nothing was learned. */
    public static Table build(List<Sample> samples, float curveOffset, float floorNits) {
        boolean[] used = used(samples);
        float[] s = new float[NODES];
        float[] w = new float[NODES];
        List<Integer> order = new ArrayList<>();
        for (int i = 0; i < used.length; i++) {
            if (used[i]) {
                order.add(i);
            }
        }
        if (order.isEmpty()) {
            return null;
        }
        order.sort((a, b) -> Long.compare(samples.get(a).timeSec, samples.get(b).timeSec));
        for (int idx : order) {
            Sample sm = samples.get(idx);
            float d = clamp(ln(sm.userNits / Math.max(sm.baseNits, 1e-3f)), -DEV_CLAMP, DEV_CLAMP);
            float x = (float) Math.log10(Math.max(sm.lux, 0f) + 1f);
            int c = Math.round(x / BIN);
            for (int j = Math.max(0, c - 3); j <= Math.min(NODES - 1, c + 3); j++) {
                float dist = (nodeX(j) - x) / BIN;
                float k = (float) Math.exp(-0.5 * dist * dist / (KERNEL * KERNEL));
                if (k < 0.02f) {
                    continue;
                }
                float age = (float) Math.pow(AGE, k);
                s[j] = s[j] * age + k * d;
                w[j] = w[j] * age + k;
            }
        }
        Table t = new Table();
        t.used = order.size();
        float lnFloor = ln(floorNits);
        float lnTop = ln(LuxCurve.NITS_MAX);
        float[] base = new float[NODES];
        float[] target = new float[NODES];
        float[] weight = new float[NODES];
        for (int j = 0; j < NODES; j++) {
            base[j] = ln(LuxCurve.nits(nodeLux(j), curveOffset, floorNits));
            float o = s[j] / (w[j] + PRIOR);
            t.conf[j] = w[j] / (w[j] + PRIOR);
            target[j] = clamp(base[j] + o, lnFloor, lnTop);
            weight[j] = w[j] + 0.5f;
        }
        isotonic(target, weight);
        for (int j = 0; j < NODES; j++) {
            t.lnNits[j] = target[j];
            t.corr[j] = target[j] - base[j];
        }
        tangents(t.lnNits, t.slope);
        return t;
    }

    /** Up to {@code max} plain facts, the biggest changes first, each at least three bins apart. */
    public static List<Summary> summaries(Table t, int max) {
        List<Summary> out = new ArrayList<>();
        if (t == null) {
            return out;
        }
        boolean[] taken = new boolean[NODES];
        for (int round = 0; round < max; round++) {
            int best = -1;
            float bestScore = 0f;
            for (int j = 0; j < NODES; j++) {
                if (taken[j] || t.conf[j] < SPEAK_CONF) {
                    continue;
                }
                float score = Math.abs(t.corr[j]) * t.conf[j];
                if (score > bestScore) {
                    bestScore = score;
                    best = j;
                }
            }
            if (best < 0) {
                break;
            }
            for (int j = Math.max(0, best - 2); j <= Math.min(NODES - 1, best + 2); j++) {
                taken[j] = true;
            }
            out.add(new Summary(nodeLux(best), Math.round((float) (Math.exp(t.corr[best]) - 1.0) * 100f)));
        }
        out.sort((a, b) -> Float.compare(a.lux, b.lux));
        return out;
    }

    // ---- the temporary hold ---------------------------------------------------------------------------------------------

    /** Width of the hold in ln lux: the user's move is kept in full at the light it was made, and fades out around it. */
    public static final float HOLD_WIDTH = 0.4f;
    /** Past this distance (ln lux) the hold is over. */
    public static final float HOLD_END = 0.85f;

    /**
     * What the user's last move still adds at this light, in ln nits. {@code devAtHold} is the change they asked for compared
     * with the curve at the light of the move, measured now (so it shrinks as the curve learns it).
     */
    public static float holdLn(float lux, float holdLux, float devAtHold) {
        float dist = Math.abs(ln((lux + 3f) / (holdLux + 3f)));
        if (dist >= HOLD_END) {
            return 0f;
        }
        float z = dist / HOLD_WIDTH;
        return devAtHold * (float) Math.exp(-0.5 * z * z);
    }

    // ---- storage --------------------------------------------------------------------------------------------------------

    /** The text kept in a Settings value: a header line, then one line per sample. */
    public static String format(List<Sample> samples, int undoAck, int resetAck, boolean paused) {
        StringBuilder sb = new StringBuilder(64 + samples.size() * 48);
        sb.append("v1|").append(undoAck).append('|').append(resetAck).append('|').append(paused ? 1 : 0);
        int from = Math.max(0, samples.size() - MAX_SAMPLES);
        for (int i = from; i < samples.size(); i++) {
            Sample s = samples.get(i);
            sb.append('\n').append(s.timeSec).append(',').append(num(s.lux)).append(',').append(num(s.baseNits)).append(',')
                .append(num(s.curveNits)).append(',').append(num(s.userNits)).append(',').append(s.status);
        }
        return sb.toString();
    }

    /** The parsed store. */
    public static final class Store {
        public final List<Sample> samples = new ArrayList<>();
        public int undoAck;
        public int resetAck;
        public boolean paused;
    }

    /** Parses {@link #format}; unreadable lines are dropped, an unreadable header gives an empty store. */
    public static Store parse(String text) {
        Store st = new Store();
        if (text == null || !text.startsWith("v1|")) {
            return st;
        }
        String[] lines = text.split("\n");
        String[] h = lines[0].split("\\|");
        try {
            st.undoAck = Integer.parseInt(h[1]);
            st.resetAck = Integer.parseInt(h[2]);
            st.paused = h.length > 3 && "1".equals(h[3]);
        } catch (RuntimeException e) {
            return st;
        }
        for (int i = 1; i < lines.length; i++) {
            String[] f = lines[i].split(",");
            if (f.length != 6) {
                continue;
            }
            try {
                int status = Integer.parseInt(f[5]);
                if (status < LEARNED || status > UNDONE) {
                    continue;
                }
                st.samples.add(new Sample(Long.parseLong(f[0]), Float.parseFloat(f[1]), Float.parseFloat(f[2]),
                    Float.parseFloat(f[3]), Float.parseFloat(f[4]), status));
            } catch (NumberFormatException ignored) {
                // a damaged line is dropped, the rest is kept
            }
        }
        return st;
    }

    private static String num(float v) {
        return String.format(Locale.ROOT, "%.4g", v);
    }

    // ---- maths helpers --------------------------------------------------------------------------------------------------

    static float ln(float v) {
        return (float) Math.log(v);
    }

    private static float clamp(float v, float lo, float hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    /** Weighted isotonic regression (pool adjacent violators): the closest non-decreasing sequence. */
    static void isotonic(float[] y, float[] w) {
        int n = y.length;
        float[] val = new float[n];
        float[] wt = new float[n];
        int[] len = new int[n];
        int m = 0;
        for (int i = 0; i < n; i++) {
            val[m] = y[i];
            wt[m] = w[i];
            len[m] = 1;
            m++;
            while (m > 1 && val[m - 2] > val[m - 1]) {
                float tw = wt[m - 2] + wt[m - 1];
                val[m - 2] = (val[m - 2] * wt[m - 2] + val[m - 1] * wt[m - 1]) / tw;
                wt[m - 2] = tw;
                len[m - 2] += len[m - 1];
                m--;
            }
        }
        int p = 0;
        for (int b = 0; b < m; b++) {
            for (int k = 0; k < len[b]; k++) {
                y[p++] = val[b];
            }
        }
    }

    /** Fritsch-Carlson tangents for equally spaced nodes (spacing {@link #BIN}); a non-decreasing input stays non-decreasing. */
    static void tangents(float[] y, float[] m) {
        int n = y.length;
        float[] d = new float[n - 1];
        for (int i = 0; i < n - 1; i++) {
            d[i] = (y[i + 1] - y[i]) / BIN;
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
            float q = a * a + b * b;
            if (q > 9) {
                float tau = 3 / (float) Math.sqrt(q);
                m[i] = tau * a * d[i];
                m[i + 1] = tau * b * d[i];
            }
        }
    }
}
