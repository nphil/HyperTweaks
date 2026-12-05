package com.sevtinge.hyperceiler.libhook.look

import android.content.res.Resources
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable
import android.widget.ImageView
import androidx.core.graphics.PathParser
import com.sevtinge.hyperceiler.common.log.XposedLog
import com.sevtinge.hyperceiler.libhook.base.HookStatus

/**
 * HYPERTWEAKS: LOOK item 4, no circled chevron: the Wi-Fi row's details button.
 *
 * Every Wi-Fi network row (saved, available, connected) has a round button with a chevron in a ring that opens the network's details
 * (`preference_detail`). Xiaomi sets its visibility, state and click handler on every bind; this item only changes the picture it shows. On
 * the same bind (ROW_BOUND) the button gets a plain gear glyph (Material Symbols "settings", 24 dp, OnSurfaceVariant), the reference's
 * details icon. The button stays, and so does what it does. The drawable is one per button view, put back by every bind. The plain trailing
 * chevrons of the other rows are not circled and stay as they are.
 * Any failure switches the item off for the life of the process and never reaches Settings.
 */
internal object LookChevrons {
    private const val TAG = "HyperTweaks.Look"
    private const val TAG_GEAR = 0x4854_0020
    private const val DP = 24f

    @Volatile
    private var off = false
    private var detailId = -1
    private var path: Path? = null
    private var reported = false

    fun install(cl: ClassLoader): Boolean {
        if (!LookBind.after(cl) { view, _, _ ->
                if (!off && LookEngine.live()) {
                    try {
                        row(view)
                    } catch (t: Throwable) {
                        off = true
                        XposedLog.e(TAG, "details button failed", t)
                        HookStatus.look("chevrons", "failed:" + t.javaClass.simpleName)
                    }
                }
            }
        ) return false
        HookStatus.look("chevrons", "waiting")
        return true
    }

    private fun row(view: android.view.View) {
        val res = view.resources
        if (detailId == -1) detailId = res.getIdentifier("preference_detail", "id", "com.android.settings")
        if (detailId == 0) return
        val button = view.findViewById<ImageView>(detailId) ?: return
        if (button.visibility != android.view.View.VISIBLE) return
        val gear = button.getTag(TAG_GEAR) as? Gear ?: Gear(glyph(), res).also { button.setTag(TAG_GEAR, it) }
        gear.set(res)
        if (button.drawable !== gear) button.setImageDrawable(gear)
        if (!reported) {
            reported = true
            HookStatus.look("chevrons", "applied")
        }
    }

    private fun glyph(): Path = path ?: PathParser.createPathFromPathData(LookGlyphs.PATHS.getValue("settings")).also { path = it }

    private class Gear(private val glyph: Path, res: Resources) : Drawable() {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private var key = -1
        private var side = 0f

        init {
            set(res)
        }

        fun set(res: Resources) {
            val night = (res.configuration.uiMode and 0x30) == 0x20
            val k = (if (night) 1 else 0) or (res.displayMetrics.densityDpi shl 1)
            if (k == key) return
            key = k
            side = DP * res.displayMetrics.density
            paint.color = res.getColor(if (night) android.R.color.system_on_surface_variant_dark else android.R.color.system_on_surface_variant_light, null)
            invalidateSelf()
        }

        override fun getIntrinsicWidth(): Int = Math.round(side)
        override fun getIntrinsicHeight(): Int = Math.round(side)

        override fun draw(canvas: Canvas) {
            val b = bounds
            if (b.isEmpty) return
            // The glyph is on a 960 grid (Material Symbols); one scale and one translate, no allocation.
            val side = Math.min(b.width(), b.height()).toFloat()
            val k = side / (LookGlyphs.GRID["settings"] ?: 960f)
            canvas.save()
            canvas.translate(b.exactCenterX() - side / 2f, b.exactCenterY() - side / 2f)
            canvas.scale(k, k)
            canvas.drawPath(glyph, paint)
            canvas.restore()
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
