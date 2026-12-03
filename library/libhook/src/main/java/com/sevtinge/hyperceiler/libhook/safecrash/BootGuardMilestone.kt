package com.sevtinge.hyperceiler.libhook.safecrash

import com.sevtinge.hyperceiler.common.log.XposedLog
import com.sevtinge.hyperceiler.features.BootGuard
import io.github.lingqiqi5211.ezhooktool.xposed.dsl.createHook

/**
 * HYPERTWEAKS: tells the boot-loop guard that this start of system_server got through boot.
 *
 * Hooks `SystemServiceManager.startBootPhase` and, once phase 1000 (PHASE_BOOT_COMPLETED) has run,
 * clears the guard's counter. ActivityManagerService starts that phase in `finishBooting`, which
 * happens at the lock screen, before the user unlocks and with no dependency on a registered
 * receiver. Nothing here may throw into system_server.
 */
class BootGuardMilestone(private val classLoader: ClassLoader, private val guard: BootGuard) {
    /** True when at least one hook is in place. */
    fun install(): Boolean {
        var installed = 0
        runCatching {
            val manager = Class.forName("com.android.server.SystemServiceManager", false, classLoader)
            for (method in manager.declaredMethods) {
                if (method.name != "startBootPhase") continue
                method.createHook {
                    after { param ->
                        runCatching {
                            if ((param.args.lastOrNull() as? Int) == PHASE_BOOT_COMPLETED) guard.bootCompleted()
                        }
                    }
                }
                installed++
            }
        }.onFailure { XposedLog.e(TAG, "Boot guard milestone hook failed", it) }
        return installed > 0
    }

    private companion object {
        const val TAG = "BootGuard"
        const val PHASE_BOOT_COMPLETED = 1000
    }
}
