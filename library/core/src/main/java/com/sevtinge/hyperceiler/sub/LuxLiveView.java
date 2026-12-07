package com.sevtinge.hyperceiler.sub;

import android.content.Context;
import android.database.ContentObserver;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.TypedValue;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.sevtinge.hyperceiler.core.R;

import java.util.Locale;

/** LuxRamp's live card: ambient light, the light the curve asks for, backlight level and picture darkening, as system_server last reported them. */
public class LuxLiveView extends LinearLayout {
    private static final String LIVE_KEY = "hypertweaks_luxramp_live";

    private final TextView big;
    private final TextView small;
    private final ContentObserver observer = new ContentObserver(new Handler(Looper.getMainLooper())) {
        @Override
        public void onChange(boolean selfChange) {
            show();
        }
    };

    public LuxLiveView(Context context) {
        super(context);
        setOrientation(VERTICAL);
        int pad = (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 16, getResources().getDisplayMetrics());
        setPadding(pad, pad, pad, pad);
        big = new TextView(context);
        big.setTextSize(TypedValue.COMPLEX_UNIT_SP, 34);
        big.setTextColor(Colors.accent(context));
        small = new TextView(context);
        small.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        small.setTextColor(Colors.secondary(context));
        addView(big);
        addView(small);
        show();
    }

    public void start() {
        getContext().getContentResolver().registerContentObserver(Settings.System.getUriFor(LIVE_KEY), false, observer);
        show();
    }

    public void stop() {
        getContext().getContentResolver().unregisterContentObserver(observer);
    }

    private void show() {
        String v = Settings.System.getString(getContext().getContentResolver(), LIVE_KEY);
        String[] p = v == null ? null : v.split("\\|");
        if (p == null || p.length < 4) {
            big.setText("—");
            small.setText(R.string.lr_live_idle);
            return;
        }
        float nits = parse(p[1]);
        float scale = parse(p[3]);
        big.setText(Float.isNaN(nits) ? "—" : String.format(Locale.US, nits < 10 ? "%.2f nits" : "%.0f nits", nits));
        small.setText(getContext().getString(R.string.lr_live_format, fmt(p[0]), fmt(p[1]), "-1".equals(p[2]) ? "—" : p[2],
            Float.isNaN(scale) ? "100" : String.format(Locale.US, "%.0f", scale * 100f)));
    }

    private static float parse(String s) {
        try {
            return Float.parseFloat(s);
        } catch (NumberFormatException e) {
            return Float.NaN;
        }
    }

    private static String fmt(String s) {
        float f = parse(s);
        return Float.isNaN(f) ? "—" : String.format(Locale.US, f < 10 ? "%.1f" : "%.0f", f);
    }
}
