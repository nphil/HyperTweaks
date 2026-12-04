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
 * Xiaomi draws that state as a tint over the whole row (a rectangle, clipped only by the group card). The reference
 * (`settingslib_preference_bg_color`, `settingslib_round_background_selected`) fills a rounded shape with SurfaceContainerHigh for the
 * pressed, selected and activated states. The row's foreground becomes a drawable that does exactly that: one allocation per row view, kept on
 * the view and pointed at again by every bind; colours are read once per colour mode. Any failure switches it off for the life of the process.
 */
internal object LookRowState {
    private const val TAG = "HyperTweaks.Look"
    private const val TAG_DRAWABLE = 0x4854_0003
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
            val own = row.getTag(TAG_DRAWABLE) as? StateDrawable
            if (own != null) {
                own.setFor(res, night)
                if (row.foreground !== own) row.foreground = own
                return
            }
            val old = row.foreground
            val created = StateDrawable(res, night)
            row.setTag(TAG_DRAWABLE, created)
            row.foreground = created
            val state = "applied:was=" + (old?.javaClass?.simpleName ?: "none")
            if (state != reported) {
                reported = state
                HookStatus.look("rowstate", state)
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
        private var on = false
        private var density = 1f
        private var nightKey = -1

        init {
            setFor(res, night)
        }

        fun setFor(res: Resources, night: Boolean) {
            val key = (if (night) 1 else 0) or (res.displayMetrics.densityDpi shl 1)
            if (key == nightKey) return
            nightKey = key
            density = res.displayMetrics.density
            paint.color = res.getColor(if (night) android.R.color.system_surface_container_high_dark else android.R.color.system_surface_container_high_light, null)
            invalidateSelf()
        }

        override fun isStateful(): Boolean = true

        override fun onStateChange(state: IntArray): Boolean {
            var now = false
            for (s in state) if (s == android.R.attr.state_pressed || s == android.R.attr.state_activated || s == android.R.attr.state_selected) now = true
            if (now == on) return false
            on = now
            invalidateSelf()
            return true
        }

        override fun draw(canvas: Canvas) {
            if (!on) return
            val b = bounds
            if (b.isEmpty) return
            box.set(b.left + INSET_X_DP * density, b.top + INSET_Y_DP * density, b.right - INSET_X_DP * density, b.bottom - INSET_Y_DP * density)
            val r = Math.min(RADIUS_DP * density, Math.min(box.width(), box.height()) / 2f)
            canvas.drawRoundRect(box, r, r, paint)
        }

        override fun setAlpha(alpha: Int) {
            paint.alpha = alpha
        }

        override fun setColorFilter(cf: ColorFilter?) {
            paint.colorFilter = cf
        }

        @Deprecated("Deprecated in Java")
        override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
    }
}
