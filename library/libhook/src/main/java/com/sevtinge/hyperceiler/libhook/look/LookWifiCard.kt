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
 * colour made for its blue card, so on the lavender card they are nearly invisible. After the row's bind (`MiuiWifiEntryPreference.onBindViewHolder`, which sets the band drawable and the lock last) both get one colour filter in the connected title colour with the alpha lifted to full,
 * and the filter is removed again when the row is not connected (rows are recycled).
 */
internal object LookWifiCard {
    private const val TAG = "HyperTweaks.Look"
    private const val HELPER = "com.android.settings.wifi.MiuiWifiConnectPreferenceHelper"
    private val ANIMS = arrayOf(
        "mDisConnectedToConnectedBgAnim", "mDisConnectedToConnectedTitleAnim", "mDisConnectedToConnectedSummaryAnim", "mDisConnectedToConnectedIconAnim",
    )
    private val STARTS = arrayOf("startDisConnectedToConnectedAnim", "startConnectedToDisConnectedAnim")

    private const val PREFERENCE = "com.android.settings.wifi.MiuiWifiEntryPreference"
    private const val STATE_CONNECTED = 1
    private val PICTURES = arrayOf("wifi_band", "encryption")

    @Volatile
    private var off = false
    private var title: Field? = null
    private var helperField: Field? = null
    private var itemView: Field? = null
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
        // The pictures are set at the very end of the row's bind (the band drawable and the lock are replaced there), so the tint is applied
        // after it, once per bind of one row.
        val pref = Class.forName(PREFERENCE, false, cl)
        helperField = pref.getDeclaredField("mHelper").apply { isAccessible = true }
        val holder = Class.forName("androidx.preference.PreferenceViewHolder", false, cl)
        itemView = holder.getField("itemView")
        pref.getDeclaredMethod("onBindViewHolder", holder).createHook {
            after { param ->
                guarded { pictures(helperField?.get(param.thisObject), itemView?.get(param.args[0]) as? View) }
            }
        }
        HookStatus.look("wificard", "waiting")
        return true
    }

    private var calls = 0

    private fun pictures(helper: Any?, row: View?) {
        val tv = title?.get(helper) as? TextView
        if (tv == null || row == null) return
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
        val want = if (connected) filter else null
        var hits = 0
        for (id in ids) {
            val iv = row.findViewById<View>(id) as? ImageView ?: continue
            if (iv.colorFilter !== want) iv.colorFilter = want
            hits++
            if (connected && id == ids[0]) {
                val ivv = iv
                ivv.postDelayed({
                    HookStatus.look("wifibadge_late", "cf=${ivv.colorFilter != null} same=${ivv.colorFilter === want} d=${ivv.drawable?.javaClass?.simpleName} vis=${ivv.visibility} w=${ivv.width} alpha=${ivv.alpha} bg=${ivv.background} tint=${ivv.imageTintList}")
                }, 2500)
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
