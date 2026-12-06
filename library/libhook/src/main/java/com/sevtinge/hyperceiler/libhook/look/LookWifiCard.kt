package com.sevtinge.hyperceiler.libhook.look

import android.animation.ValueAnimator
import android.view.View
import com.sevtinge.hyperceiler.common.log.XposedLog
import com.sevtinge.hyperceiler.features.look.HookRegistrar
import com.sevtinge.hyperceiler.libhook.base.HookStatus
import io.github.lingqiqi5211.ezhooktool.xposed.dsl.createHook
import java.lang.reflect.Field

/**
 * HYPERTWEAKS: LOOK item 1, the connected Wi-Fi card is in its final colours on every frame.
 *
 * Xiaomi's Wi-Fi row helper (`MiuiWifiConnectPreferenceHelper`) runs four 300 ms animators between the disconnected and the connected colours
 * (card fill alpha, title, summary and icon tint) whenever a row goes to or from the connected state: on a page just opened (the helper starts
 * in the disconnected state) and again whenever a rescan hands the list a new row object or flips the state. With the look's two colours that
 * reads as a flash on the card. The look owns the card's colours, so the animators are ended in the same call that starts them: the fill and the
 * text colours reach their final values before the row is drawn. Runs on a state change of one row, never per frame; main thread.
 */
internal object LookWifiCard {
    private const val TAG = "HyperTweaks.Look"
    private const val HELPER = "com.android.settings.wifi.MiuiWifiConnectPreferenceHelper"
    private val ANIMS = arrayOf(
        "mDisConnectedToConnectedBgAnim", "mDisConnectedToConnectedTitleAnim", "mDisConnectedToConnectedSummaryAnim", "mDisConnectedToConnectedIconAnim",
    )
    private val STARTS = arrayOf("startDisConnectedToConnectedAnim", "startConnectedToDisConnectedAnim")

    @Volatile
    private var off = false

    fun install(cl: ClassLoader): Boolean {
        HookRegistrar.require("WIFI_CARD")
        val cls = Class.forName(HELPER, false, cl)
        val anims = ArrayList<Field>(ANIMS.size)
        for (name in ANIMS) {
            val f = cls.getDeclaredField(name)
            if (f.type != ValueAnimator::class.java) return false
            f.isAccessible = true
            anims.add(f)
        }
        for (name in STARTS) {
            cls.getDeclaredMethod(name).createHook {
                after { param ->
                    guarded {
                        for (f in anims) (f.get(param.thisObject) as? ValueAnimator)?.end()
                        HookStatus.look("wificard", "applied")
                    }
                }
            }
        }
        HookStatus.look("wificard", "waiting")
        return true
    }

    private inline fun guarded(block: () -> Unit) {
        if (off || !LookEngine.live()) return
        try {
            block()
        } catch (t: Throwable) {
            off = true
            XposedLog.e(TAG, "wifi card failed", t)
            HookStatus.look("wificard", "failed:" + t.javaClass.simpleName)
        }
    }
}
