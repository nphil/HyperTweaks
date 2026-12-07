package com.sevtinge.hyperceiler.sub.luxramp;

import android.database.ContentObserver;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.sevtinge.hyperceiler.core.R;
import com.sevtinge.hyperceiler.features.luxramp.LuxCurve;

import java.util.Locale;

/**
 * LuxRamp's Live card: the panel's brightness now (hero readout), the light in the room, a gauge from where the panel is to where it is
 * heading, whether it is ramping or settled, and the last two minutes as a trace. The numbers come from system_server's live readout
 * ({@code hypertweaks_luxramp_live}: lux | target nits | raw | picture scale | panel nits | held); the trace is collected while this page is open.
 */
public final class LuxLiveCard {
    private static final String LIVE_KEY = "hypertweaks_luxramp_live";
    private static final long WINDOW_MS = 120_000L;
    private static final int MAX_POINTS = 240;
    private static final float PERCENT_FULL = 100f;
    private static final float PERCENT_MAX = LuxCurve.NITS_MAX / LuxCurve.NITS_NORMAL_MAX * 100f;
    private static final float RAMP_VISIBLE_PERCENT = 0.5f;
    private static final float LOG_LUX_MAX = (float) Math.log10(60001.0);

    /** The light the room has now, for the curve chart's dot. */
    public interface LuxListener {
        void onLux(float lux);
    }

    private final LuxUi ui;
    private final LuxUi.Card card;
    private final TextView panelValue;
    private final TextView luxValue;
    private final TextView caption;
    private final Gauge gauge;
    private final LuxUi.Pill badge;
    private final Trace trace;
    private final LinearLayout legend;
    private final TextView waiting;
    private final LuxUi.Spring panelSpring = new LuxUi.Spring();
    private final LuxUi.Spring targetSpring = new LuxUi.Spring();
    private final LuxUi.Spring luxSpring = new LuxUi.Spring();
    private final long[] histAt = new long[MAX_POINTS + 1];
    private final float[] histLux = new float[MAX_POINTS + 1];
    private final float[] histPct = new float[MAX_POINTS + 1];
    private int histCount;
    private boolean running;
    private boolean ramping;
    private boolean held;
    private boolean haveBadge;
    private long frameAt;
    private int shownPanel = Integer.MIN_VALUE;
    private int shownTarget = Integer.MIN_VALUE;
    private String shownLux = "";
    private LuxListener luxListener;
    private final ContentObserver observer = new ContentObserver(new Handler(Looper.getMainLooper())) {
        @Override
        public void onChange(boolean selfChange) {
            read();
        }
    };

    public LuxLiveCard(LuxUi ui) {
        this.ui = ui;
        card = ui.new Card(LuxUi.Icon.PULSE, ui.context.getString(R.string.lr_live_title), ui.context.getString(R.string.lr_live_subtitle));

        LinearLayout hero = new LinearLayout(ui.context);
        hero.setOrientation(LinearLayout.HORIZONTAL);
        hero.setGravity(Gravity.BOTTOM);
        LinearLayout left = new LinearLayout(ui.context);
        left.setOrientation(LinearLayout.VERTICAL);
        left.addView(ui.explainer(ui.context.getString(R.string.lr_live_panel_label)));
        panelValue = ui.text(R.attr.lrTextMonoDisplay, "");
        left.addView(panelValue);
        hero.addView(left, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        LinearLayout right = new LinearLayout(ui.context);
        right.setOrientation(LinearLayout.VERTICAL);
        right.setGravity(Gravity.END);
        TextView ambient = ui.explainer(ui.context.getString(R.string.lr_live_ambient_label));
        ambient.setGravity(Gravity.END);
        right.addView(ambient);
        luxValue = ui.text(R.attr.lrTextMonoReadout, "");
        luxValue.setTextColor(ui.color(R.attr.lrLux));
        luxValue.setGravity(Gravity.END);
        right.addView(luxValue);
        hero.addView(right, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        card.add(hero);

        gauge = new Gauge();
        card.add(gauge);

        LinearLayout row = new LinearLayout(ui.context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        caption = ui.text(R.attr.lrTextMono, "");
        caption.setTextColor(ui.color(R.attr.lrTarget));
        row.addView(caption, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        badge = ui.new Pill(ui.context.getString(R.string.lr_live_state_settled), R.attr.lrActive, LuxUi.Icon.CHECK, true);
        row.addView(badge);
        card.add(row);

        trace = new Trace();
        card.add(trace);
        legend = new LinearLayout(ui.context);
        legend.setOrientation(LinearLayout.HORIZONTAL);
        legend.addView(legendItem(R.attr.lrLux, R.string.lr_live_legend_lux));
        View gap = new View(ui.context);
        legend.addView(gap, new LinearLayout.LayoutParams(ui.px(R.dimen.lr_card_padding) - ui.px(R.dimen.lr_tight_gap) * 1, 1));
        legend.addView(legendItem(R.attr.lrBrightness, R.string.lr_live_legend_brightness));
        card.add(legend);
        waiting = ui.explainer(ui.context.getString(R.string.lr_live_waiting));
        card.add(waiting);
        showTrace(false);
        render(true);
    }

    public View view() {
        return card;
    }

    public void setLuxListener(LuxListener l) {
        luxListener = l;
    }

    public void start() {
        running = true;
        ui.context.getContentResolver().registerContentObserver(Settings.System.getUriFor(LIVE_KEY), false, observer);
        read();
        kick();
    }

    public void stop() {
        running = false;
        ui.context.getContentResolver().unregisterContentObserver(observer);
    }

    private View legendItem(int colorAttr, int label) {
        LinearLayout item = new LinearLayout(ui.context);
        item.setOrientation(LinearLayout.HORIZONTAL);
        item.setGravity(Gravity.CENTER_VERTICAL);
        View dot = new View(ui.context);
        dot.setBackground(ui.shape(ui.color(colorAttr), 1000f));
        int d = ui.px(R.dimen.lr_dot_legend);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(d, d);
        lp.setMarginEnd(ui.px(R.dimen.lr_icon_header_gap) * 6 / 10);
        item.addView(dot, lp);
        item.addView(ui.text(R.attr.lrTextLabelSmall, ui.context.getString(label)));
        ((TextView) item.getChildAt(1)).setTextColor(ui.color(R.attr.lrOnSurfaceVariant));
        return item;
    }

    private void showTrace(boolean on) {
        trace.setVisibility(on ? View.VISIBLE : View.GONE);
        legend.setVisibility(on ? View.VISIBLE : View.GONE);
        waiting.setVisibility(on ? View.GONE : View.VISIBLE);
    }

    // ---- data -----------------------------------------------------------------------------------------------------------

    private void read() {
        String v = Settings.System.getString(ui.context.getContentResolver(), LIVE_KEY);
        String[] p = v == null ? null : v.split("\\|");
        if (p == null || p.length < 4) {
            return;
        }
        float lux = parse(p[0]);
        float target = parse(p[1]);
        float panelNits = p.length > 4 ? parse(p[4]) : Float.NaN;
        held = p.length > 5 && "1".equals(p[5]);
        if (Float.isNaN(target)) {
            return;
        }
        float targetPct = percent(target);
        float panelPct = Float.isNaN(panelNits) ? targetPct : percent(panelNits);
        targetSpring.to(targetPct);
        panelSpring.to(panelPct);
        if (!Float.isNaN(lux)) {
            luxSpring.to(lux);
            if (luxListener != null) {
                luxListener.onLux(lux);
            }
        }
        long now = SystemClock.elapsedRealtime();
        if (histCount == MAX_POINTS) {
            System.arraycopy(histAt, 1, histAt, 0, histCount - 1);
            System.arraycopy(histLux, 1, histLux, 0, histCount - 1);
            System.arraycopy(histPct, 1, histPct, 0, histCount - 1);
            histCount--;
        }
        histAt[histCount] = now;
        histLux[histCount] = Float.isNaN(lux) ? 0f : lux;
        histPct[histCount] = panelPct;
        histCount++;
        showTrace(histCount >= 2);
        kick();
    }

    private static float percent(float nits) {
        return nits / LuxCurve.NITS_NORMAL_MAX * 100f;
    }

    private static float parse(String s) {
        try {
            return Float.parseFloat(s);
        } catch (NumberFormatException e) {
            return Float.NaN;
        }
    }

    // ---- frame loop -----------------------------------------------------------------------------------------------------

    private void kick() {
        if (running && frameAt == 0) {
            frameAt = System.nanoTime();
            card.postOnAnimation(this::frame);
        }
    }

    private void frame() {
        if (!running) {
            frameAt = 0;
            return;
        }
        long now = System.nanoTime();
        float dt = Math.min(0.05f, (now - frameAt) / 1e9f);
        frameAt = now;
        boolean moving = panelSpring.tick(dt);
        moving |= targetSpring.tick(dt);
        moving |= luxSpring.tick(dt);
        render(false);
        gauge.invalidate();
        if (histCount >= 2) {
            trace.invalidate();
        }
        if (moving || histCount >= 2) {
            card.postOnAnimation(this::frame);
        } else {
            frameAt = 0;
        }
    }

    private void render(boolean first) {
        float panel = Float.isNaN(panelSpring.value) ? 0f : panelSpring.value;
        float target = Float.isNaN(targetSpring.value) ? 0f : targetSpring.value;
        int panelDigits = Math.round(panel);
        int targetDigits = Math.round(target);
        if (first || panelDigits != shownPanel) {
            shownPanel = panelDigits;
            panelValue.setText(ui.context.getString(R.string.lr_live_value_percent, panelDigits));
        }
        if (first || targetDigits != shownTarget) {
            shownTarget = targetDigits;
            caption.setText(ui.context.getString(R.string.lr_live_target_caption, targetDigits));
        }
        float lux = luxSpring.value;
        String text;
        if (Float.isNaN(lux)) {
            text = "—";
        } else if (lux < 10f) {
            text = String.format(Locale.US, ui.context.getString(R.string.lr_live_value_lux_fine), quantise(lux));
        } else {
            text = ui.context.getString(R.string.lr_live_value_lux, Math.round(lux));
        }
        if (!text.equals(shownLux)) {
            shownLux = text;
            luxValue.setText(text);
        }
        boolean nowRamping = Math.abs(target - panel) > RAMP_VISIBLE_PERCENT;
        if (first || nowRamping != ramping || !haveBadge) {
            ramping = nowRamping;
            haveBadge = true;
            applyBadge();
        }
    }

    private void applyBadge() {
        if (held && !ramping) {
            badge.setLabel(ui.context.getString(R.string.lr_live_state_held));
            badge.setGlyph(LuxUi.Icon.SPARK);
            badge.setTint(R.attr.lrModified);
        } else if (ramping) {
            badge.setLabel(ui.context.getString(R.string.lr_live_state_ramping));
            badge.setGlyph(LuxUi.Icon.BOLT);
            badge.setTint(R.attr.lrTarget);
        } else {
            badge.setLabel(ui.context.getString(R.string.lr_live_state_settled));
            badge.setGlyph(LuxUi.Icon.CHECK);
            badge.setTint(R.attr.lrActive);
        }
    }

    /** Under ten lux the integer part stops carrying information, so one decimal is kept. */
    private static float quantise(float lux) {
        return Math.round(lux * 10f) / 10f;
    }

    // ---- gauge ----------------------------------------------------------------------------------------------------------

    /** The panel as a filled capsule, the target as a marker, the gap between them tinted while the ramp runs, a tick at 100 %. */
    private final class Gauge extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();

        Gauge() {
            super(ui.context);
        }

        @Override
        protected void onMeasure(int w, int h) {
            setMeasuredDimension(MeasureSpec.getSize(w), ui.px(R.dimen.lr_gauge_height));
        }

        @Override
        protected void onDraw(Canvas c) {
            float w = getWidth();
            float h = getHeight();
            float radius = h / 2f;
            float hair = ui.pxf(R.dimen.lr_hairline);
            int brightness = ui.color(R.attr.lrBrightness);
            int targetColor = ui.color(R.attr.lrTarget);
            paint.setStyle(Paint.Style.FILL);
            paint.setShader(null);
            paint.setColor(ui.color(R.attr.lrSurfaceContainerHighest));
            rect.set(0, 0, w, h);
            c.drawRoundRect(rect, radius, radius, paint);
            float current = Math.max(0f, Math.min(1f, (Float.isNaN(panelSpring.value) ? 0f : panelSpring.value) / PERCENT_MAX)) * w;
            float target = Math.max(0f, Math.min(1f, (Float.isNaN(targetSpring.value) ? 0f : targetSpring.value) / PERCENT_MAX)) * w;
            if (Math.abs(target - current) > hair) {
                c.save();
                c.clipRect(Math.min(current, target), 0, Math.max(current, target), h);
                paint.setColor(LuxUi.alpha(targetColor, 0.30f));
                c.drawRoundRect(rect, radius, radius, paint);
                c.restore();
            }
            if (current > 0f) {
                c.save();
                c.clipRect(0, 0, current, h);
                paint.setShader(new LinearGradient(0, 0, w, 0, LuxUi.alpha(brightness, 0.42f), brightness, Shader.TileMode.CLAMP));
                c.drawRoundRect(rect, radius, radius, paint);
                paint.setShader(null);
                c.restore();
            }
            float tick = w * (PERCENT_FULL / PERCENT_MAX);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(hair);
            paint.setColor(LuxUi.alpha(ui.color(R.attr.lrOnSurfaceVariant), 0.55f));
            c.drawLine(tick, h * 0.22f, tick, h * 0.78f, paint);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(targetColor);
            float mw = ui.pxf(R.dimen.lr_marker_width);
            float left = Math.max(0f, Math.min(w - mw, target - mw / 2f));
            rect.set(left, 0, left + mw, h);
            c.drawRoundRect(rect, mw / 2f, mw / 2f, paint);
        }
    }

    // ---- trace ----------------------------------------------------------------------------------------------------------

    /** Two minutes of ambient light (amber) against the brightness it produced (blue), the newest sample carrying a glowing dot. */
    private final class Trace extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path luxPath = new Path();
        private final Path brightPath = new Path();
        private final Path fillPath = new Path();

        Trace() {
            super(ui.context);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeJoin(Paint.Join.ROUND);
        }

        @Override
        protected void onMeasure(int w, int h) {
            setMeasuredDimension(MeasureSpec.getSize(w), ui.px(R.dimen.lr_trace_height));
        }

        @Override
        protected void onDraw(Canvas c) {
            float w = getWidth();
            float h = getHeight();
            float hair = ui.pxf(R.dimen.lr_hairline);
            float halo = ui.pxf(R.dimen.lr_halo);
            float plotW = w - halo;
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(hair);
            paint.setColor(LuxUi.alpha(ui.color(R.attr.lrOnSurfaceVariant), 0.14f));
            for (int line = 1; line < 4; line++) {
                c.drawLine(0f, h * line / 4f, w, h * line / 4f, paint);
            }
            int brightness = ui.color(R.attr.lrBrightness);
            float fullY = h * (1f - PERCENT_FULL / PERCENT_MAX);
            paint.setColor(LuxUi.alpha(brightness, 0.22f));
            c.drawLine(0f, fullY, w, fullY, paint);
            if (histCount < 2) {
                return;
            }
            long now = SystemClock.elapsedRealtime();
            luxPath.reset();
            brightPath.reset();
            fillPath.reset();
            float px = 0f;
            float lyPrev = 0f;
            float byPrev = 0f;
            float lastX = 0f;
            float lastY = 0f;
            for (int i = 0; i < histCount; i++) {
                float x = plotW * (1f - (now - histAt[i]) / (float) WINDOW_MS);
                float ly = h * (1f - Math.max(0f, Math.min(1f, (float) Math.log10(histLux[i] + 1f) / LOG_LUX_MAX)));
                float by = h * (1f - Math.max(0f, Math.min(1f, histPct[i] / PERCENT_MAX)));
                if (i == 0) {
                    luxPath.moveTo(x, ly);
                    brightPath.moveTo(x, by);
                    fillPath.moveTo(x, h);
                    fillPath.lineTo(x, by);
                } else {
                    // midpoint quadratics: the sample is the control point, which rounds the staircase without overshoot
                    float mx = (px + x) / 2f;
                    luxPath.quadTo(px, lyPrev, mx, (lyPrev + ly) / 2f);
                    brightPath.quadTo(px, byPrev, mx, (byPrev + by) / 2f);
                    fillPath.quadTo(px, byPrev, mx, (byPrev + by) / 2f);
                }
                px = x;
                lyPrev = ly;
                byPrev = by;
                lastX = x;
                lastY = by;
            }
            luxPath.lineTo(px, lyPrev);
            brightPath.lineTo(px, byPrev);
            fillPath.lineTo(px, byPrev);
            fillPath.lineTo(px, h);
            fillPath.close();
            paint.setStyle(Paint.Style.FILL);
            paint.setShader(new LinearGradient(0, 0, 0, h, LuxUi.alpha(brightness, 0.28f), LuxUi.alpha(brightness, 0f), Shader.TileMode.CLAMP));
            c.drawPath(fillPath, paint);
            paint.setShader(null);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(ui.pxf(R.dimen.lr_stroke_lux));
            paint.setColor(LuxUi.alpha(ui.color(R.attr.lrLux), 0.9f));
            c.drawPath(luxPath, paint);
            paint.setStrokeWidth(ui.pxf(R.dimen.lr_stroke_brightness));
            paint.setColor(brightness);
            c.drawPath(brightPath, paint);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(LuxUi.alpha(brightness, 0.22f));
            c.drawCircle(lastX, lastY, halo, paint);
            paint.setColor(brightness);
            c.drawCircle(lastX, lastY, ui.pxf(R.dimen.lr_dot_live) * 0.75f, paint);
        }
    }
}
