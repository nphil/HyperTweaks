package com.sevtinge.hyperceiler.libhook.rules.systemframework.luxramp;

import android.content.Context;
import android.os.Handler;
import android.os.SystemClock;
import android.provider.Settings;
import android.util.Log;

import com.sevtinge.hyperceiler.features.luxramp.DimMap;
import com.sevtinge.hyperceiler.features.luxramp.LuxCurve;
import com.sevtinge.hyperceiler.features.luxramp.LuxLearn;

import java.util.ArrayList;
import java.util.List;

/**
 * LuxRamp's smart learning, system_server side. A slider move in auto-brightness is held at once (so the screen does what the
 * user asked), and recorded as a sample once the slider has been still for a few seconds. The samples are the owner's data:
 * they are kept in a Settings value the app reads and the engine rebuilds the learned curve from. All slow work runs on the
 * engine thread; the hooks only read the volatile curve and hold, and post.
 */
final class LuxRampLearner {
    private static final String TAG = "HyperTweaks";
    /** Settings.System key holding the samples (format: {@link LuxLearn#format}). */
    static final String KEY = "hypertweaks_luxramp_learn";
    /** The slider must stay still this long before a move becomes a sample. */
    static final long STILL_MS = 5000;
    /** The user's move is held at most this long (the same order as Android's own short-term model). */
    private static final long HOLD_MS = 5 * 60 * 1000L;
    /** How far back the ambient light is looked at when a move settles. */
    private static final long WINDOW_MS = 10_000;
    private static final int TRACK = 48;

    /** What the user asked for with the last slider move. */
    private static final class Hold {
        final float lux;
        final float nits;
        final long atMs;

        Hold(float lux, float nits, long atMs) {
            this.lux = lux;
            this.nits = nits;
            this.atMs = atMs;
        }
    }

    /** A move waiting for the slider to stop. */
    private static final class Pending {
        final long firstMs;
        final long firstWallSec;
        final LuxLearn.Sample before;
        float nits;
        long lastWallSec;

        Pending(long firstMs, long firstWallSec, LuxLearn.Sample before) {
            this.firstMs = firstMs;
            this.firstWallSec = firstWallSec;
            this.before = before;
        }
    }

    private final Context context;
    private final Handler handler;

    // read by the hooks
    private volatile LuxLearn.Table table;
    private volatile Hold hold;
    private volatile float lastLux = Float.NaN;

    // engine thread only
    private final List<LuxLearn.Sample> samples = new ArrayList<>();
    private boolean loaded;
    private int undoAck;
    private int resetAck;
    private boolean storedPaused;
    private Pending pending;
    private final Runnable commitTask = this::commit;

    // lux readings that changed, oldest first (written by the display thread, read on the engine thread)
    private final long[] trackAt = new long[TRACK];
    private final float[] trackLux = new float[TRACK];
    private int trackCount;
    private int trackNext;

    LuxRampLearner(Context context, Handler handler) {
        this.context = context;
        this.handler = handler;
    }

    // ---- read by the curve hooks (any thread) ---------------------------------------------------------------------------

    /** Whether the curve hook has anything to do: a taste, a floor, something learned, or a move being held. */
    boolean shapes(LuxRampPrefs.Config c) {
        return !c.curveNeutral() || table != null || hold != null;
    }

    /** The curve at this light with learning, without the temporary hold. */
    float curveNits(LuxRampPrefs.Config c, float lux) {
        LuxLearn.Table t = table;
        return t != null ? t.nits(lux) : LuxCurve.nits(lux, c.offset, c.floorNits);
    }

    /** What the screen should be at this light: the curve plus the user's last move while it still applies. */
    float nits(LuxRampPrefs.Config c, float lux) {
        float n = curveNits(c, lux);
        Hold h = hold;
        if (h != null) {
            if (SystemClock.uptimeMillis() - h.atMs > HOLD_MS) {
                hold = null;
            } else {
                float dev = (float) Math.log(h.nits / Math.max(curveNits(c, h.lux), 1e-3f));
                float add = LuxLearn.holdLn(lux, h.lux, dev);
                if (add != 0f) {
                    n *= (float) Math.exp(add);
                }
            }
        }
        return Math.max(c.floorNits, Math.min(LuxCurve.NITS_MAX, n));
    }

    boolean held() {
        return hold != null;
    }

    /** Called with every ambient-light value the controller works with (display thread); only changes are kept. */
    void noteLux(float lux) {
        float prev = lastLux;
        lastLux = lux;
        if (!Float.isNaN(prev) && Math.abs(lux - prev) <= 0.01f * Math.max(prev, 1f)) {
            return;
        }
        synchronized (trackAt) {
            trackAt[trackNext] = SystemClock.uptimeMillis();
            trackLux[trackNext] = lux;
            trackNext = (trackNext + 1) % TRACK;
            if (trackCount < TRACK) {
                trackCount++;
            }
        }
    }

    /** The user moved the brightness slider while auto-brightness is on (display thread): hold it now, record it later. */
    void onUserMove(LuxRampPrefs.Config c, float lux, float brightness) {
        if (!(lux >= 0f) || Float.isInfinite(lux) || !(brightness > 0f)) {
            return;
        }
        float nits = DimMap.nits(brightness, c.floorNits);
        long upt = SystemClock.uptimeMillis();
        hold = new Hold(lux, nits, upt);
        long wall = System.currentTimeMillis() / 1000;
        handler.post(() -> capture(nits, upt, wall));
    }

    // ---- engine thread --------------------------------------------------------------------------------------------------

    /** Settings changed: load once, run undo/reset requests, rebuild the learned curve for the current taste and floor. */
    void onConfig() {
        LuxRampPrefs.Config c = LuxRampPrefs.get();
        if (!c.on) {
            table = null;
            hold = null;
            cancelPending();
            return;
        }
        boolean write = false;
        if (!loaded) {
            loaded = true;
            load(c);
            write = true;
        }
        if (c.resetCmd != resetAck) {
            resetAck = c.resetCmd;
            samples.clear();
            hold = null;
            cancelPending();
            write = true;
        }
        if (c.undoCmd != undoAck) {
            undoAck = c.undoCmd;
            if (!samples.isEmpty()) {
                samples.remove(samples.size() - 1);
            }
            hold = null;
            cancelPending();
            write = true;
        }
        if (c.paused != storedPaused) {
            storedPaused = c.paused;
            write = true;
        }
        if (!c.learning()) {
            cancelPending();
        }
        rebuild(c);
        if (write) {
            persist(c);
        }
    }

    private void load(LuxRampPrefs.Config c) {
        try {
            String text = Settings.System.getString(context.getContentResolver(), KEY);
            if (text != null && text.startsWith("v1|")) {
                LuxLearn.Store st = LuxLearn.parse(text);
                samples.clear();
                samples.addAll(st.samples);
                undoAck = st.undoAck;
                resetAck = st.resetAck;
                storedPaused = st.paused;
                return;
            }
        } catch (Throwable t) {
            Log.w(TAG, "luxramp: cannot read learned samples: " + t);
        }
        // nothing stored: the requests already in the settings are old news
        undoAck = c.undoCmd;
        resetAck = c.resetCmd;
        storedPaused = c.paused;
    }

    private void rebuild(LuxRampPrefs.Config c) {
        try {
            table = c.learn ? LuxLearn.build(samples, c.offset, c.floorNits) : null;
        } catch (Throwable t) {
            table = null;
            Log.w(TAG, "luxramp: learned curve failed: " + t);
        }
    }

    private void persist(LuxRampPrefs.Config c) {
        try {
            Settings.System.putString(context.getContentResolver(), KEY, LuxLearn.format(samples, undoAck, resetAck, c.paused));
        } catch (Throwable t) {
            Log.w(TAG, "luxramp: cannot store learned samples: " + t);
        }
    }

    private void cancelPending() {
        handler.removeCallbacks(commitTask);
        pending = null;
    }

    private LuxLearn.Sample newestMove() {
        return samples.isEmpty() ? null : samples.get(samples.size() - 1);
    }

    private void capture(float nits, long upt, long wallSec) {
        try {
            LuxRampPrefs.Config c = LuxRampPrefs.get();
            if (!c.learning()) {
                return;
            }
            if (pending == null) {
                pending = new Pending(upt, wallSec, newestMove());
            }
            pending.nits = nits;
            pending.lastWallSec = wallSec;
            handler.removeCallbacks(commitTask);
            handler.postDelayed(commitTask, STILL_MS);
        } catch (Throwable t) {
            Log.w(TAG, "luxramp: capture failed: " + t);
        }
    }

    private void commit() {
        try {
            Pending p = pending;
            pending = null;
            LuxRampPrefs.Config c = LuxRampPrefs.get();
            if (p == null || !c.learning()) {
                return;
            }
            float[] w = window(SystemClock.uptimeMillis() - WINDOW_MS, SystemClock.uptimeMillis());
            float lux = w[2];
            float base = LuxCurve.nits(lux, c.offset, c.floorNits);
            float curve = curveNits(c, lux);
            boolean reversal = p.before != null && LuxLearn.isReversal(p.before, p.firstWallSec, lux, p.nits);
            int status;
            if (reversal) {
                status = LuxLearn.REVERSED;
                int at = samples.indexOf(p.before);
                if (at >= 0) {
                    samples.set(at, p.before.withStatus(LuxLearn.REVERSED));
                }
            } else {
                status = LuxLearn.classify((float) Math.log(p.nits / Math.max(curve, 1e-3f)), LuxLearn.luxFast(w[0], w[1]));
            }
            samples.add(new LuxLearn.Sample(p.lastWallSec, lux, base, curve, p.nits, status));
            while (samples.size() > LuxLearn.MAX_SAMPLES) {
                samples.remove(0);
            }
            rebuild(c);
            persist(c);
        } catch (Throwable t) {
            Log.w(TAG, "luxramp: commit failed: " + t);
        }
    }

    /** Lowest, highest and time-weighted mean (geometric, on lux + 3) of the ambient light between two uptimes. */
    private float[] window(long from, long to) {
        float min = Float.MAX_VALUE;
        float max = 0f;
        double sum = 0;
        double span = 0;
        synchronized (trackAt) {
            int oldest = (trackNext - trackCount + TRACK) % TRACK;
            float cur = Float.NaN;
            for (int i = 0; i < trackCount; i++) {
                int k = (oldest + i) % TRACK;
                if (trackAt[k] <= from) {
                    cur = trackLux[k];
                }
            }
            if (Float.isNaN(cur)) {
                cur = trackCount > 0 ? trackLux[oldest] : lastLux;
            }
            long t = from;
            for (int i = 0; i <= trackCount; i++) {
                long end = to;
                float next = cur;
                if (i < trackCount) {
                    int k = (oldest + i) % TRACK;
                    if (trackAt[k] <= from || trackAt[k] > to) {
                        continue;
                    }
                    end = trackAt[k];
                    next = trackLux[k];
                }
                min = Math.min(min, cur);
                max = Math.max(max, cur);
                sum += Math.log(Math.max(cur, 0f) + 3.0) * (end - t);
                span += end - t;
                t = end;
                cur = next;
            }
        }
        if (min == Float.MAX_VALUE) {
            min = lastLux;
            max = lastLux;
        }
        float mean = span > 0 ? (float) (Math.exp(sum / span) - 3.0) : (Float.isNaN(lastLux) ? min : lastLux);
        return new float[]{min, max, Math.max(mean, 0f)};
    }
}
