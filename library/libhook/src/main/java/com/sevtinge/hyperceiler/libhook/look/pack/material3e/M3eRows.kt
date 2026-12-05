package com.sevtinge.hyperceiler.libhook.look.pack.material3e

import android.content.res.Resources
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.drawable.GradientDrawable
import android.view.View
import com.sevtinge.hyperceiler.features.look.PackValues
import com.sevtinge.hyperceiler.libhook.look.painter.PackDrawable
import com.sevtinge.hyperceiler.libhook.look.painter.PackOutline
import com.sevtinge.hyperceiler.libhook.look.painter.RowPainter
import com.sevtinge.hyperceiler.libhook.look.painter.RowStatePainter
import com.sevtinge.hyperceiler.libhook.look.painter.SearchPainter
import com.sevtinge.hyperceiler.libhook.look.painter.isNight

/** HYPERTWEAKS: the rows of the material3e pack: each row its own card (LOOK item 1), the state of the selected row and the search bar (item 7). */
internal class M3eRows(v: PackValues) : RowPainter {
    private val outerDp = v.dp("card.radius.outer")
    private val jointDp = v.dp("card.radius.joint")
    private val gapDp = v.dp("card.gap")
    private val light = v.colorId("card.fill", false)
    private val dark = v.colorId("card.fill", true)

    override fun fillColor(res: Resources): Int = res.getColor(if (res.isNight()) dark else light, null)

    override fun outline(position: Int, density: Float): PackOutline = CardOutline(position, density, outerDp, jointDp, gapDp)

    /** One per row type and density: ends and joints with their own radii, and half the gap off each joint side so two rows are a gap apart. */
    private class CardOutline(private val type: Int, density: Float, outerDp: Float, jointDp: Float, gapDp: Float) : PackOutline() {
        private val outer = outerDp * density
        private val joint = jointDp * density
        private val half = gapDp * density / 2f
        private val path = Path()
        private val radii = FloatArray(8)

        override fun getOutline(view: View, outline: Outline) {
            val w = view.width
            val h = view.height
            if (w <= 0 || h <= 0) {
                outline.setEmpty()
                return
            }
            val top = if (type == 1 || type == 2) outer else joint
            val bottom = if (type == 1 || type == 4) outer else joint
            radii[0] = top; radii[1] = top; radii[2] = top; radii[3] = top
            radii[4] = bottom; radii[5] = bottom; radii[6] = bottom; radii[7] = bottom
            path.reset()
            path.addRoundRect(
                0f, if (type == 3 || type == 4) half else 0f, w.toFloat(), h - if (type == 2 || type == 3) half else 0f,
                radii, Path.Direction.CW,
            )
            outline.setPath(path)
        }
    }
}

internal class M3eRowState(v: PackValues) : RowStatePainter {
    private val radiusDp = v.dp("rowstate.radius")
    private val insetXDp = v.dp("rowstate.inset.x")
    private val insetYDp = v.dp("rowstate.inset.y")
    private val pressed = intArrayOf(v.colorId("rowstate.pressed", false), v.colorId("rowstate.pressed", true))
    private val selected = intArrayOf(v.colorId("rowstate.selected", false), v.colorId("rowstate.selected", true))

    override fun create(res: Resources): PackDrawable = StateDrawable(res)

    private inner class StateDrawable(res: Resources) : PackDrawable() {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val box = RectF()
        private var mode = 0
        private var density = 1f
        private var nightKey = -1
        private val selectedColor = Paint(Paint.ANTI_ALIAS_FLAG)

        init {
            refresh(res)
        }

        override fun refresh(res: Resources) {
            val night = res.isNight()
            val key = (if (night) 1 else 0) or (res.displayMetrics.densityDpi shl 1)
            if (key == nightKey) return
            nightKey = key
            density = res.displayMetrics.density
            val n = if (night) 1 else 0
            paint.color = res.getColor(pressed[n], null)
            selectedColor.color = res.getColor(selected[n], null)
            invalidateSelf()
        }

        override fun isStateful(): Boolean = true

        override fun onStateChange(state: IntArray): Boolean {
            var now = 0
            for (s in state) {
                if (s == android.R.attr.state_pressed) now = 2
                else if ((s == android.R.attr.state_activated || s == android.R.attr.state_selected || s == android.R.attr.state_checked) && now == 0) now = 1
            }
            if (now == mode) return false
            mode = now
            invalidateSelf()
            return true
        }

        override fun draw(canvas: Canvas) {
            if (mode == 0) return
            val b = bounds
            if (b.isEmpty) return
            box.set(b.left + insetXDp * density, b.top + insetYDp * density, b.right - insetXDp * density, b.bottom - insetYDp * density)
            val r = Math.min(radiusDp * density, Math.min(box.width(), box.height()) / 2f)
            canvas.drawRoundRect(box, r, r, if (mode == 2) paint else selectedColor)
        }

        override fun setAlpha(alpha: Int) {
            paint.alpha = alpha
            selectedColor.alpha = alpha
        }

        override fun setColorFilter(cf: ColorFilter?) {
            paint.colorFilter = cf
        }

        @Deprecated("Deprecated in Java")
        override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
    }
}

internal class M3eSearch(v: PackValues) : SearchPainter {
    private val radiusDp = v.dp("search.radius")
    private val strokeDp = v.dp("search.stroke.width")
    private val fill = intArrayOf(v.colorId("search.fill", false), v.colorId("search.fill", true))
    private val line = intArrayOf(v.colorId("search.stroke", false), v.colorId("search.stroke", true))

    override fun apply(bar: View, res: Resources): String {
        val n = if (res.isNight()) 1 else 0
        val density = res.displayMetrics.density
        val fillColor = res.getColor(fill[n], null)
        val lineColor = res.getColor(line[n], null)
        bar.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radiusDp * density
            setColor(fillColor)
            setStroke(Math.max(1, Math.round(strokeDp * density)), lineColor)
        }
        return "applied:fill=#%06x,stroke=#%06x".format(fillColor and 0xffffff, lineColor and 0xffffff)
    }
}
