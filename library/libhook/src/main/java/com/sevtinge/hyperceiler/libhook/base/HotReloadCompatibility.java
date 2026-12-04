package com.sevtinge.hyperceiler.libhook.base;

/**
 * HYPERTWEAKS: no process hot reloads the module; a new build takes effect at the process's next start.
 *
 * <p>Hot reload swaps the module's resource loader in every process that got module resources. The old loader is then closed while
 * resource tables created from the app's own loader list (every new context inherits it) still hold its {@code ApkAssets}. The
 * process dies natively at the next configuration change (SIGSEGV in libandroidfw, {@code AssetManager2::RebuildFilterList}), or at
 * the next call into the closed object. Reproduced on 2026-12-04 in SystemUI with the look switched off, and in Settings and SystemUI
 * with it on, always after an install with a new version code; {@code system_server} died the same way three times on 2026-12-03.
 */
final class HotReloadCompatibility {
    private HotReloadCompatibility() {}

    /** Whether this process refuses the hot reload Vector offers it; also reported in the hook status file. */
    static boolean refusesHotReload() {
        return true;
    }
}
