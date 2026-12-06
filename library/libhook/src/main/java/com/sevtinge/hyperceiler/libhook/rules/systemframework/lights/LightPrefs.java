package com.sevtinge.hyperceiler.libhook.rules.systemframework.lights;

import android.content.Context;
import android.database.ContentObserver;
import android.database.Cursor;
import android.os.Handler;
import android.util.Log;

import com.sevtinge.hyperceiler.common.utils.PrefsBridge;
import com.sevtinge.hyperceiler.common.utils.prefs.PrefType;
import com.sevtinge.hyperceiler.common.utils.prefs.PrefsChangeObserver.PrefToUri;
import com.sevtinge.hyperceiler.features.notiflight.LedEffect;
import com.sevtinge.hyperceiler.features.notiflight.LightRules;
import com.sevtinge.hyperceiler.features.notiflight.LightSettings;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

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

    private static final String TAG = "HyperTweaks";
    private static final String PREFIX = "prefs_key_";
    /** The setting was never written in the app: use the default. */
    private static final Object ABSENT = new Object();

    private static final String[] BOOLEANS = {NL_MASTER, NL_IGNORE_DND, NL_CHARGING, NL_FULL, NL_LOW, NL_NIGHT, NL_AMBIENT};
    private static final String[] INTS = {NL_LOW_LEVEL, NL_BRIGHTNESS, NL_NIGHT_START, NL_NIGHT_END, NL_NIGHT_PERCENT};
    private static final String[] STRINGS = {NL_WHEN, NL_FX_CHARGING, NL_FX_FULL, NL_FX_LOW, NL_RULES, NL_PREVIEW};

    /**
     * What the app's preference provider last said. The hook's own preference snapshot is taken when the process
     * starts and does not follow changes inside system_server, so every value is read from here first.
     */
    private static volatile Map<String, Object> live = Collections.emptyMap();
    private static ContentObserver observer;
    private static Runnable changed;
    private static String lastRulesText;
    private static LightRules lastRules = LightRules.empty();

    private LightPrefs() {
    }

    static boolean master() {
        return getBoolean(NL_MASTER, false);
    }

    static boolean ignoreDnd() {
        return getBoolean(NL_IGNORE_DND, false);
    }

    static boolean showWhileScreenOn() {
        return "always".equals(getString(NL_WHEN, "screen_off"));
    }

    static synchronized LightRules rules() {
        String stored = getString(NL_RULES, "");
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
            getBoolean(NL_IGNORE_DND, false),
            getBoolean(NL_CHARGING, false),
            getBoolean(NL_FULL, false),
            getBoolean(NL_LOW, false),
            LedEffect.parse(getString(NL_FX_CHARGING, ""), LightSettings.defaultCharging()),
            LedEffect.parse(getString(NL_FX_FULL, ""), LightSettings.defaultFull()),
            LedEffect.parse(getString(NL_FX_LOW, ""), LightSettings.defaultLow()),
            getInt(NL_LOW_LEVEL, LightSettings.DEFAULT_LOW_LEVEL),
            rules(),
            getInt(NL_BRIGHTNESS, 100),
            getBoolean(NL_NIGHT, false),
            getInt(NL_NIGHT_START, LightSettings.DEFAULT_NIGHT_START),
            getInt(NL_NIGHT_END, LightSettings.DEFAULT_NIGHT_END),
            getInt(NL_NIGHT_PERCENT, LightSettings.DEFAULT_NIGHT_PERCENT),
            getBoolean(NL_AMBIENT, false));
    }

    /** The preview request as stored; null when there is none. */
    static String preview() {
        String v = getString(NL_PREVIEW, "");
        return v.isEmpty() ? null : v;
    }

    private static boolean getBoolean(String key, boolean def) {
        Object v = live.get(key);
        if (v instanceof Boolean) {
            return (Boolean) v;
        }
        return v == ABSENT ? def : PrefsBridge.getBoolean(key, def);
    }

    private static String getString(String key, String def) {
        Object v = live.get(key);
        if (v instanceof String) {
            return (String) v;
        }
        return v == ABSENT ? def : PrefsBridge.getString(key, def);
    }

    private static int getInt(String key, int def) {
        Object v = live.get(key);
        if (v instanceof Integer) {
            return (Integer) v;
        }
        return v == ABSENT ? def : PrefsBridge.getInt(key, def);
    }

    /** Asks the app's preference provider for every setting of the page. Slow (may start the app): never on a hook thread. */
    static void reload(Context context) {
        Map<String, Object> next = new HashMap<>();
        for (String key : BOOLEANS) {
            Object v = query(context, PrefType.Boolean, key);
            if (v != null) {
                next.put(key, v == ABSENT ? ABSENT : (Object) Boolean.valueOf(((Number) v).intValue() != 0));
            }
        }
        for (String key : INTS) {
            Object v = query(context, PrefType.Integer, key);
            if (v != null) {
                next.put(key, v == ABSENT ? ABSENT : (Object) Integer.valueOf(((Number) v).intValue()));
            }
        }
        for (String key : STRINGS) {
            Object v = query(context, PrefType.String, key);
            if (v != null) {
                next.put(key, v == ABSENT ? ABSENT : (Object) String.valueOf(v));
            }
        }
        // a key the provider could not answer keeps what it had (or the snapshot value)
        Map<String, Object> merged = new HashMap<>(live);
        merged.putAll(next);
        live = merged;
    }

    /** The value, ABSENT when never written, null when the provider could not answer. */
    private static Object query(Context context, PrefType type, String key) {
        try (Cursor c = context.getContentResolver().query(PrefToUri.anyPrefToUri(type, PREFIX + key), null, null, null, null)) {
            if (c == null) {
                return null;
            }
            if (!c.moveToFirst()) {
                return ABSENT;
            }
            return type == PrefType.String ? c.getString(0) : (Object) c.getInt(0);
        } catch (Throwable t) {
            Log.w(TAG, "notification light: cannot read " + key + " from the app: " + t);
            return null;
        }
    }

    /**
     * Calls {@code onChange} (on the engine's thread) whenever any setting changes: the app announces every write, and the
     * values are read again from its provider first. The first read happens at once, so a stale boot snapshot is corrected.
     */
    static synchronized void listen(Context context, Handler handler, Runnable onChange) {
        Runnable reread = () -> {
            reload(context);
            onChange.run();
        };
        changed = reread;
        observer = new ContentObserver(handler) {
            @Override
            public void onChange(boolean selfChange) {
                handler.removeCallbacks(reread);
                handler.postDelayed(reread, 60);
            }
        };
        context.getContentResolver().registerContentObserver(PrefToUri.anyPrefToUri(), true, observer);
        handler.post(reread);
    }

    /** Undoes {@link #listen} (a failed engine start, before it is tried again): no observer and no pending read stay behind. */
    static synchronized void stopListening(Context context, Handler handler) {
        if (changed != null) {
            handler.removeCallbacks(changed);
            changed = null;
        }
        if (observer != null) {
            try {
                context.getContentResolver().unregisterContentObserver(observer);
            } catch (Throwable t) {
                Log.w(TAG, "notification light: cannot unregister the settings observer: " + t);
            }
            observer = null;
        }
    }
}
