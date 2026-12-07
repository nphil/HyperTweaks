package com.sevtinge.hyperceiler.sub;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.MotionEvent;
import android.view.View;

import com.sevtinge.hyperceiler.common.utils.PrefsBridge;
import com.sevtinge.hyperceiler.features.luxramp.DimMap;
import com.sevtinge.hyperceiler.features.luxramp.LuxCurve;

/**
 * LuxRamp's curve card: ambient light (log scale) against light output (log scale), Xiaomi's stock curve dotted, the user's curve solid,
 * the sunlight band shaded. Dragging moves the curve up or down (the brightness taste) with the finger's height at that light level.
 */
public class LuxChartView extends View {
    private static final float LUX_MAX = 60000f;
    private static final float NITS_TOP = 800f;
    private static final float NITS_BOTTOM = 0.1f;

    private final Paint stock = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint user = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint band = new Paint();
    private final Paint grid = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final float dp;
    private float offset;
    private float floor;
    private Runnable onChange;
    private long lastWrite;

    public LuxChartView(Context context) {
        super(context);
        dp = getResources().getDisplayMetrics().density;
        int accent = Colors.accent(context);
        user.setColor(accent);
        user.setStyle(Paint.Style.STROKE);
        user.setStrokeWidth(3 * dp);
        user.setStrokeCap(Paint.Cap.ROUND);
        stock.setColor(Colors.secondary(context));
        stock.setStyle(Paint.Style.STROKE);
        stock.setStrokeWidth(1.5f * dp);
        stock.setPathEffect(new DashPathEffect(new float[] {2 * dp, 4 * dp}, 0));
        band.setColor((accent & 0x00FFFFFF) | 0x26000000);
        grid.setColor((Colors.secondary(context) & 0x00FFFFFF) | 0x30000000);
        grid.setStrokeWidth(dp);
        refresh();
    }

    public void setOnChange(Runnable r) {
        onChange = r;
    }

    public void refresh() {
        offset = PrefsBridge.getInt("system_luxramp_offset", 0) / 1000f;
        floor = DimMap.clampFloor(PrefsBridge.getInt("system_luxramp_floor", 200) / 100f);
        invalidate();
    }

    @Override
    protected void onMeasure(int w, int h) {
        int width = MeasureSpec.getSize(w);
        setMeasuredDimension(width, (int) (width * 0.55f));
    }

    private float xOf(float lux) {
        return getWidth() * (float) (Math.log10(lux + 1) / Math.log10(LUX_MAX + 1));
    }

    private float yOf(float nits) {
        float t = (float) (Math.log(Math.max(nits, NITS_BOTTOM) / NITS_BOTTOM) / Math.log(NITS_TOP / NITS_BOTTOM));
        return getHeight() * (1f - t);
    }

    private float luxAt(float x) {
        return (float) Math.pow(10, Math.max(0f, Math.min(1f, x / getWidth())) * Math.log10(LUX_MAX + 1)) - 1;
    }

    private float nitsAt(float y) {
        float t = 1f - Math.max(0f, Math.min(1f, y / getHeight()));
        return NITS_BOTTOM * (float) Math.pow(NITS_TOP / NITS_BOTTOM, t);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float w = getWidth();
        canvas.drawRect(0, 0, w, yOf(LuxCurve.NITS_NORMAL_MAX), band);
        for (float n : new float[] {1f, 10f, 100f}) {
            canvas.drawLine(0, yOf(n), w, yOf(n), grid);
        }
        plot(canvas, stock, false);
        plot(canvas, user, true);
    }

    private void plot(Canvas canvas, Paint p, boolean shaped) {
        path.reset();
        int steps = 120;
        for (int i = 0; i <= steps; i++) {
            float x = w() * i / steps;
            float lux = luxAt(x);
            float nits = shaped ? LuxCurve.nits(lux, offset, floor) : LuxCurve.stockNits(lux);
            if (i == 0) {
                path.moveTo(x, yOf(nits));
            } else {
                path.lineTo(x, yOf(nits));
            }
        }
        canvas.drawPath(path, p);
    }

    private float w() {
        return getWidth();
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        int a = e.getActionMasked();
        if (a == MotionEvent.ACTION_DOWN) {
            getParent().requestDisallowInterceptTouchEvent(true);
        }
        if (a == MotionEvent.ACTION_DOWN || a == MotionEvent.ACTION_MOVE || a == MotionEvent.ACTION_UP) {
            solve(e.getX(), e.getY());
            long now = System.currentTimeMillis();
            if (a == MotionEvent.ACTION_UP || now - lastWrite > 120) {
                lastWrite = now;
                PrefsBridge.putInt("system_luxramp_offset", Math.round(offset * 1000f));
                if (onChange != null) {
                    onChange.run();
                }
            }
        }
        return true;
    }

    /** The taste that puts the curve through the finger: gamma exponent from stock fraction to wanted fraction. */
    private void solve(float x, float y) {
        float lux = luxAt(x);
        float u = LuxCurve.stockNits(lux) / LuxCurve.NITS_MAX;
        float want = Math.min(LuxCurve.NITS_MAX, Math.max(floor, nitsAt(y))) / LuxCurve.NITS_MAX;
        if (u <= 0f || u >= 0.9999f || want <= 0f) {
            return;
        }
        double exponent = Math.log(want) / Math.log(u);
        float o = (float) (-Math.log(exponent) / Math.log(3.0));
        offset = LuxCurve.clampOffset(Math.round(o * 100f) / 100f);
        invalidate();
    }
}
