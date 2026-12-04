package com.sevtinge.hyperceiler.libhook.look

import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable
import android.util.SparseArray
import android.widget.ImageView
import androidx.core.graphics.PathParser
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
 * our own drawable: a Material Symbols glyph on a 40 dp circle, coloured like (Android 17's homepage circles: a hue per section, tone 90 light / 80 dark, glyph tone 30). Only this list is touched: the swap is on the row, not on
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
    private const val DP = 40
    private const val GLYPH_DP = 24
    private const val GRID = 960f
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
    private val paths = HashMap<String, Path>()
    private val names = SparseArray<String>()
    private var checkedList: Any? = null
    private var checkedSize = -1
    private var verdict = false
    private var lastBg = 0
    private var lastFg = 0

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
        val night = (res.configuration.uiMode and 0x30) == 0x20
        val tones = TONES[HUE_OF_GLYPH[glyph]] ?: TONES.getValue("blue")
        val bg = if (night) tones[1] else tones[0]
        val fg = tones[2]
        val path = paths.getOrPut(glyph) { PathParser.createPathFromPathData(LookGlyphs.PATHS.getValue(glyph)) }
        if (bg != lastBg || fg != lastFg) {
            lastBg = bg
            lastFg = fg
            HookStatus.look("icons_bg", "#%06x".format(bg and 0xffffff))
            HookStatus.look("icons_fg", "#%06x".format(fg and 0xffffff))
            HookStatus.look("icons_night", night.toString())
        }
        val grid = LookGlyphs.GRID[glyph] ?: GRID
        val px = Math.round(DP * res.displayMetrics.density)
        // One drawable per holder, kept on its icon view and re-pointed at the row's glyph: a bind with unchanged colours and density
        // allocates nothing (the stock bind has just put Xiaomi's drawable back, so the view is pointed at ours again).
        val own = icon.getTag(TAG_DRAWABLE) as? GlyphDrawable
        if (own == null) {
            val created = GlyphDrawable(path, grid, px, bg, fg)
            icon.setTag(TAG_DRAWABLE, created)
            icon.setImageDrawable(created)
        } else {
            own.set(path, grid, px, bg, fg)
            if (icon.drawable !== own) icon.setImageDrawable(own)
        }
    }

    /**
     * Android 17's homepage circles: one hue per section, the circle tone 90 (light) or 80 (dark), the glyph tone 30 in both (the reference finds no night override).
     * The values are those tones of the hue (HCT) with ARGB opaque: light circle, dark circle, glyph.
     */
    private val TONES: Map<String, IntArray> = mapOf(
        "blue" to intArrayOf(0xffd7e2ff.toInt(), 0xffacc7ff.toInt(), 0xff09458e.toInt()),
        "blue_variant" to intArrayOf(0xffc8e6ff.toInt(), 0xff94cdf6.toInt(), 0xff004c6d.toInt()),
        "pink" to intArrayOf(0xffffd8e8.toInt(), 0xffffafd6.toInt(), 0xff772957.toInt()),
        "orange" to intArrayOf(0xffffdcc5.toInt(), 0xffffb783.toInt(), 0xff703700.toInt()),
        "yellow" to intArrayOf(0xffffe17a.toInt(), 0xffe5c449.toInt(), 0xff554500.toInt()),
        "green" to intArrayOf(0xffacf4a2.toInt(), 0xff91d888.toInt(), 0xff0b5314.toInt()),
        "cyan" to intArrayOf(0xff9df0f9.toInt(), 0xff81d4dc.toInt(), 0xff004f55.toInt()),
        "grey" to intArrayOf(0xffe1e2e9.toInt(), 0xffc5c6cd.toInt(), 0xff45474c.toInt()),
        "red" to intArrayOf(0xffffdad6.toInt(), 0xffffb4ab.toInt(), 0xff87201b.toInt()),
        "purple" to intArrayOf(0xfff0dbff.toInt(), 0xffdcb8ff.toInt(), 0xff5b3383.toInt()),
    )

    /** The hue of a row's section, by the glyph it gets (the homepage groups of the reference: network and connected devices blue-variant, device and apps blue, notifications and sound pink, display and wallpaper orange, battery green, system and about grey, security, location and accounts cyan). */
    private val HUE_OF_GLYPH: Map<String, String> = mapOf(
        "wifi" to "blue_variant", "wifi_tethering" to "blue_variant", "sim_card" to "blue_variant", "satellite_alt" to "blue_variant", "vpn_key" to "blue_variant",
        "bluetooth" to "blue_variant", "link" to "blue_variant", "devices_other" to "blue_variant",
        "notifications" to "pink", "volume_up" to "pink", "flash_on" to "pink",
        "brightness_medium" to "orange", "wallpaper" to "orange", "palette" to "orange", "screen_lock_portrait" to "orange", "photo_camera" to "orange",
        "battery_full" to "green", "mode_fan" to "green",
        // Rows the reference has no hue for: HyperTweaks customises the look (display and wallpaper group, orange), the system apps updater updates apps (apps group, blue).
        "settings" to "grey", "info" to "grey", "system_update" to "blue", "tune" to "orange", "bug_report" to "grey",
        "security" to "cyan", "verified_user" to "cyan", "privacy_tip" to "cyan", "policy" to "cyan", "location_on" to "cyan", "account_circle" to "cyan",
        "google_g" to "cyan", "cloud" to "cyan", "family_restroom" to "cyan", "digital_wellbeing" to "cyan",
        "emergency" to "red",
        "accessibility_new" to "purple", "auto_awesome" to "purple", "smart_toy" to "purple", "mic" to "purple",
    )

    /** The glyph for a row, or null for a row that is not ours to change (account avatar, no icon). A row with an icon and no glyph throws. */
    private fun glyphOf(a: Access, header: Any, res: Resources): String? {
        val id = a.headerId.getLong(header)
        if (id == OWN_HEADER_ID) return LookGlyphs.BY_DRAWABLE.getValue("hypertweaks")
        val iconRes = a.headerIcon.getInt(header)
        if (iconRes == 0 || entry(res, id.toInt()) == "mi_account_settings") return null
        return LookGlyphs.BY_DRAWABLE[entry(res, iconRes)]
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
        if (position in 0 until list.size && a.getItem.invoke(adapter, position) !== list[position]) missing += "getItem-differs"
        for (h in list) {
            if (h == null) continue
            if (a.headerId.getLong(h) == OWN_HEADER_ID) continue
            val iconRes = a.headerIcon.getInt(h)
            if (iconRes == 0 || entry(res, a.headerId.getLong(h).toInt()) == "mi_account_settings") continue
            val n = entry(res, iconRes)
            if (n !in LookGlyphs.BY_DRAWABLE) missing += n
        }
        checkedList = list
        checkedSize = list.size
        verdict = missing.isEmpty()
        HookStatus.look("icons", if (verdict) "applied" else "stock:unmapped:" + missing.joinToString(","))
        return verdict
    }

    /**
     * A circle with a glyph centred in it; sizes scale with the bounds. It is mutable ([set]) so one drawable can serve every bind of
     * its row view; a new palette is picked up at the next bind.
     */
    /** One rendered icon: glyph (by its cached Path), grid, size and colours. */
    private data class Key(val glyph: Path, val grid: Float, val size: Int, val bg: Int, val fg: Int)

    // Main thread only. A few dozen bitmaps at most (about 20 glyphs, light and dark); a full cache is dropped, drawables keep their own.
    private val rendered = HashMap<Key, Bitmap>()
    private const val CACHE_MAX = 96

    private fun render(key: Key): Bitmap {
        rendered[key]?.let { return it }
        if (rendered.size >= CACHE_MAX) rendered.clear()
        val bm = Bitmap.createBitmap(key.size, key.size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bm)
        val w = key.size.toFloat()
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.color = key.bg
        c.drawCircle(w / 2f, w / 2f, w / 2f, paint)
        paint.color = key.fg
        val inset = w * (DP - GLYPH_DP) / 2f / DP
        val s = w * GLYPH_DP / DP / key.grid
        c.translate(inset, inset)
        c.scale(s, s)
        c.drawPath(key.glyph, paint)
        rendered[key] = bm
        return bm
    }

    /**
     * The icon as a bitmap drawn once per glyph and palette (a path would be rasterised again on every frame of a scroll). Re-pointing it
     * at another glyph or palette swaps the bitmap; with the values it already has, nothing happens.
     */
    internal class GlyphDrawable(private var glyph: Path, private var grid: Float, private var size: Int, private var bg: Int, private var fg: Int) : Drawable() {
        private var bitmap = render(Key(glyph, grid, size, bg, fg))
        private val paint = Paint(Paint.FILTER_BITMAP_FLAG)

        fun set(glyph: Path, grid: Float, size: Int, bg: Int, fg: Int) {
            if (glyph === this.glyph && grid == this.grid && size == this.size && bg == this.bg && fg == this.fg) return
            this.glyph = glyph
            this.grid = grid
            this.size = size
            this.bg = bg
            this.fg = fg
            bitmap = render(Key(glyph, grid, size, bg, fg))
            invalidateSelf()
        }

        override fun getIntrinsicWidth() = size
        override fun getIntrinsicHeight() = size

        override fun draw(canvas: Canvas) {
            canvas.drawBitmap(bitmap, null, bounds, paint)
        }

        override fun setAlpha(alpha: Int) {
            paint.alpha = alpha
            invalidateSelf()
        }

        override fun setColorFilter(cf: ColorFilter?) {
            paint.colorFilter = cf
            invalidateSelf()
        }

        @Deprecated("Deprecated in Java")
        override fun getOpacity() = PixelFormat.TRANSLUCENT
    }
}
