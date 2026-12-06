package com.sevtinge.hyperceiler.libhook.look

import android.animation.ValueAnimator
import android.view.View
import com.sevtinge.hyperceiler.common.log.XposedLog
import com.sevtinge.hyperceiler.features.look.HookRegistrar
import com.sevtinge.hyperceiler.libhook.base.HookStatus
import io.github.lingqiqi5211.ezhooktool.xposed.dsl.createHook
import java.lang.ref.WeakReference
import java.lang.reflect.Field

/**
 * HYPERTWEAKS: LOOK item 1, the connected Wi-Fi card is in its final colours on the first frame of a page.
 *
 * Xiaomi's Wi-Fi row helper (`MiuiWifiConnectPreferenceHelper`) starts every row in the disconnected state and, when the row is bound for a
 * connected network, runs four 300 ms animators from the disconnected to the connected colours (card fill alpha, title, summary and icon
 * tint). On a page just opened that is a fade from the row colour to the card colour, which with the look's two colours reads as a flash.
 * When the helper is bound for the first time (its stored last state is still -1: a page was just opened) the animators are ended in the
 * same call that starts them, so the fill and the text colours reach their final values before the row is drawn. A helper that is bound
 * again (the user connects to a network while the page is open) keeps Xiaomi's fade. Runs once per page open, never per frame; main thread.
 */
internal object LookWifiCard {
    private const val TAG = "HyperTweaks.Look"
    private const val HELPER = "com.android.settings.wifi.MiuiWifiConnectPreferenceHelper"
    private const val PVH = "androidx.preference.PreferenceViewHolder"
    private val ANIMS = arrayOf(
        "mDisConnectedToConnectedBgAnim", "mDisConnectedToConnectedTitleAnim", "mDisConnectedToConnectedSummaryAnim", "mDisConnectedToConnectedIconAnim",
    )

    @Volatile
    private var off = false

    /** The helper whose current bind is its first (main thread only). */
    private var fresh: WeakReference<Any>? = null

    fun install(cl: ClassLoader): Boolean {
        HookRegistrar.require("WIFI_CARD")
        val cls = Class.forName(HELPER, false, cl)
        val pvh = Class.forName(PVH, false, cl)
        val bind = cls.getDeclaredMethod("onBindViewHolder", pvh, View::class.java)
        val start = cls.getDeclaredMethod("startDisConnectedToConnectedAnim")
        val last = cls.getDeclaredField("mLastState")
        if (last.type != Int::class.javaPrimitiveType) return false
        last.isAccessible = true
        val anims = ArrayList<Field>(ANIMS.size)
        for (name in ANIMS) {
            val f = cls.getDeclaredField(name)
            if (f.type != ValueAnimator::class.java) return false
            f.isAccessible = true
            anims.add(f)
        }
        bind.createHook {
            before { param ->
                guarded { fresh = if (last.getInt(param.thisObject) == -1) WeakReference(param.thisObject) else null }
            }
        }
        start.createHook {
            after { param ->
                guarded {
                    if (fresh?.get() === param.thisObject) {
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
