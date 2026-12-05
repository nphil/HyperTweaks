package com.sevtinge.hyperceiler.libhook.look

import android.content.res.Resources
import android.graphics.drawable.Drawable
import android.util.SparseArray
import android.widget.ImageView
import com.sevtinge.hyperceiler.common.log.XposedLog
import com.sevtinge.hyperceiler.features.look.HookRegistrar
import com.sevtinge.hyperceiler.libhook.base.HookStatus
import io.github.lingqiqi5211.ezhooktool.xposed.dsl.createHook
import java.lang.reflect.Field
import java.lang.reflect.Method

/**
 * HYPERTWEAKS: LOOK item 7, icons of the Settings main list (a T3 object swap).
 *
 * When the list binds a row (`MiuiSettings.HeaderAdapter.onBindViewHolder`, once per row on scroll, never per frame) the row's icon gets
 * the pack's drawable (material3e: a Material Symbols glyph on a 40 dp circle, coloured like Android 17's homepage circles). Only this list is touched: the swap is on the row, not on
 * Xiaomi's drawable resources, so no other screen changes.
 *
 * All or nothing: before the first row is changed the whole list is checked, and if any row with an icon has no glyph the list stays
 * stock (reported as `icons: stock:unmapped:...`). Any failure switches the swap off for the life of the process and never reaches Settings.
 */
internal object LookIcons {
    private const val TAG = "HyperTweaks.Look"
    private const val ADAPTER = "com.android.settings.MiuiSettings\$HeaderAdapter"
    private const val HOLDER = "com.android.settings.MiuiSettings\$HeaderViewHolder"
    private const val OWN_HEADER_ID = 6670L
    private const val TAG_DRAWABLE = 0x4854_0001

    private class Access(
        val itemView: Field,
        val getItem: Method,
        val headersField: Field,
        val icon: Field,
        val headerId: Field,
        val headerIcon: Field,
    )

    @Volatile
    private var off = false
    private var access: Access? = null

    // Main thread only (rows are bound there).
    private val names = SparseArray<String>()
    private var checkedList: Any? = null
    private var checkedSize = -1
    private var verdict = false

    fun install(cl: ClassLoader): Boolean {
        HookRegistrar.require("HEADER_BIND")
        val adapter = Class.forName(ADAPTER, false, cl)
        val holder = Class.forName(HOLDER, false, cl)
        val getItem = adapter.getDeclaredMethod("getItem", Int::class.javaPrimitiveType).apply { isAccessible = true }
        val header = getItem.returnType
        access = Access(
            holder.getField("itemView"),
            getItem,
            adapter.getDeclaredField("mHeaders").apply { isAccessible = true },
            holder.getDeclaredField("icon").apply { isAccessible = true },
            header.getField("id"),
            header.getField("iconRes"),
        )
        val bind = adapter.declaredMethods.firstOrNull {
            it.name == "onBindViewHolder" && it.parameterTypes.size == 2 && it.parameterTypes[0] == holder && it.parameterTypes[1] == Int::class.javaPrimitiveType
        } ?: return false
        bind.createHook {
            after { param ->
                if (!off && LookEngine.live()) {
                    try {
                        swap(param.thisObject, param.args[0], param.args[1] as Int)
                    } catch (t: Throwable) {
                        off = true
                        XposedLog.e(TAG, "icon swap failed", t)
                        HookStatus.look("icons", "failed:" + t.javaClass.simpleName)
                    }
                }
            }
        }
        HookStatus.look("icons", "waiting")
        HookStatus.look("search", "waiting")
        HookStatus.look("rowstate", "waiting")
        return true
    }

    private fun swap(adapter: Any?, holder: Any?, position: Int) {
        val a = access ?: return
        if (adapter == null || holder == null) return
        val icon = a.icon.get(holder) as? ImageView ?: return
        if (icon.visibility != ImageView.VISIBLE) return
        val res = icon.resources
        LookSearch.style(icon)
        (a.itemView.get(holder) as? android.view.View)?.let { LookRowState.apply(it) }
        val list = a.headersField.get(adapter) as? List<*> ?: return
        if (!listIsMapped(a, adapter, list, position, res)) return
        // The adapter's own list: `getItem` is a reflection call with boxed arguments, which would allocate on every bind.
        if (position < 0 || position >= list.size) return
        val header = list[position] ?: return
        val glyph = glyphOf(a, header, res) ?: return
        // One drawable per holder, kept on its icon view and re-pointed at the row's glyph: a bind with unchanged colours and density
        // allocates nothing (the stock bind has just put Xiaomi's drawable back, so the view is pointed at ours again).
        val own = icon.getTag(TAG_DRAWABLE) as? Drawable
        val shown = LookEngine.painters().icons.listIcon(res, glyph, own)
        if (shown !== own) icon.setTag(TAG_DRAWABLE, shown)
        if (icon.drawable !== shown) icon.setImageDrawable(shown)
    }

    /** The glyph for a row, or null for a row that is not ours to change (account avatar, no icon). A row with an icon and no glyph throws. */
    private fun glyphOf(a: Access, header: Any, res: Resources): String? {
        val id = a.headerId.getLong(header)
        if (id == OWN_HEADER_ID) return LookIconNames.BY_DRAWABLE.getValue("hypertweaks")
        val iconRes = a.headerIcon.getInt(header)
        if (iconRes == 0 || entry(res, id.toInt()) == "mi_account_settings") return null
        return LookIconNames.BY_DRAWABLE[entry(res, iconRes)]
    }

    private fun entry(res: Resources, id: Int): String {
        var n = names.get(id)
        if (n == null) {
            n = try {
                res.getResourceEntryName(id)
            } catch (_: Resources.NotFoundException) {
                ""
            }
            names.put(id, n)
        }
        return n
    }

    /**
     * True when every row of the list that shows an icon has a glyph; decided again only when the list changes. That decision also
     * proves once that `getItem(position)` is the list's own entry, since the binds read the list directly.
     */
    private fun listIsMapped(a: Access, adapter: Any, list: List<*>, position: Int, res: Resources): Boolean {
        if (list === checkedList && list.size == checkedSize) return verdict
        val missing = ArrayList<String>()
        val icons = LookEngine.painters().icons
        if (position in 0 until list.size && a.getItem.invoke(adapter, position) !== list[position]) missing += "getItem-differs"
        for (h in list) {
            if (h == null) continue
            if (a.headerId.getLong(h) == OWN_HEADER_ID) continue
            val iconRes = a.headerIcon.getInt(h)
            if (iconRes == 0 || entry(res, a.headerId.getLong(h).toInt()) == "mi_account_settings") continue
            val n = entry(res, iconRes)
            val g = LookIconNames.BY_DRAWABLE[n]
            if (g == null || !icons.hasGlyph(g)) missing += n
        }
        checkedList = list
        checkedSize = list.size
        verdict = missing.isEmpty()
        HookStatus.look("icons", if (verdict) "applied" else "stock:unmapped:" + missing.joinToString(","))
        return verdict
    }
}
