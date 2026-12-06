package com.sevtinge.hyperceiler.libhook.look.pack.material3e

import android.content.res.ColorStateList
import android.content.res.Resources
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.drawable.GradientDrawable
import android.util.DisplayMetrics
import android.util.TypedValue
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.sevtinge.hyperceiler.features.look.PackValues
import com.sevtinge.hyperceiler.libhook.look.painter.BatteryGlyph
import com.sevtinge.hyperceiler.libhook.look.painter.BatteryPainter
import com.sevtinge.hyperceiler.libhook.look.painter.RecentsPainter
import com.sevtinge.hyperceiler.libhook.look.painter.SharePainter
import com.sevtinge.hyperceiler.libhook.look.painter.isNight

private fun dpPx(dp: Float, dm: DisplayMetrics): Float = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, dp, dm)

/** B12h: recents in the reference's sizes: 48 dp app icon, 14 sp title, a 48 dp clear-all pill in the surface colour with a 28 dp radius. */
internal class M3eRecents(v: PackValues) : RecentsPainter {
    private val iconDp = v.dp("recents.icon.size")
    private val titleSp = v.sp("recents.header.title.size")
    private val clearDp = v.dp("recents.clear.height")
    private val clearRadiusDp = v.dp("recents.clear.radius")
    private val clearSp = v.sp("recents.clear.text.size")
    private val text = IntArray(2) { v.colorId("recents.text", it == 1) }
    private val fill = IntArray(2) { v.colorId("recents.clear.fill", it == 1) }

    override fun header(icon: View?, title: TextView?) {
        val res = (title ?: icon)?.resources ?: return
        val lp = icon?.layoutParams
        if (icon != null && lp != null) {
            val px = dpPx(iconDp, res.displayMetrics).toInt()
            lp.width = px
            lp.height = px
            icon.layoutParams = lp
        }
        if (title != null) {
            title.setTextSize(TypedValue.COMPLEX_UNIT_SP, titleSp)
            title.setTextColor(res.getColor(text[if (res.isNight()) 1 else 0], null))
        }
    }

    override fun clearAll(pill: LinearLayout) {
        val res = pill.resources
        val night = if (res.isNight()) 1 else 0
        pill.background = GradientDrawable().apply {
            setColor(res.getColor(fill[night], null))
            cornerRadius = dpPx(clearRadiusDp, res.displayMetrics)
        }
        pill.layoutParams?.let {
            it.height = dpPx(clearDp, res.displayMetrics).toInt()
            pill.layoutParams = it
        }
        val ink = res.getColor(text[night], null)
        for (i in 0 until pill.childCount) {
            when (val c = pill.getChildAt(i)) {
                is TextView -> {
                    c.setTextSize(TypedValue.COMPLEX_UNIT_SP, clearSp)
                    c.setTextColor(ink)
                }
                is ImageView -> c.imageTintList = ColorStateList.valueOf(ink)
            }
        }
    }
}

/** B12k: the share sheet content in the reference's fill with 28 dp top corners. */
internal class M3eShare(v: PackValues) : SharePainter {
    private val radiusDp = v.dp("share.sheet.radius")
    private val fill = IntArray(2) { v.colorId("share.sheet.fill", it == 1) }

    override fun sheet(content: View) {
        val res = content.resources
        val r = dpPx(radiusDp, res.displayMetrics)
        content.background = GradientDrawable().apply {
            setColor(res.getColor(fill[if (res.isNight()) 1 else 0], null))
            cornerRadii = floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f)
        }
        content.clipToOutline = true
    }
}

/** B12j: the status bar battery in the reference's shape: a rounded body with the level as a fill, a terminal, a bolt while charging. */
internal class M3eBattery(v: PackValues) : BatteryPainter {
    private val widthDp = v.dp("battery.width")
    private val heightDp = v.dp("battery.height")
    private val low = IntArray(2) { v.colorId("battery.low", it == 1) }
    private val saver = IntArray(2) { v.colorId("battery.saver", it == 1) }

    override fun glyph(res: Resources): BatteryGlyph {
        val n = if (res.isNight()) 1 else 0
        return PixelBattery(
            dpPx(widthDp, res.displayMetrics), dpPx(heightDp, res.displayMetrics),
            res.getColor(low[n], null), res.getColor(saver[n], null),
        )
    }
}

private class PixelBattery(private val w: Float, private val h: Float, private val lowColor: Int, private val saverColor: Int) : BatteryGlyph() {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val body = RectF()
    private val bolt = Path()
    private var level = 0
    private var charging = false
    private var powerSave = false
    private var low = false
    private var tint = Color.WHITE

    override fun set(level: Int, charging: Boolean, powerSave: Boolean, low: Boolean, tint: Int) {
        if (this.level == level && this.charging == charging && this.powerSave == powerSave && this.low == low && this.tint == tint) return
        this.level = level
        this.charging = charging
        this.powerSave = powerSave
        this.low = low
        this.tint = tint
        invalidateSelf()
    }

    override fun getIntrinsicWidth(): Int = Math.ceil(w.toDouble()).toInt()
    override fun getIntrinsicHeight(): Int = Math.ceil(h.toDouble()).toInt()

    override fun draw(canvas: Canvas) {
        val b = bounds
        if (b.isEmpty) return
        val sx = b.width() / w
        val sy = b.height() / h
        val save = canvas.save()
        canvas.translate(b.left.toFloat(), b.top.toFloat())
        canvas.scale(sx, sy)
        val term = w * 0.07f
        val r = h * 0.28f
        body.set(0f, 0f, w - term - w * 0.02f, h)
        val accent = when {
            powerSave -> saverColor
            low && !charging -> lowColor
            else -> tint
        }
        paint.style = Paint.Style.FILL
        paint.color = tint
        paint.alpha = 77
        canvas.drawRoundRect(body, r, r, paint)
        // the terminal
        val ty = h * 0.3f
        canvas.drawRoundRect(RectF(body.right + w * 0.02f, ty, w, h - ty), term / 2f, term / 2f, paint)
        // the level, clipped to the body so its corners follow the body's
        val clip = canvas.save()
        val shape = Path().apply { addRoundRect(body, r, r, Path.Direction.CW) }
        canvas.clipPath(shape)
        paint.color = accent
        paint.alpha = 255
        canvas.drawRect(0f, 0f, body.right * level.coerceIn(0, 100) / 100f, h, paint)
        canvas.restoreToCount(clip)
        if (charging) {
            val cx = body.centerX()
            val u = h / 12f
            bolt.rewind()
            bolt.moveTo(cx + 0.6f * u, 1.8f * u)
            bolt.lineTo(cx - 2.2f * u, 6.6f * u)
            bolt.lineTo(cx - 0.2f * u, 6.6f * u)
            bolt.lineTo(cx - 0.8f * u, 10.2f * u)
            bolt.lineTo(cx + 2.2f * u, 5.2f * u)
            bolt.lineTo(cx + 0.2f * u, 5.2f * u)
            bolt.close()
            // the bolt is drawn in the opposite of the fill so it reads on both the filled and the empty part
            paint.color = if (Color.luminance(accent) > 0.5f) Color.BLACK else Color.WHITE
            paint.alpha = 255
            canvas.drawPath(bolt, paint)
        }
        canvas.restoreToCount(save)
    }

    override fun setAlpha(alpha: Int) {}
    override fun setColorFilter(colorFilter: ColorFilter?) {}
    @Deprecated("Drawable API")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}
