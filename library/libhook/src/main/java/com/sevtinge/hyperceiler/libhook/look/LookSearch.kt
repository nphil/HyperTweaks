package com.sevtinge.hyperceiler.libhook.look

import android.view.View
import com.sevtinge.hyperceiler.common.log.XposedLog
import com.sevtinge.hyperceiler.libhook.base.HookStatus

/**
 * HYPERTWEAKS: LOOK item 7, the search bar of the Settings main list (a T3 object swap, riding on the icon item's row bind: no hook of its own).
 *
 * Xiaomi's bar is a pill filled with a colour of the table and has no outline. Android 17's is SurfaceContainerLowest with a 1 dp
 * OutlineVariant stroke; a stroke cannot come from a colour of the table, so the bar's background becomes a plain rounded rectangle of the same
 * fill with the stroke. Done once per window and colour mode (the tag on the window's root view), on the main thread, from a row bind; a bar
 * that is not there yet (it is inflated after the first rows bind) costs one tree walk per bind until it is. Any failure switches it off for the life of the process.
 */
internal object LookSearch {
    private const val TAG = "HyperTweaks.Look"
    private const val TAG_DONE = 0x4854_0002

    @Volatile
    private var off = false
    private var reported = ""

    /** Main thread, from a row bind of the main list. */
    fun style(from: View) {
        if (off) return
        try {
            val res = from.resources
            val night = (res.configuration.uiMode and 0x30) == 0x20
            val key = (if (night) 1 else 0) or (res.displayMetrics.densityDpi shl 1)
            val root = from.rootView ?: return
            if (root.getTag(TAG_DONE) == key) return
            val bar = root.findViewById<View>(android.R.id.inputArea)
            if (bar == null) return
            val state = LookEngine.painters().search.apply(bar, res)
            root.setTag(TAG_DONE, key)
            if (state != reported) {
                reported = state
                HookStatus.look("search", state)
            }
        } catch (t: Throwable) {
            off = true
            XposedLog.e(TAG, "search bar style failed", t)
            HookStatus.look("search", "failed:" + t.javaClass.simpleName)
        }
    }
}
