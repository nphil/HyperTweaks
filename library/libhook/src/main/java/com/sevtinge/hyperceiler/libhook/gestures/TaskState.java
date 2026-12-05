/* SPDX-License-Identifier: AGPL-3.0-or-later */
package com.sevtinge.hyperceiler.libhook.gestures;

import android.app.ActivityManager;
import android.app.Application;
import android.app.TaskStackListener;
import android.content.ComponentName;
import android.content.Context;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.PowerManager;
import android.os.SystemClock;
import android.util.Log;

import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Supplier;

/**
 * What is in front and which launcher is the default home, kept up to date off the main thread. MiuiHome's touch path used to
 * ask the system for both on every finger-down; a system service that stalled then froze all touch input. Now the touch path
 * only reads the last answer, and a background thread asks: when the system says the task stack changed (where it lets this
 * process listen), after a gesture, and on a slow timer as a safety net. When it cannot listen, the timer is quick.
 */
final class TaskState {
    /** The front task: its top activity (never null here) and its base activity (may be null). */
    record Top(ComponentName top, ComponentName base) {
    }

    interface HomeLookup {
        ComponentName find() throws Throwable;
    }

    private static final long POLL_MS = 500;      // without a listener
    private static final long SAFETY_MS = 3000;   // with one
    private static final long IDLE_MS = 5000;     // screen off
    private static final long FRESH_MS = 2000;    // without a listener, an older answer is not trusted
    private static final long HOME_MAX_AGE_MS = 10_000;

    private static HomeLookup lookup;
    private static Supplier<Application> applications;
    private static volatile Application app;
    private static volatile Handler bg;
    private static volatile boolean started;
    private static volatile boolean listening;
    private static volatile Top top;
    private static volatile long topAt;
    private static volatile ComponentName home;
    private static volatile boolean homeDirty = true;
    private static long homeAt; // background thread only
    private static final AtomicBoolean queued = new AtomicBoolean();

    private TaskState() {
    }

    /** Says how to find the home and the application. Nothing runs until the first answer is wanted and the application exists. */
    static void arm(HomeLookup homeLookup, Supplier<Application> application) {
        lookup = homeLookup;
        applications = application;
    }

    /** Never blocks: starts the background reader once the application exists. */
    private static void ensureStarted() {
        if (started) return;
        Supplier<Application> source = applications;
        Application a = source == null ? null : source.get();
        if (a == null) return;
        synchronized (TaskState.class) {
            if (started) return;
            started = true;
        }
        app = a;
        HandlerThread t = new HandlerThread("HyperTweaksGesturesTasks", android.os.Process.THREAD_PRIORITY_BACKGROUND);
        t.start();
        Handler h = new Handler(t.getLooper());
        bg = h;
        h.post(new Runnable() {
            @Override
            public void run() {
                listen();
                read();
                h.postDelayed(this, delay());
            }
        });
    }

    /** The front task as last read, or null when unknown, empty or too old to trust. Safe on any thread, never waits. */
    static Top top() {
        ensureStarted();
        Top t = top;
        if (t == null) return null;
        return listening || SystemClock.uptimeMillis() - topAt < FRESH_MS ? t : null;
    }

    /** The default home as last looked up, or null when not known (yet). Safe on any thread, never waits. */
    static ComponentName home() {
        ensureStarted();
        return home;
    }

    /** Read the front task again, soon, off the calling thread. */
    static void refresh() {
        ensureStarted();
        Handler h = bg;
        if (h != null && queued.compareAndSet(false, true)) {
            h.post(() -> {
                queued.set(false);
                read();
            });
        }
    }

    /** Look the home up again, soon, off the calling thread. */
    static void invalidateHome() {
        refreshHome(null);
    }

    /** Looks the home up again off the calling thread, then runs {@code then} there (it may be null). */
    static void refreshHome(Runnable then) {
        ensureStarted();
        homeDirty = true;
        Handler h = bg;
        if (h == null) return;
        h.post(() -> {
            read();
            if (then != null) {
                try {
                    then.run();
                } catch (Throwable t) {
                    Log.w("HyperTweaks.Gestures", "after looking up the home", t);
                }
            }
        });
    }

    private static long delay() {
        try {
            PowerManager pm = (PowerManager) app.getSystemService(Context.POWER_SERVICE);
            if (!pm.isInteractive()) return IDLE_MS;
        } catch (Throwable ignored) {
            // treated as on
        }
        return listening ? SAFETY_MS : POLL_MS;
    }

    /** Background thread: one read of the front task, and of the home when it is stale or was asked for. */
    @SuppressWarnings("deprecation")
    private static void read() {
        try {
            ActivityManager am = (ActivityManager) app.getSystemService(Context.ACTIVITY_SERVICE);
            List<ActivityManager.RunningTaskInfo> t = am.getRunningTasks(1);
            ComponentName at = t == null || t.isEmpty() ? null : t.get(0).topActivity;
            top = at == null ? null : new Top(at, t.get(0).baseActivity);
            topAt = SystemClock.uptimeMillis();
        } catch (Throwable ignored) {
            // the old answer stays and grows stale
        }
        long now = SystemClock.uptimeMillis();
        if (homeDirty || now - homeAt > HOME_MAX_AGE_MS) {
            homeDirty = false; // before asking, so a change meanwhile asks again
            try {
                home = lookup.find();
            } catch (Throwable t) {
                home = null; // unknown
            }
            homeAt = now;
        }
    }

    /** Asks the system to say when the task stack changes. Where it refuses, the quick timer does the job. */
    private static void listen() {
        try {
            Object service = Class.forName("android.app.ActivityTaskManager").getMethod("getService").invoke(null);
            Class<?> listenerType = Class.forName("android.app.ITaskStackListener");
            Class.forName("android.app.IActivityTaskManager").getMethod("registerTaskStackListener", listenerType)
                    .invoke(service, new Listener());
            listening = true;
        } catch (Throwable t) {
            Log.i("HyperTweaks.Gestures", "no task change callbacks here; the front task is read twice a second instead");
        }
    }

    /** Told by the system that something about the tasks changed. Only asks for a new read. */
    private static final class Listener extends TaskStackListener {
        @Override
        public void onTaskStackChanged() {
            refresh();
        }
    }
}
