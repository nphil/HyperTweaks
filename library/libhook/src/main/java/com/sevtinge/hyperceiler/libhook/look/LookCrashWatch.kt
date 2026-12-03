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

    @JvmStatic
    fun onCrash(pkg: String, timeMillis: Long) {
        try {
            if (LookSwitches.surfaceKey(pkg) == null) return
            val on = PrefsBridge.getBoolean("look_master") && PrefsBridge.getBoolean("look_surface_settings")
            if (watch.onReport(pkg, timeMillis, on)) {
                val now = PropUtils.getProp(CrashWatch.TRIP_PROPERTY, "")
                PropUtils.setProp(CrashWatch.TRIP_PROPERTY, CrashWatch.addTripped(now, pkg))
                XposedLog.e(TAG, "look tripped for $pkg: two crashes within ${CrashWatch.WINDOW_MS / 60000} minutes")
            }
        } catch (t: Throwable) {
            XposedLog.e(TAG, "crash watch failed", t)
        }
    }
}
