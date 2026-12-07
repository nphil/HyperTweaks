package com.sevtinge.hyperceiler.sub.luxramp;

import android.animation.ArgbEvaluator;
import android.animation.ValueAnimator;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.util.TypedValue;
import android.view.ContextThemeWrapper;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.PathInterpolator;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.sevtinge.hyperceiler.core.R;

/**
 * The building blocks of the LuxRamp section, ported from LuxRamp's own screens: cards, pills, the switch, the slider, text buttons, icons
 * and the springs that carry numbers between readings. Every colour, corner and text style comes from the {@code lr*} theme attributes
 * ({@code ThemeOverlay.LuxRamp}); sizes come from {@code dimens_luxramp.xml}.
 */
public final class LuxUi {
    /** Motion: the same durations and curve as LuxRamp (fast 140, medium 260, slow 420 ms; standard easing). */
    public static final int FAST_MS = 140;
    public static final int MEDIUM_MS = 260;
    public static final int SLOW_MS = 420;
    private static final PathInterpolator STANDARD = new PathInterpolator(0.2f, 0f, 0f, 1f);

    public final Context context;

    public LuxUi(Context base) {
        this.context = new ContextThemeWrapper(base, R.style.ThemeOverlay_LuxRamp);
    }

    // ---- theme ----------------------------------------------------------------------------------------------------------

    public int color(int attr) {
        TypedValue v = new TypedValue();
        context.getTheme().resolveAttribute(attr, v, true);
        return v.resourceId != 0 ? context.getColor(v.resourceId) : v.data;
    }

    public float corner(int attr) {
        TypedValue v = new TypedValue();
        context.getTheme().resolveAttribute(attr, v, true);
        return v.getDimension(context.getResources().getDisplayMetrics());
    }

    public int px(int dimenRes) {
        return context.getResources().getDimensionPixelSize(dimenRes);
    }

    public float pxf(int dimenRes) {
        return context.getResources().getDimension(dimenRes);
    }

    public static int alpha(int color, float a) {
        return (color & 0x00FFFFFF) | (Math.round(255f * a) << 24);
    }

    /** A text view in one of the LuxRamp text styles. */
    public TextView text(int styleAttr, CharSequence value) {
        TextView t = new TextView(context);
        style(t, styleAttr);
        t.setText(value);
        return t;
    }

    public void style(TextView t, int styleAttr) {
        TypedValue v = new TypedValue();
        context.getTheme().resolveAttribute(styleAttr, v, true);
        t.setTextAppearance(v.resourceId);
    }

    public GradientDrawable shape(int color, float radius) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(radius);
        return g;
    }

    public TextView explainer(CharSequence value) {
        TextView t = text(R.attr.lrTextBodySmall, value);
        t.setTextColor(color(R.attr.lrOnSurfaceVariant));
        return t;
    }

    public LinearLayout.LayoutParams stackParams(int top) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = top;
        return lp;
    }

    // ---- icons ----------------------------------------------------------------------------------------------------------

    public enum Icon {SUN, SPARK, SLIDERS, PULSE, POWER, CHECK, BOLT, PLAY, STOP}

    /** A 24-unit glyph, stroked with round caps like LuxRamp's own icon set. */
    public final class IconView extends View {
        private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();
        private Icon icon;

        public IconView(Icon icon, int attr) {
            super(context);
            this.icon = icon;
            stroke.setStyle(Paint.Style.STROKE);
            stroke.setStrokeCap(Paint.Cap.ROUND);
            stroke.setStrokeJoin(Paint.Join.ROUND);
            setTint(color(attr));
        }

        public void setTint(int c) {
            stroke.setColor(c);
            fill.setColor(c);
            invalidate();
        }

        public void setIcon(Icon i) {
            icon = i;
            invalidate();
        }

        @Override
        protected void onDraw(Canvas c) {
            float s = Math.min(getWidth(), getHeight()) / 24f;
            c.save();
            c.translate((getWidth() - 24f * s) / 2f, (getHeight() - 24f * s) / 2f);
            c.scale(s, s);
            stroke.setStrokeWidth(2f);
            Path p = path;
            p.reset();
            switch (icon) {
                case SUN:
                    c.drawCircle(12, 12, 4, fill);
                    float[][] rays = {{12, 3, 12, 5}, {12, 19, 12, 21}, {3, 12, 5, 12}, {19, 12, 21, 12}, {5.6f, 5.6f, 7, 7},
                        {17, 17, 18.4f, 18.4f}, {5.6f, 18.4f, 7, 17}, {17, 7, 18.4f, 5.6f}};
                    for (float[] r : rays) {
                        c.drawLine(r[0], r[1], r[2], r[3], stroke);
                    }
                    break;
                case SPARK:
                    p.moveTo(12, 3);
                    p.cubicTo(12.8f, 8.2f, 15.8f, 11.2f, 21, 12);
                    p.cubicTo(15.8f, 12.8f, 12.8f, 15.8f, 12, 21);
                    p.cubicTo(11.2f, 15.8f, 8.2f, 12.8f, 3, 12);
                    p.cubicTo(8.2f, 11.2f, 11.2f, 8.2f, 12, 3);
                    p.close();
                    c.drawPath(p, stroke);
                    break;
                case SLIDERS:
                    c.drawLine(4, 6, 20, 6, stroke);
                    c.drawLine(4, 12, 20, 12, stroke);
                    c.drawLine(4, 18, 20, 18, stroke);
                    c.drawCircle(9, 6, 1.8f, fill);
                    c.drawCircle(16, 12, 1.8f, fill);
                    c.drawCircle(7, 18, 1.8f, fill);
                    break;
                case PULSE:
                    p.moveTo(2, 12);
                    p.lineTo(6, 12);
                    p.lineTo(9, 4);
                    p.lineTo(12, 20);
                    p.lineTo(14, 12);
                    p.lineTo(18, 12);
                    c.drawPath(p, stroke);
                    c.drawCircle(20, 12, 2, fill);
                    break;
                case POWER:
                    p.arcTo(new RectF(3, 3, 21, 21), -45, 270);
                    p.moveTo(12, 2);
                    p.lineTo(12, 12);
                    c.drawPath(p, stroke);
                    break;
                case CHECK:
                    p.moveTo(20, 6);
                    p.lineTo(9, 17);
                    p.lineTo(4, 12);
                    c.drawPath(p, stroke);
                    break;
                case BOLT:
                    p.moveTo(13, 2);
                    p.lineTo(3, 14);
                    p.lineTo(12, 14);
                    p.lineTo(11, 22);
                    p.lineTo(21, 10);
                    p.lineTo(12, 10);
                    p.close();
                    c.drawPath(p, stroke);
                    break;
                case PLAY:
                    p.moveTo(6, 4);
                    p.lineTo(19, 12);
                    p.lineTo(6, 20);
                    p.close();
                    c.drawPath(p, fill);
                    break;
                case STOP:
                    c.drawRoundRect(5, 5, 19, 19, 2, 2, fill);
                    break;
                default:
                    break;
            }
            c.restore();
        }
    }

    public IconView icon(Icon icon, int colorAttr, int sizeDimen) {
        IconView v = new IconView(icon, colorAttr);
        v.setLayoutParams(new LinearLayout.LayoutParams(px(sizeDimen), px(sizeDimen)));
        return v;
    }

    // ---- card -----------------------------------------------------------------------------------------------------------

    /** LuxRamp's SectionCard: rounded surface, icon + title + subtitle header with an optional trailing control, then the content. */
    public final class Card extends LinearLayout {
        private final LinearLayout header;
        private final LinearLayout.LayoutParams iconLp;

        public Card(Icon icon, CharSequence title, CharSequence subtitle) {
            super(context);
            setOrientation(VERTICAL);
            int pad = px(R.dimen.lr_card_padding);
            setPadding(pad, pad, pad, pad);
            setBackground(shape(color(R.attr.lrSurfaceContainer), corner(R.attr.lrCornerLarge)));
            header = new LinearLayout(context);
            header.setOrientation(HORIZONTAL);
            header.setGravity(Gravity.CENTER_VERTICAL);
            iconLp = new LinearLayout.LayoutParams(px(R.dimen.lr_icon_header), px(R.dimen.lr_icon_header));
            iconLp.setMarginEnd(px(R.dimen.lr_icon_header_gap));
            if (icon != null) {
                IconView iv = new IconView(icon, R.attr.lrPrimary);
                iv.setLayoutParams(iconLp);
                header.addView(iv);
            }
            LinearLayout titles = new LinearLayout(context);
            titles.setOrientation(VERTICAL);
            titles.addView(text(R.attr.lrTextTitleMedium, title));
            if (subtitle != null) {
                TextView sub = explainer(subtitle);
                titles.addView(sub);
            }
            header.addView(titles, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            addView(header, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }

        public void trailing(View v) {
            header.addView(v);
        }

        /** Adds content below the header or the previous content, one inner gap apart. */
        public void add(View v) {
            addView(v, stackParams(px(R.dimen.lr_inner_gap)));
        }

        public void add(View v, int topPx) {
            addView(v, stackParams(topPx));
        }
    }

    // ---- pill and button ------------------------------------------------------------------------------------------------

    /** LuxRamp's StatusPill: a capsule tinted with its colour, optionally outlined only. */
    public final class Pill extends LinearLayout {
        private final TextView label;
        private final IconView icon;
        private final boolean filled;
        private int tint;
        private ValueAnimator anim;

        public Pill(CharSequence text, int tintAttr, Icon glyph, boolean filled) {
            super(context);
            this.filled = filled;
            setOrientation(HORIZONTAL);
            setGravity(Gravity.CENTER_VERTICAL);
            int h = px(R.dimen.lr_pill_pad_h);
            int v = px(R.dimen.lr_pill_pad_v);
            setPadding(h, v, h, v);
            tint = color(tintAttr);
            icon = glyph != null ? new IconView(glyph, tintAttr) : null;
            if (icon != null) {
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(px(R.dimen.lr_icon_pill), px(R.dimen.lr_icon_pill));
                lp.setMarginEnd(px(R.dimen.lr_label_pad) + px(R.dimen.lr_tight_gap));
                addView(icon, lp);
            }
            label = LuxUi.this.text(R.attr.lrTextLabelMedium, text);
            label.setSingleLine(true);
            addView(label);
            paint();
        }

        public void setLabel(CharSequence s) {
            label.setText(s);
        }

        public void setGlyph(Icon g) {
            if (icon != null) {
                icon.setIcon(g);
            }
        }

        /** Moves to another colour over the medium duration. */
        public void setTint(int tintAttr) {
            int to = color(tintAttr);
            if (to == tint) {
                return;
            }
            if (anim != null) {
                anim.cancel();
            }
            anim = ValueAnimator.ofObject(new ArgbEvaluator(), tint, to);
            anim.setDuration(MEDIUM_MS);
            anim.setInterpolator(STANDARD);
            anim.addUpdateListener(a -> {
                tint = (Integer) a.getAnimatedValue();
                paint();
            });
            anim.start();
        }

        private void paint() {
            label.setTextColor(tint);
            if (icon != null) {
                icon.setTint(tint);
            }
            GradientDrawable g = shape(filled ? alpha(tint, 0.18f) : 0, 1000f);
            if (!filled) {
                g.setStroke(px(R.dimen.lr_hairline), alpha(tint, 0.45f));
            }
            setBackground(g);
        }
    }

    /** A tinted capsule button with an icon, like LuxRamp's Preview toggle. */
    public final class ChipButton extends LinearLayout {
        private final TextView label;
        private final IconView icon;
        private int tintAttr;
        private boolean on;

        public ChipButton(CharSequence text, Icon glyph, int tintAttr) {
            super(context);
            this.tintAttr = tintAttr;
            setOrientation(HORIZONTAL);
            setGravity(Gravity.CENTER_VERTICAL);
            int h = px(R.dimen.lr_button_pad_h);
            int v = px(R.dimen.lr_button_pad_v);
            setPadding(h, v, h, v);
            icon = new IconView(glyph, tintAttr);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(px(R.dimen.lr_icon_button), px(R.dimen.lr_icon_button));
            lp.setMarginEnd(px(R.dimen.lr_icon_header_gap) / 2 + px(R.dimen.lr_tight_gap));
            addView(icon, lp);
            label = LuxUi.this.text(R.attr.lrTextLabelLarge, text);
            addView(label);
            setClickable(true);
            paint();
        }

        public void set(CharSequence text, Icon glyph, int tintAttr, boolean on) {
            this.tintAttr = tintAttr;
            this.on = on;
            label.setText(text);
            icon.setIcon(glyph);
            paint();
        }

        private void paint() {
            int c = color(tintAttr);
            label.setTextColor(c);
            icon.setTint(c);
            GradientDrawable g = shape(alpha(c, on ? 0.20f : 0.10f), 1000f);
            setBackground(new RippleDrawable(ColorStateList.valueOf(alpha(c, 0.16f)), g, shape(0xFF000000, 1000f)));
        }
    }

    /** A text button (LuxRamp's TextButton): primary-coloured label, rounded ripple. */
    public TextView button(CharSequence label, View.OnClickListener click) {
        TextView t = text(R.attr.lrTextLabelLarge, label);
        int c = color(R.attr.lrPrimary);
        t.setTextColor(c);
        int h = px(R.dimen.lr_button_pad_h);
        int v = px(R.dimen.lr_pill_pad_v) * 2;
        t.setPadding(h, v, h, v);
        t.setGravity(Gravity.CENTER);
        t.setClickable(true);
        t.setBackground(new RippleDrawable(ColorStateList.valueOf(alpha(c, 0.12f)), null, shape(0xFF000000, 1000f)));
        t.setOnClickListener(click);
        return t;
    }

    // ---- switch ---------------------------------------------------------------------------------------------------------

    /** Material 3 switch: 52x32 track, a thumb that grows from 16 to 24 dp, 260 ms between the states. */
    public final class Switch extends View {
        public interface Listener {
            void onChanged(boolean checked);
        }

        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();
        private boolean checked;
        private float progress;
        private ValueAnimator anim;
        private Listener listener;

        public Switch(boolean initial) {
            super(context);
            checked = initial;
            progress = initial ? 1f : 0f;
            setClickable(true);
            setFocusable(true);
            setOnClickListener(v -> {
                if (isEnabled()) {
                    setChecked(!checked, true);
                    if (listener != null) {
                        listener.onChanged(checked);
                    }
                }
            });
        }

        public void setListener(Listener l) {
            listener = l;
        }

        public boolean isChecked() {
            return checked;
        }

        public void setChecked(boolean value, boolean animate) {
            if (value == checked && (animate || progress == (value ? 1f : 0f))) {
                return;
            }
            checked = value;
            if (anim != null) {
                anim.cancel();
            }
            if (!animate) {
                progress = value ? 1f : 0f;
                invalidate();
                return;
            }
            anim = ValueAnimator.ofFloat(progress, value ? 1f : 0f);
            anim.setDuration(MEDIUM_MS);
            anim.setInterpolator(STANDARD);
            anim.addUpdateListener(a -> {
                progress = (Float) a.getAnimatedValue();
                invalidate();
            });
            anim.start();
        }

        @Override
        protected void onMeasure(int w, int h) {
            setMeasuredDimension(px(R.dimen.lr_switch_width), px(R.dimen.lr_switch_height));
        }

        @Override
        protected void onDraw(Canvas c) {
            float w = getWidth();
            float h = getHeight();
            float a = isEnabled() ? 1f : 0.38f;
            int on = color(R.attr.lrPrimary);
            int off = color(R.attr.lrSurfaceContainerHighest);
            int edge = color(R.attr.lrOnSurfaceVariant);
            ArgbEvaluator ev = new ArgbEvaluator();
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(alpha((Integer) ev.evaluate(progress, off, on), a));
            rect.set(0, 0, w, h);
            c.drawRoundRect(rect, h / 2f, h / 2f, paint);
            float stroke = pxf(R.dimen.lr_hairline) * 2f;
            if (progress < 1f) {
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(stroke);
                paint.setColor(alpha(edge, a * (1f - progress)));
                rect.set(stroke / 2f, stroke / 2f, w - stroke / 2f, h - stroke / 2f);
                c.drawRoundRect(rect, h / 2f, h / 2f, paint);
            }
            float r = (pxf(R.dimen.lr_switch_thumb_off) + (pxf(R.dimen.lr_switch_thumb_on) - pxf(R.dimen.lr_switch_thumb_off)) * progress) / 2f;
            float travel = w - h;
            float cx = h / 2f + travel * progress;
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(alpha((Integer) ev.evaluate(progress, edge, color(R.attr.lrOnPrimary)), a));
            c.drawCircle(cx, h / 2f, r, paint);
        }
    }

    // ---- slider ---------------------------------------------------------------------------------------------------------

    /** Material 3 slider: a 4 dp track in two colours and a round thumb; value changes while dragging, a commit when released. */
    public final class Slider extends View {
        public interface Listener {
            void onDrag(float value);

            void onCommit(float value);
        }

        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();
        private final float min;
        private final float max;
        private final float step;
        private float value;
        private boolean pressed;
        private Listener listener;

        public Slider(float min, float max, float step, float value) {
            super(context);
            this.min = min;
            this.max = max;
            this.step = step;
            this.value = value;
        }

        public void setListener(Listener l) {
            listener = l;
        }

        public void setValue(float v) {
            if (!pressed) {
                value = Math.max(min, Math.min(max, v));
                invalidate();
            }
        }

        @Override
        protected void onMeasure(int w, int h) {
            setMeasuredDimension(MeasureSpec.getSize(w), px(R.dimen.lr_slider_height));
        }

        private float inset() {
            return pxf(R.dimen.lr_slider_thumb) * 2f;
        }

        @Override
        protected void onDraw(Canvas c) {
            float a = isEnabled() ? 1f : 0.38f;
            float cy = getHeight() / 2f;
            float left = inset();
            float right = getWidth() - inset();
            float x = left + (right - left) * (value - min) / (max - min);
            float t = pxf(R.dimen.lr_slider_track) / 2f;
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(alpha(color(R.attr.lrSurfaceContainerHighest), a));
            rect.set(left - inset() / 2f, cy - t, right + inset() / 2f, cy + t);
            c.drawRoundRect(rect, t, t, paint);
            paint.setColor(alpha(color(R.attr.lrPrimary), a));
            rect.set(left - inset() / 2f, cy - t, x, cy + t);
            c.drawRoundRect(rect, t, t, paint);
            float r = pxf(R.dimen.lr_slider_thumb);
            if (pressed) {
                paint.setColor(alpha(color(R.attr.lrPrimary), 0.14f));
                c.drawCircle(x, cy, r * 2f, paint);
            }
            paint.setColor(alpha(color(R.attr.lrPrimary), a));
            c.drawCircle(x, cy, r, paint);
        }

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            if (!isEnabled()) {
                return false;
            }
            int action = e.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                pressed = true;
                getParent().requestDisallowInterceptTouchEvent(true);
            }
            if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_MOVE) {
                float left = inset();
                float right = getWidth() - inset();
                float f = Math.max(0f, Math.min(1f, (e.getX() - left) / (right - left)));
                float v = min + f * (max - min);
                if (step > 0f) {
                    v = min + Math.round((v - min) / step) * step;
                }
                v = Math.max(min, Math.min(max, v));
                if (v != value) {
                    value = v;
                    performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                    if (listener != null) {
                        listener.onDrag(value);
                    }
                }
                invalidate();
                return true;
            }
            if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                pressed = false;
                invalidate();
                if (listener != null) {
                    listener.onCommit(value);
                }
                return true;
            }
            return true;
        }
    }

    // ---- spring ---------------------------------------------------------------------------------------------------------

    /**
     * A critically damped spring (LuxRamp's "track" motion: no bounce, medium-low stiffness) that carries a number to the latest reading.
     * Steps on the frame clock; {@link #tick} returns true while it is still moving.
     */
    public static final class Spring {
        private static final float STIFFNESS = 400f;
        private static final float REST = 1e-3f;
        public float value;
        public float target;
        private float velocity;
        private boolean started;

        public void jump(float v) {
            value = v;
            target = v;
            velocity = 0f;
            started = true;
        }

        public void to(float v) {
            if (!started || Float.isNaN(value) || Float.isNaN(v)) {
                jump(v);
                return;
            }
            target = v;
        }

        public boolean tick(float dt) {
            if (!started || Float.isNaN(target)) {
                return false;
            }
            float damping = 2f * (float) Math.sqrt(STIFFNESS);
            int steps = Math.max(1, (int) Math.ceil(dt / 0.004f));
            float h = dt / steps;
            for (int i = 0; i < steps; i++) {
                float acc = -STIFFNESS * (value - target) - damping * velocity;
                velocity += acc * h;
                value += velocity * h;
            }
            float scale = Math.max(1f, Math.abs(target));
            if (Math.abs(value - target) < REST * scale && Math.abs(velocity) < REST * scale) {
                value = target;
                velocity = 0f;
                return false;
            }
            return true;
        }
    }
}
