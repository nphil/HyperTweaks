package com.sevtinge.hyperceiler.libhook.look

import android.view.View
import com.sevtinge.hyperceiler.common.log.XposedLog
import com.sevtinge.hyperceiler.features.look.HookRegistrar
import com.sevtinge.hyperceiler.libhook.base.HookStatus
import com.sevtinge.hyperceiler.libhook.look.painter.PackOutline
import com.sevtinge.hyperceiler.libhook.look.painter.RowPainter
import io.github.lingqiqi5211.ezhooktool.xposed.dsl.createHook
import java.lang.reflect.Field

/**
 * HYPERTWEAKS: LOOK item 1, every row of every Settings list as its own card.
 *
 * Xiaomi draws one rounded rectangle per group behind the rows (two decoration classes, one per list family) and clips the first and last
 * row of a group to its corners. Android 17 draws each row as its own card: 20 dp corners at the ends of a group, 4 dp at the joints, a 2 dp
 * gap, no divider. So:
 *  - once per list (when the list's decoration is built) the group rectangle's drawable is dropped, so the decoration paints nothing;
 *  - when a row gets its card outline from the kit's helper (`ViewOutlineHelper.setOutline`, once per row on scroll, never per frame) the row
 *    gets the SurfaceBright fill as a layer of its [RowBg] and our outline provider, which rounds the corners (20 dp ends, 4 dp joints, 1 dp
 *    inset on each joint side) and clips the fill, the pressed tint and the selected state to that shape. Nothing is drawn per frame by code of ours.
 * A row that Xiaomi does not give a card outline (type 0, or a Wi-Fi row that draws its own card) stays as it was; a recycled row view that is
 * now such a row has the fill and the outline taken away again, in the same bind. The fill and the outline are in place when the row is bound,
 * not when the kit's own delayed outline call arrives (see the hook on `setItemCardOutline`): a row's first frame already has its card.
 *
 * All or nothing: both decoration families and the row outline are hooked together, or none (a half-hooked list would lose its card or keep
 * the group rectangle under ours). Any failure switches the item off for the life of the process and never reaches Settings.
 */
internal object LookCards {
    private const val TAG = "HyperTweaks.Look"
    private const val HELPER = "miuix.recyclerview.card.base.ViewOutlineHelper"
    private const val HOLDER = "androidx.recyclerview.widget.RecyclerView\$ViewHolder"
    private const val ADAPTER = "miuix.preference.PreferenceGroupAdapter"
    private const val PVH = "androidx.preference.PreferenceViewHolder"
    private const val FRAME = "miuix.preference.PreferenceFragment\$FrameDecoration"
    private const val CARD_DECORATION = "miuix.recyclerview.card.CardItemDecoration"
    private const val TAG_BOUND = 0x4854_0010
    private const val TAG_HEADER = 0x4854_0011
    private const val CATEGORY = "androidx.preference.PreferenceCategory"
    private const val GROUP_ADAPTER = "androidx.preference.PreferenceGroupAdapter"

    @Volatile
    private var off = false
    private var itemView: Field? = null

    // Main thread only.
    private var colorKey = -1
    private var color = 0
    private val providers = arrayOfNulls<PackOutline>(5)
    private lateinit var rows: RowPainter
    private var providerDensity = 0f
    private var reported = false

    fun install(cl: ClassLoader): Boolean {
        rows = LookEngine.painters().rows
        HookRegistrar.require("LIST_CARD_FILL")
        HookRegistrar.require("ROW_OUTLINE")
        HookRegistrar.require("CARD_ROWS")
        HookRegistrar.require("ROW_BOUND")
        val holder = Class.forName(LookNames.cls(HOLDER), false, cl)
        val helper = Class.forName(LookNames.cls(HELPER), false, cl)
        val frame = Class.forName(LookNames.cls(FRAME), false, cl)
        val deco = Class.forName(LookNames.cls(CARD_DECORATION), false, cl)
        val adapter = Class.forName(LookNames.cls(ADAPTER), false, cl)
        val pvh = Class.forName(LookNames.cls(PVH), false, cl)
        val view = holder.getField("itemView")
        itemView = view
        val frameBg = frame.getDeclaredField(LookNames.member(FRAME, "mCardGroupBackground")).apply { isAccessible = true }
        val decoBg = deco.getDeclaredField(LookNames.member(CARD_DECORATION, "mGroupDrawable")).apply { isAccessible = true }
        val setCard = frame.getDeclaredMethod(LookNames.member(FRAME, "setCardDrawable"))
        val initDeco = deco.getDeclaredMethod(LookNames.member(CARD_DECORATION, "initCardPaddingAndMargin"), android.content.Context::class.java)
        val setOutline = helper.getDeclaredMethod(LookNames.member(HELPER, "setOutline"), View::class.java, Int::class.javaPrimitiveType, Float::class.javaPrimitiveType)
        val setItem = helper.getDeclaredMethod(
            LookNames.member(HELPER, "setItemCardOutline"), holder, Int::class.javaPrimitiveType, Float::class.javaPrimitiveType, Boolean::class.javaPrimitiveType, Long::class.javaPrimitiveType,
        )
        val category = Class.forName(LookNames.cls(CATEGORY), false, cl)
        val getItem = adapter.getMethod(LookNames.member(GROUP_ADAPTER, "getItem"), Int::class.javaPrimitiveType)
        val bind = adapter.declaredMethods.firstOrNull {
            it.name == LookNames.member(ADAPTER, "onBindViewHolder") && it.parameterTypes.size == 2 && it.parameterTypes[0] == pvh && it.parameterTypes[1] == Int::class.javaPrimitiveType
        } ?: return false

        setCard.createHook {
            after { param -> guarded("frame") { frameBg.set(param.thisObject, null) } }
        }
        initDeco.createHook {
            after { param -> guarded("decoration") { decoBg.set(param.thisObject, null) } }
        }
        setOutline.createHook {
            after { param ->
                guarded("outline") {
                    val v = param.args[0] as? View ?: return@guarded
                    dress(v, param.args[1] as Int, param.args[2] as Float)
                }
            }
        }
        setItem.createHook {
            after { param ->
                guarded("mark") {
                    val v = view.get(param.args[0]) as? View ?: return@guarded
                    v.setTag(TAG_BOUND, true)
                    // The kit puts the outline on a row 100 ms later (its add-animation time) whenever the card type it stored for the row
                    // differs from the new one, and a page just opened has no stored type: every row of it. Left to that call the rows would be
                    // drawn for those frames with no card at all. The fill and the outline go on now, in the bind, before the row's first
                    // frame; the kit's later call finds them in place (and our hook on it sets the same again).
                    if (param.args[3] as Boolean) dress(v, param.args[1] as Int, param.args[2] as Float)
                }
            }
        }
        bind.createHook {
            // A category header is a row of the group but no card: it keeps the page colour. Known before the row's outline is requested.
            before { param ->
                guarded("header") {
                    val v = view.get(param.args[0]) as? View ?: return@guarded
                    v.setTag(TAG_HEADER, category.isInstance(getItem.invoke(param.thisObject, param.args[1])))
                }
            }
            after { param ->
                guarded("bind") {
                    val v = view.get(param.args[0]) as? View ?: return@guarded
                    // A bind that did not ask the helper for an outline binds a row that is no card now: a recycled view must not keep the last one's card.
                    if (v.getTag(TAG_BOUND) == true) v.setTag(TAG_BOUND, false) else undress(v)
                }
            }
        }
        HookStatus.look("rows", "waiting")
        // The connected Wi-Fi card's own colour fade: separate from the rows, so a build without that helper keeps the rows.
        try {
            if (!LookWifiCard.install(cl)) HookStatus.look("wificard", "skipped:hooks")
        } catch (t: Throwable) {
            XposedLog.e(TAG, "wifi card install failed", t)
            HookStatus.look("wificard", "failed:" + t.javaClass.simpleName)
        }
        return true
    }

    private inline fun guarded(what: String, block: () -> Unit) {
        if (off || !LookEngine.live()) return
        try {
            block()
        } catch (t: Throwable) {
            off = true
            XposedLog.e(TAG, "rows failed at $what", t)
            HookStatus.look("rows", "failed:" + what + ":" + t.javaClass.simpleName)
        }
    }

    private fun dress(v: View, type: Int, radius: Float) {
        if (type < 1 || type > 4 || radius <= 0f || v.getTag(TAG_HEADER) == true) {
            undress(v)
            return
        }
        val res = v.resources
        val night = (res.configuration.uiMode and 0x30) == 0x20
        val key = (if (night) 1 else 0) or (res.displayMetrics.densityDpi shl 1)
        if (key != colorKey) {
            colorKey = key
            color = rows.fillColor(res)
            HookStatus.look("rows_fill", "#%06x".format(color and 0xffffff))
        }
        val density = res.displayMetrics.density
        if (density != providerDensity) {
            providerDensity = density
            providers.fill(null)
        }
        val provider = providers[type] ?: rows.outline(type, density).also { providers[type] = it }
        RowBg.of(v).setFill(color)
        if (v.outlineProvider !== provider) v.outlineProvider = provider
        if (!v.clipToOutline) v.clipToOutline = true
        if (!reported) {
            reported = true
            HookStatus.look("rows", "applied")
        }
    }

    private fun undress(v: View) {
        val bg = v.background
        if (bg is RowBg && bg.fill != 0) bg.setFill(0)
        if (v.outlineProvider is PackOutline) {
            v.outlineProvider = null
            v.clipToOutline = false
        }
    }
}
