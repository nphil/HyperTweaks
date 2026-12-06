package com.sevtinge.hyperceiler.libhook.look.pack.material3e

import android.content.res.Resources
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable
import com.sevtinge.hyperceiler.features.look.PackValues
import com.sevtinge.hyperceiler.libhook.look.painter.UnlockPainter
import com.sevtinge.hyperceiler.libhook.look.painter.isNight
import kotlin.math.min

/**
 * The PIN pad in the reference (Pixel's bouncer): a round key in a surface container colour that changes to the primary colour while
 * held (the shape never changes), the digit in the on-surface colour (on-primary while held) in the pack's font. Visual only.
 */
internal class M3eUnlock(v: PackValues) : UnlockPainter {
    private val fillId = IntArray(2) { v.colorId("unlock.pin.key.fill", it == 1) }
    private val pressedId = IntArray(2) { v.colorId("unlock.pin.key.pressed", it == 1) }
    private val digitId = IntArray(2) { v.colorId("unlock.pin.digit.color", it == 1) }
    private val digitPressedId = IntArray(2) { v.colorId("unlock.pin.digit.pressed", it == 1) }

    override val digitWeight: Int = v.intValue("unlock.pin.digit.weight")

    override fun digitColor(res: Resources, pressed: Boolean): Int =
        res.getColor((if (pressed) digitPressedId else digitId)[if (res.isNight()) 1 else 0], null)

    override fun keyFill(res: Resources): Int = res.getColor(fillId[if (res.isNight()) 1 else 0], null)

    override fun keyBackground(res: Resources): Drawable {
        val n = if (res.isNight()) 1 else 0
        return KeyDrawable(res.getColor(fillId[n], null), res.getColor(pressedId[n], null), MAX_KEY_DP * res.displayMetrics.density)
    }

    /**
     * One key: a circle no wider than the key's box (84 dp at most, the reference's largest key). Held keys are the same circle with the
     * pressed colour; the shape never changes.
     */
    private class KeyDrawable(private val fill: Int, private val held: Int, private val maxSize: Float) : Drawable() {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private var down = false

        override fun isStateful(): Boolean = true

        override fun onStateChange(state: IntArray): Boolean {
            var pressed = false
            var enabled = false
            for (s in state) {
                if (s == android.R.attr.state_pressed) pressed = true else if (s == android.R.attr.state_enabled) enabled = true
            }
            val now = pressed && enabled
            if (now == down) return false
            down = now
            return true
        }

        override fun draw(canvas: Canvas) {
            val b = bounds
            val d = min(min(b.width().toFloat(), b.height().toFloat()), maxSize)
            if (d <= 0f) return
            val cx = b.exactCenterX()
            val cy = b.exactCenterY()
            paint.color = if (down) held else fill
            canvas.drawCircle(cx, cy, d / 2f, paint)
        }

        override fun setAlpha(alpha: Int) {
            paint.alpha = alpha
        }

        override fun setColorFilter(filter: ColorFilter?) {
            paint.colorFilter = filter
        }

        @Deprecated("Deprecated in Java")
        override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
    }

    private companion object {
        const val MAX_KEY_DP = 84f
    }
}
