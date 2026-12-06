package com.sevtinge.hyperceiler.libhook.look

import android.graphics.Typeface
import android.util.TypedValue
import android.view.View
import android.widget.TextView
import com.sevtinge.hyperceiler.common.log.XposedLog
import com.sevtinge.hyperceiler.libhook.base.HookStatus
import com.sevtinge.hyperceiler.libhook.look.painter.HeaderPainter
import java.lang.reflect.Method

/**
 * HYPERTWEAKS: LOOK item 5, every list header in the reference style (Primary colour, Label Large, no capital letters).
 *
 * Some pages draw their group headers in Xiaomi's grey capitals (Bluetooth "AVAILABLE DEVICES"), others in the accent: the headers are
 * several layouts. When a header row binds (ROW_BOUND: the adapter's item is a `PreferenceCategory`, once per row on scroll, never per
 * frame) its title view gets one style: Primary, 14 sp, medium weight, no upper-casing. Values are compared before they are set, so a bind
 * that finds the style in place changes nothing.
 * Any failure switches the item off for the life of the process and never reaches Settings.
 */
internal object LookHeaders {
    private const val TAG = "HyperTweaks.Look"
    private const val CATEGORY = "androidx.preference.PreferenceCategory"
    private const val GROUP_ADAPTER = "androidx.preference.PreferenceGroupAdapter"

    @Volatile
    private var off = false
    private var getItem: Method? = null
    private var category: Class<*>? = null
    private var base: Typeface? = null
    private var derived: Typeface? = null
    private var reported = false
    private lateinit var painter: HeaderPainter
    private var colorKey = -1
    private var color = 0

    fun install(cl: ClassLoader): Boolean {
        painter = LookEngine.painters().headers
        category = Class.forName(LookNames.cls(CATEGORY), false, cl)
        getItem = Class.forName(LookNames.cls(GROUP_ADAPTER), false, cl).getMethod(LookNames.member(GROUP_ADAPTER, "getItem"), Int::class.javaPrimitiveType)
        if (!LookBind.after(cl) { view, adapter, position ->
                if (!off && LookEngine.live()) {
                    try {
                        row(view, adapter, position)
                    } catch (t: Throwable) {
                        off = true
                        XposedLog.e(TAG, "header style failed", t)
                        HookStatus.look("headers", "failed:" + t.javaClass.simpleName)
                    }
                }
            }
        ) return false
        HookStatus.look("headers", "waiting")
        return true
    }

    private fun row(view: View, adapter: Any, position: Int) {
        if (!category!!.isInstance(getItem!!.invoke(adapter, position))) return
        val tv = view.findViewById<View>(android.R.id.title) as? TextView ?: return
        val res = view.resources
        val night = (res.configuration.uiMode and 0x30) == 0x20
        val key = (if (night) 1 else 0) or (res.displayMetrics.densityDpi shl 1)
        if (key != colorKey) {
            colorKey = key
            color = painter.color(res)
        }
        if (tv.isAllCaps) tv.isAllCaps = false
        if (tv.currentTextColor != color) tv.setTextColor(color)
        val size = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, painter.sizeSp, res.displayMetrics)
        if (Math.abs(tv.textSize - size) > 0.5f) tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, painter.sizeSp)
        if (tv.letterSpacing != 0f) tv.letterSpacing = 0f
        val now = tv.typeface
        if (now !== derived) {
            if (now !== base) {
                base = now
                derived = Typeface.create(now, painter.weight, false)
            }
            tv.typeface = derived
        }
        if (!reported) {
            reported = true
            HookStatus.look("headers", "applied")
        }
    }
}
