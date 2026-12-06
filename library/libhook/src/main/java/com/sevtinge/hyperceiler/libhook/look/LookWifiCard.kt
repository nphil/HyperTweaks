package com.sevtinge.hyperceiler.libhook.look

import android.animation.ValueAnimator
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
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
 *
 * The row's two small pictures (the "2.4G/5G" band badge `wifi_band` and the lock `encryption`) are drawn by Xiaomi at 40 % alpha in a
 * colour made for its blue card, so on the lavender card they are nearly invisible. When the helper sets the row's widget for a state
 * (`updateWidgetDrawable`, once per state change) both get one colour filter in the connected title colour with the alpha lifted to full,
 * and the filter is removed again when the row is not connected (rows are recycled).
 */
internal object LookWifiCard {
    private const val TAG = "HyperTweaks.Look"
    private const val HELPER = "com.android.settings.wifi.MiuiWifiConnectPreferenceHelper"
    private val ANIMS = arrayOf(
        "mDisConnectedToConnectedBgAnim", "mDisConnectedToConnectedTitleAnim", "mDisConnectedToConnectedSummaryAnim", "mDisConnectedToConnectedIconAnim",
    )
    private val STARTS = arrayOf("startDisConnectedToConnectedAnim", "startConnectedToDisConnectedAnim")

    private const val STATE_CONNECTED = 1
    private val PICTURES = arrayOf("wifi_band", "encryption")

    @Volatile
    private var off = false
    private var title: Field? = null
    private var stateField: Field? = null
    private var pictureIds: IntArray? = null
    private var filterColor = 0
    private var filter: ColorMatrixColorFilter? = null

    fun install(cl: ClassLoader): Boolean {
        HookRegistrar.require("WIFI_CARD")
        // A host without the helper (Security Center) has no Wi-Fi card: nothing to style, nothing to report.
        val cls = try {
            Class.forName(HELPER, false, cl)
        } catch (_: ClassNotFoundException) {
            return true
        }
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
        title = cls.getDeclaredField("mTitleView").apply { isAccessible = true }
        stateField = cls.getDeclaredField("mState").apply { isAccessible = true }
        cls.getDeclaredMethod("updateWidgetDrawable", IntArray::class.java).createHook {
            after { param ->
                guarded { pictures(param.thisObject) }
            }
        }
        HookStatus.look("wificard", "waiting")
        return true
    }

    private var calls = 0

    private fun pictures(helper: Any?) {
        val tv = title?.get(helper) as? TextView
        if (tv == null) {
            HookStatus.look("wifibadge", "calls=${++calls} title=null")
            return
        }
        val ids = pictureIds ?: IntArray(PICTURES.size) { tv.resources.getIdentifier(PICTURES[it], "id", tv.context.packageName) }.also { pictureIds = it }
        // The helper's own state: 0 disconnected, 1 connected, 2 connecting (the argument of this call is not always the row's state).
        val connected = stateField?.getInt(helper) == STATE_CONNECTED
        val color = tv.currentTextColor
        if (connected && (filter == null || color != filterColor)) {
            val a = ((color ushr 24) / 255f)
            // R, G, B from the colour; alpha x2.5 (Xiaomi draws both pictures at 40 %, so they come out solid).
            filter = ColorMatrixColorFilter(ColorMatrix(floatArrayOf(
                0f, 0f, 0f, 0f, ((color shr 16) and 0xFF).toFloat(),
                0f, 0f, 0f, 0f, ((color shr 8) and 0xFF).toFloat(),
                0f, 0f, 0f, 0f, (color and 0xFF).toFloat(),
                0f, 0f, 0f, 2.5f * a, 0f,
            )))
            filterColor = color
        }
        // Each picture is looked up from the title upwards until its own level of the row is reached (the badge sits next to the title,
        // the lock in the widget frame at the other end of the card).
        val want = if (connected) filter else null
        var hits = 0
        for (id in ids) {
            var node: View? = tv
            var depth = 0
            while (node != null && depth < 7) {    // up to the row root (title, l_title, l_apinfo, ., l_highlight, cardview, row): never another row
                val iv = (node as? ViewGroup)?.findViewById<View>(id) as? ImageView
                if (iv != null) {
                    if (iv.colorFilter !== want) iv.colorFilter = want
                    hits++
                    break
                }
                node = node.parent as? View
                depth++
            }
        }
        if (connected) HookStatus.look("wifibadge", "calls=${++calls} connected color=${Integer.toHexString(color)} pictures=$hits")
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
