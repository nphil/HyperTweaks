package com.sevtinge.hyperceiler.libhook.look

import com.sevtinge.hyperceiler.common.log.XposedLog
import com.sevtinge.hyperceiler.common.utils.PrefsBridge
import com.sevtinge.hyperceiler.features.look.CrashWatch
import com.sevtinge.hyperceiler.features.look.LookSwitches
import com.sevtinge.hyperceiler.libhook.utils.api.PropUtils
import java.io.File

/** HYPERTWEAKS: crash guard S2 line (b), fed from CrashMonitor's AppErrors hook inside system_server. Never throws. */
object LookCrashWatch {
    private const val TAG = "HyperTweaks.LookCrashWatch"
    private val watch by lazy { CrashWatch(File("/data/system/hypertweaks").toPath()) }

    private fun lookActive(pkg: String): Boolean {
        val on = HashSet<String>()
        for (k in listOf("look_master", "look_surface_settings", "look_layer_colors", "look_layer_shapes", "look_layer_type")) {
            if (PrefsBridge.getBoolean(k)) on += k
        }
        return LookSwitches.activeLayers(pkg) { it in on }.isNotEmpty()
    }

    /** An ANR or native crash reported through the drop box (tag and text of the entry). */
    @JvmStatic
    fun onDropBox(tag: String?, text: String?) {
        try {
            val pkg = CrashWatch.packageOfReport(tag, text) ?: return
            onCrash(pkg, System.currentTimeMillis())
        } catch (t: Throwable) {
            XposedLog.e(TAG, "drop box report failed", t)
        }
    }

    @JvmStatic
    fun onCrash(pkg: String, timeMillis: Long) {
        try {
            if (LookSwitches.surfaceKey(pkg) == null) return
            // Nothing happens unless a look layer is active for this app: no file, no property, no log line.
            if (!lookActive(pkg)) return
            if (watch.onReport(pkg, timeMillis, true)) {
                val now = PropUtils.getProp(CrashWatch.TRIP_PROPERTY, "")
                PropUtils.setProp(CrashWatch.TRIP_PROPERTY, CrashWatch.addTripped(now, pkg))
                XposedLog.e(TAG, "look tripped for $pkg: two crashes within ${CrashWatch.WINDOW_MS / 60000} minutes")
            }
        } catch (t: Throwable) {
            XposedLog.e(TAG, "crash watch failed", t)
        }
    }
}
