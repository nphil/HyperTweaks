package com.sevtinge.hyperceiler.sub;

import android.content.Context;
import android.util.TypedValue;

/** Theme colours for the custom views, taken from the app's current theme so light and dark follow it. */
final class Colors {
    private Colors() {
    }

    static int accent(Context c) {
        return attr(c, android.R.attr.colorAccent, 0xFF3482FF);
    }

    static int primary(Context c) {
        return attr(c, android.R.attr.textColorPrimary, 0xFF202020);
    }

    static int secondary(Context c) {
        return attr(c, android.R.attr.textColorSecondary, 0xFF808080);
    }

    private static int attr(Context c, int attr, int fallback) {
        TypedValue v = new TypedValue();
        if (c.getTheme().resolveAttribute(attr, v, true)) {
            if (v.type >= TypedValue.TYPE_FIRST_COLOR_INT && v.type <= TypedValue.TYPE_LAST_COLOR_INT) {
                return v.data;
            }
            try {
                return c.getColor(v.resourceId);
            } catch (Throwable ignored) {
                return fallback;
            }
        }
        return fallback;
    }
}
