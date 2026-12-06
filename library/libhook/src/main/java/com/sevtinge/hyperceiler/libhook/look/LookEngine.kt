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
import com.sevtinge.hyperceiler.features.GuardChannel
import com.sevtinge.hyperceiler.features.GuardRule
import com.sevtinge.hyperceiler.features.look.LookGuard
import com.sevtinge.hyperceiler.libhook.base.GuardLink
import com.sevtinge.hyperceiler.features.look.LookRecordSet
import com.sevtinge.hyperceiler.features.look.LookRollback
import com.sevtinge.hyperceiler.features.look.LookSwitches
import com.sevtinge.hyperceiler.features.look.PackRegistry
import com.sevtinge.hyperceiler.features.look.StyleTable
import com.sevtinge.hyperceiler.libhook.base.HookStatus
import com.sevtinge.hyperceiler.libhook.look.pack.material3e.Material3ePack
import com.sevtinge.hyperceiler.libhook.look.painter.PainterSet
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
    private const val SETTINGS_PKG = "com.android.settings"
    private var hostPkg: String? = null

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

    /** The design packs this build carries (LOOK section 11): the id the user chose, mapped to the painters built from the bundle's values. */
    private val packs = PackRegistry<PainterSet>().add(Material3ePack.ID, Material3ePack::create)

    @Volatile
    private var chosen: PainterSet? = null

    /** The painters of the pack this process applies; set before the session is, so every item that starts after the first attach has them. */
    internal fun painters(): PainterSet = chosen ?: throw IllegalStateException("no design pack")

    /** What a rollback must undo besides the loaders (font, Control Center switch) and the switch that turns the item hooks into no-ops. */
    private val rollback = LookRollback()

    /** False once the look was rolled back in this process: item hooks and queued callbacks (a pending font swap) check it first. */
    internal fun live(): Boolean = rollback.live()

    /** Registers how to undo a change just made; false when the look was rolled back meanwhile (the undo has run, drop the change). */
    internal fun undoOnRollback(undo: Runnable): Boolean = rollback.onRevoke(undo)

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
        if (dir == null || !LookSwitches.isSurfaceProcess(pkg, process)) return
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
            if (PrefsBridge.getBoolean("look_item_rows")) on += LookSwitches.ITEM_ROWS
            if (PrefsBridge.getBoolean("look_item_cc")) on += LookSwitches.ITEM_CC
            if (PrefsBridge.getBoolean("look_item_controls")) on += LookSwitches.ITEM_CONTROLS
            if (PrefsBridge.getBoolean("look_item_title")) on += LookSwitches.ITEM_TITLE
            if (PrefsBridge.getBoolean("look_item_chevrons")) on += LookSwitches.ITEM_CHEVRONS
            if (PrefsBridge.getBoolean("look_item_headers")) on += LookSwitches.ITEM_HEADERS
            if (PrefsBridge.getBoolean("look_item_power")) on += LookSwitches.ITEM_POWER
            if (PrefsBridge.getBoolean("look_item_lock")) on += LookSwitches.ITEM_LOCK
            if (PrefsBridge.getBoolean("look_item_motion")) on += LookSwitches.ITEM_MOTION
            if (PrefsBridge.getBoolean("look_item_panes")) on += LookSwitches.ITEM_PANES
            if (PrefsBridge.getBoolean("look_item_recents")) on += LookSwitches.ITEM_RECENTS
            if (PrefsBridge.getBoolean("look_item_security")) on += LookSwitches.ITEM_SECURITY
            if (PrefsBridge.getBoolean("look_item_battery")) on += LookSwitches.ITEM_BATTERY
            if (PrefsBridge.getBoolean("look_item_statusicons")) on += LookSwitches.ITEM_STATUSICONS
            if (PrefsBridge.getBoolean("look_item_share")) on += LookSwitches.ITEM_SHARE
            if (PrefsBridge.getBoolean("look_item_unlock_pad")) on += LookSwitches.ITEM_UNLOCK_PAD
            // The pull-down sliders are composed into the bundle by the app; the engine only reports what the process was told.
            if (PrefsBridge.getBoolean("look_item_pulldown")) {
                HookStatus.look("pulldown", "blur=" + PrefsBridge.getInt("look_pulldown_blur", 50) + ",tint=" + PrefsBridge.getInt("look_pulldown_tint", 50))
            }
            val layers = LookSwitches.activeLayers(pkg) { it in on }
            val surfaces = LookSwitches.activeSurfaces(pkg) { it in on }
            items = LookSwitches.activeItems(pkg) { it in on }
            itemShapes = StyleTable.LAYER_SHAPES in layers
            itemColors = StyleTable.LAYER_COLORS in layers
            hostSurfaces = surfaces
            hostLoader = classLoader
            hostPkg = pkg
            val tPrefs = SystemClock.elapsedRealtimeNanos()
            if (layers.isEmpty()) {
                HookStatus.look("state", "off")
                return
            }
            // Literal key: the hook-key index is built from this call. The pack the user chose; a bundle made for another one is stale.
            val packId = PrefsBridge.getString("look_pack", LookSwitches.DEFAULT_PACK)
            HookStatus.ruleEvent(RULE_ID, "INITIALIZING")
            HookStatus.ruleEvent(RULE_ID, "INITIALIZED")
            val guard = LookGuard(dir.toPath())
            // The app's re-arm (non-root): clear this process's markers before they are read. system_server clears the property.
            GuardLink.applyRearm(GuardChannel.LOOK, dir.toPath()) { guard.rearm() }
            if (CrashWatch.isTripped(PropUtils.getProp(CrashWatch.TRIP_PROPERTY, ""), pkg)) {
                GuardLink.reportTripped(GuardChannel.LOOK, pkg, "tripped:crash-watch")
                return skip("tripped:crash-watch")
            }
            if (guard.onStart(android.os.Process.myPid()) { exitCountsAsFailure(pkg, it) } == LookGuard.Outcome.TRIPPED) {
                GuardLink.reportTripped(GuardChannel.LOOK, pkg, "tripped:in-process")
                return skip("tripped:in-process")
            }
            // Cleared once this start has drawn its first frame and the main thread went idle (or after a minute): a start that crashes or
            // freezes first leaves the count behind.
            armGuardClear(guard)
            val tGuard = SystemClock.elapsedRealtimeNanos()

            // The app prepared everything; here only the stored records are read and compared, nothing is built. The process's tables
            // are one record set (a start in the middle of a write reads the whole old set or the whole new one), and the set must name the
            // pack the user chose, agree with itself on the pack, its values and its revision, and hold exactly this process's tables:
            // all of that is settled before a loader is built, let alone attached. Every table must then pass the gate, else nothing is
            // applied: a surface is never half converted. Records of earlier versions count as the first pack until the app replaces them.
            val os = PropUtils.getProp("ro.mi.os.version.incremental", Build.VERSION.INCREMENTAL)
            val targets = LookSwitches.targets(pkg, surfaces)
            val sel = LookRecordSet.select(
                PrefsBridge.getString(LookSwitches.setKey(pkg), ""),
                { PrefsBridge.getString(LookSwitches.recordKey(it), "") },
                targets.map { it.table() }, packId
            )
            if (!sel.ok()) return skip(sel.reason())
            val tSet = SystemClock.elapsedRealtimeNanos()
            val decisions = targets.indices.map { LookGate.decide(os, sel.prepared()[it], layers, surfaces, ::statOf) }
            decisions.firstOrNull { !it.apply() }?.let { return skip(it.reason()) }
            val tDecide = SystemClock.elapsedRealtimeNanos()
            val bundles = ArrayList<Bundle>()
            for ((i, t) in targets.withIndex()) {
                val loader = loaderOf(t, sel.prepared()[i]) ?: continue
                bundles += Bundle(t.table(), sel.prepared()[i], loader, decisions[i])
            }
            if (bundles.isEmpty()) return skip("skipped:no-entries")
            // HYPERTWEAKS: the name map of an obfuscated app (Security Center), from the verified table; stock names where there is none.
            LookNames.set(bundles.fold(emptyMap<String, String>()) { acc, b -> acc + b.prepared.names })
            val tLoaders = SystemClock.elapsedRealtimeNanos()
            // Painters are built when an item first asks for them, not here.
            chosen = packs.create(sel) ?: return skip(if (packs.has(sel.pack())) LookGate.REASON_PACK else LookGate.REASON_NO_PACK)
            HookStatus.look("pack", sel.pack())
            HookStatus.look("pack_record", if (sel.legacy()) "legacy" else "set")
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
            // The gate's own steps: switches (prefs), guard, stored set (select), gate decision, loaders, pack.
            HookStatus.look(
                "phase_ms",
                "gate " + us(tGate - t0) + " [prefs " + us(tPrefs - t0) + " guard " + us(tGuard - tPrefs) + " set " + us(tSet - tGuard) +
                    " decide " + us(tDecide - tSet) + " loaders " + us(tLoaders - tDecide) + " pack " + us(tGate - tLoaders) + "] hooks " +
                    us(tHooks - tGate) + " attach " + us(tDone - tHooks)
            )
        } catch (t: Throwable) {
            XposedLog.e(TAG, "look install failed", t)
            active = null
            HookStatus.look("state", "failed:" + t.javaClass.simpleName)
        } finally {
            HookStatus.look("style_init_ms", "%.2f".format((SystemClock.elapsedRealtimeNanos() - t0) / 1_000_000.0))
        }
    }

    /**
     * Whether the earlier process [pid] of this package ended in a real failure ([GuardRule.countsAsExit]: crash, native crash, ANR,
     * initialisation failure), by the system's own record of how it exited. Shared by the look and the gesture guards. Asked only when an earlier start was left uncleared; a force-stop, the low-memory killer or a
     * restart is not a failure, and neither is a pid the system has no record of. Any error reading the record also counts as no
     * failure: the system_server line of the guard still sees crashes.
     */
    @JvmStatic
    fun exitCountsAsFailure(pkg: String, pid: Int): Boolean = try {
        val am = Class.forName("android.app.ActivityManager").getMethod("getService").invoke(null)
        val slice = am.javaClass.getMethod(
            "getHistoricalProcessExitReasons", String::class.java, Int::class.javaPrimitiveType, Int::class.javaPrimitiveType, Int::class.javaPrimitiveType
        ).invoke(am, pkg, pid, 1, android.os.Process.myUid() / 100000)
        val list = slice?.javaClass?.getMethod("getList")?.invoke(slice) as? List<*>
        val info = list?.firstOrNull() as? android.app.ApplicationExitInfo
        info != null && info.pid == pid && GuardRule.countsAsExit(info.reason)
    } catch (t: Throwable) {
        XposedLog.e(TAG, "exit record not read", t)
        false
    }

    /**
     * LOOK S2(a): the counter is cleared when the first window of this process has drawn a frame and the main thread has then gone idle,
     * or after [LookGuard.CLEAR_AFTER_MS] (processes without a window). Public API only (activity lifecycle callbacks and the window's frame
     * metrics listener, both removed after the first frame); nothing per frame afterwards. Any failure leaves the 60 s rule.
     */
    private fun armGuardClear(guard: LookGuard) {
        val gate = com.sevtinge.hyperceiler.features.look.LookGuardClear()
        val clear = Runnable { runCatching { guard.clear() } }
        main.postDelayed({ if (gate.onTimeout()) clear.run() }, LookGuard.CLEAR_AFTER_MS)
        main.post { runCatching { watchFirstFrame(gate, clear, 0) } }
    }

    private fun watchFirstFrame(gate: com.sevtinge.hyperceiler.features.look.LookGuardClear, clear: Runnable, tries: Int) {
        val app = Class.forName("android.app.ActivityThread").getMethod("currentApplication").invoke(null) as? android.app.Application
        if (app == null) {
            if (tries < 50) main.postDelayed({ runCatching { watchFirstFrame(gate, clear, tries + 1) } }, 100)
            return
        }
        app.registerActivityLifecycleCallbacks(object : android.app.Application.ActivityLifecycleCallbacks {
            private var done = false
            override fun onActivityResumed(activity: android.app.Activity) {
                if (done) return
                done = true
                app.unregisterActivityLifecycleCallbacks(this)
                runCatching {
                    val w = activity.window
                    w.addOnFrameMetricsAvailableListener(object : android.view.Window.OnFrameMetricsAvailableListener {
                        private var seen = false

                        override fun onFrameMetricsAvailable(window: android.view.Window, fm: android.view.FrameMetrics, dropCount: Int) {
                            if (seen) return
                            seen = true
                            // Removing from inside the callback can fail (the window's frame observer list may already be gone): it must never
                            // reach the app, and a listener that stays does nothing after the first frame.
                            runCatching { window.removeOnFrameMetricsAvailableListener(this) }
                            gate.onFrameDrawn()
                            Looper.myQueue().addIdleHandler {
                                if (gate.onIdle()) clear.run()
                                false
                            }
                        }
                    }, main)
                }
            }

            override fun onActivityCreated(a: android.app.Activity, b: android.os.Bundle?) {}
            override fun onActivityStarted(a: android.app.Activity) {}
            override fun onActivityPaused(a: android.app.Activity) {}
            override fun onActivityStopped(a: android.app.Activity) {}
            override fun onActivitySaveInstanceState(a: android.app.Activity, b: android.os.Bundle) {}
            override fun onActivityDestroyed(a: android.app.Activity) {}
        })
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

    /** The resource table loader of a verified bundle, or null when the bundle has no entries (its files are still checked). */
    private fun loaderOf(t: LookSwitches.Target, prepared: LookGate.Prepared): ResourcesLoader? {
        if (prepared.arsc.isEmpty()) return null
        val loader = ResourcesLoader()
        (ParcelFileDescriptor::class.java.getMethod("fromData", ByteArray::class.java, String::class.java)
            .invoke(null, prepared.arsc, "look-${t.table()}") as ParcelFileDescriptor).use {
            loader.addProvider(ResourcesProvider.loadFromTable(it, filesOf(prepared.files)))
        }
        return loader
    }

    /** Serves the bytes of a table's file-backed entries (B12j vectors) by path; null when the table has none. */
    private fun filesOf(files: Map<String, ByteArray>): android.content.res.loader.AssetsProvider? {
        if (files.isEmpty()) return null
        return object : android.content.res.loader.AssetsProvider {
            // Not in the public stub, but the interface of some builds also has it; without `override` it implements it when it exists.
            @Suppress("unused")
            fun loadAsset(path: String, accessMode: Int): java.io.InputStream? =
                files[path]?.let { java.io.ByteArrayInputStream(it) }

            override fun loadAssetFd(path: String, accessMode: Int): android.content.res.AssetFileDescriptor? {
                val b = files[path] ?: return null
                val pfd = ParcelFileDescriptor::class.java.getMethod("fromData", ByteArray::class.java, String::class.java)
                    .invoke(null, b, "look-file") as ParcelFileDescriptor
                return android.content.res.AssetFileDescriptor(pfd, 0, b.size.toLong())
            }
        }
    }

    /** Size and time of a file as it is now, for the gate; null when it is not there. */
    private fun statOf(path: String): LookGate.Stat? {
        val f = File(path)
        return if (f.isFile) LookGate.Stat(path, f.length(), f.lastModified()) else null
    }

    /** Microseconds as "1.23" ms without String.format (its first call costs a fraction of a millisecond). */
    private fun us(ns: Long): String {
        val u = ns / 10_000
        return (u / 100).toString() + "." + (u % 100).toString().padStart(2, '0')
    }

    private fun hookCreation(cl: ClassLoader): Boolean {
        val cls = Class.forName("android.app.ResourcesManager", false, cl)
        var hooked = 0
        for (m in cls.declaredMethods) {
            if (m.returnType != Resources::class.java) continue
            val want = creationMethods[m.name] ?: continue
            if (m.parameterTypes.joinToString(",") { it.name } != want) continue
            m.createHook {
                after { param -> (param.result as? Resources)?.let { attach(it) } }
            }
            hooked++
        }
        return hooked > 0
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

    private var tGate = 0L

    /** T3 items switched on for this process; they start with the first good attach and only then (LOOK section 9). */
    private var items: Set<String> = emptySet()
    private var itemShapes = false
    private var itemColors = false
    private var hostSurfaces: Set<String> = emptySet()
    private var hostLoader: ClassLoader? = null

    /** Items follow the resources: installed once, after the canaries passed; a failure leaves stock and never reaches the host. */
    private val reporter: java.util.concurrent.ExecutorService by lazy {
        java.util.concurrent.Executors.newSingleThreadExecutor { r -> Thread(r, "ht-look-report").apply { isDaemon = true } }
    }

    /**
     * HYPERTWEAKS: in Settings the item hooks are installed on a worker thread while the main thread finishes the app's own start; the
     * next message of the main thread (the first activity's launch) waits for them at the front of the queue, so every hook is in place
     * before any Settings page code runs. SystemUI installs in line: its plugin loads on its own threads and has no such join point.
     */
    private fun startItems() {
        val cl = hostLoader ?: return
        itemsStarted = true
        if (hostPkg != SETTINGS_PKG) return runItems(cl)
        val done = java.util.concurrent.CountDownLatch(1)
        Thread({
            try {
                runItems(cl)
            } finally {
                done.countDown()
            }
        }, "ht-look-items").apply { isDaemon = true }.start()
        main.postAtFrontOfQueue {
            val w = SystemClock.elapsedRealtimeNanos()
            done.await(500, java.util.concurrent.TimeUnit.MILLISECONDS)
            HookStatus.look("items_join_ms", "%.2f".format((SystemClock.elapsedRealtimeNanos() - w) / 1_000_000.0))
        }
    }

    private fun runItems(cl: ClassLoader) {
        val tItems = SystemClock.elapsedRealtimeNanos()
        if ("icons" in items) {
            val ts = SystemClock.elapsedRealtimeNanos()
            try {
                if (!LookIcons.install(cl)) HookStatus.look("icons", "skipped:hooks")
            } catch (t: Throwable) {
                XposedLog.e(TAG, "icons install failed", t)
                HookStatus.look("icons", "failed:" + t.javaClass.simpleName)
            }
            HookStatus.look("icons_install_ms", "%.2f".format((SystemClock.elapsedRealtimeNanos() - ts) / 1_000_000.0))
        }
        if ("icons" in items) {
            try {
                if (!LookPages.install(cl)) HookStatus.look("pages", "skipped:hooks")
            } catch (t: Throwable) {
                XposedLog.e(TAG, "page icons install failed", t)
                HookStatus.look("pages", "failed:" + t.javaClass.simpleName)
            }
        }
        if ("dialogbuttons" in items) {
            try {
                if (!LookDialogButtons.install(cl)) HookStatus.look("dialogbuttons", "skipped:hooks")
            } catch (t: Throwable) {
                XposedLog.e(TAG, "dialog buttons install failed", t)
                HookStatus.look("dialogbuttons", "failed:" + t.javaClass.simpleName)
            }
        }
        if ("rows" in items) {
            try {
                if (!LookCards.install(cl)) HookStatus.look("rows", "skipped:hooks")
            } catch (t: Throwable) {
                XposedLog.e(TAG, "rows install failed", t)
                HookStatus.look("rows", "failed:" + t.javaClass.simpleName)
            }
        }
        if ("controls" in items) {
            try {
                if (!LookControls.install(cl)) HookStatus.look("controls", "skipped:hooks")
            } catch (t: Throwable) {
                XposedLog.e(TAG, "controls install failed", t)
                HookStatus.look("controls", "failed:" + t.javaClass.simpleName)
            }
        }
        if ("title" in items) {
            try {
                if (!LookTitle.install(cl)) HookStatus.look("title", "skipped:hooks")
            } catch (t: Throwable) {
                XposedLog.e(TAG, "title install failed", t)
                HookStatus.look("title", "failed:" + t.javaClass.simpleName)
            }
        }
        if ("chevrons" in items) {
            try {
                if (!LookChevrons.install(cl)) HookStatus.look("chevrons", "skipped:hooks")
            } catch (t: Throwable) {
                XposedLog.e(TAG, "chevrons install failed", t)
                HookStatus.look("chevrons", "failed:" + t.javaClass.simpleName)
            }
        }
        if ("headers" in items) {
            try {
                if (!LookHeaders.install(cl)) HookStatus.look("headers", "skipped:hooks")
            } catch (t: Throwable) {
                XposedLog.e(TAG, "headers install failed", t)
                HookStatus.look("headers", "failed:" + t.javaClass.simpleName)
            }
        }
        if ("cc" in items) {
            try {
                if (!LookCc.install(cl, itemShapes)) HookStatus.look("cc", "skipped:hooks")
            } catch (t: Throwable) {
                XposedLog.e(TAG, "control center install failed", t)
                HookStatus.look("cc", "failed:" + t.javaClass.simpleName)
            }
        }
        if ("power" in items) {
            try {
                if (!LookPower.install(cl)) HookStatus.look("power", "skipped:hooks")
            } catch (t: Throwable) {
                XposedLog.e(TAG, "power menu install failed", t)
                HookStatus.look("power", "failed:" + t.javaClass.simpleName)
            }
        }
        if ("lock" in items) {
            try {
                if (!LookLock.install(cl, itemColors)) HookStatus.look("lock", "skipped:hooks")
                if (!LookUnlock.install(cl, itemColors, "unlockpad" in items)) HookStatus.look("unlock", "skipped:hooks")
            } catch (t: Throwable) {
                XposedLog.e(TAG, "lock screen install failed", t)
                HookStatus.look("lock", "failed:" + t.javaClass.simpleName)
            }
        }
        if ("motion" in items) {
            try {
                if (!LookMotion.install(cl, hostPkg ?: "", hostSurfaces)) HookStatus.look("motion", "skipped:hooks")
            } catch (t: Throwable) {
                XposedLog.e(TAG, "motion install failed", t)
                HookStatus.look("motion", "failed:" + t.javaClass.simpleName)
            }
        }
        if ("panes" in items) {
            try {
                if (!LookPanes.install(cl, itemColors)) HookStatus.look("panes", "skipped:hooks")
            } catch (t: Throwable) {
                XposedLog.e(TAG, "two-pane install failed", t)
                HookStatus.look("panes", "failed:" + t.javaClass.simpleName)
            }
        }
        if ("statusicons" in items) {
            // File-backed glyphs of the SystemUI table: the bundle's read-back already inflated them (S7), so here is nothing to hook.
            HookStatus.look("statusicons", "applied")
        }
        if ("recents" in items) {
            try {
                if (!LookRecents.install(cl)) HookStatus.look("recents", "skipped:hooks")
            } catch (t: Throwable) {
                XposedLog.e(TAG, "recents install failed", t)
                HookStatus.look("recents", "failed:" + t.javaClass.simpleName)
            }
        }
        if ("battery" in items) {
            try {
                if (!LookBattery.install(cl)) HookStatus.look("battery", "skipped:hooks")
            } catch (t: Throwable) {
                XposedLog.e(TAG, "battery icon install failed", t)
                HookStatus.look("battery", "failed:" + t.javaClass.simpleName)
            }
        }
        if ("share" in items) {
            try {
                if (!LookShare.install(cl)) HookStatus.look("share", "skipped:hooks")
            } catch (t: Throwable) {
                XposedLog.e(TAG, "share sheet install failed", t)
                HookStatus.look("share", "failed:" + t.javaClass.simpleName)
            }
        }
        if ("volume" in items) {
            try {
                if (!LookVolume.install(cl)) HookStatus.look("volume", "skipped:hooks")
            } catch (t: Throwable) {
                XposedLog.e(TAG, "volume panel install failed", t)
                HookStatus.look("volume", "failed:" + t.javaClass.simpleName)
            }
        }
        HookStatus.look("items_ms", "%.2f".format((SystemClock.elapsedRealtimeNanos() - tItems) / 1_000_000.0))
    }

    private val CANARY_VALUE = Regex("""(-?[0-9.]+)(dp|sp)""")

    private val apkAssetsMethod by lazy { android.content.res.AssetManager::class.java.getMethod("getApkAssets") }

    // HYPERTWEAKS: looked up once per process; a lookup per ApkAssets entry of every Resources object cost milliseconds at start.
    private val assetPathMethod by lazy { Class.forName("android.content.res.ApkAssets").getMethod("getAssetPath") }

    // HYPERTWEAKS: ApkAssets.getAssetPath() does not check that the object is still open; on a closed one it takes a lock at address 0
    // and kills the process natively. getDebugName() only reads the Java field and says "<destroyed>" for a closed one. ApkAssets.close()
    // and both getters synchronize on the ApkAssets itself, so holding its monitor across the check and the read keeps close() from running in between.
    private val debugNameMethod by lazy { Class.forName("android.content.res.ApkAssets").getMethod("getDebugName") }

    /** The APK paths this Resources object loads, or null when one of its ApkAssets is already closed (somebody else's loader): leave it alone. */
    private fun apkPaths(r: Resources): List<String>? {
        val assets = apkAssetsMethod.invoke(r.assets) as Array<*>
        val paths = ArrayList<String>(assets.size)
        for (a in assets) {
            synchronized(a!!) {
                if (debugNameMethod.invoke(a) == "<destroyed>") return null
                paths += assetPathMethod.invoke(a) as String
            }
        }
        return paths
    }

    private val attached: MutableSet<Resources> = Collections.newSetFromMap(WeakHashMap())

    /** Attachment is serialized on the main thread: other threads hand over and wait briefly, else leave stock values. */
    private fun attach(r: Resources) {
        if (active == null || seen.containsKey(r)) return
        if (Looper.myLooper() == Looper.getMainLooper()) {
            attachNow(r)
        } else {
            val latch = java.util.concurrent.CountDownLatch(1)
            main.post { try { attachNow(r) } finally { latch.countDown() } }
            latch.await(300, java.util.concurrent.TimeUnit.MILLISECONDS)
        }
    }

    private fun attachNow(r: Resources) {
        val a = active ?: return
        if (seen.containsKey(r)) return
        try {
            val paths = apkPaths(r) ?: return
            var matched = false
            for (b in a.bundles) {
                if (b.prepared.apks[0].path !in paths) continue
                if (!b.canariesChecked) {
                    b.canariesChecked = true
                    // S1: the files the process loads for this package now must be exactly the verified ones (a split added since the
                    // digests were checked changes what the package's resources are), each by size and time.
                    val live = LookGate.checkInstalledSet(b.prepared, paths, ::statOf)
                    if (!live.apply()) {
                        b.decision = live
                        return rollBack(live.reason())
                    }
                    val bad = b.prepared.canaries.filter { !canaryMatches(r, it) }.map { it.name() }
                    b.decision = LookGate.withCanaries(b.decision, bad)
                    if (!b.decision.apply()) return rollBack(b.decision.reason())
                }
                r.addLoaders(b.loader)
                attached += r
                val wrong = readBack(r, b)
                if (wrong != null) return rollBack("failed:readback:$wrong")
                matched = true
            }
            if (!matched) return
            seen[r] = true
            if (!reported) {
                reported = true
                HookStatus.look("state", "applied")
                HookStatus.ruleEvent(RULE_ID, "INSTALLED")
                HookStatus.ruleEvent(RULE_ID, "EXECUTED")
                HookStatus.look("density", r.displayMetrics.density.toString())
                HookStatus.look("font_scale", r.configuration.fontScale.toString())
                // The font follows the resources (S1 canaries passed) and never takes them down with it.
                if (a.font) LookFont.start(HookStatus.moduleApk(), main, painters().font)
                startItems()
            }
            // HYPERTWEAKS: the status rows (one formatted string per changed value, a dozen to a hundred per Resources object) are only a
            // read-back for the tests and the app: they are written on a worker thread, not on the start path.
            val paths2 = paths
            val bundles = a.bundles
            reporter.execute {
                try {
                    for (b in bundles) {
                        if (b.prepared.apks[0].path !in paths2) continue
                        for (c in b.prepared.checks) {
                            val id = java.lang.Long.decode(c.id()).toInt()
                            when (c.kind()) {
                                "c" -> HookStatus.look("color." + c.name(), "#%08x".format(r.getColor(id, null)))
                                "i" -> HookStatus.look("int." + c.name(), r.getInteger(id).toString())
                                "f" -> HookStatus.look("float." + c.name(), r.getFloat(id).toString())
                                else -> HookStatus.look("px." + c.name(), r.getDimensionPixelSize(id).toString())
                            }
                        }
                    }
                } catch (t: Throwable) {
                    XposedLog.e(TAG, "check rows failed", t)
                }
            }
        } catch (t: Throwable) {
            XposedLog.e(TAG, "attach failed", t)
            rollBack("failed:" + t.javaClass.simpleName)
        }
    }

    /**
     * Any failure: every loader attached in this process comes off again, nothing more is attached, and what the look changed besides
     * the loaders is undone (the font is put back, the Control Center's switch gets its real value). Hooks that cannot be removed see
     * [live] false and pass everything through; a font swap still waiting for the main thread is refused.
     */
    private fun rollBack(reason: String) {
        val a = active
        active = null
        if (a != null) {
            for (r in attached.toList()) for (b in a.bundles) runCatching { r.removeLoaders(b.loader) }
        }
        attached.clear()
        rollback.revoke()
        if (itemsStarted) {
            for ((item, keys) in ITEM_KEYS) if (item in items) for (k in keys) HookStatus.look(k, "off:rolled-back")
        }
        HookStatus.look("state", reason)
    }

    private val ITEM_KEYS = mapOf(
        "icons" to listOf("icons", "pages", "search", "rowstate"),
        "dialogbuttons" to listOf("dialogbuttons"),
        "rows" to listOf("rows", "rows_fill"),
        "controls" to listOf("switch"),
        "title" to listOf("title"),
        "chevrons" to listOf("chevrons"),
        "headers" to listOf("headers"),
        "cc" to listOf("cc", "cc_backdrop", "cc_tiles"),
        "power" to listOf("power"),
        "lock" to listOf("lock"),
        "motion" to listOf("motion", "motion_settings", "motion_shade", "motion_cc", "motion_press", "motion_settings_left", "motion_shade_left", "motion_cc_left"),
        "panes" to listOf("panes"),
        "volume" to listOf("volume"),
        "recents" to listOf("recents", "recents_clear"),
        "battery" to listOf("battery"),
        "share" to listOf("share"),
        "statusicons" to listOf("statusicons"),
    )
    private var itemsStarted = false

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
                tv.type == (when (c.kind()) {
                    "i" -> TypedValue.TYPE_INT_DEC
                    "f" -> TypedValue.TYPE_FLOAT
                    else -> TypedValue.TYPE_DIMENSION
                }) && tv.data == c.data()
            }
            if (!ok) {
                if (c.kind() == "c") {
                    val ref = if (night && c.refNight() != null) c.refNight() else c.ref()
                    HookStatus.look("readback_detail", "%s got %08x want %08x night %b ui %x".format(c.name(), r.getColor(id, null), r.getColor(java.lang.Long.decode(ref).toInt(), null), night, r.configuration.uiMode))
                }
                return c.name()
            }
        }
        // File-backed entries: the first and the last must inflate (a table whose XML the framework rejects is rolled back whole).
        val ids = a.prepared.fileIds
        for (fid in listOfNotNull(ids.firstOrNull(), ids.lastOrNull()).distinct()) {
            val ok = try { r.getDrawable(java.lang.Long.decode(fid).toInt(), null) != null } catch (_: Throwable) { false }
            if (!ok) return "file:$fid"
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
