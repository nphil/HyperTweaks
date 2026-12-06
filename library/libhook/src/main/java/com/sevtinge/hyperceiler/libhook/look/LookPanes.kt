package com.sevtinge.hyperceiler.libhook.look

import android.app.Activity
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.os.Bundle
import android.view.ViewGroup
import com.sevtinge.hyperceiler.common.log.XposedLog
import com.sevtinge.hyperceiler.features.look.HookRegistrar
import com.sevtinge.hyperceiler.libhook.base.HookStatus
import com.sevtinge.hyperceiler.libhook.look.painter.PanePainter
import io.github.lingqiqi5211.ezhooktool.xposed.dsl.createHook
import java.lang.ref.WeakReference
import java.lang.reflect.Field

/**
 * HYPERTWEAKS: LOOK item 13, the left pane of the two-pane Settings in the reference.
 *
 * Xiaomi's Settings home (`MiuiSettings`, the left pane of the activity-embedding split) puts a 1 px frame-line drawable on its content
 * container when the device is a split tablet, and shares its window background with the right pane (`SubSettings`), so a table value
 * cannot tell the panes apart. The reference has the left pane on the dim surface role and no divider line: after
 * `createPhoneMainFragment` (once per creation, before the first draw) the container's line drawable is taken off and the window background
 * becomes the pack's left backdrop. The activity is recreated on a light/dark change, so the colour is read fresh each time. The width of the
 * pane (36.36 %) is table values, not this hook. A device whose Settings did not put the line drawable on (not a split device) is left alone.
 */
internal object LookPanes {
    private const val TAG = "HyperTweaks.Look"
    private const val ACTIVITY = "com.android.settings.MiuiSettings"

    @Volatile
    private var off = false
    private var reported = false
    private lateinit var painter: PanePainter
    private lateinit var content: Field

    /** What a rollback gives back: the window background and the container background Xiaomi had. */
    private class Undo(activity: Activity, val window: Drawable?, val container: Drawable?) {
        val activity = WeakReference(activity)
    }

    private val done = ArrayList<Undo>()

    fun install(cl: ClassLoader, colors: Boolean): Boolean {
        if (!colors) {
            HookStatus.look("panes", "skipped:colors-layer")
            return true
        }
        HookRegistrar.require("SPLIT_PANE")
        painter = LookEngine.painters().pane
        val cls = Class.forName(ACTIVITY, false, cl)
        content = cls.getDeclaredField("mContent").apply { isAccessible = true }
        cls.getDeclaredMethod("createPhoneMainFragment", Bundle::class.java).createHook {
            after { param ->
                if (!off && LookEngine.live()) {
                    try {
                        apply(param.thisObject as Activity)
                    } catch (t: Throwable) {
                        off = true
                        XposedLog.e(TAG, "two-pane failed", t)
                        HookStatus.look("panes", "failed:" + t.javaClass.simpleName)
                    }
                }
            }
        }
        if (!LookEngine.undoOnRollback { undo() }) return true
        HookStatus.look("panes", "waiting")
        return true
    }

    private fun apply(activity: Activity) {
        val box = content.get(activity) as? ViewGroup ?: return
        val line = box.background ?: return
        val window = activity.window ?: return
        val before = window.decorView.background
        val backdrop = painter.leftBackdrop(activity.resources)
        box.background = null
        window.setBackgroundDrawable(ColorDrawable(backdrop))
        synchronized(done) {
            if (done.size >= 8) done.removeAt(0)
            done.add(Undo(activity, before, line))
        }
        if (!reported) {
            reported = true
            HookStatus.look("panes", "applied:backdrop=#%06x".format(backdrop and 0xffffff))
        }
    }

    /** Rollback (any thread): each live activity gets Xiaomi's backgrounds back on its own thread. */
    private fun undo() {
        val all = synchronized(done) { done.toList().also { done.clear() } }
        for (u in all) {
            val a = u.activity.get() ?: continue
            a.runOnUiThread {
                runCatching {
                    (content.get(a) as? ViewGroup)?.background = u.container
                    a.window?.setBackgroundDrawable(u.window)
                }
            }
        }
    }
}
