package com.sevtinge.hyperceiler.libhook.look

import android.content.res.AssetManager
import android.graphics.Typeface
import android.graphics.fonts.Font
import android.graphics.fonts.FontFamily
import android.graphics.fonts.FontStyle
import android.os.Handler
import android.os.SystemClock
import android.util.ArrayMap
import com.sevtinge.hyperceiler.features.look.FontNames
import com.sevtinge.hyperceiler.libhook.base.HookStatus
import com.sevtinge.hyperceiler.libhook.look.painter.FontSpec
import java.nio.channels.FileChannel

/**
 * HYPERTWEAKS: the Google font (LOOK section 7), built on a worker thread at start and installed once per process on the main thread.
 *
 * The font of the pack (material3e: Google Sans Flex, see its [FontSpec]) ships uncompressed in the module APK and is mapped straight from it (no copy, no read on the main thread beyond
 * the page faults of the glyphs that are drawn). One family holds nine weights of the one variable file, with the system family as
 * fallback so Chinese and other scripts still use MiSans. The names Xiaomi's apps ask for (`sans-serif*`, `miui*`, `mipro*`,
 * `misans*`) are pointed at the weight their name says, in a copy of the system name map that replaces the old map in one step; the
 * static default typefaces and the native default follow. Any failure puts every old value back.
 */
internal object LookFont {

    /** The regular face of the pack's family once it is installed in this process (null before, and after a rollback); items that need the family itself read it here. */
    @Volatile
    internal var regular: Typeface? = null
        private set

    private class Prepared(
        val oldMap: Map<String, Typeface>,
        val newMap: Map<String, Typeface>,
        val replaced: Int,
        val regular: Typeface,
        val bold: Typeface,
        val italic: Typeface,
        val boldItalic: Typeface,
        val mapField: java.lang.reflect.Field,
        val defaultsField: java.lang.reflect.Field,
        val setDefault: java.lang.reflect.Method,
        val force: java.lang.reflect.Method,
    )

    /**
     * Builds the typefaces on a worker thread and installs them on `main` when they are ready, so the font leaves the start path (the
     * typefaces are only needed when text is first drawn). Reports "pending" now and "applied" or the reason from the main thread.
     */
    fun start(modulePath: String?, main: Handler, spec: FontSpec) {
        if (modulePath == null) {
            HookStatus.look("font", "skipped:no-module")
            return
        }
        HookStatus.look("font", "pending")
        Thread({
            val t0 = SystemClock.elapsedRealtimeNanos()
            val prepared = try {
                prepare(modulePath, spec)
            } catch (t: Throwable) {
                HookStatus.look("font", "failed:" + t.javaClass.simpleName)
                return@Thread
            }
            HookStatus.look("font_build_ms", "%.2f".format((SystemClock.elapsedRealtimeNanos() - t0) / 1_000_000.0))
            main.post { swap(prepared) }
        }, "look-font").start()
    }

    private fun prepare(modulePath: String, spec: FontSpec): Prepared {
        val buffer = mapFont(modulePath, spec.asset)
        val fonts = spec.weights.map { w ->
            Font.Builder(buffer).setWeight(w).setSlant(FontStyle.FONT_SLANT_UPRIGHT).setFontVariationSettings("'wght' $w").build()
        }
        val family = FontFamily.Builder(fonts[0]).also { b -> fonts.drop(1).forEach { b.addFont(it) } }.build()
        val base = Typeface.CustomFallbackBuilder(family).setSystemFallback("sans-serif")
            .setStyle(FontStyle(400, FontStyle.FONT_SLANT_UPRIGHT)).build()
        val byWeight = spec.weights.associateWith { Typeface.create(base, it, false) }
        val mapField = Typeface::class.java.getDeclaredField("sSystemFontMap").apply { isAccessible = true }
        val defaultsField = Typeface::class.java.getDeclaredField("sDefaults").apply { isAccessible = true }
        val setDefault = Typeface::class.java.getDeclaredMethod("setDefault", Typeface::class.java).apply { isAccessible = true }
        val force = Typeface::class.java.getDeclaredMethod("nativeForceSetStaticFinalField", String::class.java, Typeface::class.java)
            .apply { isAccessible = true }
        @Suppress("UNCHECKED_CAST")
        val oldMap = mapField.get(null) as Map<String, Typeface>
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
        return Prepared(oldMap, newMap, replaced, byWeight.getValue(400), byWeight.getValue(700),
            Typeface.create(base, 400, true), Typeface.create(base, 700, true), mapField, defaultsField, setDefault, force)
    }

    /** Main thread: replaces the name map and the defaults in one step; any failure puts every old value back. */
    private fun swap(p: Prepared) {
        // The look was rolled back while this swap waited for the main thread: nothing is changed.
        if (!LookEngine.live()) {
            HookStatus.look("font", "skipped:rolled-back")
            return
        }
        val t0 = SystemClock.elapsedRealtimeNanos()
        var restore: (() -> Unit)? = null
        try {
            if (p.mapField.get(null) !== p.oldMap) {
                HookStatus.look("font", "skipped:font-map-changed")
                return
            }
            val oldDefaults = (p.defaultsField.get(null) as Array<Typeface?>).copyOf()
            val oldDefault = Typeface.DEFAULT
            val oldBold = Typeface.DEFAULT_BOLD
            val oldSans = Typeface.SANS_SERIF
            restore = {
                runCatching { p.mapField.set(null, p.oldMap) }
                runCatching { System.arraycopy(oldDefaults, 0, p.defaultsField.get(null) as Array<Typeface?>, 0, oldDefaults.size) }
                runCatching { p.force.invoke(null, "DEFAULT", oldDefault) }
                runCatching { p.force.invoke(null, "DEFAULT_BOLD", oldBold) }
                runCatching { p.force.invoke(null, "SANS_SERIF", oldSans) }
                runCatching { p.setDefault.invoke(null, oldDefault) }
            }
            p.mapField.set(null, p.newMap)
            val defaults = p.defaultsField.get(null) as Array<Typeface?>
            defaults[Typeface.NORMAL] = p.regular
            defaults[Typeface.BOLD] = p.bold
            defaults[Typeface.ITALIC] = p.italic
            defaults[Typeface.BOLD_ITALIC] = p.boldItalic
            p.force.invoke(null, "DEFAULT", p.regular)
            p.force.invoke(null, "DEFAULT_BOLD", p.bold)
            p.force.invoke(null, "SANS_SERIF", p.regular)
            p.setDefault.invoke(null, p.regular)
            val undo = checkNotNull(restore)
            restore = null
            // A later rollback puts the old map and defaults back (the same step a failed swap takes).
            val kept = LookEngine.undoOnRollback {
                undo()
                regular = null
                HookStatus.look("font", "off:rolled-back")
            }
            if (!kept) return
            regular = p.regular
            HookStatus.look("font_names", p.replaced.toString())
            HookStatus.look("font", "applied")
            // Text that was set up before the font arrived (the lock screen clock) takes it now.
            LookLock.onFontReady()
            LookUnlock.onFontReady()
        } catch (t: Throwable) {
            restore?.invoke()
            HookStatus.look("font", "failed:" + t.javaClass.simpleName)
        } finally {
            HookStatus.look("font_init_ms", "%.2f".format((SystemClock.elapsedRealtimeNanos() - t0) / 1_000_000.0))
        }
    }

    /** The font file inside the module APK as a read-only mapping (the asset is stored uncompressed). */
    private fun mapFont(modulePath: String, asset: String): java.nio.ByteBuffer {
        val am = AssetManager::class.java.getDeclaredConstructor().newInstance()
        val cookie = AssetManager::class.java.getMethod("addAssetPath", String::class.java).invoke(am, modulePath) as Int
        check(cookie != 0) { "module apk not readable" }
        val fd = am.openFd(asset)
        try {
            return fd.createInputStream().use { it.channel.map(FileChannel.MapMode.READ_ONLY, fd.startOffset, fd.length) }
        } finally {
            fd.close()
        }
    }
}
