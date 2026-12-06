package com.sevtinge.hyperceiler.libhook.look

import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import com.sevtinge.hyperceiler.common.log.XposedLog
import com.sevtinge.hyperceiler.features.look.HookRegistrar
import com.sevtinge.hyperceiler.libhook.base.HookStatus
import com.sevtinge.hyperceiler.libhook.look.painter.RecentsPainter
import io.github.lingqiqi5211.ezhooktool.xposed.dsl.createHook
import java.lang.reflect.Field

/**
 * HYPERTWEAKS: B12h, the launcher's recents. Two creation-time hooks only (nothing per frame, nothing on a gesture or scroll path):
 * after a task card header inflates (`TaskViewHeader.onFinishInflate`: icon size, title size and colour) and after the recents window
 * finds its views (`RecentsDecorations.findAndSetupViews`: the tablet clear-all pill's background, height and text colour). The card
 * radius, header height and colours are table values. Any failure switches the item off for the life of the process.
 */
internal object LookRecents {
    private const val TAG = "HyperTweaks.Look"
    private const val HEADER = "com.miui.home.recents.views.TaskViewHeader"
    private const val DECOR = "com.miui.home.recents.views.RecentsDecorations"

    @Volatile
    private var off = false
    private var headerReported = false
    private var clearReported = false
    private lateinit var painter: RecentsPainter

    private fun field(c: Class<*>, name: String): Field = c.getDeclaredField(name).apply { isAccessible = true }

    fun install(cl: ClassLoader): Boolean {
        HookRegistrar.require("RECENTS_HEADER")
        HookRegistrar.require("RECENTS_CLEAR")
        painter = LookEngine.painters().recents
        val header = Class.forName(HEADER, false, cl)
        val icon = field(header, "mIconView")
        val title = field(header, "mTitleView")
        header.getDeclaredMethod("onFinishInflate").createHook {
            after { param ->
                if (!off && LookEngine.live()) {
                    try {
                        painter.header(icon.get(param.thisObject) as? View, title.get(param.thisObject) as? TextView)
                        if (!headerReported) {
                            headerReported = true
                            HookStatus.look("recents", "applied")
                        }
                    } catch (t: Throwable) {
                        fail("recents", "header", t)
                    }
                }
            }
        }
        val decor = Class.forName(DECOR, false, cl)
        val pill = field(decor, "mClearAllTaskContainerForPad")
        decor.getDeclaredMethod("findAndSetupViews").createHook {
            after { param ->
                if (!off && LookEngine.live()) {
                    try {
                        val p = pill.get(param.thisObject) as? LinearLayout ?: return@after
                        painter.clearAll(p)
                        if (!clearReported) {
                            clearReported = true
                            HookStatus.look("recents_clear", "applied")
                        }
                    } catch (t: Throwable) {
                        fail("recents_clear", "clear", t)
                    }
                }
            }
        }
        HookStatus.look("recents", "waiting")
        HookStatus.look("recents_clear", "waiting")
        return true
    }

    private fun fail(key: String, what: String, t: Throwable) {
        off = true
        XposedLog.e(TAG, "recents $what failed", t)
        HookStatus.look(key, "failed:" + t.javaClass.simpleName)
    }
}
