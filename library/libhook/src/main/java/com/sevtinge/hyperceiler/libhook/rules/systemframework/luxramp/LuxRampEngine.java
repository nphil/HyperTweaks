package com.sevtinge.hyperceiler.libhook.rules.systemframework.luxramp;

import android.content.Context;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.SystemClock;
import android.provider.Settings;
import android.util.Log;

import com.sevtinge.hyperceiler.features.luxramp.ToneMath;
import com.sevtinge.hyperceiler.features.luxramp.ToneSmoother;

/**
 * The slow work of LuxRamp, off the display threads: reads the settings, applies the picture darkening of the super-dim zone
 * through Android's display colour matrix (one owner level), and publishes the live readout the app shows. Hooks only set volatile
 * values and post here.
 */
final class LuxRampEngine {
    private static final String TAG = "HyperTweaks";
    /** Settings.System key the app reads for its live card: "lux|target nits|raw|scale|panel nits|held (0/1)". */
    static final String LIVE_KEY = "hypertweaks_luxramp_live";
    /** Our own level in DisplayTransformManager (between saturation 150 and grayscale 200). */
    private static final int LEVEL = 160;
    private static final long LIVE_MS = 500;

    private static volatile LuxRampEngine instance;
    private static volatile ClassLoader serverLoader;

    static void setServerLoader(ClassLoader loader) {
        serverLoader = loader;
    }

    private final Context context;
    private final Handler handler;
    private Object transformManager;
    private java.lang.reflect.Method setMatrix;
    private boolean transformTried;
    private long retryAt;

    private volatile float wantScale = 1f;
    private float appliedScale = 1f;
    private float[] appliedTone;
    private boolean scalePending;
    private volatile float liveLux = Float.NaN;
    private volatile float liveNits = Float.NaN;
    private volatile int liveRaw = -1;
    private volatile float livePanel = Float.NaN;
    private final LuxRampLearner learner;
    private long lastLive;

    // ambient colour (engine thread, except the volatile readings)
    private static final int SENSOR_CCT = 33171088;
    private static final long READING_VALID_MS = 10_000;
    private static final long TONE_TICK_MS = 250;
    private static final float TONE_MIN_LUX = 8f;
    private static final String TT_KEY = "screen_true_tone";
    private static final String TT_PREV_KEY = "hypertweaks_luxramp_tt_prev";
    private final ToneSmoother smoother = new ToneSmoother();
    private SensorManager sensors;
    private boolean toneRunning;
    private volatile float cctMired = Float.NaN;
    private volatile long cctAt;
    private volatile float alsLux = Float.NaN;
    private float[] toneMatrix;
    private float lastMired = Float.NaN;
    private final SensorEventListener sensorListener = new SensorEventListener() {
        @Override
        public void onSensorChanged(SensorEvent e) {
            try {
                if (e.sensor.getType() == Sensor.TYPE_LIGHT) {
                    alsLux = e.values[0];
                } else if (e.sensor.getType() == SENSOR_CCT && e.values.length > 0) {
                    float kelvin = e.values[0];
                    cctMired = kelvin >= 1500f && kelvin <= 20000f ? 1e6f / kelvin : Float.NaN;
                    cctAt = SystemClock.uptimeMillis();
                }
            } catch (Throwable t) {
                Log.w(TAG, "luxramp: sensor event failed: " + t);
            }
        }

        @Override
        public void onAccuracyChanged(Sensor sensor, int accuracy) {
        }
    };
    private boolean livePending;

    private LuxRampEngine(Context context) {
        this.context = context;
        HandlerThread thread = new HandlerThread("HyperTweaks-luxramp");
        thread.start();
        this.handler = new Handler(thread.getLooper());
        this.learner = new LuxRampLearner(context, handler);
        LuxRampPrefs.listen(context, handler, this::onConfigChanged);
    }

    LuxRampLearner learner() {
        return learner;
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

    /** What the panel is lit to right now, in nits (the animated value on its way to the target). */
    void notePanel(float nits) {
        livePanel = nits;
        publishSoon();
    }

    private void onConfigChanged() {
        LuxRampPrefs.Config c = LuxRampPrefs.get();
        if (!c.on) {
            wantScale = 1f;
        }
        learner.onConfig();
        if (c.on && c.tone) {
            startTone();
        } else {
            stopTone();
        }
        applyScale();
    }

    /** Ambient colour on: Xiaomi's True Tone goes off (one transform at a time) and the colour sensor is read slowly. */
    private void startTone() {
        if (toneRunning) {
            return;
        }
        try {
            if (sensors == null) {
                sensors = (SensorManager) context.getSystemService(Context.SENSOR_SERVICE);
            }
            Sensor cct = null;
            Sensor als = sensors.getDefaultSensor(Sensor.TYPE_LIGHT);
            for (Sensor s : sensors.getSensorList(Sensor.TYPE_ALL)) {
                if (s.getType() == SENSOR_CCT && !s.isWakeUpSensor()) {
                    cct = s;
                    break;
                }
            }
            if (cct == null || als == null) {
                Log.w(TAG, "luxramp: colour sensor missing, ambient colour stays off");
                return;
            }
            android.content.ContentResolver cr = context.getContentResolver();
            int tt = Settings.System.getInt(cr, TT_KEY, 0);
            if (tt != 0) {
                Settings.System.putInt(cr, TT_PREV_KEY, tt);
                Settings.System.putInt(cr, TT_KEY, 0);
            }
            sensors.registerListener(sensorListener, cct, 1_000_000, handler);
            sensors.registerListener(sensorListener, als, 1_000_000, handler);
            toneRunning = true;
            handler.postDelayed(this::toneTick, TONE_TICK_MS);
        } catch (Throwable t) {
            Log.w(TAG, "luxramp: ambient colour start failed: " + t);
        }
    }

    private void stopTone() {
        if (!toneRunning) {
            return;
        }
        toneRunning = false;
        try {
            sensors.unregisterListener(sensorListener);
            android.content.ContentResolver cr = context.getContentResolver();
            int prev = Settings.System.getInt(cr, TT_PREV_KEY, 0);
            if (prev != 0) {
                Settings.System.putInt(cr, TT_KEY, prev);
                Settings.System.putInt(cr, TT_PREV_KEY, 0);
            }
        } catch (Throwable t) {
            Log.w(TAG, "luxramp: ambient colour stop failed: " + t);
        }
        toneMatrix = null;
        lastMired = Float.NaN;
        smoother.reset();
        applyScale();
    }

    private void toneTick() {
        if (!toneRunning) {
            return;
        }
        try {
            LuxRampPrefs.Config c = LuxRampPrefs.get();
            long now = SystemClock.uptimeMillis();
            float reading = now - cctAt <= READING_VALID_MS && alsLux >= TONE_MIN_LUX ? cctMired : Float.NaN;
            float mired = smoother.step(reading, TONE_TICK_MS / 1000f);
            if (Float.isNaN(lastMired) || Math.abs(mired - lastMired) >= 0.05f) {
                lastMired = mired;
                float strength = c.toneStrength / 100f;
                toneMatrix = Math.abs(mired - ToneMath.D65_MIRED) < 0.05f || strength <= 0f ? null : ToneMath.matrix(mired, strength);
                applyScale();
            }
        } catch (Throwable t) {
            Log.w(TAG, "luxramp: ambient colour tick failed: " + t);
        }
        handler.postDelayed(this::toneTick, TONE_TICK_MS);
    }

    private void applyScale() {
        synchronized (this) {
            scalePending = false;
        }
        try {
            float s = wantScale;
            float[] tone = toneMatrix;
            if (s == appliedScale && tone == appliedTone) {
                return;
            }
            if (SystemClock.uptimeMillis() < retryAt) {
                return;
            }
            if (!transformTried || transformManager == null) {
                transformTried = true;
                // the display service classes live in services.jar: the loader the hooks use sees them, the module's own loader does not
                ClassLoader loader = serverLoader != null ? serverLoader : ClassLoader.getSystemClassLoader();
                Class<?> dtm = Class.forName("com.android.server.display.color.DisplayTransformManager", false, loader);
                Class<?> ls = Class.forName("com.android.server.LocalServices", false, loader);
                transformManager = ls.getMethod("getService", Class.class).invoke(null, dtm);
                setMatrix = dtm.getMethod("setColorMatrix", int.class, float[].class);
            }
            if (transformManager == null) {
                transformTried = false;
                return;
            }
            float[] m = s >= 1f ? null : new float[] {s, 0, 0, 0, 0, s, 0, 0, 0, 0, s, 0, 0, 0, 0, 1};
            if (tone != null) {
                m = m == null ? tone : ToneMath.multiply(m, tone);
            }
            setMatrix.invoke(transformManager, LEVEL, m);
            appliedScale = s;
            appliedTone = tone;
        } catch (Throwable t) {
            retryAt = SystemClock.uptimeMillis() + 5000;
            Log.w(TAG, "luxramp: darkening failed (retry in 5 s): " + t);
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
            String v = liveLux + "|" + liveNits + "|" + liveRaw + "|" + wantScale + "|" + livePanel + "|" + (learner.held() ? 1 : 0);
            Settings.System.putString(context.getContentResolver(), LIVE_KEY, v);
        } catch (Throwable t) {
            Log.w(TAG, "luxramp: live readout failed: " + t);
        }
    }
}
