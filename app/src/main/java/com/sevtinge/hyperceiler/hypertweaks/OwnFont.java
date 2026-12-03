package com.sevtinge.hyperceiler.hypertweaks;

import android.content.Context;
import android.content.res.AssetManager;
import android.graphics.Typeface;
import android.util.Log;

import java.lang.reflect.Field;
import java.util.HashMap;
import java.util.Map;

/**
 * HYPERTWEAKS: Google Sans Flex for HyperTweaks' own screens. The UI kit asks for the family names
 * {@code sans-serif} and {@code sans-serif-medium} (in its text styles); this points those two names, in this
 * process only, at the bundled font (weights 400 and 500), with the system family as fallback so other scripts
 * still render. Done once, before the first screen is inflated. If anything is unavailable the system font stays.
 */
public final class OwnFont {
    private static final String TAG = "HyperTweaksFont";
    private static final String ASSET = "fonts/GoogleSansFlex.ttf";
    private static boolean installed;

    private OwnFont() {
    }

    public static synchronized void install(Context context) {
        if (installed) return;
        installed = true;
        try {
            AssetManager assets = context.getAssets();
            Typeface regular = build(assets, 400);
            Typeface medium = build(assets, 500);
            if (regular == null || medium == null) return;
            Field field = Typeface.class.getDeclaredField("sSystemFontMap");
            field.setAccessible(true);
            @SuppressWarnings("unchecked")
            Map<String, Typeface> current = (Map<String, Typeface>) field.get(null);
            Map<String, Typeface> next = new HashMap<>(current);
            next.put("sans-serif", regular);
            next.put("sans-serif-medium", medium);
            field.set(null, next);
        } catch (Throwable t) {
            Log.w(TAG, "font not applied: " + t);
        }
    }

    private static Typeface build(AssetManager assets, int weight) {
        return new Typeface.Builder(assets, ASSET)
            .setFontVariationSettings("'wght' " + weight + ", 'wdth' 100, 'opsz' 18, 'ROND' 0")
            .setWeight(weight)
            .setFallback("sans-serif")
            .build();
    }
}
