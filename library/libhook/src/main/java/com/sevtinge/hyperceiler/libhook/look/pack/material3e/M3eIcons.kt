package com.sevtinge.hyperceiler.libhook.look.pack.material3e

import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable
import androidx.core.graphics.PathParser
import com.sevtinge.hyperceiler.features.look.PackValues
import com.sevtinge.hyperceiler.libhook.base.HookStatus
import com.sevtinge.hyperceiler.libhook.look.painter.IconPainter
import com.sevtinge.hyperceiler.libhook.look.painter.PackDrawable
import com.sevtinge.hyperceiler.libhook.look.painter.isNight

/**
 * HYPERTWEAKS: the icons of the material3e pack (LOOK item 7): a Material Symbols glyph on a circle. Main-list rows get the hue of their
 * section (Android 17's homepage circles), the pages' rows one palette circle, the Wi-Fi details button a plain gear.
 */
internal class M3eIcons(v: PackValues) : IconPainter {
    private val circleDp = v.dp("icon.circle.size")
    private val glyphDp = v.dp("icon.glyph.size")
    private val pageCircle = intArrayOf(v.colorId("icon.page.circle", false), v.colorId("icon.page.circle", true))
    private val pageGlyph = intArrayOf(v.colorId("icon.page.glyph", false), v.colorId("icon.page.glyph", true))
    private val detailsDp = v.dp("details.size")
    private val detailsColor = intArrayOf(v.colorId("text.secondary", false), v.colorId("text.secondary", true))

    // Main thread only (rows are bound there).
    private val paths = HashMap<String, Path>()
    private val pagePaths = HashMap<String, Path>()
    private var gearPath: Path? = null
    private var lastBg = 0
    private var lastFg = 0

    override fun hasGlyph(glyph: String): Boolean = glyph in M3eGlyphs.PATHS

    override fun hasPageGlyph(glyph: String): Boolean = glyph in M3eGlyphsPages.PATHS

    override fun listIcon(res: Resources, glyph: String, existing: Drawable?): Drawable {
        val night = res.isNight()
        val tones = TONES[HUE_OF_GLYPH[glyph]] ?: TONES.getValue("blue")
        val bg = if (night) tones[1] else tones[0]
        val fg = tones[2]
        val path = paths.getOrPut(glyph) { PathParser.createPathFromPathData(M3eGlyphs.PATHS.getValue(glyph)) }
        if (bg != lastBg || fg != lastFg) {
            lastBg = bg
            lastFg = fg
            HookStatus.look("icons_bg", "#%06x".format(bg and 0xffffff))
            HookStatus.look("icons_fg", "#%06x".format(fg and 0xffffff))
            HookStatus.look("icons_night", night.toString())
        }
        val grid = M3eGlyphs.GRID[glyph] ?: GRID
        val px = Math.round(circleDp * res.displayMetrics.density)
        // One drawable per holder, re-pointed at the row's glyph: a bind with unchanged colours and density allocates nothing.
        val own = existing as? GlyphDrawable ?: return GlyphDrawable(path, grid, px, bg, fg)
        own.set(path, grid, px, bg, fg)
        return own
    }

    override fun pageIcon(res: Resources, glyph: String): Drawable {
        val n = if (res.isNight()) 1 else 0
        val path = pagePaths.getOrPut(glyph) { PathParser.createPathFromPathData(M3eGlyphsPages.PATHS.getValue(glyph)) }
        val px = Math.round(circleDp * res.displayMetrics.density)
        return GlyphDrawable(path, M3eGlyphsPages.GRID[glyph] ?: GRID, px, res.getColor(pageCircle[n], null), res.getColor(pageGlyph[n], null))
    }

    override fun detailsIcon(res: Resources): PackDrawable {
        val path = gearPath ?: PathParser.createPathFromPathData(M3eGlyphs.PATHS.getValue("settings")).also { gearPath = it }
        return Gear(path, res)
    }

    /** One rendered icon: glyph (by its cached Path), grid, size and colours. */
    private data class Key(val glyph: Path, val grid: Float, val size: Int, val bg: Int, val fg: Int)

    // Main thread only. A few dozen bitmaps at most (about 20 glyphs, light and dark); a full cache is dropped, drawables keep their own.
    private val rendered = HashMap<Key, Bitmap>()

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
        val inset = w * (circleDp - glyphDp) / 2f / circleDp
        val s = w * glyphDp / circleDp / key.grid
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
    private inner class GlyphDrawable(private var glyph: Path, private var grid: Float, private var size: Int, private var bg: Int, private var fg: Int) : Drawable() {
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

    /** The plain gear of the Wi-Fi details button: one per button view, re-read by every bind. */
    private inner class Gear(private val glyph: Path, res: Resources) : PackDrawable() {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private var key = -1
        private var side = 0f

        init {
            refresh(res)
        }

        override fun refresh(res: Resources) {
            val night = res.isNight()
            val k = (if (night) 1 else 0) or (res.displayMetrics.densityDpi shl 1)
            if (k == key) return
            key = k
            side = detailsDp * res.displayMetrics.density
            paint.color = res.getColor(detailsColor[if (night) 1 else 0], null)
            invalidateSelf()
        }

        override fun getIntrinsicWidth(): Int = Math.round(side)
        override fun getIntrinsicHeight(): Int = Math.round(side)

        override fun draw(canvas: Canvas) {
            val b = bounds
            if (b.isEmpty) return
            // The glyph is on a 960 grid (Material Symbols); one scale and one translate, no allocation.
            val side = Math.min(b.width(), b.height()).toFloat()
            val k = side / (M3eGlyphs.GRID["settings"] ?: GRID)
            canvas.save()
            canvas.translate(b.exactCenterX() - side / 2f, b.exactCenterY() - side / 2f)
            canvas.scale(k, k)
            canvas.drawPath(glyph, paint)
            canvas.restore()
        }

        override fun setAlpha(alpha: Int) {
            paint.alpha = alpha
        }

        override fun setColorFilter(cf: ColorFilter?) {
            paint.colorFilter = cf
        }

        @Deprecated("Deprecated in Java")
        override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
    }

    private companion object {
        const val GRID = 960f
        const val CACHE_MAX = 96

        /**
         * Android 17's homepage circles: one hue per section, the circle tone 90 (light) or 80 (dark), the glyph tone 30 in both (the reference finds no night override).
         * The values are those tones of the hue (HCT) with ARGB opaque: light circle, dark circle, glyph.
         */
        val TONES: Map<String, IntArray> = mapOf(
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
        val HUE_OF_GLYPH: Map<String, String> = mapOf(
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
    }
}
