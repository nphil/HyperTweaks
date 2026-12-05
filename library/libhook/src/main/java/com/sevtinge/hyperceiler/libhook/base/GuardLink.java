/* SPDX-License-Identifier: AGPL-3.0-or-later */
package com.sevtinge.hyperceiler.libhook.base;

import android.content.Context;
import android.net.Uri;
import android.os.Bundle;
import android.util.Log;

import com.sevtinge.hyperceiler.common.utils.PrefsBridge;
import com.sevtinge.hyperceiler.features.GuardChannel;

import java.nio.file.Path;

/**
 * The hooked side of the non-root guard channel (see {@link GuardChannel}). Nothing here throws, and nothing runs on a main thread.
 */
public final class GuardLink {
    private static final String TAG = "HyperTweaks.GuardLink";
    private static final Uri PROVIDER = Uri.parse("content://net.nateshome.hypertweaks.provider.sharedprefs");
    private static final int TRIES = 6;
    private static final long RETRY_MS = 10_000;

    private GuardLink() {
    }

    /** The time of the user's last re-arm for a guard (0 when never), read from the module's remote preferences. */
    public static long requested(String guard) {
        try {
            return PrefsBridge.getLong(GuardChannel.rearmKey(guard), 0L);
        } catch (Throwable t) {
            return 0L;
        }
    }

    /**
     * Clears this process's markers when the user re-armed since the last time it looked. Called at the start of the process, before the
     * guard reads its markers. Returns whether it cleared.
     */
    public static boolean applyRearm(String guard, Path dir, GuardChannel.Clear clear) {
        try {
            return GuardChannel.consumeRearm(dir, guard, requested(guard), clear);
        } catch (Throwable t) {
            Log.w(TAG, "re-arm not applied for " + guard + ": " + t);
            return false;
        }
    }

    /**
     * Tells the app that a guard tripped for {@code pkg}, from a background thread. The app process may need a moment (or, in a hooked
     * process, the application object does), so it tries a few times and then gives up quietly: the guard itself has already acted.
     */
    public static void reportTripped(String guard, String pkg, String reason) {
        try {
            Thread t = new Thread(() -> {
                for (int i = 0; i < TRIES; i++) {
                    if (send(guard, pkg, reason)) return;
                    try {
                        Thread.sleep(RETRY_MS);
                    } catch (InterruptedException stop) {
                        return;
                    }
                }
                Log.w(TAG, "app did not take the " + guard + " trip report for " + pkg);
            }, "HyperTweaksGuardReport");
            t.setDaemon(true);
            t.start();
        } catch (Throwable t) {
            Log.w(TAG, "trip report not started: " + t);
        }
    }

    private static boolean send(String guard, String pkg, String reason) {
        try {
            Context context = context();
            if (context == null) return false;
            Bundle extras = new Bundle();
            extras.putString(GuardChannel.EXTRA_GUARD, guard);
            extras.putString(GuardChannel.EXTRA_PKG, pkg);
            extras.putString(GuardChannel.EXTRA_REASON, reason);
            Bundle answer = context.getContentResolver().call(PROVIDER, GuardChannel.METHOD_REPORT, null, extras);
            return answer != null && Boolean.TRUE.equals(answer.get("ok"));
        } catch (Throwable t) {
            return false;
        }
    }

    /** The process's application, or system_server's system context (it has no application). */
    private static Context context() throws Throwable {
        Class<?> at = Class.forName("android.app.ActivityThread");
        Object app = at.getMethod("currentApplication").invoke(null);
        if (app instanceof Context c) return c;
        Object thread = at.getMethod("currentActivityThread").invoke(null);
        return thread == null ? null : (Context) at.getMethod("getSystemContext").invoke(thread);
    }
}
