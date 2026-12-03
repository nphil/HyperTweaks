package com.sevtinge.hyperceiler.libhook.look

import android.content.res.Resources
import android.content.res.loader.ResourcesLoader
import android.content.res.loader.ResourcesProvider
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.util.TypedValue
import com.sevtinge.hyperceiler.common.log.XposedLog
import com.sevtinge.hyperceiler.common.utils.PrefsBridge
import com.sevtinge.hyperceiler.features.look.ArscWriter
import com.sevtinge.hyperceiler.features.look.CrashWatch
import com.sevtinge.hyperceiler.features.look.HookRegistrar
import com.sevtinge.hyperceiler.features.look.LookGate
import com.sevtinge.hyperceiler.features.look.LookGuard
import com.sevtinge.hyperceiler.features.look.LookSwitches
import com.sevtinge.hyperceiler.features.look.StyleTable
import com.sevtinge.hyperceiler.libhook.base.HookStatus
import com.sevtinge.hyperceiler.libhook.utils.api.PropUtils
import io.github.lingqiqi5211.ezhooktool.xposed.dsl.createHook
import java.io.File
import java.io.InputStreamReader
import java.lang.ref.WeakReference
import java.util.Collections
import java.util.WeakHashMap
import java.util.zip.ZipFile

/**
 * HYPERTWEAKS: the Google look engine (LOOK sections 3 to 6, mechanism L): serves our values for the resources named in a style table by
 * attaching a loader built from the table to every Resources object of the target APK.
 *
 * It does nothing at all (no file, no hook, no thread) unless the master, the surface and a layer switch are on. Then, in order:
 * crash guard (S2), exact-build gate (S1), table build, canary read-back on the first Resources object (S1), attach, read-back of
 * every changed value (S7). Any failure leaves stock values. Nothing here throws into the host app or touches the main thread
 * except the guard's counter file.
 */
object LookEngine {
    private const val TAG = "HyperTweaks.Look"
    private const val RULE_ID = "com.sevtinge.hyperceiler.libhook.look.LookEngine"

    private class Active(
        val table: StyleTable,
        val entries: List<StyleTable.Entry>,
        val loader: ResourcesLoader,
        var decision: LookGate.Decision
    )

    @Volatile
    private var active: Active? = null
    private val seen: MutableMap<Resources, Boolean> = Collections.synchronizedMap(WeakHashMap())
    private var canariesChecked = false
    private var reported = false

    @JvmStatic
    fun install(process: String?, pkg: String, dir: File?, classLoader: ClassLoader) {
        val surface = LookSwitches.surfaceName(pkg) ?: return
        if (dir == null || process != pkg) return
        val t0 = SystemClock.elapsedRealtimeNanos()
        try {
            val on = HashSet<String>()
            if (PrefsBridge.getBoolean("look_master")) on += LookSwitches.MASTER
            if (PrefsBridge.getBoolean("look_surface_settings")) on += LookSwitches.SURFACE_SETTINGS
            if (PrefsBridge.getBoolean("look_layer_colors")) on += LookSwitches.LAYER_COLORS
            if (PrefsBridge.getBoolean("look_layer_shapes")) on += LookSwitches.LAYER_SHAPES
            if (PrefsBridge.getBoolean("look_layer_type")) on += LookSwitches.LAYER_TYPE
            val layers = LookSwitches.activeLayers(pkg) { it in on }
            if (layers.isEmpty()) {
                HookStatus.look("state", "off")
                return
            }
            HookStatus.ruleEvent(RULE_ID, "INITIALIZING")
            HookStatus.ruleEvent(RULE_ID, "INITIALIZED")
            if (CrashWatch.isTripped(PropUtils.getProp(CrashWatch.TRIP_PROPERTY, ""), pkg)) {
                return skip("tripped:crash-watch")
            }
            val guard = LookGuard(dir.toPath())
            if (guard.onStart() == LookGuard.Outcome.TRIPPED) {
                return skip("tripped:in-process")
            }
            // Cleared by a main-thread task a few seconds from now: a start that crashes or freezes first leaves the count behind.
            Handler(Looper.getMainLooper()).postDelayed({ runCatching { guard.clear() } }, LookGuard.CLEAR_AFTER_MS)

            val apkPath = HookStatus.moduleApk() ?: return skip("skipped:no-module-apk")
            val os = PropUtils.getProp("ro.mi.os.version.incremental", Build.VERSION.INCREMENTAL)
            val table = loadTable(apkPath, "$os-$surface") ?: return skip(LookGate.REASON_OS)
            val decision = LookGate.decide(os, table, PrefsBridge.getString("look_verified_settings", "")) { path ->
                val f = File(path)
                if (f.isFile) LookGate.Stat(path, f.length(), f.lastModified()) else null
            }
            if (!decision.apply()) return skip(decision.reason())

            val entries = table.entries.filter { it.layer in layers }
            val arsc = ArscWriter.build(table, layers) ?: return skip("skipped:empty-table")
            val file = File(dir, "look-$surface.arsc")
            val tmp = File(dir, file.name + ".tmp")
            tmp.writeBytes(arsc)
            tmp.renameTo(file)
            val loader = ResourcesLoader()
            ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use {
                loader.addProvider(ResourcesProvider.loadFromTable(it, null))
            }
            active = Active(table, entries, loader, decision)
            HookStatus.look("state", "waiting")
            HookStatus.look("layers", layers.joinToString(","))
            HookRegistrar.require("RESOURCES_CREATED")
            hookCreation(classLoader)
            attachExisting()
        } catch (t: Throwable) {
            XposedLog.e(TAG, "look install failed", t)
            active = null
            HookStatus.look("state", "failed:" + t.javaClass.simpleName)
        } finally {
            HookStatus.look("style_init_ms", "%.2f".format((SystemClock.elapsedRealtimeNanos() - t0) / 1_000_000.0))
        }
    }

    private fun skip(reason: String) {
        active = null
        HookStatus.look("state", reason)
    }

    private fun loadTable(moduleApk: String, id: String): StyleTable? {
        ZipFile(moduleApk).use { zip ->
            val e = zip.getEntry("assets/hypertweaks/look/$id.json") ?: return null
            return InputStreamReader(zip.getInputStream(e), Charsets.UTF_8).use { StyleTable.parse(it) }
        }
    }

    private fun hookCreation(cl: ClassLoader) {
        val cls = Class.forName("android.app.ResourcesManager", false, cl)
        for (m in cls.declaredMethods) {
            if (m.returnType != Resources::class.java) continue
            m.createHook {
                after { param -> (param.result as? Resources)?.let { attach(it) } }
            }
        }
    }

    /** Resources objects that exist already (created before the hook). */
    private fun attachExisting() {
        val cls = Class.forName("android.app.ResourcesManager")
        val rm = cls.getMethod("getInstance").invoke(null)
        val refs = ArrayList<Resources>()
        runCatching {
            val f = cls.getDeclaredField("mResourceReferences").apply { isAccessible = true }
            synchronized(rm) { (f.get(rm) as List<*>).forEach { (it as? WeakReference<*>)?.get()?.let { r -> refs += r as Resources } } }
        }
        runCatching {
            val f = cls.getDeclaredField("mActivityResourceReferences").apply { isAccessible = true }
            val map = f.get(rm) as Map<*, *>
            synchronized(rm) {
                for (ar in map.values) {
                    val list = ar!!.javaClass.getDeclaredField("activityResources").apply { isAccessible = true }.get(ar) as List<*>
                    list.forEach { (it as? WeakReference<*>)?.get()?.let { r -> refs += r as Resources } }
                }
            }
        }
        refs.forEach { attach(it) }
    }

    private val apkAssetsMethod by lazy { android.content.res.AssetManager::class.java.getMethod("getApkAssets") }

    private fun apkPaths(r: Resources): List<String> {
        val assets = apkAssetsMethod.invoke(r.assets) as Array<*>
        return assets.map { it!!.javaClass.getMethod("getAssetPath").invoke(it) as String }
    }

    private fun attach(r: Resources) {
        val a = active ?: return
        if (seen.containsKey(r)) return
        try {
            val target = a.table.apks[0].path
            if (target !in apkPaths(r)) return
            if (!canariesChecked) {
                canariesChecked = true
                val bad = a.table.canaries.filter { !canaryMatches(r, it) }.map { it.name }
                a.decision = LookGate.withCanaries(a.decision, bad)
                if (!a.decision.apply()) return skip(a.decision.reason())
            }
            r.addLoaders(a.loader)
            val wrong = readBack(r, a)
            if (wrong != null) {
                r.removeLoaders(a.loader)
                return skip("failed:readback:$wrong")
            }
            seen[r] = true
            if (!reported) {
                reported = true
                HookStatus.look("state", "applied")
                HookStatus.ruleEvent(RULE_ID, "INSTALLED")
                HookStatus.ruleEvent(RULE_ID, "EXECUTED")
                for (e in a.entries) {
                    if (e.type == "color") HookStatus.look("color." + e.name, "#%08x".format(r.getColor(e.idValue(), null)))
                }
            }
        } catch (t: Throwable) {
            XposedLog.e(TAG, "attach failed", t)
            skip("failed:" + t.javaClass.simpleName)
        }
    }

    /** S7: every changed value must now read as ours through this Resources. Returns the first name that does not, or null. */
    private fun readBack(r: Resources, a: Active): String? {
        val night = (r.configuration.uiMode and 0x30) == 0x20
        for (e in a.entries) {
            val ok = if (e.type == "color") {
                val ref = if (night && e.ref_night_id != null) e.ref_night_id else e.ref_id
                r.getColor(e.idValue(), null) == r.getColor(java.lang.Long.decode(ref).toInt(), null)
            } else {
                val tv = TypedValue()
                r.getValue(e.idValue(), tv, true)
                tv.type == TypedValue.TYPE_DIMENSION && tv.data == ArscWriter.dimension(e.ours)
            }
            if (!ok) return e.name
        }
        return null
    }

    /** S1: a stock dimension that is not in our table must still read as the table says, else ids moved. */
    private fun canaryMatches(r: Resources, c: StyleTable.Canary): Boolean {
        val m = Regex("""(-?[0-9.]+)(dp|sp)""").matchEntire(c.value) ?: return false
        val tv = TypedValue()
        r.getValue(java.lang.Long.decode(c.id).toInt(), tv, true)
        if (tv.type != TypedValue.TYPE_DIMENSION) return false
        val unit = if (m.groupValues[2] == "dp") 1 else 2
        return (tv.data and 0xf) == unit && Math.abs(TypedValue.complexToFloat(tv.data) - m.groupValues[1].toFloat()) < 0.02f
    }
}
