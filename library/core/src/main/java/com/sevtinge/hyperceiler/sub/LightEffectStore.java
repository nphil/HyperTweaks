package com.sevtinge.hyperceiler.sub;

import android.content.Context;
import android.content.pm.PackageManager;

import com.sevtinge.hyperceiler.common.utils.PrefsBridge;
import com.sevtinge.hyperceiler.core.R;
import com.sevtinge.hyperceiler.features.notiflight.LedEffect;
import com.sevtinge.hyperceiler.features.notiflight.LightRules;
import com.sevtinge.hyperceiler.features.notiflight.LightSettings;

import java.util.Locale;

/**
 * Reads and writes the effects the Notification light pages edit. A "target" says which effect:
 * {@code D} (all notifications), {@code A|package}, {@code C|package|contact}, {@code G|package|group}
 * or one of the battery states {@code charging}, {@code full}, {@code low}.
 */
public final class LightEffectStore {
    public static final String RULES = "system_notification_light_rules";
    public static final String PRESETS = "system_notification_light_presets";
    public static final String PREVIEW = "system_notification_light_preview";
    public static final String CHARGING = "charging";
    public static final String FULL = "full";
    public static final String LOW = "low";

    private LightEffectStore() {
    }

    public static boolean isBattery(String target) {
        return CHARGING.equals(target) || FULL.equals(target) || LOW.equals(target);
    }

    private static String batteryKey(String target) {
        return "system_notification_light_fx_" + target;
    }

    private static LedEffect batteryDefault(String target) {
        return CHARGING.equals(target) ? LightSettings.defaultCharging()
            : FULL.equals(target) ? LightSettings.defaultFull() : LightSettings.defaultLow();
    }

    public static LightRules rules() {
        return LightRules.parse(PrefsBridge.getString(RULES, ""));
    }

    /** The effect saved for {@code target}; null when a rule target has none (it then follows the next one). */
    public static LedEffect load(String target) {
        if (isBattery(target)) {
            return LedEffect.parse(PrefsBridge.getString(batteryKey(target), ""), batteryDefault(target));
        }
        return rules().get(target);
    }

    public static void save(String target, LedEffect effect) {
        if (isBattery(target)) {
            PrefsBridge.putString(batteryKey(target), effect.serialize());
        } else {
            PrefsBridge.putString(RULES, rules().with(target, effect).serialize());
        }
    }

    /** Back to the standard: a battery state's default, or no rule at all. */
    public static void clear(String target) {
        if (isBattery(target)) {
            PrefsBridge.putString(batteryKey(target), batteryDefault(target).serialize());
        } else {
            PrefsBridge.putString(RULES, rules().without(target).serialize());
        }
    }

    /** Shows {@code effect} on the LED for a moment (about ten seconds, or as long as a finite effect lasts). */
    public static void preview(LedEffect effect) {
        PrefsBridge.putString(PREVIEW, System.currentTimeMillis() + "|" + effect.serialize());
    }

    public static void stopPreview() {
        PrefsBridge.putString(PREVIEW, System.currentTimeMillis() + "|");
    }

    /** A short plain description for a row's summary. */
    public static String describe(Context context, LedEffect fx) {
        if (fx == null) {
            return context.getString(R.string.nl_fx_not_set);
        }
        String[] names = context.getResources().getStringArray(R.array.nl_type_names);
        StringBuilder sb = new StringBuilder(names[fx.type.ordinal()]);
        if (fx.type == LedEffect.Type.NONE || fx.type == LedEffect.Type.APP) {
            return sb.toString();
        }
        if (fx.type == LedEffect.Type.BLINK) {
            sb.append(" · ").append(seconds(fx.onMs)).append(" / ").append(seconds(fx.offMs));
        } else if (fx.animated()) {
            sb.append(" · ").append(seconds(fx.periodMs));
        }
        if (fx.type != LedEffect.Type.RAINBOW) {
            if (fx.source == LedEffect.Source.PALETTE) {
                sb.append(" · ").append(context.getString(R.string.nl_source_palette_short));
            } else if (fx.source == LedEffect.Source.FIXED) {
                for (int i = 0; i < (fx.type == LedEffect.Type.CROSSFADE ? fx.colorCount() : 1); i++) {
                    sb.append(i == 0 ? " · #" : " #").append(String.format(Locale.ROOT, "%06X", fx.color(i)));
                }
            }
        }
        return sb.toString();
    }

    private static String seconds(int ms) {
        return ms % 1000 == 0 ? (ms / 1000) + " s" : String.format(Locale.ROOT, "%.1f s", ms / 1000f);
    }

    public static String appLabel(PackageManager pm, String pkg) {
        try {
            return pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString();
        } catch (PackageManager.NameNotFoundException e) {
            return pkg;
        }
    }
}
