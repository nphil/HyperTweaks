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

    /** Supporting text at onSurfaceVariant contrast: the theme's own secondary colour resolves to a faint state-list default here. */
    static int secondary(Context c) {
        boolean night = (c.getResources().getConfiguration().uiMode & android.content.res.Configuration.UI_MODE_NIGHT_MASK)
            == android.content.res.Configuration.UI_MODE_NIGHT_YES;
        return night ? 0xFFCAC4D0 : 0xFF49454F;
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
