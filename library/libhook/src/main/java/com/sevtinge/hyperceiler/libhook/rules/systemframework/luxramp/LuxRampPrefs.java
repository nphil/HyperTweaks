package com.sevtinge.hyperceiler.libhook.rules.systemframework.luxramp;

import android.content.Context;
import android.database.ContentObserver;
import android.database.Cursor;
import android.os.Handler;
import android.util.Log;

import com.sevtinge.hyperceiler.common.utils.prefs.PrefType;
import com.sevtinge.hyperceiler.common.utils.prefs.PrefsChangeObserver.PrefToUri;
import com.sevtinge.hyperceiler.features.luxramp.DimMap;
import com.sevtinge.hyperceiler.features.luxramp.LuxCurve;

/** LuxRamp's settings, read inside system_server. Hooks only ever read the immutable snapshot; the provider is queried on the engine thread. */
final class LuxRampPrefs {
    static final String MASTER = "system_luxramp";
    /** Gamma preference in thousandths, -1000..1000 (0 = stock). */
    static final String OFFSET = "system_luxramp_offset";
    /** Dimmest light in hundredths of a nit, 5..200 (200 = stock 2 nits). */
    static final String FLOOR = "system_luxramp_floor";
    /** Brighter-sunlight on/off is the curve itself; this key switches the ambient colour mode. */
    static final String TONE = "system_luxramp_tone";
    static final String TONE_STRENGTH = "system_luxramp_tone_strength";

    private static final String TAG = "HyperTweaks";
    private static final String PREFIX = "prefs_key_";

    /** An immutable set of settings. */
    static final class Config {
        static final Config OFF = new Config(false, 0f, DimMap.STOCK_FLOOR_NITS, false, 50);
        final boolean on;
        final float offset;
        final float floorNits;
        final boolean tone;
        final int toneStrength;

        Config(boolean on, float offset, float floorNits, boolean tone, int toneStrength) {
            this.on = on;
            this.offset = LuxCurve.clampOffset(offset);
            this.floorNits = DimMap.clampFloor(floorNits);
            this.tone = tone;
            this.toneStrength = Math.max(0, Math.min(100, toneStrength));
        }

        /** Whether the curve hook has nothing to change (stock exactly). */
        boolean curveNeutral() {
            return offset == 0f && floorNits >= DimMap.STOCK_FLOOR_NITS;
        }
    }

    private static volatile Config config = Config.OFF;
    private static ContentObserver observer;

    private LuxRampPrefs() {
    }

    static Config get() {
        return config;
    }

    /** Reads the first value now and again on every change in the app. */
    static synchronized void listen(Context context, Handler handler, Runnable changed) {
        Runnable reread = () -> {
            reload(context);
            changed.run();
        };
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

    private static void reload(Context context) {
        Config c = config;
        boolean on = bool(context, MASTER, c.on);
        float offset = integer(context, OFFSET, Math.round(c.offset * 1000f)) / 1000f;
        float floor = integer(context, FLOOR, Math.round(c.floorNits * 100f)) / 100f;
        boolean tone = bool(context, TONE, c.tone);
        int strength = integer(context, TONE_STRENGTH, c.toneStrength);
        config = new Config(on, offset, floor, tone, strength);
    }

    private static boolean bool(Context context, String key, boolean def) {
        return integer(context, key, def ? 1 : 0) != 0;
    }

    private static int integer(Context context, String key, int def) {
        try (Cursor c = context.getContentResolver().query(PrefToUri.anyPrefToUri(PrefType.Integer, PREFIX + key), null, null, null, null)) {
            if (c != null && c.moveToFirst()) {
                return c.getInt(0);
            }
        } catch (Throwable t) {
            Log.w(TAG, "luxramp: cannot read " + key + ": " + t);
        }
        try (Cursor c = context.getContentResolver().query(PrefToUri.anyPrefToUri(PrefType.Boolean, PREFIX + key), null, null, null, null)) {
            if (c != null && c.moveToFirst()) {
                return c.getInt(0);
            }
        } catch (Throwable t) {
            Log.w(TAG, "luxramp: cannot read " + key + ": " + t);
        }
        return def;
    }
}
