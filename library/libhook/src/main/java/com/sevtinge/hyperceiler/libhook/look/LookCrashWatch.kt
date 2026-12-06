package com.sevtinge.hyperceiler.libhook.look

import com.sevtinge.hyperceiler.common.log.XposedLog
import com.sevtinge.hyperceiler.common.utils.PrefsBridge
import com.sevtinge.hyperceiler.features.GuardChannel
import com.sevtinge.hyperceiler.features.GuardRule
import com.sevtinge.hyperceiler.features.gestures.GestureGroups
import com.sevtinge.hyperceiler.features.gestures.GestureGuard
import com.sevtinge.hyperceiler.features.look.CrashWatch
import com.sevtinge.hyperceiler.features.look.LookSwitches
import com.sevtinge.hyperceiler.libhook.utils.api.PropUtils
import android.content.Context
import android.os.DropBoxManager
import android.os.SystemProperties
import com.sevtinge.hyperceiler.libhook.base.BaseHook
import com.sevtinge.hyperceiler.libhook.base.GuardLink
import android.content.SharedPreferences
import java.io.File
import java.util.concurrent.Executors

/**
 * HYPERTWEAKS: crash guard S2 line (b), fed from CrashMonitor's AppErrors hook inside system_server. Never throws. Besides the look it
 * guards the home-screen gestures, with their own crash list and trip property: MiuiHome or the default launcher crashing twice
 * within ten minutes with a gesture switch on trips that package, and the process then installs no gesture group.
 */
object LookCrashWatch {
    private const val TAG = "HyperTweaks.LookCrashWatch"
    private val WATCHED_TAGS = setOf("data_app_anr", "data_app_native_crash", "system_app_anr", "system_app_native_crash", "SYSTEM_TOMBSTONE")
    private val watch by lazy { CrashWatch(File("/data/system/hypertweaks").toPath()) }
    private val gestureWatch by lazy { GestureGuard.watcher(File("/data/system/hypertweaks").toPath()) }
    private val worker by lazy {
        Executors.newSingleThreadExecutor { r -> Thread(r, "HyperTweaks-LookCrashWatch").apply { isDaemon = true } }
    }

    /** Per drop box tag, the time of the newest entry already read. Touched by the worker thread only. */
    private val cursor = HashMap<String, Long>()
    @Volatile private var since = Long.MAX_VALUE

    private fun lookActive(pkg: String): Boolean {
        val on = HashSet<String>()
        for (k in LookSwitches.ALL_KEYS) {
            if (PrefsBridge.getBoolean(k)) on += k
        }
        return LookSwitches.activeLayers(pkg) { it in on }.isNotEmpty()
    }

    private fun gesturesActive(pkg: String): Boolean {
        val side = GestureGroups.sideOf(pkg) ?: return false
        return GestureGroups.all().any { it.side() == side && PrefsBridge.getBoolean(it.key()) }
    }
    /** The drop box hook is in place: only entries added from now on are read. */
    @JvmStatic
    fun hookInstalled() {
        since = System.currentTimeMillis()
        watchRearm()
    }

    private val serverDir = File("/data/system/hypertweaks").toPath()
    private var rearmListener: SharedPreferences.OnSharedPreferenceChangeListener? = null

    /**
     * The user's re-arm from the app (no root): the app writes a time into the module's remote preferences, and this clears the trip
     * properties when it is newer than the one acted on last. Done now (a re-arm made while system_server was restarting), when the
     * preference changes, and before every report is counted. Never throws.
     */
    private fun watchRearm() {
        try {
            worker.execute { applyRearms() }
            val l = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
                if (key != null && key.contains("guard_rearm_")) worker.execute { applyRearms() }
            }
            rearmListener = l // preferences hold listeners weakly
            PrefsBridge.getSharedPreferences().registerOnSharedPreferenceChangeListener(l)
        } catch (t: Throwable) {
            XposedLog.e(TAG, "re-arm listener not registered", t)
        }
    }

    private fun applyRearms() {
        GuardLink.applyRearm(GuardChannel.LOOK, serverDir) { SystemProperties.set(CrashWatch.TRIP_PROPERTY, "") }
        GuardLink.applyRearm(GuardChannel.GESTURES, serverDir) { SystemProperties.set(GestureGuard.TRIP_PROPERTY, "") }
    }

    /**
     * A drop box entry was just stored by {@code DropBoxManagerService.addEntry}. Called on the service's own thread, so this
     * only queues work: the entry is read back from the drop box on a worker thread and the service's input is never touched.
     */
    @JvmStatic
    fun onDropBoxAdded(tag: String?, service: Any?) {
        if (tag == null || tag !in WATCHED_TAGS || service == null) return
        try {
            worker.execute { drain(tag, service) }
        } catch (t: Throwable) {
            XposedLog.e(TAG, "drop box report not queued", t)
        }
    }

    private fun drain(tag: String, service: Any) {
        try {
            val context = BaseHook.getObjectField(service, "mContext") as Context
            val box = context.getSystemService(DropBoxManager::class.java) ?: return
            var after = cursor[tag] ?: since
            while (true) {
                val entry = box.getNextEntry(tag, after) ?: break
                try {
                    after = entry.timeMillis
                    val text = entry.getText(4096)
                    val process = CrashWatch.processOfReport(tag, text) ?: continue
                    onReport(process, CrashWatch.incidentOfReport(tag, text), entry.timeMillis)
                } finally {
                    entry.close()
                }
            }
            cursor[tag] = after
        } catch (t: Throwable) {
            XposedLog.e(TAG, "drop box report failed", t)
        }
    }

    /** A crash seen by AppErrors; the process instance (pid) names the incident. */
    @JvmStatic
    fun onCrash(process: String, pid: Int, timeMillis: Long) {
        onReport(process, if (pid > 0) "crash:$pid" else null, timeMillis)
    }

    /** One real failure (crash, native crash, ANR) of [process]; the rule is [GuardRule]'s, a trip is for the process's package. */
    private fun onReport(process: String, incident: String?, timeMillis: Long) {
        applyRearms()
        val pkg = GuardRule.packageOf(process)
        lookReport(pkg, process, incident, timeMillis)
        gestureReport(pkg, process, incident, timeMillis)
    }

    private fun lookReport(pkg: String, process: String, incident: String?, timeMillis: Long) {
        try {
            if (!LookSwitches.hasSurface(pkg)) return
            // Nothing happens unless a look layer is active for this app: no file, no property, no log line.
            if (!lookActive(pkg)) return
            if (watch.onReport(process, incident, timeMillis, true)) {
                val now = PropUtils.getProp(CrashWatch.TRIP_PROPERTY, "")
                // system_server has no root shell: set the property directly (it may set persist.sys.*).
                SystemProperties.set(CrashWatch.TRIP_PROPERTY, CrashWatch.addTripped(now, pkg))
                GuardLink.reportTripped(GuardChannel.LOOK, pkg, "tripped:crash-watch")
                XposedLog.e(TAG, "look tripped for $pkg: two failures of $process within ${GuardRule.WINDOW_MS / 60000} minutes")
            }
        } catch (t: Throwable) {
            XposedLog.e(TAG, "crash watch failed", t)
        }
    }

    private fun gestureReport(pkg: String, process: String, incident: String?, timeMillis: Long) {
        try {
            // Nothing happens unless a gesture switch is on for this app: no file, no property, no log line.
            if (!gesturesActive(pkg)) return
            if (gestureWatch.onReport(process, incident, timeMillis, true)) {
                val now = PropUtils.getProp(GestureGuard.TRIP_PROPERTY, "")
                SystemProperties.set(GestureGuard.TRIP_PROPERTY, CrashWatch.addTripped(now, pkg))
                GuardLink.reportTripped(GuardChannel.GESTURES, pkg, "tripped:crash-watch")
                XposedLog.e(TAG, "gestures tripped for $pkg: two failures of $process within ${GuardRule.WINDOW_MS / 60000} minutes")
            }
        } catch (t: Throwable) {
            XposedLog.e(TAG, "gesture crash watch failed", t)
        }
    }
}
