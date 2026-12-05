package com.sevtinge.hyperceiler.libhook.look

import android.view.View
import com.sevtinge.hyperceiler.common.log.XposedLog
import com.sevtinge.hyperceiler.libhook.base.HookStatus
import com.sevtinge.hyperceiler.libhook.look.painter.PackDrawable

/**
 * HYPERTWEAKS: LOOK item 7, the selected and pressed row of the Settings main list (a T3 object swap, riding on the icon item's row bind).
 *
 * Xiaomi draws that state as a tint over the whole row (a foreground drawable, `CardStateDrawable`: a rectangle, clipped only by the group
 * card, drawn over the row's text and icon). The reference gives the selected row of the two-pane list the page colour (SurfaceContainer) in
 * a rounded shape of 28 dp (`settingslib_round_background_selected`) and the pressed row SurfaceContainerHigh (`settingslib_preference_bg_color`).
 * Our drawable does that behind the row's content: it is a layer above the row's own background, and the stock foreground is removed. One
 * allocation per row view, kept on the view and put back by every bind (the stock bind may set a background again); colours are read once per
 * colour mode. Any failure switches it off for the life of the process.
 */
internal object LookRowState {
    private const val TAG = "HyperTweaks.Look"
    private const val TAG_DRAWABLE = 0x4854_0003

    @Volatile
    private var off = false
    private var reported = ""

    /** Main thread, from a row bind of the main list. */
    fun apply(row: View) {
        if (off) return
        try {
            val res = row.resources
            var own = row.getTag(TAG_DRAWABLE) as? PackDrawable
            val first = own == null
            if (own == null) {
                own = LookEngine.painters().rowState.create(res)
                row.setTag(TAG_DRAWABLE, own)
            } else {
                own.refresh(res)
            }
            if (row.foreground != null) row.foreground = null
            RowBg.of(row).setState(own)
            // a layer put into a LayerDrawable is not told the view's current state: without this a row that was activated before its
            // bind (the selected row of the list) shows nothing until its state changes again
            own.state = row.drawableState
            if (first) {
                val state = "applied"
                if (state != reported) {
                    reported = state
                    HookStatus.look("rowstate", state)
                }
            }
        } catch (t: Throwable) {
            off = true
            XposedLog.e(TAG, "row state failed", t)
            HookStatus.look("rowstate", "failed:" + t.javaClass.simpleName)
        }
    }
}
