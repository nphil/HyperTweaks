package com.sevtinge.hyperceiler.libhook.look

import android.content.Context
import android.content.res.TypedArray
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable
import com.sevtinge.hyperceiler.common.log.XposedLog
import com.sevtinge.hyperceiler.features.look.HookRegistrar
import com.sevtinge.hyperceiler.libhook.base.HookStatus
import io.github.lingqiqi5211.ezhooktool.xposed.dsl.createHook
import java.lang.reflect.Field
import java.lang.reflect.Method

/**
 * HYPERTWEAKS: LOOK item 2, the switch handle (Material 3: a check in the handle when on, an X when off).
 *
 * Xiaomi's switch (`SlidingSwitch`, `SlidingSwitchCompat`, `SlidingButton`) draws its handle from two private drawables of the shared helper
 * (`SlidingButtonHelper.mSliderOn` / `mSliderOff`) that are read when the widget is created. At that creation point
 * (`SlidingButtonHelper.initResource`, once per switch view, never per frame) both are replaced by one small drawable of ours: a circle in
 * the palette colour (on: OnPrimary, off: Outline) with a check or an X in it (on: Primary, off: SurfaceContainerHighest). The widget class,
 * its state, touch handling, animation and accessibility are untouched; the handle's size and position come from the table (handle 24 dp,
 * track 52 dp), exactly as before. A view is created again on a colour mode change, so the colours are read once per view.
 * Any failure switches the item off for the life of the process and never reaches Settings.
 */
internal object LookControls {
    private const val TAG = "HyperTweaks.Look"
    private const val HELPER = "miuix.slidingwidget.widget.SlidingButtonHelper"

    @Volatile
    private var off = false
    private var sliderOn: Field? = null
    private var sliderOff: Field? = null
    private var barOff: Field? = null
    private var strokeWidth: Method? = null
    private var strokeColor: Method? = null
    private var smooth: Class<*>? = null
    private var reported = false

    fun install(cl: ClassLoader): Boolean {
        HookRegistrar.require("SWITCH_CREATED")
        val helper = Class.forName(HELPER, false, cl)
        val init = helper.getDeclaredMethod("initResource", Context::class.java, TypedArray::class.java)
        sliderOn = helper.getDeclaredField("mSliderOn").apply { isAccessible = true }
        sliderOff = helper.getDeclaredField("mSliderOff").apply { isAccessible = true }
        barOff = helper.getDeclaredField("mMaskUnCheckedSlideBar").apply { isAccessible = true }
        // The off track is a kit SmoothContainerDrawable2 (rounded clip around the bar colour) that can draw its own stroke inside its bounds and
        // fades it with the track's alpha.
        smooth = Class.forName("miuix.smooth.SmoothContainerDrawable2", false, cl).also {
            strokeWidth = it.getMethod("setStrokeWidth", Int::class.javaPrimitiveType)
            strokeColor = it.getMethod("setStrokeColor", Int::class.javaPrimitiveType)
        }
        init.createHook {
            after { param ->
                if (!off && LookEngine.live()) {
                    try {
                        swap(param.thisObject, param.args[0] as Context)
                    } catch (t: Throwable) {
                        off = true
                        XposedLog.e(TAG, "switch swap failed", t)
                        HookStatus.look("switch", "failed:" + t.javaClass.simpleName)
                    }
                }
            }
        }
        HookStatus.look("switch", "waiting")
        return true
    }

    private fun swap(helper: Any?, context: Context) {
        if (helper == null) return
        val res = context.resources
        val night = (res.configuration.uiMode and 0x30) == 0x20
        val density = res.displayMetrics.density
        val on = Handle(
            true, density,
            res.getColor(if (night) android.R.color.system_on_primary_dark else android.R.color.system_on_primary_light, null),
            res.getColor(if (night) android.R.color.system_primary_dark else android.R.color.system_primary_light, null),
        )
        val offHandle = Handle(
            false, density,
            res.getColor(if (night) android.R.color.system_outline_dark else android.R.color.system_outline_light, null),
            res.getColor(if (night) android.R.color.system_surface_container_highest_dark else android.R.color.system_surface_container_highest_light, null),
        )
        sliderOn?.set(helper, on)
        sliderOff?.set(helper, offHandle)
        // The off track gets the Material 3 outline (2 dp, Outline colour); it fades out as the track turns on.
        val bar = barOff?.get(helper)
        if (bar != null && smooth!!.isInstance(bar)) {
            strokeWidth!!.invoke(bar, Math.round(2f * density))
            strokeColor!!.invoke(bar, res.getColor(if (night) android.R.color.system_outline_dark else android.R.color.system_outline_light, null))
        }
        if (!reported) {
            reported = true
            HookStatus.look("switch", "applied")
        }
    }

    /** A circle the size of its bounds with a check (on) or an X (off) 16/24 of its size, strokes 2/24 of it. */
    private class Handle(private val checked: Boolean, density: Float, circle: Int, glyph: Int) : Drawable() {
        private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = circle }
        private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = glyph
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        private val path = Path()
        private val side = 24f * density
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
            val a = if (enabled) 255 else 97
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
