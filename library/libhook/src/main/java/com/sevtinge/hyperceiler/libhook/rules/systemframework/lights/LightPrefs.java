package com.sevtinge.hyperceiler.libhook.rules.systemframework.lights;

import android.content.SharedPreferences;

import com.sevtinge.hyperceiler.common.utils.PrefsBridge;
import com.sevtinge.hyperceiler.features.notiflight.AppColors;
import com.sevtinge.hyperceiler.features.notiflight.LightSettings;

/** The Notification light page's settings, read live inside system_server. */
final class LightPrefs {
    static final String NL_MASTER = "system_notification_light";
    static final String NL_WHEN = "system_notification_light_when";
    static final String NL_IGNORE_DND = "system_notification_light_ignore_dnd";
    static final String NL_EFFECT = "system_notification_light_effect";
    static final String NL_CHARGING = "system_notification_light_charging";
    static final String NL_FULL = "system_notification_light_full";
    static final String NL_LOW = "system_notification_light_low";
    static final String NL_APPS = "system_notification_light_apps";
    static final String NL_TEST = "system_notification_light_test";

    private static SharedPreferences.OnSharedPreferenceChangeListener listener;
    private static String lastApps;
    private static AppColors lastColors = AppColors.empty();

    private LightPrefs() {
    }

    static boolean master() {
        return PrefsBridge.getBoolean(NL_MASTER, false);
    }

    static boolean showWhileScreenOn() {
        return "always".equals(PrefsBridge.getString(NL_WHEN, "screen_off"));
    }

    static synchronized AppColors apps() {
        String stored = PrefsBridge.getString(NL_APPS, "");
        if (!stored.equals(lastApps)) {
            lastApps = stored;
            lastColors = AppColors.parse(stored);
        }
        return lastColors;
    }

    static LightSettings read() {
        return new LightSettings(
            master(),
            showWhileScreenOn(),
            PrefsBridge.getBoolean(NL_IGNORE_DND, false),
            LightSettings.Effect.parse(PrefsBridge.getString(NL_EFFECT, "app")),
            PrefsBridge.getBoolean(NL_CHARGING, false),
            PrefsBridge.getBoolean(NL_FULL, false),
            PrefsBridge.getBoolean(NL_LOW, false),
            apps());
    }

    /** Wall-clock time of the last press of the test button (0 = never). */
    static long testRequestedAt() {
        return PrefsBridge.getLong(NL_TEST, 0L);
    }

    /** Calls {@code onChange} (on the preferences' thread) whenever any setting changes. */
    static synchronized void listen(Runnable onChange) {
        listener = (prefs, key) -> onChange.run();
        PrefsBridge.getSharedPreferences().registerOnSharedPreferenceChangeListener(listener);
    }
}
