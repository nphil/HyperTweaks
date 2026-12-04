package com.sevtinge.hyperceiler.libhook.look

import android.graphics.drawable.GradientDrawable
import android.view.View
import com.sevtinge.hyperceiler.common.log.XposedLog
import com.sevtinge.hyperceiler.libhook.base.HookStatus

/**
 * HYPERTWEAKS: LOOK item 7, the search bar of the Settings main list (a T3 object swap, riding on the icon item's row bind: no hook of its own).
 *
 * Xiaomi's bar is a pill filled with a colour of the table and has no outline. Android 17's is SurfaceContainerLowest with a 1 dp
 * OutlineVariant stroke; a stroke cannot come from a colour of the table, so the bar's background becomes a plain rounded rectangle of the same
 * fill with the stroke. Done once per window and colour mode (the tag on the window's root view), on the main thread, from a row bind; a bar
 * that is not there (a page without it) costs a few tree walks and is then given up on. Any failure switches it off for the life of the process.
 */
internal object LookSearch {
    private const val TAG = "HyperTweaks.Look"
    private const val TAG_DONE = 0x4854_0002
    private const val STROKE_DP = 1f
    private const val RADIUS_DP = 40f
    private const val GIVE_UP = 6

    @Volatile
    private var off = false
    private var misses = 0
    private var reported = ""

    /** Main thread, from a row bind of the main list. */
    fun style(from: View) {
        if (off || misses >= GIVE_UP) return
        try {
            val res = from.resources
            val night = (res.configuration.uiMode and 0x30) == 0x20
            val key = (if (night) 1 else 0) or (res.displayMetrics.densityDpi shl 1)
            val root = from.rootView ?: return
            if (root.getTag(TAG_DONE) == key) return
            val bar = root.findViewById<View>(android.R.id.inputArea)
            if (bar == null) {
                misses++
                return
            }
            val density = res.displayMetrics.density
            val fill = res.getColor(if (night) android.R.color.system_surface_container_lowest_dark else android.R.color.system_surface_container_lowest_light, null)
            val line = res.getColor(if (night) android.R.color.system_outline_variant_dark else android.R.color.system_outline_variant_light, null)
            bar.background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = RADIUS_DP * density
                setColor(fill)
                setStroke(Math.max(1, Math.round(STROKE_DP * density)), line)
            }
            root.setTag(TAG_DONE, key)
            val state = "applied:fill=#%06x,stroke=#%06x".format(fill and 0xffffff, line and 0xffffff)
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
