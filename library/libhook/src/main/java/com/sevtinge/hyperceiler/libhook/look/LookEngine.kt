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
import java.lang.ref.WeakReference
import java.util.Collections
import java.util.WeakHashMap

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

    /** One verified table of a process: its loader and the APK it is for. A process has one per table (SystemUI's plugin APK would add a second). */
    private class Bundle(
        val table: String,
        val prepared: LookGate.Prepared,
        val loader: ResourcesLoader,
        var decision: LookGate.Decision
    ) {
        var canariesChecked = false
    }

    private class Session(val bundles: List<Bundle>, val font: Boolean)

    @Volatile
    private var active: Session? = null
    private val seen: MutableMap<Resources, Boolean> = Collections.synchronizedMap(WeakHashMap())
    private var reported = false
    private var installedOnce = false
    private val main = Handler(Looper.getMainLooper())

    /** The only ResourcesManager methods that create Resources objects on this build; any other shape means no look. */
    private val creationMethods = mapOf(
        "createBaseTokenResources" to
            "android.os.IBinder,java.lang.String,[Ljava.lang.String;,[Ljava.lang.String;,[Ljava.lang.String;,[Ljava.lang.String;," +
            "int,android.content.res.Configuration,android.content.res.CompatibilityInfo,java.lang.ClassLoader,java.util.List",
        "getResources" to
            "android.os.IBinder,java.lang.String,[Ljava.lang.String;,[Ljava.lang.String;,[Ljava.lang.String;,[Ljava.lang.String;," +
            "java.lang.Integer,android.content.res.Configuration,android.content.res.CompatibilityInfo,java.lang.ClassLoader,java.util.List"
    )

    @JvmStatic
    fun install(process: String?, pkg: String, dir: File?, classLoader: ClassLoader) {
        if (!LookSwitches.hasSurface(pkg)) return
        if (dir == null || process != pkg) return
        // Vector can deliver the package to the module twice in one SystemUI start; a second pass would count a second start for the
        // crash guard and replace the live session with one that never attaches.
        synchronized(this) {
            if (installedOnce) return
            installedOnce = true
        }
        val t0 = SystemClock.elapsedRealtimeNanos()
        try {
            val on = HashSet<String>()
            // Literal keys: the hook-key index is built from these calls.
            if (PrefsBridge.getBoolean("look_master")) on += LookSwitches.MASTER
            if (PrefsBridge.getBoolean("look_surface_settings")) on += LookSwitches.SURFACE_SETTINGS
            if (PrefsBridge.getBoolean("look_surface_dialogs")) on += LookSwitches.SURFACE_DIALOGS
            if (PrefsBridge.getBoolean("look_surface_shade")) on += LookSwitches.SURFACE_SHADE
            if (PrefsBridge.getBoolean("look_surface_cc")) on += LookSwitches.SURFACE_CC
            if (PrefsBridge.getBoolean("look_surface_volume")) on += LookSwitches.SURFACE_VOLUME
            if (PrefsBridge.getBoolean("look_layer_colors")) on += LookSwitches.LAYER_COLORS
            if (PrefsBridge.getBoolean("look_layer_shapes")) on += LookSwitches.LAYER_SHAPES
            if (PrefsBridge.getBoolean("look_layer_type")) on += LookSwitches.LAYER_TYPE
            if (PrefsBridge.getBoolean("look_item_icons")) on += LookSwitches.ITEM_ICONS
            if (PrefsBridge.getBoolean("look_item_dialogbuttons")) on += LookSwitches.ITEM_DIALOG_BUTTONS
            if (PrefsBridge.getBoolean("look_item_cc")) on += LookSwitches.ITEM_CC
            val layers = LookSwitches.activeLayers(pkg) { it in on }
            val surfaces = LookSwitches.activeSurfaces(pkg) { it in on }
            items = LookSwitches.activeItems(pkg) { it in on }
            itemShapes = StyleTable.LAYER_SHAPES in layers
            hostLoader = classLoader
            val tPrefs = SystemClock.elapsedRealtimeNanos()
            if (layers.isEmpty()) {
                HookStatus.look("state", "off")
                return
            }
            HookStatus.ruleEvent(RULE_ID, "INITIALIZING")
            HookStatus.ruleEvent(RULE_ID, "INITIALIZED")
            if (CrashWatch.isTripped(PropUtils.getProp(CrashWatch.TRIP_PROPERTY, ""), pkg)) {
                return skip("tripped:crash-watch")
            }
            // HYPERTWEAKS: the start work that does not depend on each other runs side by side, so the start costs the longest piece, not
            // the sum: the crash guard's file write, and for each table the stored bundle's parse, its fingerprint compare and the
            // resource table's loader. Every piece is joined before anything is hooked; a failure in any of them stops the whole look.
            val guard = LookGuard(dir.toPath())
            val os = PropUtils.getProp("ro.mi.os.version.incremental", Build.VERSION.INCREMENTAL)
            val guardTask = Task("HyperTweaks-look-guard") { guard.onStart() }
            val tableTasks = LookSwitches.targets(pkg, surfaces).map { t -> t to Task("HyperTweaks-look-" + t.table()) { prepareTable(t, os, layers, surfaces) } }
            if (guardTask.await() == LookGuard.Outcome.TRIPPED) {
                return skip("tripped:in-process")
            }
            val tGuard = SystemClock.elapsedRealtimeNanos()
            // Cleared by a main-thread task a minute from now: a start that crashes or freezes first leaves the count behind.
            main.postDelayed({ runCatching { guard.clear() } }, LookGuard.CLEAR_AFTER_MS)

            // The app prepared everything; here only the stored bundles are read and compared, nothing is built. Every table of the
            // process must pass, else nothing is applied: a surface is never half converted.
            val bundles = ArrayList<Bundle>()
            val tableMs = ArrayList<String>()
            for ((t, task) in tableTasks) {
                val r = task.await()
                tableMs += "%s %.2f".format(t.table(), task.millis)
                if (!r.decision.apply() || r.prepared == null) return skip(r.decision.reason())
                if (r.loader != null) bundles += Bundle(t.table(), r.prepared, r.loader, r.decision)
            }
            if (bundles.isEmpty()) return skip("skipped:no-entries")
            tGate = SystemClock.elapsedRealtimeNanos()
            active = Session(bundles, StyleTable.LAYER_TYPE in layers)
            HookStatus.look("state", "waiting")
            HookStatus.look("layers", layers.joinToString(","))
            HookStatus.look("surfaces", surfaces.joinToString(","))
            HookRegistrar.require("RESOURCES_CREATED")
            if (!hookCreation(classLoader)) return skip("skipped:hooks")
            val tHooks = SystemClock.elapsedRealtimeNanos()
            attachExisting()
            val tDone = SystemClock.elapsedRealtimeNanos()
            // HYPERTWEAKS: where the start time goes (ms): prefs and gate, the creation hooks, attaching the existing resources.
            HookStatus.look("phase_ms", "gate %.2f hooks %.2f attach %.2f".format((tGate - t0) / 1e6, (tHooks - tGate) / 1e6, (tDone - tHooks) / 1e6))
            HookStatus.look("gate_ms", "prefs %.2f guard %.2f (%.2f) tables %s".format((tPrefs - t0) / 1e6, (tGuard - tPrefs) / 1e6, guardTask.millis,
                tableMs.joinToString(" ")))
        } catch (t: Throwable) {
            XposedLog.e(TAG, "look install failed", t)
            active = null
            HookStatus.look("state", "failed:" + t.javaClass.simpleName)
        } finally {
            HookStatus.look("style_init_ms", "%.2f".format((SystemClock.elapsedRealtimeNanos() - t0) / 1_000_000.0))
        }
    }

    /** True once the table of this name is attached and its canaries passed in a live session: an item that depends on it may start. */
    internal fun tableApplied(table: String): Boolean {
        val a = active ?: return false
        return a.bundles.any { it.table == table && it.canariesChecked && it.decision.apply() }
    }

    private fun skip(reason: String) {
        active = null
        HookStatus.look("state", reason)
    }

    /** One piece of the start work on its own thread: the caller waits for it and gets its value, or its failure thrown. */
    private class Task<T>(name: String, body: () -> T) {
        private var value: T? = null
        private var error: Throwable? = null
        var millis = 0.0
            private set
        private val thread = Thread({
            val t = SystemClock.elapsedRealtimeNanos()
            try {
                value = body()
            } catch (e: Throwable) {
                error = e
            }
            millis = (SystemClock.elapsedRealtimeNanos() - t) / 1e6
        }, name).also { it.start() }

        fun await(): T {
            thread.join()
            error?.let { throw it }
            @Suppress("UNCHECKED_CAST")
            return value as T
        }
    }

    private class TableResult(val prepared: LookGate.Prepared?, val decision: LookGate.Decision, val loader: ResourcesLoader?)

    /** The stored bundle of one table, its fingerprint decision and (when it has entries) the resource table loader. */
    private fun prepareTable(t: LookSwitches.Target, os: String, layers: Set<String>, surfaces: Set<String>): TableResult {
        val prepared = LookGate.parse(PrefsBridge.getString(LookSwitches.recordKey(t.table), ""))
        val decision = LookGate.decide(os, prepared, layers, surfaces, prepared?.installed ?: emptyList(), prepared?.updated ?: 0L) { path ->
            val f = File(path)
            if (f.isFile) LookGate.Stat(path, f.length(), f.lastModified()) else null
        }
        if (!decision.apply() || prepared == null || prepared.arsc.isEmpty()) return TableResult(prepared, decision, null)
        val loader = ResourcesLoader()
        (ParcelFileDescriptor::class.java.getMethod("fromData", ByteArray::class.java, String::class.java)
            .invoke(null, prepared.arsc, "look-${t.table()}") as ParcelFileDescriptor).use {
            loader.addProvider(ResourcesProvider.loadFromTable(it, null))
        }
        return TableResult(prepared, decision, loader)
    }

    private fun rollBack(reason: String) {
        val a = active
        active = null
        if (a != null) {
            for (r in attached.toList()) for (b in a.bundles) runCatching { r.removeLoaders(b.loader) }
        }
        attached.clear()
        HookStatus.look("state", reason)
    }

    /** S7: every changed value must now read as ours through this Resources. Returns the first name that does not, or null. */
    private fun readBack(r: Resources, a: Bundle): String? {
        val night = (r.configuration.uiMode and 0x30) == 0x20
        for (c in a.prepared.checks) {
            val id = java.lang.Long.decode(c.id()).toInt()
            val ok = if (c.kind() == "c") {
                val ref = if (night && c.refNight() != null) c.refNight() else c.ref()
                r.getColor(id, null) == r.getColor(java.lang.Long.decode(ref).toInt(), null)
            } else {
                val tv = TypedValue()
                r.getValue(id, tv, true)
                tv.type == (if (c.kind() == "i") TypedValue.TYPE_INT_DEC else TypedValue.TYPE_DIMENSION) && tv.data == c.data()
            }
            if (!ok) {
                if (c.kind() == "c") {
                    val ref = if (night && c.refNight() != null) c.refNight() else c.ref()
                    HookStatus.look("readback_detail", "%s got %08x want %08x night %b ui %x".format(c.name(), r.getColor(id, null), r.getColor(java.lang.Long.decode(ref).toInt(), null), night, r.configuration.uiMode))
                }
                return c.name()
            }
        }
        return null
    }

    /** S1: a stock dimension that is not in our table must still read as the table says, else ids moved. */
    private fun canaryMatches(r: Resources, c: LookGate.Canary): Boolean {
        val m = CANARY_VALUE.matchEntire(c.value()) ?: return false
        val tv = TypedValue()
        r.getValue(java.lang.Long.decode(c.id()).toInt(), tv, true)
        if (tv.type != TypedValue.TYPE_DIMENSION) return false
        val unit = if (m.groupValues[2] == "dp") 1 else 2
        return (tv.data and 0xf) == unit && Math.abs(TypedValue.complexToFloat(tv.data) - m.groupValues[1].toFloat()) < 0.02f
    }
}
