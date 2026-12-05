package com.sevtinge.hyperceiler.libhook.look

import android.content.res.ColorStateList
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import com.sevtinge.hyperceiler.common.log.XposedLog
import com.sevtinge.hyperceiler.features.look.HookRegistrar
import com.sevtinge.hyperceiler.libhook.base.HookStatus
import com.sevtinge.hyperceiler.libhook.look.painter.DialogButtonPainter
import io.github.lingqiqi5211.ezhooktool.xposed.dsl.createHook

/**
 * HYPERTWEAKS: LOOK item 2, dialog buttons as right-aligned text buttons (Settings dialogs).
 *
 * Xiaomi's button bar (`DialogButtonPanel`) writes the width, weight and margins of its buttons every time it is measured, so the change is
 * made right after that step (`handleButtonLayout`, which runs when the bar is measured, not per frame): the bar's gravity is the end
 * edge, each button keeps its own text width, its filled background becomes a transparent ripple and its text takes the palette primary (a disabled button keeps dimmed text)
 * colour (light or dark by configuration). Only properties of views that exist are set; no view is added, removed or moved. A failure
 * switches the change off for the life of the process and never reaches Settings.
 */
internal object LookDialogButtons {
    private const val TAG = "HyperTweaks.Look"
    private const val PANEL = "miuix.appcompat.internal.widget.DialogButtonPanel"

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
        val p = LookEngine.painters().dialogButtons
        val primary = p.accent(res)
        val onSurface = p.content(res)
        val density = res.displayMetrics.density
        val colors = textColors(p, primary, onSurface)
        val vertical = panel.orientation == LinearLayout.VERTICAL
        panel.gravity = if (vertical) Gravity.END else Gravity.END or Gravity.CENTER_VERTICAL
        for (i in 0 until panel.childCount) {
            val b = panel.getChildAt(i)
            val lp = b.layoutParams as? LinearLayout.LayoutParams ?: continue
            lp.width = LinearLayout.LayoutParams.WRAP_CONTENT
            lp.weight = 0f
            if (vertical) lp.gravity = Gravity.END
            if (b is TextView) {
                // A state list, so a disabled button keeps its dimmed text; installed only when it is not the current one (palette change).
                if (b.textColors !== colors) b.setTextColor(colors)
                val applied = b.getTag(TAG_KEY) as? Applied
                if (applied == null || applied.primary != primary || applied.density != density) {
                    b.setTag(TAG_KEY, Applied(primary, density))
                    b.background = p.ripple(density, primary)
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

    /** What the ripple of a button was built for. */
    private class Applied(val primary: Int, val density: Float)

    // Main thread only (the bar is measured there). One list per palette, shared by every button.
    private var listPrimary = 0
    private var listOnSurface = 0
    private var list: ColorStateList? = null

    /** The pack's list for the palette: the engine keeps one, shared by every button (buttons compare it by identity). */
    private fun textColors(p: DialogButtonPainter, primary: Int, onSurface: Int): ColorStateList {
        val have = list
        if (have != null && listPrimary == primary && listOnSurface == onSurface) return have
        val made = p.textColors(primary, onSurface)
        listPrimary = primary
        listOnSurface = onSurface
        list = made
        return made
    }
}
