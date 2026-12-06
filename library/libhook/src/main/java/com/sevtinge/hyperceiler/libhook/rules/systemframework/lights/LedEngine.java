package com.sevtinge.hyperceiler.libhook.rules.systemframework.lights;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.database.ContentObserver;
import android.os.BatteryManager;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.PowerManager;
import android.os.SystemClock;
import android.provider.Settings;

import android.util.Log;
import com.sevtinge.hyperceiler.features.notiflight.BatteryState;
import com.sevtinge.hyperceiler.features.notiflight.Breath;
import com.sevtinge.hyperceiler.features.notiflight.LedAnimator;
import com.sevtinge.hyperceiler.features.notiflight.LightPlanner;
import com.sevtinge.hyperceiler.features.notiflight.LightRequest;
import com.sevtinge.hyperceiler.features.notiflight.LightSettings;
import com.sevtinge.hyperceiler.features.notiflight.Plan;
import com.sevtinge.hyperceiler.features.notiflight.Rainbow;
import com.sevtinge.hyperceiler.features.notiflight.SysfsLedDriver;

import java.io.IOException;

/**
 * Owns the LED while Notification light is on. Android's light requests only arrive here and are
 * handled on this engine's own thread, so the notification and battery threads never wait on the
 * LED. Everything below runs on that thread.
 */
final class LedEngine {
    private static final String TAG = "HyperTweaks";
    private static final int NOTIFICATION_LIGHT = 4;
    private static final int FLASH_NONE = 0;
    private static final long TEST_WINDOW_MS = 5000;

    private static volatile LedEngine instance;

    private final Context context;
    private final Handler handler;
    private final SysfsLedDriver driver = new SysfsLedDriver(new SysfsFiles());
    private final LedAnimator animator = new LedAnimator();

    private PowerManager.WakeLock wake;
    private LightRequest notification;
    private BatteryState battery;
    private boolean screenOn;
    private boolean dnd;
    private boolean shuttingDown;
    private boolean testing;
    private long testStart;
    private long lastTest;
    private Plan current;
    private Plan budgetSpent;
    private long planSince;
    private boolean warned;

    private final Runnable settle = () -> {
        budgetSpent = current;
        apply(current.settled());
    };

    /** One frame of whatever effect is running; about 60 a second, and only while something moves. */
    private final Runnable frameTick = new Runnable() {
        @Override
        public void run() {
            long now = SystemClock.uptimeMillis();
            int rgb = animator.frame(now);
            write(() -> driver.solid(rgb));
            if (animator.moving(now)) {
                handler.postDelayed(this, Math.max(1, Breath.FRAME_MS - (SystemClock.uptimeMillis() - now)));
            } else if (!current.animated()) {
                release();
            }
        }
    };

    private final Runnable testTick = new Runnable() {
        @Override
        public void run() {
            if (!testing) {
                return;
            }
            long t = SystemClock.uptimeMillis() - testStart;
            if (Rainbow.finished(t)) {
                testing = false;
                current = null;
                replan();
                return;
            }
            long now = SystemClock.uptimeMillis();
            animator.snap(Rainbow.colorAt(t), now);
            write(() -> driver.solid(animator.frame(now)));
            handler.postDelayed(this, Breath.FRAME_MS);
        }
    };

    private LedEngine(Context context) {
        this.context = context;
        HandlerThread thread = new HandlerThread("HyperTweaks-led");
        thread.start();
        handler = new Handler(thread.getLooper());
        handler.post(this::start);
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
    void submit(int lightId, int color, int flashMode, int onMs, int offMs) {
        if (lightId != NOTIFICATION_LIGHT) {
            return; // battery is worked out here; attention pulses are dropped
        }
        LightRequest request = new LightRequest(color, flashMode != FLASH_NONE, onMs, offMs);
        handler.post(() -> {
            notification = request.rgb == 0 ? null : request;
            replan();
        });
    }

    private void start() {
        try {
            PowerManager pm = context.getSystemService(PowerManager.class);
            wake = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "HyperTweaks:notification-light");
            wake.setReferenceCounted(false);
            screenOn = pm.isInteractive();
            lastTest = LightPrefs.testRequestedAt();
            write(driver::reset);

            BroadcastReceiver receiver = new BroadcastReceiver() {
                @Override
                public void onReceive(Context c, Intent intent) {
                    onBroadcast(intent);
                }
            };
            IntentFilter screen = new IntentFilter(Intent.ACTION_SCREEN_ON);
            screen.addAction(Intent.ACTION_SCREEN_OFF);
            screen.addAction(Intent.ACTION_SHUTDOWN);
            context.registerReceiver(receiver, screen, null, handler);
            Intent sticky = context.registerReceiver(receiver, new IntentFilter(Intent.ACTION_BATTERY_CHANGED), null, handler);
            if (sticky != null) {
                onBroadcast(sticky);
            }

            dnd = readDnd();
            context.getContentResolver().registerContentObserver(Settings.Global.getUriFor("zen_mode"), false,
                new ContentObserver(handler) {
                    @Override
                    public void onChange(boolean selfChange) {
                        dnd = readDnd();
                        replan();
                    }
                });
            LightPrefs.listen(() -> handler.post(this::onPrefs));
            Log.i(TAG, "notification light: engine started");
            replan();
        } catch (Throwable t) {
            Log.w(TAG, "notification light: engine start failed: " + t);
        }
    }

    private boolean readDnd() {
        return Settings.Global.getInt(context.getContentResolver(), "zen_mode", 0) != 0;
    }

    private void onBroadcast(Intent intent) {
        String action = intent.getAction();
        if (Intent.ACTION_SCREEN_ON.equals(action)) {
            screenOn = true;
        } else if (Intent.ACTION_SCREEN_OFF.equals(action)) {
            screenOn = false;
        } else if (Intent.ACTION_SHUTDOWN.equals(action)) {
            shuttingDown = true;
            handler.removeCallbacksAndMessages(null);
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
        long requested = LightPrefs.testRequestedAt();
        if (requested != lastTest) {
            lastTest = requested;
            long age = System.currentTimeMillis() - requested;
            if (age >= 0 && age <= TEST_WINDOW_MS && LightPrefs.master()) {
                startTest();
                return;
            }
        }
        replan();
    }

    private void startTest() {
        handler.removeCallbacks(frameTick);
        handler.removeCallbacks(settle);
        testing = true;
        current = null;
        testStart = SystemClock.uptimeMillis();
        wake.acquire(Rainbow.DURATION_MS + 3000L);
        handler.post(testTick);
    }

    private int plansLogged;

    private void replan() {
        if (testing || shuttingDown) {
            return;
        }
        LightSettings settings = LightPrefs.read();
        Plan wanted = LightPlanner.plan(settings, notification, battery, screenOn, dnd);
        Plan plan = wanted;
        if (wanted.equals(budgetSpent)) {
            plan = wanted.settled();
        } else {
            budgetSpent = null;
        }
        apply(plan);
    }

    private void apply(Plan plan) {
        if (plan.equals(current)) {
            return;
        }
        handler.removeCallbacks(frameTick);
        handler.removeCallbacks(settle);
        current = plan;
        planSince = SystemClock.uptimeMillis();
        if (plansLogged < 60) {
            plansLogged++;
            Log.i(TAG, "notification light: plan " + plan.kind + " rgb=" + Integer.toHexString(plan.rgb));
        }
        animator.setPlan(plan, planSince);
        frameTick.run();
        if (plan.animated()) {
            wake.acquire(Plan.ANIMATION_BUDGET_MS + 30_000L);
            handler.postDelayed(settle, Plan.ANIMATION_BUDGET_MS);
        } else {
            wake.acquire(LedAnimator.FADE_MS + 1000L); // the fade must finish even with the screen off
        }
    }

    private void release() {
        if (wake.isHeld()) {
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
