package com.sevtinge.hyperceiler.libhook.base;

import android.os.Build;

import androidx.annotation.Nullable;

import com.sevtinge.hyperceiler.libhook.utils.api.DeviceHelper;

/** In-process resource migration compatibility, independent of launcher APK versions. */
final class HotReloadCompatibility {
    private HotReloadCompatibility() {}

    /**
     * Preflight veto, not a feature/configuration gate: normal target startup and live
     * preference delivery are unchanged. Two cases keep the old generation until the process
     * restarts:
     * <ul>
     * <li>OS4 on Android 17 reproduced resource-table native crashes after APK hot replacement.</li>
     * <li>HYPERTWEAKS: {@code system_server}. Replacing the module there closed the old
     * generation's resource loaders while framework resource tables still used them; the tablet
     * then died natively (SIGSEGV in libandroidfw) 10 s to 40 min after an install, three times
     * on 2026-12-03. A crash in {@code system_server} soft-restarts the whole device, and the new
     * build is picked up at its next start anyway.</li>
     * </ul>
     */
    static boolean requiresProcessRestart(int sdk, boolean hyperOs4, boolean systemServer) {
        return systemServer || (sdk == 37 && hyperOs4);
    }

    /** What this process does when Vector offers it a hot reload; also reported in the hook status file. */
    static boolean refusesHotReload(@Nullable String processName) {
        return requiresProcessRestart(Build.VERSION.SDK_INT, DeviceHelper.System.isHyperOSVersion(4f),
            BaseLoad.SYSTEM_SERVER.equals(processName) || "system_server".equals(processName));
    }
}
