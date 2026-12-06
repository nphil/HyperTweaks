package com.sevtinge.hyperceiler.libhook.rules.systemframework.lights;

import android.content.SharedPreferences;

import com.sevtinge.hyperceiler.common.utils.PrefsBridge;
import com.sevtinge.hyperceiler.features.notiflight.LedEffect;
import com.sevtinge.hyperceiler.features.notiflight.LightRules;
import com.sevtinge.hyperceiler.features.notiflight.LightSettings;

/** The Notification light page's settings, read live inside system_server. */
final class LightPrefs {
    static final String NL_MASTER = "system_notification_light";
    static final String NL_WHEN = "system_notification_light_when";
    static final String NL_IGNORE_DND = "system_notification_light_ignore_dnd";
    static final String NL_CHARGING = "system_notification_light_charging";
    static final String NL_FULL = "system_notification_light_full";
    static final String NL_LOW = "system_notification_light_low";
    static final String NL_LOW_LEVEL = "system_notification_light_low_level";
    static final String NL_FX_CHARGING = "system_notification_light_fx_charging";
    static final String NL_FX_FULL = "system_notification_light_fx_full";
    static final String NL_FX_LOW = "system_notification_light_fx_low";
    static final String NL_RULES = "system_notification_light_rules";
    static final String NL_BRIGHTNESS = "system_notification_light_brightness";
    static final String NL_NIGHT = "system_notification_light_night";
    static final String NL_NIGHT_START = "system_notification_light_night_start";
    static final String NL_NIGHT_END = "system_notification_light_night_end";
    static final String NL_NIGHT_PERCENT = "system_notification_light_night_percent";
    static final String NL_AMBIENT = "system_notification_light_ambient";
    /** "&lt;wall clock ms&gt;|&lt;effect&gt;": shows that effect for a moment; an empty effect stops it. */
    static final String NL_PREVIEW = "system_notification_light_preview";

    private static SharedPreferences.OnSharedPreferenceChangeListener listener;
    private static String lastRulesText;
    private static LightRules lastRules = LightRules.empty();

    private LightPrefs() {
    }

    static boolean master() {
        return PrefsBridge.getBoolean(NL_MASTER, false);
    }

    static boolean showWhileScreenOn() {
        return "always".equals(PrefsBridge.getString(NL_WHEN, "screen_off"));
    }

    static synchronized LightRules rules() {
        String stored = PrefsBridge.getString(NL_RULES, "");
        if (!stored.equals(lastRulesText)) {
            lastRulesText = stored;
            lastRules = LightRules.parse(stored);
        }
        return lastRules;
    }

    static LightSettings read() {
        return new LightSettings(
            master(),
            showWhileScreenOn(),
            PrefsBridge.getBoolean(NL_IGNORE_DND, false),
            PrefsBridge.getBoolean(NL_CHARGING, false),
            PrefsBridge.getBoolean(NL_FULL, false),
            PrefsBridge.getBoolean(NL_LOW, false),
            LedEffect.parse(PrefsBridge.getString(NL_FX_CHARGING, ""), LightSettings.defaultCharging()),
            LedEffect.parse(PrefsBridge.getString(NL_FX_FULL, ""), LightSettings.defaultFull()),
            LedEffect.parse(PrefsBridge.getString(NL_FX_LOW, ""), LightSettings.defaultLow()),
            PrefsBridge.getInt(NL_LOW_LEVEL, LightSettings.DEFAULT_LOW_LEVEL),
            rules(),
            PrefsBridge.getInt(NL_BRIGHTNESS, 100),
            PrefsBridge.getBoolean(NL_NIGHT, false),
            PrefsBridge.getInt(NL_NIGHT_START, LightSettings.DEFAULT_NIGHT_START),
            PrefsBridge.getInt(NL_NIGHT_END, LightSettings.DEFAULT_NIGHT_END),
            PrefsBridge.getInt(NL_NIGHT_PERCENT, LightSettings.DEFAULT_NIGHT_PERCENT),
            PrefsBridge.getBoolean(NL_AMBIENT, false));
    }

    /** The preview request as stored; null when there is none. */
    static String preview() {
        String v = PrefsBridge.getString(NL_PREVIEW, "");
        return v.isEmpty() ? null : v;
    }

    /** Calls {@code onChange} (on the preferences' thread) whenever any setting changes. */
    static synchronized void listen(Runnable onChange) {
        listener = (prefs, key) -> onChange.run();
        PrefsBridge.getSharedPreferences().registerOnSharedPreferenceChangeListener(listener);
    }
}
