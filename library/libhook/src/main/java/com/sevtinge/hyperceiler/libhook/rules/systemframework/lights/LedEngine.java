package com.sevtinge.hyperceiler.libhook.rules.systemframework.lights;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.database.ContentObserver;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.BatteryManager;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.PowerManager;
import android.os.SystemClock;
import android.provider.Settings;

import android.util.Log;
import com.sevtinge.hyperceiler.features.notiflight.EngineStart;
import com.sevtinge.hyperceiler.features.notiflight.BatteryState;
import com.sevtinge.hyperceiler.features.notiflight.Brightness;
import com.sevtinge.hyperceiler.features.notiflight.LedAnimator;
import com.sevtinge.hyperceiler.features.notiflight.LedEffect;
import com.sevtinge.hyperceiler.features.notiflight.LightPlanner;
import com.sevtinge.hyperceiler.features.notiflight.LightRequest;
import com.sevtinge.hyperceiler.features.notiflight.LightSettings;
import com.sevtinge.hyperceiler.features.notiflight.Plan;
import com.sevtinge.hyperceiler.features.notiflight.PreviewRequest;
import com.sevtinge.hyperceiler.libhook.base.HookStatus;
import com.sevtinge.hyperceiler.features.notiflight.SysfsLedDriver;

import java.io.IOException;
import java.time.LocalTime;
import java.util.Objects;

/**
 * Owns the LED while Notification light is on. Android's light requests only arrive here and are
 * handled on this engine's own thread, so the notification and battery threads never wait on the
 * LED. Everything below runs on that thread. With the feature off the engine lets go of the LED
 * completely: no timers, no writes, no sensor.
 */
final class LedEngine {
    private static final String TAG = "HyperTweaks";
    private static final int NOTIFICATION_LIGHT = 4;
    private static final int FLASH_NONE = 0;
    private static final long RESCALE_MS = 30_000;
    private static final float AMBIENT_SMOOTHING = 0.3f;

    private static volatile LedEngine instance;

    private final Context context;
    private final Handler handler;
    private final SysfsLedDriver driver = new SysfsLedDriver(new SysfsFiles());
    private final LedAnimator animator = new LedAnimator();

    private PowerManager.WakeLock wake;
    private boolean started;
    private BroadcastReceiver receiver;
    private ContentObserver zenObserver;
    private EngineStart startMachine;
    private LightRequest notification;
    private BatteryState battery;
    private LightSettings settings;
    private boolean screenOn;
    private boolean dnd;
    private boolean shuttingDown;
    private boolean ledTouched;
    private Plan current;
    private Plan budgetSpent;
    private Plan previewPlan;
    private long previewUntil;
    private String lastPreview;
    private float appliedScale = -1f;
    private float ambientFactor = 1f;
    private boolean ambientKnown;
    private boolean sensorOn;
    private SensorManager sensors;
    private int plansLogged;
    private boolean warned;

    private final Runnable settle = () -> {
        budgetSpent = current;
        apply(current.settled());
    };

    private final Runnable endPreview = () -> {
        previewPlan = null;
        replan();
    };

    private final Runnable rescaleTick = this::rescale;

    private final SensorEventListener lightSensor = new SensorEventListener() {
        @Override
        public void onSensorChanged(SensorEvent event) {
            float f = Brightness.ambient(event.values[0]);
            ambientFactor = ambientKnown ? ambientFactor + (f - ambientFactor) * AMBIENT_SMOOTHING : f;
            ambientKnown = true;
            rescale();
        }

        @Override
        public void onAccuracyChanged(Sensor sensor, int accuracy) {
        }
    };

    /**
     * One frame of whatever effect is running: about 60 a second while it moves, nothing while it
     * holds or is dark (it sleeps until the next change), and a clean, undithered last picture when
     * it stops.
     */
    private final Runnable frameTick = new Runnable() {
        @Override
        public void run() {
            long now = SystemClock.uptimeMillis();
            int rgb = animator.frame(now);
            if (!animator.moving(now)) {
                write(() -> driver.solid(animator.restingFrame()));
                release();
                return;
            }
            long steady = animator.steadyForMs(now);
            if (steady > 2L * LedAnimator.FRAME_MS) {
                write(() -> driver.solid(animator.restingFrame()));
                handler.postDelayed(this, steady);
            } else {
                write(() -> driver.solid(rgb));
                handler.postDelayed(this, Math.max(1, LedAnimator.FRAME_MS - (SystemClock.uptimeMillis() - now)));
            }
        }
    };

    private LedEngine(Context context) {
        this.context = context;
        HandlerThread thread = new HandlerThread("HyperTweaks-led");
        thread.start();
        // Nothing that fails on this thread may take system_server down with it.
        handler = new Handler(thread.getLooper()) {
            @Override
            public void dispatchMessage(android.os.Message msg) {
                try {
                    super.dispatchMessage(msg);
                } catch (Throwable t) {
                    Log.w(TAG, "notification light: engine step failed: " + t);
                }
            }
        };
        startMachine = new EngineStart(new EngineStart.Env() {
            @Override
            public boolean bootCompleted() {
                return LedEngine.bootCompleted();
            }

            @Override
            public void start() throws Throwable {
                startOnce();
            }

            @Override
            public void undo() {
                undoStart();
            }

            @Override
            public void schedule(long delayMs) {
                handler.postDelayed(startMachine::run, delayMs);
            }

            @Override
            public void status(String text) {
                Log.i(TAG, "notification light: engine " + text);
                HookStatus.look("engine", text);
            }
        });
        handler.post(startMachine::run);
    }

    /** The engine, started on first use; null while the system has no context yet. */
    static LedEngine get() {
        LedEngine e = instance;
        if (e != null) {
            return e;
        }
        synchronized (LedEngine.class) {
            if (instance == null) {
                Context c = systemContext();
                if (c == null) {
                    return null;
                }
                instance = new LedEngine(c);
            }
            return instance;
        }
    }

    private static volatile Context cachedContext;

    /** system_server has no application; its system context is the one to use. */
    static Context systemContext() {
        Context c = cachedContext;
        if (c == null) {
            try {
                Class<?> at = Class.forName("android.app.ActivityThread");
                Object thread = at.getMethod("currentActivityThread").invoke(null);
                c = thread == null ? null : (Context) at.getMethod("getSystemContext").invoke(thread);
                cachedContext = c;
            } catch (Throwable t) {
                return null;
            }
        }
        return c;
    }

    /** Called from the light service's threads for every battery, notification or attention request. */
    void submit(int lightId, int color, int flashMode, int onMs, int offMs, LedEffect effect) {
        if (lightId != NOTIFICATION_LIGHT) {
            return; // battery is worked out here; attention pulses are dropped
        }
        LightRequest request = new LightRequest(color, flashMode != FLASH_NONE, onMs, offMs, effect);
        handler.post(() -> {
            notification = request.rgb == 0 ? null : request;
            replan();
        });
    }

    /** The engine's start, retried by {@link EngineStart} until it works; throws when any step fails. */
    private void startOnce() throws Throwable {
        PowerManager pm = lookupPower();
        if (pm == null) {
            throw new IllegalStateException("no PowerManager");
        }
        wake = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "HyperTweaks:notification-light");
        wake.setReferenceCounted(false);
        sensors = context.getSystemService(SensorManager.class);
        screenOn = pm.isInteractive();
        lastPreview = LightPrefs.preview();
        write(driver::reset);
        ledTouched = true;

        receiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context c, Intent intent) {
                onBroadcast(intent);
            }
        };
        IntentFilter screen = new IntentFilter(Intent.ACTION_SCREEN_ON);
        screen.addAction(Intent.ACTION_SCREEN_OFF);
        screen.addAction(Intent.ACTION_SHUTDOWN);
        screen.addAction(Intent.ACTION_USER_UNLOCKED);
        context.registerReceiver(receiver, screen, null, handler);
        Intent sticky = context.registerReceiver(receiver, new IntentFilter(Intent.ACTION_BATTERY_CHANGED), null, handler);
        if (sticky != null) {
            onBroadcast(sticky);
        }

        dnd = readDnd();
        zenObserver = new ContentObserver(handler) {
            @Override
            public void onChange(boolean selfChange) {
                dnd = readDnd();
                replan();
            }
        };
        context.getContentResolver().registerContentObserver(Settings.Global.getUriFor("zen_mode"), false, zenObserver);
        LightPrefs.listen(context, handler, this::onPrefs);
        started = true;
        Log.i(TAG, "notification light: engine started");
        handler.post(this::replan);
    }

    /** Takes back what a failed start registered, so the next try cannot register anything twice. */
    private void undoStart() {
        started = false;
        if (receiver != null) {
            try {
                context.unregisterReceiver(receiver);
            } catch (Throwable ignored) {
                // it was not registered after all
            }
            receiver = null;
        }
        if (zenObserver != null) {
            try {
                context.getContentResolver().unregisterContentObserver(zenObserver);
            } catch (Throwable ignored) {
                // same
            }
            zenObserver = null;
        }
        LightPrefs.stopListening(context, handler);
        wake = null;
    }

    /**
     * The shared system context may have been asked for the power service before it existed (by system_server itself) and then answers
     * null for good; a fresh context of the "android" package has no such memory.
     */
    private PowerManager lookupPower() {
        PowerManager pm = context.getSystemService(PowerManager.class);
        if (pm == null) {
            try {
                pm = context.createPackageContext("android", Context.CONTEXT_IGNORE_SECURITY).getSystemService(PowerManager.class);
            } catch (Throwable t) {
                Log.w(TAG, "notification light: fresh context failed: " + t);
            }
        }
        return pm;
    }

    private static volatile java.lang.reflect.Method propertyGet;
    private static boolean propertyWarned;

    /** sys.boot_completed is 1 (hidden API, read by reflection; counted as booted if it cannot be read, so the engine still starts). */
    private static boolean bootCompleted() {
        try {
            java.lang.reflect.Method m = propertyGet;
            if (m == null) {
                m = Class.forName("android.os.SystemProperties").getMethod("get", String.class, String.class);
                propertyGet = m;
            }
            return "1".equals(m.invoke(null, "sys.boot_completed", "0"));
        } catch (Throwable t) {
            if (!propertyWarned) {
                propertyWarned = true;
                Log.w(TAG, "notification light: cannot read sys.boot_completed: " + t);
            }
            return true;
        }
    }

    private boolean readDnd() {
        return Settings.Global.getInt(context.getContentResolver(), "zen_mode", 0) != 0;
    }

    private void onBroadcast(Intent intent) {
        String action = intent.getAction();
        if (Intent.ACTION_USER_UNLOCKED.equals(action)) {
            // The app's settings provider only answers once the user has unlocked: read them again now.
            LightPrefs.reload(context);
            onPrefs();
            return;
        } else if (Intent.ACTION_SCREEN_ON.equals(action)) {
            screenOn = true;
        } else if (Intent.ACTION_SCREEN_OFF.equals(action)) {
            screenOn = false;
        } else if (Intent.ACTION_SHUTDOWN.equals(action)) {
            shuttingDown = true;
            handler.removeCallbacksAndMessages(null);
            stopSensor();
            animator.clear();
            write(driver::reset);
            return;
        } else if (Intent.ACTION_BATTERY_CHANGED.equals(action)) {
            int level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
            int scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
            boolean plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0;
            boolean full = intent.getIntExtra(BatteryManager.EXTRA_STATUS, 0) == BatteryManager.BATTERY_STATUS_FULL;
            battery = new BatteryState(level < 0 || scale <= 0 ? -1 : level * 100 / scale, plugged, full);
        }
        replan();
    }

    private void onPrefs() {
        String preview = LightPrefs.preview();
        if (!Objects.equals(preview, lastPreview)) {
            lastPreview = preview;
            onPreviewRequest(preview);
        }
        replan();
    }

    /** "millis|effect": show that effect for a moment (the editor's preview). An empty effect stops it. */
    private void onPreviewRequest(String request) {
        previewPlan = null;
        handler.removeCallbacks(endPreview);
        if (request == null || !LightPrefs.master()) {
            return;
        }
        PreviewRequest r = PreviewRequest.parse(request, System.currentTimeMillis());
        if (r == null) {
            return;
        }
        previewPlan = LightPlanner.preview(r.effect, IconColors.accent(context), IconColors.palette(context));
        previewUntil = SystemClock.uptimeMillis() + r.lengthMs;
        current = null; // a repeated preview starts from the beginning again
        handler.postDelayed(endPreview, r.lengthMs);
        Log.i(TAG, "notification light: preview " + previewPlan + " for " + r.lengthMs + " ms");
    }

    private void replan() {
        if (shuttingDown || !started) {
            return;
        }
        LightSettings s = LightPrefs.read();
        settings = s;
        if (!s.master) {
            letGo();
            return;
        }
        Plan plan;
        if (previewPlan != null && SystemClock.uptimeMillis() < previewUntil) {
            plan = previewPlan;
        } else {
            previewPlan = null;
            Plan wanted = LightPlanner.plan(s, notification, battery, screenOn, dnd, IconColors.palette(context));
            plan = wanted;
            if (wanted.equals(budgetSpent)) {
                plan = wanted.settled();
            } else {
                budgetSpent = null;
            }
        }
        apply(plan);
    }

    /** Feature switched off: the LED goes dark at once and nothing of ours keeps running. */
    private void letGo() {
        handler.removeCallbacks(frameTick);
        handler.removeCallbacks(settle);
        handler.removeCallbacks(endPreview);
        handler.removeCallbacks(rescaleTick);
        stopSensor();
        animator.clear();
        current = null;
        budgetSpent = null;
        notification = null;
        previewPlan = null;
        appliedScale = -1f;
        release();
        if (ledTouched) {
            ledTouched = false;
            write(driver::reset);
        }
    }

    private void apply(Plan plan) {
        if (plan.equals(current)) {
            return;
        }
        handler.removeCallbacks(frameTick);
        handler.removeCallbacks(settle);
        current = plan;
        ledTouched = true;
        if (plansLogged < 60) {
            plansLogged++;
            Log.i(TAG, "notification light: plan " + plan);
        }
        appliedScale = computeScale(settings);
        animator.setScale(appliedScale);
        animator.setPlan(plan, SystemClock.uptimeMillis());
        frameTick.run();
        long hold = LedAnimator.FADE_MS + 1000L; // the fade must finish even with the screen off
        if (plan.animated()) {
            long total = plan.effect.totalMs();
            if (total >= 0) {
                hold = total + LedAnimator.FADE_MS + 2000L;
            } else {
                hold = Plan.ANIMATION_BUDGET_MS + 30_000L;
                handler.postDelayed(settle, Plan.ANIMATION_BUDGET_MS);
            }
        }
        wake.acquire(hold);
        rescale();
    }

    private float computeScale(LightSettings s) {
        float scale = Brightness.percent(s.brightnessPercent);
        if (s.nightDim) {
            LocalTime now = LocalTime.now();
            scale *= Brightness.night(now.getHour() * 60 + now.getMinute(), s.nightStartHour, s.nightEndHour, s.nightPercent);
        }
        if (s.ambient) {
            scale *= ambientFactor;
        }
        return scale;
    }

    /**
     * Night dimming and the room light change the brightness while the LED is lit: re-checked every
     * 30 seconds (night) or on every sensor reading (room light; the sensor is only listened to while lit).
     */
    private void rescale() {
        handler.removeCallbacks(rescaleTick);
        LightSettings s = settings;
        boolean lit = s != null && current != null && current.lit();
        updateSensor(lit && s.ambient);
        if (!lit) {
            return;
        }
        float scale = computeScale(s);
        if (Math.abs(scale - appliedScale) > 0.004f) {
            appliedScale = scale;
            animator.setScale(scale);
            handler.removeCallbacks(frameTick);
            frameTick.run();
        }
        if (s.nightDim) {
            handler.postDelayed(rescaleTick, RESCALE_MS);
        }
    }

    private void updateSensor(boolean wanted) {
        if (wanted == sensorOn || sensors == null) {
            return;
        }
        try {
            if (wanted) {
                Sensor light = sensors.getDefaultSensor(Sensor.TYPE_LIGHT);
                if (light == null) {
                    return;
                }
                sensors.registerListener(lightSensor, light, SensorManager.SENSOR_DELAY_NORMAL, handler);
            } else {
                sensors.unregisterListener(lightSensor);
            }
            sensorOn = wanted;
        } catch (Throwable t) {
            Log.w(TAG, "notification light: light sensor failed: " + t);
        }
    }

    private void stopSensor() {
        updateSensor(false);
    }

    private void release() {
        if (wake != null && wake.isHeld()) {
            wake.release();
        }
    }

    private interface LedWrite {
        void run() throws IOException;
    }

    private void write(LedWrite action) {
        try {
            action.run();
        } catch (IOException e) {
            if (!warned) {
                warned = true;
                Log.w(TAG, "notification light: cannot write the LED: " + e);
            }
        }
    }
}
