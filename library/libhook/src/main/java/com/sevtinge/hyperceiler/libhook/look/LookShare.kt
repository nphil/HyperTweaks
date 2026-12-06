package com.sevtinge.hyperceiler.libhook.look

import android.view.View
import com.sevtinge.hyperceiler.common.log.XposedLog
import com.sevtinge.hyperceiler.features.look.HookRegistrar
import com.sevtinge.hyperceiler.libhook.base.HookStatus
import com.sevtinge.hyperceiler.libhook.look.painter.SharePainter
import io.github.lingqiqi5211.ezhooktool.xposed.dsl.createHook
import java.lang.reflect.Field

/**
 * HYPERTWEAKS: B12k, the share sheet (`com.android.intentresolver`). One hook, once per sheet, after Xiaomi's stub configures its bottom
 * sheet: the content view gets the pack's fill and top corners. The sheet's own container, drag, scrim and animation stay Xiaomi's;
 * radius, width and colours of the sheet are table values.
 */
internal object LookShare {
    private const val TAG = "HyperTweaks.Look"
    private const val STUB = "com.android.intentresolver.ChooserActivityStubImpl"

    @Volatile
    private var off = false
    private var reported = false
    private lateinit var painter: SharePainter

    fun install(cl: ClassLoader): Boolean {
        HookRegistrar.require("SHARE_SHEET")
        painter = LookEngine.painters().share
        val stub = Class.forName(STUB, false, cl)
        val content: Field = stub.getDeclaredField("mContentView").apply { isAccessible = true }
        stub.getDeclaredMethod("configureBottomSheet").createHook {
            after { param ->
                if (!off && LookEngine.live()) {
                    try {
                        painter.sheet(content.get(param.thisObject) as? View ?: return@after)
                        if (!reported) {
                            reported = true
                            HookStatus.look("share", "applied")
                        }
                    } catch (t: Throwable) {
                        off = true
                        XposedLog.e(TAG, "share sheet failed", t)
                        HookStatus.look("share", "failed:" + t.javaClass.simpleName)
                    }
                }
            }
        }
        HookStatus.look("share", "waiting")
        return true
    }
}
