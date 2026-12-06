package com.sevtinge.hyperceiler.libhook.rules.systemframework.lights;

import android.content.Context;
import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;

import com.sevtinge.hyperceiler.features.notiflight.DominantColor;
import com.sevtinge.hyperceiler.features.notiflight.LedColor;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/** Icon and system colours for the light, worked out off the notification thread and remembered. */
final class IconColors {
    private static final int SIZE = 32;
    private static final long FIRST_LOOK_WAIT_MS = 60;
    private static final int FALLBACK_ACCENT = 0x3F7FFF;

    private static final ConcurrentHashMap<String, Integer> CACHE = new ConcurrentHashMap<>();
    private static final ExecutorService POOL = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "HyperTweaks-iconcolor");
        t.setDaemon(true);
        return t;
    });
    private static volatile int systemDefault;
    private static volatile boolean systemDefaultKnown;

    private IconColors() {
    }

    /**
     * The icon's dominant colour, 0 when it has none or is not known yet. The first look waits a
     * moment at most; a slower answer is kept for the app's next notification.
     */
    static int dominant(Context context, String pkg) {
        Integer cached = CACHE.get(pkg);
        if (cached != null) {
            return cached;
        }
        Future<Integer> job = POOL.submit(() -> {
            Integer known = CACHE.get(pkg);
            if (known != null) {
                return known;
            }
            int c = compute(context, pkg);
            CACHE.put(pkg, c);
            return c;
        });
        try {
            return job.get(FIRST_LOOK_WAIT_MS, TimeUnit.MILLISECONDS);
        } catch (TimeoutException e) {
            return 0;
        } catch (Exception e) {
            CACHE.put(pkg, 0);
            return 0;
        }
    }

    private static int compute(Context context, String pkg) {
        try {
            Drawable icon = context.getPackageManager().getApplicationIcon(pkg);
            Bitmap bitmap = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888);
            try {
                icon.setBounds(0, 0, SIZE, SIZE);
                icon.draw(new Canvas(bitmap));
                int[] pixels = new int[SIZE * SIZE];
                bitmap.getPixels(pixels, 0, SIZE, 0, 0, SIZE, SIZE);
                return DominantColor.of(pixels);
            } finally {
                bitmap.recycle();
            }
        } catch (Throwable t) {
            return 0;
        }
    }

    /** The system accent (the palette), at full strength for the LED. */
    static int accent(Context context) {
        try {
            return LedColor.vivid(context.getResources().getColor(android.R.color.system_accent1_500, null));
        } catch (Throwable t) {
            return FALLBACK_ACCENT;
        }
    }

    /** The live system palette (accent 1, 2 and 3), each at full strength for the LED. */
    static int[] palette(Context context) {
        try {
            android.content.res.Resources r = context.getResources();
            return new int[]{
                LedColor.vivid(r.getColor(android.R.color.system_accent1_500, null)),
                LedColor.vivid(r.getColor(android.R.color.system_accent2_500, null)),
                LedColor.vivid(r.getColor(android.R.color.system_accent3_500, null))};
        } catch (Throwable t) {
            return new int[]{FALLBACK_ACCENT};
        }
    }

    /** The colour Android gives a notification that did not choose one (blue). */
    static int systemDefault() {
        if (!systemDefaultKnown) {
            int c = 0xFF0000FF;
            try {
                Resources r = Resources.getSystem();
                int id = r.getIdentifier("config_defaultNotificationColor", "color", "android");
                if (id != 0) {
                    c = r.getColor(id, null);
                }
            } catch (Throwable ignored) {
                // blue is Android's own default
            }
            systemDefault = c;
            systemDefaultKnown = true;
        }
        return systemDefault;
    }
}
