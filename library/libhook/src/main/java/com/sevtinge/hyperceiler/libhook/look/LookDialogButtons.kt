package com.sevtinge.hyperceiler.libhook.look

import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import com.sevtinge.hyperceiler.common.log.XposedLog
import com.sevtinge.hyperceiler.features.look.HookRegistrar
import com.sevtinge.hyperceiler.libhook.base.HookStatus
import io.github.lingqiqi5211.ezhooktool.xposed.dsl.createHook

/**
 * HYPERTWEAKS: LOOK item 2, dialog buttons as right-aligned text buttons (Settings dialogs).
 *
 * Xiaomi's button bar (`DialogButtonPanel`) writes the width, weight and margins of its buttons every time it is measured, so the change is
 * made right after that step (`handleButtonLayout`, which runs when the bar is measured, not per frame): the bar's gravity is the end
 * edge, each button keeps its own text width, its filled background becomes a transparent ripple and its text takes the palette primary
 * colour (light or dark by configuration). Only properties of views that exist are set; no view is added, removed or moved. A failure
 * switches the change off for the life of the process and never reaches Settings.
 */
internal object LookDialogButtons {
    private const val TAG = "HyperTweaks.Look"
    private const val PANEL = "miuix.appcompat.internal.widget.DialogButtonPanel"
    private const val CORNER_DP = 20f

    @Volatile
    private var off = false

    fun install(cl: ClassLoader): Boolean {
        HookRegistrar.require("DIALOG_BUTTONS")
        val cls = Class.forName(PANEL, false, cl)
        val m = cls.getDeclaredMethod("handleButtonLayout", Int::class.javaPrimitiveType)
        m.createHook {
            after { param ->
                if (!off && LookEngine.live()) {
                    try {
                        (param.thisObject as? LinearLayout)?.let { patch(it) }
                    } catch (t: Throwable) {
                        off = true
                        XposedLog.e(TAG, "dialog buttons failed", t)
                        HookStatus.look("dialogbuttons", "failed:" + t.javaClass.simpleName)
                    }
                }
            }
        }
        HookStatus.look("dialogbuttons", "waiting")
        return true
    }

    private fun patch(panel: LinearLayout) {
        val res = panel.resources
        val night = (res.configuration.uiMode and 0x30) == 0x20
        val primary = res.getColor(if (night) android.R.color.system_primary_dark else android.R.color.system_primary_light, null)
        val vertical = panel.orientation == LinearLayout.VERTICAL
        panel.gravity = if (vertical) Gravity.END else Gravity.END or Gravity.CENTER_VERTICAL
        for (i in 0 until panel.childCount) {
            val b = panel.getChildAt(i)
            val lp = b.layoutParams as? LinearLayout.LayoutParams ?: continue
            lp.width = LinearLayout.LayoutParams.WRAP_CONTENT
            lp.weight = 0f
            if (vertical) lp.gravity = Gravity.END
            if (b is TextView) {
                b.setTextColor(primary)
                if (b.getTag(TAG_KEY) != primary) {
                    b.setTag(TAG_KEY, primary)
                    b.background = ripple(res.displayMetrics.density, primary)
                }
            }
        }
        if (!reported) {
            reported = true
            HookStatus.look("dialogbuttons", "applied")
        }
    }

    private var reported = false
    private const val TAG_KEY = 0x4854_0002

    private fun ripple(density: Float, color: Int): RippleDrawable {
        val mask = GradientDrawable().apply {
            setColor(0xff000000.toInt())
            cornerRadius = CORNER_DP * density
        }
        return RippleDrawable(ColorStateList.valueOf((color and 0xffffff) or 0x1f000000), null, mask)
    }
}
