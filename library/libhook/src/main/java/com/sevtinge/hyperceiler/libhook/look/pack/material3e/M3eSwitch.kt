package com.sevtinge.hyperceiler.libhook.look.pack.material3e

import android.content.res.ColorStateList
import android.content.res.Resources
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextView
import com.sevtinge.hyperceiler.features.look.PackValues
import com.sevtinge.hyperceiler.libhook.look.painter.DialogButtonPainter
import com.sevtinge.hyperceiler.libhook.look.painter.HeaderPainter
import com.sevtinge.hyperceiler.libhook.look.painter.SwitchPainter
import com.sevtinge.hyperceiler.libhook.look.painter.TitlePainter
import com.sevtinge.hyperceiler.libhook.look.painter.isNight

/** HYPERTWEAKS: the switch of the material3e pack (LOOK item 2): a check in the handle when on, an X when off, and the outline of the off track. */
internal class M3eSwitch(v: PackValues) : SwitchPainter {
    private val sideDp = v.dp("switch.thumb.size")
    private val disabledAlpha = v.intValue("switch.disabled.alpha")
    private val strokeDp = v.dp("switch.track.stroke.width")
    private val thumbOn = intArrayOf(v.colorId("switch.thumb.on", false), v.colorId("switch.thumb.on", true))
    private val thumbOff = intArrayOf(v.colorId("switch.thumb.off", false), v.colorId("switch.thumb.off", true))
    private val glyphOn = intArrayOf(v.colorId("switch.glyph.on", false), v.colorId("switch.glyph.on", true))
    private val glyphOff = intArrayOf(v.colorId("switch.glyph.off", false), v.colorId("switch.glyph.off", true))
    private val track = intArrayOf(v.colorId("switch.track.stroke", false), v.colorId("switch.track.stroke", true))

    override fun handle(res: Resources, checked: Boolean): Drawable {
        val n = if (res.isNight()) 1 else 0
        val density = res.displayMetrics.density
        return if (checked) {
            Handle(true, density, res.getColor(thumbOn[n], null), res.getColor(glyphOn[n], null))
        } else {
            Handle(false, density, res.getColor(thumbOff[n], null), res.getColor(glyphOff[n], null))
        }
    }

    override fun trackStrokeWidthPx(res: Resources): Int = Math.round(strokeDp * res.displayMetrics.density)

    override fun trackStrokeColor(res: Resources): Int = res.getColor(track[if (res.isNight()) 1 else 0], null)

    /** A circle the size of its bounds with a check (on) or an X (off) 16/24 of its size, strokes 2/24 of it. */
    private inner class Handle(private val checked: Boolean, density: Float, circle: Int, glyph: Int) : Drawable() {
        private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = circle }
        private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = glyph
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        private val path = Path()
        private val side = sideDp * density
        private var enabled = true

        override fun isStateful(): Boolean = true

        override fun onStateChange(state: IntArray): Boolean {
            val now = state.contains(android.R.attr.state_enabled)
            if (now == enabled) return false
            enabled = now
            invalidateSelf()
            return true
        }

        override fun getIntrinsicWidth(): Int = Math.round(side)
        override fun getIntrinsicHeight(): Int = Math.round(side)

        override fun draw(canvas: Canvas) {
            val b = bounds
            if (b.isEmpty) return
            val w = b.width().toFloat()
            val h = b.height().toFloat()
            val r = Math.min(w, h) / 2f
            val cx = b.exactCenterX()
            val cy = b.exactCenterY()
            // A disabled switch is drawn at 38 % (the Material rule), as Xiaomi's disabled states are.
            val a = if (enabled) 255 else disabledAlpha
            fill.alpha = a
            stroke.alpha = a
            canvas.drawCircle(cx, cy, r, fill)
            // The glyph lives in a 24 x 24 box scaled to the handle.
            val k = r * 2f / 24f
            val x0 = cx - 12f * k
            val y0 = cy - 12f * k
            stroke.strokeWidth = 2f * k
            path.reset()
            if (checked) {
                path.moveTo(x0 + 7.2f * k, y0 + 12.4f * k)
                path.lineTo(x0 + 10.4f * k, y0 + 15.6f * k)
                path.lineTo(x0 + 16.8f * k, y0 + 8.6f * k)
            } else {
                path.moveTo(x0 + 8.4f * k, y0 + 8.4f * k)
                path.lineTo(x0 + 15.6f * k, y0 + 15.6f * k)
                path.moveTo(x0 + 15.6f * k, y0 + 8.4f * k)
                path.lineTo(x0 + 8.4f * k, y0 + 15.6f * k)
            }
            canvas.drawPath(path, stroke)
        }

        override fun setAlpha(alpha: Int) {}

        override fun setColorFilter(cf: ColorFilter?) {
            fill.colorFilter = cf
            stroke.colorFilter = cf
        }

        @Deprecated("Deprecated in Java")
        override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
    }
}

/** Dialog buttons of the pack (LOOK item 2): text buttons in the accent with a transparent ripple. */
internal class M3eDialogButtons(v: PackValues) : DialogButtonPainter {
    private val accent = intArrayOf(v.colorId("accent", false), v.colorId("accent", true))
    private val content = intArrayOf(v.colorId("text.primary", false), v.colorId("text.primary", true))
    private val cornerDp = v.dp("dialog.button.radius")
    private val disabledAlpha = v.intValue("dialog.button.disabled.alpha")
    private val rippleAlpha = v.intValue("dialog.button.ripple.alpha")

    /** Right-aligned text buttons: the bar's content sits at the end edge and each button keeps its own text width. */
    override fun layout(panel: LinearLayout) {
        val vertical = panel.orientation == LinearLayout.VERTICAL
        panel.gravity = if (vertical) Gravity.END else Gravity.END or Gravity.CENTER_VERTICAL
        for (i in 0 until panel.childCount) {
            val lp = panel.getChildAt(i).layoutParams as? LinearLayout.LayoutParams ?: continue
            lp.width = LinearLayout.LayoutParams.WRAP_CONTENT
            lp.weight = 0f
            if (vertical) lp.gravity = Gravity.END
        }
    }

    override fun accent(res: Resources): Int = res.getColor(accent[if (res.isNight()) 1 else 0], null)

    override fun content(res: Resources): Int = res.getColor(content[if (res.isNight()) 1 else 0], null)

    /** The accent when enabled, the content colour at the disabled alpha (Material's 38 %) when disabled. */
    override fun textColors(accent: Int, content: Int): ColorStateList = ColorStateList(
        arrayOf(intArrayOf(-android.R.attr.state_enabled), intArrayOf()),
        intArrayOf((content and 0xffffff) or (disabledAlpha shl 24), accent),
    )

    override fun ripple(density: Float, accent: Int): Drawable {
        val mask = GradientDrawable().apply {
            setColor(0xff000000.toInt())
            cornerRadius = cornerDp * density
        }
        return RippleDrawable(ColorStateList.valueOf((accent and 0xffffff) or (rippleAlpha shl 24)), null, mask)
    }
}

/** List headers of the pack (LOOK item 5): the accent colour, Label Large. */
internal class M3eHeaders(v: PackValues) : HeaderPainter {
    private val accent = intArrayOf(v.colorId("accent", false), v.colorId("accent", true))
    override val sizeSp: Float = v.sp("header.size")
    override val weight: Int = v.intValue("header.weight")

    override fun color(res: Resources): Int = res.getColor(accent[if (res.isNight()) 1 else 0], null)
}

/** The page title of the pack (LOOK item 3): Display Small Emphasized, and the collapsed Title Large Emphasized. */
internal class M3eTitle(v: PackValues) : TitlePainter {
    private val sizeSp = v.sp("title.size")
    private val collapsedSp = v.sp("title.collapsed.size")
    private val weight = v.intValue("title.weight")

    override fun style(tv: TextView, collapsed: Boolean) {
        tv.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, if (collapsed) collapsedSp else sizeSp)
        tv.typeface = android.graphics.Typeface.create(tv.typeface, weight, false)
    }
}
