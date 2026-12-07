package com.sevtinge.hyperceiler.libhook.rules.systemframework.luxramp;

import android.content.Context;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.SystemClock;
import android.provider.Settings;
import android.util.Log;

/**
 * The slow work of LuxRamp, off the display threads: reads the settings, applies the picture darkening of the super-dim zone
 * through Android's display colour matrix (one owner level), and publishes the live readout the app shows. Hooks only set volatile
 * values and post here.
 */
final class LuxRampEngine {
    private static final String TAG = "HyperTweaks";
    /** Settings.System key the app reads for its live card: "lux|nits|raw|scale". */
    static final String LIVE_KEY = "hypertweaks_luxramp_live";
    /** Our own level in DisplayTransformManager (between saturation 150 and grayscale 200). */
    private static final int LEVEL = 160;
    private static final long LIVE_MS = 500;

    private static volatile LuxRampEngine instance;

    private final Context context;
    private final Handler handler;
    private Object transformManager;
    private java.lang.reflect.Method setMatrix;
    private boolean transformTried;

    private volatile float wantScale = 1f;
    private float appliedScale = 1f;
    private boolean scalePending;
    private volatile float liveLux = Float.NaN;
    private volatile float liveNits = Float.NaN;
    private volatile int liveRaw = -1;
    private long lastLive;
    private boolean livePending;

    private LuxRampEngine(Context context) {
        this.context = context;
        HandlerThread thread = new HandlerThread("HyperTweaks-luxramp");
        thread.start();
        this.handler = new Handler(thread.getLooper());
        LuxRampPrefs.listen(context, handler, this::onConfigChanged);
    }

    /** The engine, started on first use; null while system_server has no system context yet. */
    static LuxRampEngine get() {
        LuxRampEngine e = instance;
        if (e != null) {
            return e;
        }
        synchronized (LuxRampEngine.class) {
            if (instance == null) {
                Context c = systemContext();
                if (c == null) {
                    return null;
                }
                instance = new LuxRampEngine(c);
            }
            return instance;
        }
    }

    private static Context systemContext() {
        try {
            Class<?> at = Class.forName("android.app.ActivityThread");
            Object thread = at.getMethod("currentActivityThread").invoke(null);
            return thread == null ? null : (Context) at.getMethod("getSystemContext").invoke(thread);
        } catch (Throwable t) {
            return null;
        }
    }

    /** Called by the hooks (any thread): the picture should be darkened to this factor (1 = not at all). */
    void requestScale(float scale) {
        if (scale == wantScale) {
            return;
        }
        wantScale = scale;
        synchronized (this) {
            if (scalePending) {
                return;
            }
            scalePending = true;
        }
        handler.post(this::applyScale);
    }

    void noteLux(float lux, float nits) {
        liveLux = lux;
        liveNits = nits;
        publishSoon();
    }

    void noteRaw(int raw) {
        liveRaw = raw;
        publishSoon();
    }

    private void onConfigChanged() {
        if (!LuxRampPrefs.get().on) {
            wantScale = 1f;
            applyScale();
        }
    }

    private void applyScale() {
        synchronized (this) {
            scalePending = false;
        }
        try {
            float s = wantScale;
            if (s == appliedScale) {
                return;
            }
            if (!transformTried || transformManager == null) {
                transformTried = true;
                Class<?> dtm = Class.forName("com.android.server.display.color.DisplayTransformManager");
                Class<?> ls = Class.forName("com.android.server.LocalServices");
                transformManager = ls.getMethod("getService", Class.class).invoke(null, dtm);
                setMatrix = dtm.getMethod("setColorMatrix", int.class, float[].class);
            }
            if (transformManager == null) {
                transformTried = false;
                return;
            }
            float[] m = s >= 1f ? null : new float[] {s, 0, 0, 0, 0, s, 0, 0, 0, 0, s, 0, 0, 0, 0, 1};
            setMatrix.invoke(transformManager, LEVEL, m);
            appliedScale = s;
        } catch (Throwable t) {
            Log.w(TAG, "luxramp: darkening failed: " + t);
        }
    }

    private void publishSoon() {
        long now = SystemClock.uptimeMillis();
        synchronized (this) {
            if (livePending) {
                return;
            }
            livePending = true;
        }
        handler.postDelayed(this::publish, Math.max(0, lastLive + LIVE_MS - now));
    }

    private void publish() {
        synchronized (this) {
            livePending = false;
        }
        lastLive = SystemClock.uptimeMillis();
        try {
            String v = liveLux + "|" + liveNits + "|" + liveRaw + "|" + wantScale;
            Settings.System.putString(context.getContentResolver(), LIVE_KEY, v);
        } catch (Throwable t) {
            Log.w(TAG, "luxramp: live readout failed: " + t);
        }
    }
}
