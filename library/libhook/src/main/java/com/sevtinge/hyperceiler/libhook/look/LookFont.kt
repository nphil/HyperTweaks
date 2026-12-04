package com.sevtinge.hyperceiler.libhook.look

import android.content.res.AssetManager
import android.graphics.Typeface
import android.graphics.fonts.Font
import android.graphics.fonts.FontFamily
import android.graphics.fonts.FontStyle
import android.os.SystemClock
import android.util.ArrayMap
import com.sevtinge.hyperceiler.features.look.FontNames
import com.sevtinge.hyperceiler.libhook.base.HookStatus
import java.nio.channels.FileChannel

/**
 * HYPERTWEAKS: the Google font (LOOK section 7), applied once per process at start.
 *
 * Google Sans Flex ships uncompressed in the module APK and is mapped straight from it (no copy, no read on the main thread beyond
 * the page faults of the glyphs that are drawn). One family holds nine weights of the one variable file, with the system family as
 * fallback so Chinese and other scripts still use MiSans. The names Xiaomi's apps ask for (`sans-serif*`, `miui*`, `mipro*`,
 * `misans*`) are pointed at the weight their name says, in a copy of the system name map that replaces the old map in one step; the
 * static default typefaces and the native default follow. Any failure puts every old value back.
 */
internal object LookFont {
    private const val ASSET = "hypertweaks/look/fonts/GoogleSansFlex.ttf"
    private val WEIGHTS = intArrayOf(100, 200, 300, 400, 500, 600, 700, 800, 900)

    /** Returns "applied" or the reason nothing was changed. */
    fun apply(modulePath: String?): String {
        if (modulePath == null) return "skipped:no-module"
        val t0 = SystemClock.elapsedRealtimeNanos()
        var restore: (() -> Unit)? = null
        return try {
            val buffer = mapFont(modulePath)
            val t1 = SystemClock.elapsedRealtimeNanos()
            val fonts = WEIGHTS.map { w ->
                Font.Builder(buffer).setWeight(w).setSlant(FontStyle.FONT_SLANT_UPRIGHT).setFontVariationSettings("'wght' $w").build()
            }
            val family = FontFamily.Builder(fonts[0]).also { b -> fonts.drop(1).forEach { b.addFont(it) } }.build()
            val t2 = SystemClock.elapsedRealtimeNanos()
            val base = Typeface.CustomFallbackBuilder(family).setSystemFallback("sans-serif")
                .setStyle(FontStyle(400, FontStyle.FONT_SLANT_UPRIGHT)).build()
            val t3 = SystemClock.elapsedRealtimeNanos()
            val byWeight = WEIGHTS.associateWith { Typeface.create(base, it, false) }
            val t4 = SystemClock.elapsedRealtimeNanos()

            val mapField = Typeface::class.java.getDeclaredField("sSystemFontMap").apply { isAccessible = true }
            val defaultsField = Typeface::class.java.getDeclaredField("sDefaults").apply { isAccessible = true }
            val setDefault = Typeface::class.java.getDeclaredMethod("setDefault", Typeface::class.java).apply { isAccessible = true }
            val force = Typeface::class.java.getDeclaredMethod("nativeForceSetStaticFinalField", String::class.java, Typeface::class.java)
                .apply { isAccessible = true }

            @Suppress("UNCHECKED_CAST")
            val oldMap = mapField.get(null) as Map<String, Typeface>
            val oldDefaults = (defaultsField.get(null) as Array<Typeface?>).copyOf()
            val oldDefault = Typeface.DEFAULT
            val oldBold = Typeface.DEFAULT_BOLD
            val oldSans = Typeface.SANS_SERIF
            restore = {
                runCatching { mapField.set(null, oldMap) }
                runCatching { System.arraycopy(oldDefaults, 0, defaultsField.get(null) as Array<Typeface?>, 0, oldDefaults.size) }
                runCatching { force.invoke(null, "DEFAULT", oldDefault) }
                runCatching { force.invoke(null, "DEFAULT_BOLD", oldBold) }
                runCatching { force.invoke(null, "SANS_SERIF", oldSans) }
                runCatching { setDefault.invoke(null, oldDefault) }
            }

            val newMap = ArrayMap<String, Typeface>(oldMap.size)
            var replaced = 0
            for ((k, v) in oldMap) {
                val w = FontNames.weightFor(k)
                if (w != null) {
                    newMap[k] = byWeight.getValue(w)
                    replaced++
                } else {
                    newMap[k] = v
                }
            }
            val regular = byWeight.getValue(400)
            val bold = byWeight.getValue(700)
            mapField.set(null, newMap)
            val defaults = defaultsField.get(null) as Array<Typeface?>
            defaults[Typeface.NORMAL] = regular
            defaults[Typeface.BOLD] = bold
            defaults[Typeface.ITALIC] = Typeface.create(base, 400, true)
            defaults[Typeface.BOLD_ITALIC] = Typeface.create(base, 700, true)
            force.invoke(null, "DEFAULT", regular)
            force.invoke(null, "DEFAULT_BOLD", bold)
            force.invoke(null, "SANS_SERIF", regular)
            setDefault.invoke(null, regular)
            restore = null
            val t5 = SystemClock.elapsedRealtimeNanos()
            // HYPERTWEAKS: where the font time goes (ms): map the file, nine fonts and the family, the fallback collection, nine weights, the swap.
            HookStatus.look("font_phase_ms", "map %.2f fonts %.2f base %.2f weights %.2f swap %.2f".format(
                (t1 - t0) / 1e6, (t2 - t1) / 1e6, (t3 - t2) / 1e6, (t4 - t3) / 1e6, (t5 - t4) / 1e6))
            HookStatus.look("font_names", replaced.toString())
            "applied"
        } catch (t: Throwable) {
            restore?.invoke()
            "failed:" + t.javaClass.simpleName
        } finally {
            HookStatus.look("font_init_ms", "%.2f".format((SystemClock.elapsedRealtimeNanos() - t0) / 1_000_000.0))
        }
    }

    /** The font file inside the module APK as a read-only mapping (the asset is stored uncompressed). */
    private fun mapFont(modulePath: String): java.nio.ByteBuffer {
        val am = AssetManager::class.java.getDeclaredConstructor().newInstance()
        val cookie = AssetManager::class.java.getMethod("addAssetPath", String::class.java).invoke(am, modulePath) as Int
        check(cookie != 0) { "module apk not readable" }
        val fd = am.openFd(ASSET)
        try {
            return fd.createInputStream().use { it.channel.map(FileChannel.MapMode.READ_ONLY, fd.startOffset, fd.length) }
        } finally {
            fd.close()
        }
    }
}
