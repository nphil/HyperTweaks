/* SPDX-License-Identifier: AGPL-3.0-or-later */
package com.sevtinge.hyperceiler.libhook.provider;

import android.content.Context;
import android.content.SharedPreferences;

import com.sevtinge.hyperceiler.common.utils.PrefsBridge;
import com.sevtinge.hyperceiler.features.GuardChannel;

import java.util.Map;

/**
 * The app's copy of what the crash guards report (see {@link GuardChannel}): kept in the app's own preferences, so the app reads it
 * without root. Trips arrive through {@link SharedPrefsProvider}; a re-arm clears them and asks every guarded process to clear its own
 * markers through the module's remote preferences.
 */
public final class GuardStore {
    private static final String FILE = "hypertweaks_guard_state";

    private GuardStore() {
    }

    private static SharedPreferences prefs(Context context) {
        return PrefsBridge.getProtectedContext(context).getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }

    public static void record(Context context, String guard, String pkg, String reason) {
        prefs(context).edit().putString(GuardChannel.stateKey(guard, pkg), GuardChannel.storedReason(reason)).apply();
    }

    public static boolean isTripped(Context context, String guard) {
        Map<String, ?> all = prefs(context).getAll();
        return GuardChannel.isTripped(all, guard);
    }

    /** Forgets the stored trips and asks the processes to re-arm. The state is cleared first so the app never shows a trip it has handled. */
    public static void rearm(Context context, String guard) {
        SharedPreferences p = prefs(context);
        SharedPreferences.Editor e = p.edit();
        for (String k : GuardChannel.storedKeys(p.getAll(), guard)) e.remove(k);
        e.commit();
        PrefsBridge.putLong(GuardChannel.rearmKey(guard), System.currentTimeMillis());
    }
}
