package com.sevtinge.hyperceiler.libhook.look.pack.material3e

import android.content.res.Resources
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import com.sevtinge.hyperceiler.features.look.PackValues
import com.sevtinge.hyperceiler.libhook.look.painter.PackDrawable
import com.sevtinge.hyperceiler.libhook.look.painter.VolumePainter
import com.sevtinge.hyperceiler.libhook.look.painter.isNight

/**
 * The volume panel's slider in the reference: the unfilled column is the highest surface container, the filled part is the primary
 * colour, and the icon is the highest surface container on the fill and the primary colour on the unfilled column. The colours are
 * read through the view's own Resources, so the palette overlay and the day or night mode apply.
 */
internal class M3eVolume(v: PackValues) : VolumePainter {
    private val trackId = IntArray(2) { v.colorId("volume.track", it == 1) }
    private val fillId = IntArray(2) { v.colorId("volume.fill", it == 1) }
    private val iconId = IntArray(2) { v.colorId("volume.icon", it == 1) }

    override fun track(res: Resources): PackDrawable = Flat(trackId, res)

    override fun fill(res: Resources): PackDrawable = Flat(fillId, res)

    override fun iconColor(res: Resources, onFill: Boolean): Int =
        res.getColor((if (onFill) iconId else fillId)[if (res.isNight()) 1 else 0], null)

    /** One flat colour over the view's bounds (the view's outline gives it its shape). */
    private class Flat(private val ids: IntArray, res: Resources) : PackDrawable() {
        private val paint = Paint()
        private var mode = -1

        init {
            refresh(res)
        }

        override fun refresh(res: Resources) {
            val night = if (res.isNight()) 1 else 0
            if (night == mode) return
            mode = night
            paint.color = res.getColor(ids[night], null)
            invalidateSelf()
        }

        override fun draw(canvas: Canvas) {
            canvas.drawRect(bounds, paint)
        }

        override fun setAlpha(alpha: Int) {
            paint.alpha = alpha
        }

        override fun setColorFilter(colorFilter: ColorFilter?) {
            paint.colorFilter = colorFilter
        }

        @Deprecated("Deprecated in Java")
        override fun getOpacity(): Int = PixelFormat.OPAQUE
    }
}
