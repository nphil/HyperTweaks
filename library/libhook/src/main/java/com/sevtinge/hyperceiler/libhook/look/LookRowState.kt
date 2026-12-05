package com.sevtinge.hyperceiler.libhook.look

import android.content.res.Resources
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.view.View
import com.sevtinge.hyperceiler.common.log.XposedLog
import com.sevtinge.hyperceiler.libhook.base.HookStatus

/**
 * HYPERTWEAKS: LOOK item 7, the selected and pressed row of the Settings main list (a T3 object swap, riding on the icon item's row bind).
 *
 * Xiaomi draws that state as a tint over the whole row (a foreground drawable, `CardStateDrawable`: a rectangle, clipped only by the group
 * card, drawn over the row's text and icon). The reference gives the selected row of the two-pane list the page colour (SurfaceContainer) in
 * a rounded shape of 28 dp (`settingslib_round_background_selected`) and the pressed row SurfaceContainerHigh (`settingslib_preference_bg_color`).
 * Our drawable does that behind the row's content: it is a layer above the row's own background, and the stock foreground is removed. One
 * allocation per row view, kept on the view and put back by every bind (the stock bind may set a background again); colours are read once per
 * colour mode. Any failure switches it off for the life of the process.
 */
internal object LookRowState {
    private const val TAG = "HyperTweaks.Look"
    private const val TAG_DRAWABLE = 0x4854_0003
    private const val TAG_LAYERS = 0x4854_0004
    private const val RADIUS_DP = 28f
    private const val INSET_X_DP = 8f
    private const val INSET_Y_DP = 4f

    @Volatile
    private var off = false
    private var reported = ""

    /** Main thread, from a row bind of the main list. */
    fun apply(row: View) {
        if (off) return
        try {
            val res = row.resources
            val night = (res.configuration.uiMode and 0x30) == 0x20
            var own = row.getTag(TAG_DRAWABLE) as? StateDrawable
            val first = own == null
            if (own == null) {
                own = StateDrawable(res, night)
                row.setTag(TAG_DRAWABLE, own)
            } else {
                own.setFor(res, night)
            }
            if (row.foreground != null) row.foreground = null
            val layers = row.getTag(TAG_LAYERS)
            if (layers == null || row.background !== layers) {
                val base = row.background
                val made = if (base == null) android.graphics.drawable.LayerDrawable(arrayOf<Drawable>(own)) else android.graphics.drawable.LayerDrawable(arrayOf(base, own))
                // Stack: each layer keeps the view's bounds (nest mode would inset ours by the padding of the stock background).
                made.paddingMode = android.graphics.drawable.LayerDrawable.PADDING_MODE_STACK
                row.setTag(TAG_LAYERS, made)
                row.background = made
            }
            if (first) {
                val state = "applied"
                if (state != reported) {
                    reported = state
                    HookStatus.look("rowstate", state)
                }
            }
        } catch (t: Throwable) {
            off = true
            XposedLog.e(TAG, "row state failed", t)
            HookStatus.look("rowstate", "failed:" + t.javaClass.simpleName)
        }
    }

    private class StateDrawable(res: Resources, night: Boolean) : Drawable() {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val box = RectF()
        private var mode = 0
        private var density = 1f
        private var nightKey = -1
        private val selectedColor = Paint(Paint.ANTI_ALIAS_FLAG)

        init {
            setFor(res, night)
        }

        fun setFor(res: Resources, night: Boolean) {
            val key = (if (night) 1 else 0) or (res.displayMetrics.densityDpi shl 1)
            if (key == nightKey) return
            nightKey = key
            density = res.displayMetrics.density
            paint.color = res.getColor(if (night) android.R.color.system_surface_container_high_dark else android.R.color.system_surface_container_high_light, null)
            selectedColor.color = res.getColor(if (night) android.R.color.system_surface_container_dark else android.R.color.system_surface_container_light, null)
            invalidateSelf()
        }

        override fun isStateful(): Boolean = true

        override fun onStateChange(state: IntArray): Boolean {
            var now = 0
            for (s in state) {
                if (s == android.R.attr.state_pressed) now = 2
                else if ((s == android.R.attr.state_activated || s == android.R.attr.state_selected) && now == 0) now = 1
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
            box.set(b.left + INSET_X_DP * density, b.top + INSET_Y_DP * density, b.right - INSET_X_DP * density, b.bottom - INSET_Y_DP * density)
            val r = Math.min(RADIUS_DP * density, Math.min(box.width(), box.height()) / 2f)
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
