package com.sevtinge.hyperceiler.libhook.look.pack.material3e

import android.animation.ValueAnimator
import android.content.res.Resources
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.view.animation.PathInterpolator
import com.sevtinge.hyperceiler.features.look.PackValues
import com.sevtinge.hyperceiler.libhook.look.painter.UnlockPainter
import com.sevtinge.hyperceiler.libhook.look.painter.isNight
import kotlin.math.min

/**
 * The PIN pad in the reference (Pixel's bouncer): a round key in a surface container colour that becomes a rounded square in the
 * primary colour while held, the digit in the on-surface colour (on-primary while held) in the pack's font. Visual only.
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

    /** One key: a circle no wider than the key's box (84 dp at most, the reference's largest key), radius from half to a quarter of its height while held. */
    private class KeyDrawable(private val fill: Int, private val held: Int, private val maxSize: Float) : Drawable() {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val box = RectF()
        private var fraction = ROUND
        private var down = false
        private var anim: ValueAnimator? = null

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
            anim?.cancel()
            val a = ValueAnimator.ofFloat(fraction, if (now) SQUARE else ROUND)
            a.duration = if (now) 100L else 250L
            a.interpolator = EASE
            a.addUpdateListener {
                fraction = it.animatedValue as Float
                invalidateSelf()
            }
            anim = a
            a.start()
            return true
        }

        override fun draw(canvas: Canvas) {
            val b = bounds
            val d = min(min(b.width().toFloat(), b.height().toFloat()), maxSize)
            if (d <= 0f) return
            val cx = b.exactCenterX()
            val cy = b.exactCenterY()
            box.set(cx - d / 2f, cy - d / 2f, cx + d / 2f, cy + d / 2f)
            paint.color = if (down) held else fill
            val r = fraction * d
            canvas.drawRoundRect(box, r, r, paint)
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
        const val ROUND = 0.5f
        const val SQUARE = 0.25f
        val EASE = PathInterpolator(0.2f, 0f, 0f, 1f)
    }
}
