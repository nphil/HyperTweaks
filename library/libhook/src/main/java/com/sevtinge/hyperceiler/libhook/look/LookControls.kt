package com.sevtinge.hyperceiler.libhook.look

import android.content.Context
import android.content.res.TypedArray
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
        // Security Center's build is obfuscated: the names come from the verified table's map (stock names elsewhere).
        val helper = Class.forName(LookNames.cls(HELPER), false, cl)
        val init = helper.getDeclaredMethod(LookNames.member(HELPER, "initResource"), Context::class.java, TypedArray::class.java)
        sliderOn = helper.getDeclaredField(LookNames.member(HELPER, "mSliderOn")).apply { isAccessible = true }
        sliderOff = helper.getDeclaredField(LookNames.member(HELPER, "mSliderOff")).apply { isAccessible = true }
        barOff = helper.getDeclaredField(LookNames.member(HELPER, "mMaskUnCheckedSlideBar")).apply { isAccessible = true }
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
        val p = LookEngine.painters().switches
        val on = p.handle(res, true)
        val offHandle = p.handle(res, false)
        sliderOn?.set(helper, on)
        sliderOff?.set(helper, offHandle)
        // The off track gets the pack's outline (the reference: 2 dp, Outline colour); it fades out as the track turns on.
        val bar = barOff?.get(helper)
        if (bar != null && smooth!!.isInstance(bar)) {
            strokeWidth!!.invoke(bar, p.trackStrokeWidthPx(res))
            strokeColor!!.invoke(bar, p.trackStrokeColor(res))
        }
        if (!reported) {
            reported = true
            HookStatus.look("switch", "applied")
        }
    }
}
