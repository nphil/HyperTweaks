package com.sevtinge.hyperceiler.sub.luxramp;

import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;

import com.sevtinge.hyperceiler.core.R;
import com.sevtinge.hyperceiler.features.luxramp.LuxCurve;
import com.sevtinge.hyperceiler.features.luxramp.LuxLearn;

import java.util.List;
import java.util.Locale;

/**
 * LuxRamp's curve chart: ambient light (log) against brightness (percent of the normal maximum), the stock curve dashed, your curve solid
 * with a soft glow, the difference shaded, a dot at the light the room has now, a crosshair with a readout while a finger is on it, and
 * the moves the app learned from (filled when used, grey when ignored). Dragging up or down retunes the curve; dragging sideways reads it.
 */
public final class LuxChartView extends View {
    /** Called while the curve is dragged ({@code commit} false) and when the finger lifts ({@code commit} true). */
    public interface Listener {
        void onOffset(float offset, boolean commit);
    }

    private static final int POINTS = 96;
    private static final float LUX_MAX = LuxLearn.LUX_TOP;
    private static final float LOG_LUX_MAX = (float) Math.log10(LUX_MAX + 1f);
    private static final float PERCENT_AXIS_TOP = LuxCurve.NITS_MAX / LuxCurve.NITS_NORMAL_MAX * 100f;
    private static final float[] DECADES = {10f, 100f, 1000f, 10000f};
    private static final String[] DECADE_LABELS = {"10", "100", "1k", "10k"};

    private final LuxUi ui;
    private final Paint stockPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint modifiedPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint deltaPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint labelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint readoutPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path stockPath = new Path();
    private final Path modifiedPath = new Path();
    private final Path deltaPath = new Path();
    private final RectF rect = new RectF();
    private final float[] stockY = new float[POINTS];
    private final float[] modifiedY = new float[POINTS];
    private final LuxUi.Spring live = new LuxUi.Spring();
    private final int slop;
    private long frameAt;

    private float offset;
    private float floor = 2f;
    private LuxLearn.Table table;
    private List<LuxLearn.Sample> samples;
    private boolean[] used;
    private boolean liveVisible;
    private boolean scrubbing;
    private float scrubX;
    private Listener listener;

    // gesture
    private float downX;
    private float downY;
    private float lastY;
    private boolean decided;
    private boolean vertical;
    private boolean tracking;
    private float working;

    public LuxChartView(LuxUi ui) {
        super(ui.context);
        this.ui = ui;
        slop = ViewConfiguration.get(ui.context).getScaledTouchSlop();
        float hair = ui.pxf(R.dimen.lr_hairline);
        stockPaint.setStyle(Paint.Style.STROKE);
        stockPaint.setStrokeWidth(ui.pxf(R.dimen.lr_stroke_stock));
        stockPaint.setPathEffect(new DashPathEffect(new float[] {ui.pxf(R.dimen.lr_dash), ui.pxf(R.dimen.lr_dash)}, 0));
        modifiedPaint.setStyle(Paint.Style.STROKE);
        modifiedPaint.setStrokeWidth(ui.pxf(R.dimen.lr_stroke_modified));
        modifiedPaint.setStrokeJoin(Paint.Join.ROUND);
        glowPaint.setStyle(Paint.Style.STROKE);
        glowPaint.setStrokeWidth(ui.pxf(R.dimen.lr_stroke_glow));
        glowPaint.setStrokeJoin(Paint.Join.ROUND);
        linePaint.setStyle(Paint.Style.STROKE);
        linePaint.setStrokeWidth(hair);
        labelPaint.setTextSize(ui.pxf(R.dimen.lr_text_label_small));
        labelPaint.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        readoutPaint.setTextSize(ui.pxf(R.dimen.lr_text_mono_small));
        readoutPaint.setTypeface(Typeface.MONOSPACE);
        setContentDescription(ui.context.getString(R.string.lr_curve_chart_description));
    }

    public void setListener(Listener l) {
        listener = l;
    }

    /** The curve as it stands (taste, floor, learned table) and the moves behind it. */
    public void setCurve(float offset, float floor, LuxLearn.Table table, List<LuxLearn.Sample> samples, boolean[] used) {
        this.offset = offset;
        this.floor = floor;
        this.table = table;
        this.samples = samples;
        this.used = used;
        rebuild();
        invalidate();
    }

    /** The light the room has now; NaN or 0 hides the dot. */
    public void setLiveLux(float lux) {
        boolean visible = lux > 0f && !Float.isNaN(lux) && !Float.isInfinite(lux);
        liveVisible = visible;
        live.to(visible ? luxFraction(lux) : 0f);
        kick();
    }

    private void kick() {
        if (isAttachedToWindow() && frameAt == 0) {
            frameAt = System.nanoTime();
            postOnAnimation(this::frame);
        }
    }

    private void frame() {
        long now = System.nanoTime();
        float dt = Math.min(0.05f, (now - frameAt) / 1e9f);
        frameAt = now;
        boolean moving = live.tick(dt);
        invalidate();
        if (moving) {
            postOnAnimation(this::frame);
        } else {
            frameAt = 0;
        }
    }

    private static float luxAt(float fraction) {
        return (float) Math.pow(10.0, Math.max(0f, Math.min(1f, fraction)) * LOG_LUX_MAX) - 1f;
    }

    private static float luxFraction(float lux) {
        return Math.max(0f, Math.min(1f, (float) Math.log10(Math.max(lux, 0f) + 1f) / LOG_LUX_MAX));
    }

    private float yFor(float nits) {
        float percent = nits / LuxCurve.NITS_NORMAL_MAX * 100f;
        return getHeight() * (1f - Math.max(0f, Math.min(1f, percent / PERCENT_AXIS_TOP)));
    }

    private float modifiedNits(float lux) {
        return table != null ? table.nits(lux) : LuxCurve.nits(lux, offset, floor);
    }

    private void rebuild() {
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) {
            return;
        }
        stockPath.reset();
        modifiedPath.reset();
        deltaPath.reset();
        for (int i = 0; i < POINTS; i++) {
            float f = i / (POINTS - 1f);
            float lux = luxAt(f);
            float x = f * w;
            stockY[i] = yFor(LuxCurve.stockNits(lux));
            modifiedY[i] = yFor(modifiedNits(lux));
            if (i == 0) {
                stockPath.moveTo(x, stockY[i]);
                modifiedPath.moveTo(x, modifiedY[i]);
                deltaPath.moveTo(x, stockY[i]);
            } else {
                stockPath.lineTo(x, stockY[i]);
                modifiedPath.lineTo(x, modifiedY[i]);
                deltaPath.lineTo(x, stockY[i]);
            }
        }
        for (int i = POINTS - 1; i >= 0; i--) {
            deltaPath.lineTo(i / (POINTS - 1f) * w, modifiedY[i]);
        }
        deltaPath.close();
        deltaPaint.setShader(new LinearGradient(0, 0, 0, h * 2f, LuxUi.alpha(ui.color(R.attr.lrModified), 0.20f),
            LuxUi.alpha(ui.color(R.attr.lrModified), 0f), Shader.TileMode.CLAMP));
    }

    @Override
    protected void onMeasure(int w, int h) {
        setMeasuredDimension(MeasureSpec.getSize(w), ui.px(R.dimen.lr_chart_height));
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        rebuild();
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        kick();
    }

    private float yAt(float[] ys, float fraction) {
        float position = Math.max(0f, Math.min(1f, fraction)) * (POINTS - 1);
        int index = Math.max(0, Math.min(POINTS - 2, (int) position));
        return ys[index] + (ys[index + 1] - ys[index]) * (position - index);
    }

    @Override
    protected void onDraw(Canvas c) {
        float w = getWidth();
        float h = getHeight();
        if (w <= 0f || h <= 0f) {
            return;
        }
        float hair = ui.pxf(R.dimen.lr_hairline);
        int variant = ui.color(R.attr.lrOnSurfaceVariant);
        int modified = ui.color(R.attr.lrModified);
        int stock = ui.color(R.attr.lrStock);
        c.drawPath(deltaPath, deltaPaint);

        linePaint.setPathEffect(null);
        linePaint.setColor(LuxUi.alpha(variant, 0.14f));
        for (float d : DECADES) {
            float x = luxFraction(d) * w;
            c.drawLine(x, 0f, x, h, linePaint);
        }
        float normalY = h * (1f - 100f / PERCENT_AXIS_TOP);
        linePaint.setColor(LuxUi.alpha(variant, 0.28f));
        float dash = ui.pxf(R.dimen.lr_dash_rule);
        linePaint.setPathEffect(new DashPathEffect(new float[] {dash, dash * 1.5f}, 0));
        c.drawLine(0f, normalY, w, normalY, linePaint);
        linePaint.setPathEffect(null);

        float pad = ui.pxf(R.dimen.lr_label_pad);
        labelPaint.setColor(LuxUi.alpha(variant, 0.55f));
        float baseline = h - pad - labelPaint.descent();
        String min = ui.context.getString(R.string.lr_curve_axis_min);
        String max = ui.context.getString(R.string.lr_curve_axis_max);
        float maxX = w - labelPaint.measureText(max) - pad;
        c.drawText(min, pad, baseline, labelPaint);
        c.drawText(max, maxX, baseline, labelPaint);
        for (int i = 0; i < DECADES.length; i++) {
            float x = luxFraction(DECADES[i]) * w + pad;
            if (x + labelPaint.measureText(DECADE_LABELS[i]) < maxX - pad && x > pad + labelPaint.measureText(min)) {
                c.drawText(DECADE_LABELS[i], x, baseline, labelPaint);
            }
        }
        String normal = ui.context.getString(R.string.lr_curve_axis_normal_top);
        c.drawText(normal, w - labelPaint.measureText(normal) - pad, normalY + pad - labelPaint.ascent(), labelPaint);

        stockPaint.setColor(stock);
        c.drawPath(stockPath, stockPaint);
        glowPaint.setColor(LuxUi.alpha(modified, 0.12f));
        modifiedPaint.setColor(modified);
        c.drawPath(modifiedPath, glowPaint);
        c.drawPath(modifiedPath, modifiedPaint);

        drawMoves(c, w);

        if (liveVisible) {
            float f = Math.max(0f, Math.min(1f, live.value));
            float x = f * w;
            float y = yAt(modifiedY, f);
            linePaint.setColor(LuxUi.alpha(modified, 0.35f));
            c.drawLine(x, y, x, h, linePaint);
            fillPaint.setColor(modified);
            c.drawCircle(x, y, ui.pxf(R.dimen.lr_dot_live), fillPaint);
            fillPaint.setColor(ui.color(R.attr.lrSurfaceContainer));
            c.drawCircle(x, y, ui.pxf(R.dimen.lr_dot_live_core), fillPaint);
        }
        if (scrubbing) {
            float x = Math.max(0f, Math.min(w, scrubX));
            float f = x / w;
            linePaint.setColor(LuxUi.alpha(ui.color(R.attr.lrOnSurface), 0.45f));
            c.drawLine(x, 0f, x, h, linePaint);
            fillPaint.setColor(stock);
            c.drawCircle(x, yAt(stockY, f), ui.pxf(R.dimen.lr_dot_scrub) * 6f / 7f, fillPaint);
            fillPaint.setColor(modified);
            c.drawCircle(x, yAt(modifiedY, f), ui.pxf(R.dimen.lr_dot_scrub), fillPaint);
            drawReadout(c, x, f, w);
        }
    }

    /** The moves the curve was taught by: filled when used, hollow and grey when ignored. */
    private void drawMoves(Canvas c, float w) {
        if (samples == null || used == null) {
            return;
        }
        float r = ui.pxf(R.dimen.lr_dot_learned);
        float hair = ui.pxf(R.dimen.lr_hairline) * 1.5f;
        int target = ui.color(R.attr.lrTarget);
        int idle = ui.color(R.attr.lrIdle);
        for (int pass = 0; pass < 2; pass++) {
            for (int i = 0; i < samples.size(); i++) {
                LuxLearn.Sample s = samples.get(i);
                boolean isUsed = i < used.length && used[i];
                if ((pass == 0) == isUsed) {
                    continue;
                }
                float x = luxFraction(s.lux) * w;
                float y = yFor(s.userNits);
                if (isUsed) {
                    fillPaint.setStyle(Paint.Style.FILL);
                    fillPaint.setColor(target);
                    c.drawCircle(x, y, r, fillPaint);
                    fillPaint.setColor(ui.color(R.attr.lrSurfaceContainer));
                    c.drawCircle(x, y, r * 0.4f, fillPaint);
                } else {
                    linePaint.setColor(LuxUi.alpha(idle, 0.55f));
                    linePaint.setStrokeWidth(hair);
                    c.drawCircle(x, y, r, linePaint);
                    linePaint.setStrokeWidth(ui.pxf(R.dimen.lr_hairline));
                }
            }
        }
        fillPaint.setStyle(Paint.Style.FILL);
    }

    private void drawReadout(Canvas c, float x, float fraction, float w) {
        float lux = luxAt(fraction);
        int stockPct = Math.round(LuxCurve.stockNits(lux) / LuxCurve.NITS_NORMAL_MAX * 100f);
        int modPct = Math.round(modifiedNits(lux) / LuxCurve.NITS_NORMAL_MAX * 100f);
        int delta = modPct - stockPct;
        String l1 = ui.context.getString(R.string.lr_curve_readout_lux, String.format(Locale.US, "%d", Math.round(lux)));
        String l2 = ui.context.getString(R.string.lr_curve_readout_values, stockPct, modPct, delta > 0 ? "+" + delta : String.valueOf(delta));
        float padH = ui.pxf(R.dimen.lr_readout_pad_h);
        float padV = ui.pxf(R.dimen.lr_readout_pad_v);
        float tw = Math.max(readoutPaint.measureText(l1), readoutPaint.measureText(l2));
        float lineH = readoutPaint.descent() - readoutPaint.ascent();
        float bw = tw + padH * 2f;
        float bh = lineH * 2f + padV * 2f;
        float left = Math.max(0f, Math.min(w - bw, x - bw / 2f));
        float top = ui.pxf(R.dimen.lr_label_pad) + ui.pxf(R.dimen.lr_tight_gap) / 2f;
        rect.set(left, top, left + bw, top + bh);
        fillPaint.setColor(ui.color(R.attr.lrSurfaceContainerHighest));
        c.drawRoundRect(rect, ui.corner(R.attr.lrCornerSmall), ui.corner(R.attr.lrCornerSmall), fillPaint);
        readoutPaint.setColor(ui.color(R.attr.lrOnSurface));
        c.drawText(l1, left + padH, top + padV - readoutPaint.ascent(), readoutPaint);
        readoutPaint.setColor(ui.color(R.attr.lrOnSurfaceVariant));
        c.drawText(l2, left + padH, top + padV + lineH - readoutPaint.ascent(), readoutPaint);
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                getParent().requestDisallowInterceptTouchEvent(true);
                downX = e.getX();
                downY = e.getY();
                lastY = downY;
                scrubX = downX;
                scrubbing = true;
                decided = false;
                vertical = false;
                tracking = true;
                working = offset;
                performHapticFeedback(HapticFeedbackConstants.TEXT_HANDLE_MOVE);
                invalidate();
                return true;
            case MotionEvent.ACTION_MOVE:
                if (!tracking) {
                    return true;
                }
                if (!decided) {
                    float dx = e.getX() - downX;
                    float dy = e.getY() - downY;
                    if (Math.abs(dx) < slop && Math.abs(dy) < slop) {
                        return true;
                    }
                    decided = true;
                    vertical = Math.abs(dy) > Math.abs(dx);
                    lastY = e.getY();
                    if (vertical) {
                        scrubbing = false;
                    }
                }
                if (vertical) {
                    float delta = (e.getY() - lastY) / getHeight() * 2f;
                    lastY = e.getY();
                    working = Math.max(-1f, Math.min(1f, working - delta));
                    if (listener != null) {
                        listener.onOffset(working, false);
                    }
                } else {
                    scrubX = Math.max(0f, Math.min(getWidth(), e.getX()));
                }
                invalidate();
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                if (tracking && vertical && listener != null) {
                    listener.onOffset(working, true);
                }
                tracking = false;
                scrubbing = false;
                invalidate();
                return true;
            default:
                return true;
        }
    }
}
