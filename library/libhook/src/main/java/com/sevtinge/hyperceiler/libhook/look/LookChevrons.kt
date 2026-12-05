package com.sevtinge.hyperceiler.libhook.look

import android.widget.ImageView
import com.sevtinge.hyperceiler.common.log.XposedLog
import com.sevtinge.hyperceiler.libhook.base.HookStatus
import com.sevtinge.hyperceiler.libhook.look.painter.PackDrawable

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

    @Volatile
    private var off = false
    private var detailId = -1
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
        val gear = button.getTag(TAG_GEAR) as? PackDrawable ?: LookEngine.painters().icons.detailsIcon(res).also { button.setTag(TAG_GEAR, it) }
        gear.refresh(res)
        if (button.drawable !== gear) button.setImageDrawable(gear)
        if (!reported) {
            reported = true
            HookStatus.look("chevrons", "applied")
        }
    }
}
