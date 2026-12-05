package com.sevtinge.hyperceiler.libhook.look

import android.graphics.Outline
import android.graphics.Path
import android.view.View
import android.view.ViewOutlineProvider
import com.sevtinge.hyperceiler.common.log.XposedLog
import com.sevtinge.hyperceiler.features.look.HookRegistrar
import com.sevtinge.hyperceiler.libhook.base.HookStatus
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
 * now such a row has the fill and the outline taken away again, in the same bind.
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
    private const val OUTER_DP = 20f
    private const val JOINT_DP = 4f
    private const val GAP_DP = 2f
    private const val TAG_BOUND = 0x4854_0010
    private const val TAG_HEADER = 0x4854_0011
    private const val CATEGORY = "androidx.preference.PreferenceCategory"

    @Volatile
    private var off = false
    private var itemView: Field? = null

    // Main thread only.
    private var colorKey = -1
    private var color = 0
    private val providers = arrayOfNulls<CardOutline>(5)
    private var providerDensity = 0f
    private var reported = false

    fun install(cl: ClassLoader): Boolean {
        HookRegistrar.require("LIST_CARD_FILL")
        HookRegistrar.require("ROW_OUTLINE")
        HookRegistrar.require("CARD_ROWS")
        HookRegistrar.require("ROW_BOUND")
        val holder = Class.forName(HOLDER, false, cl)
        val helper = Class.forName(HELPER, false, cl)
        val frame = Class.forName(FRAME, false, cl)
        val deco = Class.forName(CARD_DECORATION, false, cl)
        val adapter = Class.forName(ADAPTER, false, cl)
        val pvh = Class.forName(PVH, false, cl)
        val view = holder.getField("itemView")
        itemView = view
        val frameBg = frame.getDeclaredField("mCardGroupBackground").apply { isAccessible = true }
        val decoBg = deco.getDeclaredField("mGroupDrawable").apply { isAccessible = true }
        val setCard = frame.getDeclaredMethod("setCardDrawable")
        val initDeco = deco.getDeclaredMethod("initCardPaddingAndMargin", android.content.Context::class.java)
        val setOutline = helper.getDeclaredMethod("setOutline", View::class.java, Int::class.javaPrimitiveType, Float::class.javaPrimitiveType)
        val setItem = helper.getDeclaredMethod(
            "setItemCardOutline", holder, Int::class.javaPrimitiveType, Float::class.javaPrimitiveType, Boolean::class.javaPrimitiveType, Long::class.javaPrimitiveType,
        )
        val category = Class.forName(CATEGORY, false, cl)
        val getItem = adapter.getMethod("getItem", Int::class.javaPrimitiveType)
        val bind = adapter.declaredMethods.firstOrNull {
            it.name == "onBindViewHolder" && it.parameterTypes.size == 2 && it.parameterTypes[0] == pvh && it.parameterTypes[1] == Int::class.javaPrimitiveType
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
                guarded("mark") { (view.get(param.args[0]) as? View)?.setTag(TAG_BOUND, true) }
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
            color = res.getColor(if (night) android.R.color.system_surface_bright_dark else android.R.color.system_surface_bright_light, null)
            HookStatus.look("rows_fill", "#%06x".format(color and 0xffffff))
        }
        val density = res.displayMetrics.density
        if (density != providerDensity) {
            providerDensity = density
            providers.fill(null)
        }
        val provider = providers[type] ?: CardOutline(type, density).also { providers[type] = it }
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
        if (v.outlineProvider is CardOutline) {
            v.outlineProvider = null
            v.clipToOutline = false
        }
    }

    /** One per row type and density: ends 20 dp, joints 4 dp, and 1 dp off each joint side so two rows are 2 dp apart. */
    private class CardOutline(private val type: Int, density: Float) : ViewOutlineProvider() {
        private val outer = OUTER_DP * density
        private val joint = JOINT_DP * density
        private val half = GAP_DP * density / 2f
        private val path = Path()
        private val radii = FloatArray(8)

        override fun getOutline(view: View, outline: Outline) {
            val w = view.width
            val h = view.height
            if (w <= 0 || h <= 0) {
                outline.setEmpty()
                return
            }
            val top = if (type == 1 || type == 2) outer else joint
            val bottom = if (type == 1 || type == 4) outer else joint
            radii[0] = top; radii[1] = top; radii[2] = top; radii[3] = top
            radii[4] = bottom; radii[5] = bottom; radii[6] = bottom; radii[7] = bottom
            path.reset()
            path.addRoundRect(
                0f, if (type == 3 || type == 4) half else 0f, w.toFloat(), h - if (type == 2 || type == 3) half else 0f,
                radii, Path.Direction.CW,
            )
            outline.setPath(path)
        }
    }
}
