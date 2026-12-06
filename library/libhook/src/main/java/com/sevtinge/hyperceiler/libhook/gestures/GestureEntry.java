/* SPDX-License-Identifier: AGPL-3.0-or-later */
package com.sevtinge.hyperceiler.libhook.gestures;

import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import com.sevtinge.hyperceiler.common.utils.PrefsBridge;
import com.sevtinge.hyperceiler.features.GuardChannel;
import com.sevtinge.hyperceiler.features.gestures.GestureGroups;
import com.sevtinge.hyperceiler.features.gestures.GestureGroups.Side;
import com.sevtinge.hyperceiler.features.gestures.GestureGuard;
import com.sevtinge.hyperceiler.features.look.CrashWatch;
import com.sevtinge.hyperceiler.features.look.LookGuard;
import com.sevtinge.hyperceiler.libhook.base.DataBase;
import com.sevtinge.hyperceiler.libhook.base.GuardLink;
import com.sevtinge.hyperceiler.libhook.base.HookStatus;
import com.sevtinge.hyperceiler.libhook.base.ModuleMatcher;
import com.sevtinge.hyperceiler.libhook.utils.api.PropUtils;

import java.io.File;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

import io.github.libxposed.api.XposedModule;

/**
 * B6: HyperLauncherX folded into the module. Lets MiuiHome's gesture navigation and recents run while another launcher
 * (Smart Launcher) is the default home. Started from {@code XposedInitEntry} for the target process, so it runs only where
 * the module's own gates (hooks allowed for the app, verified OS, safe mode, modified app) let hooks load.
 *
 * <p>Each group is one switch, default off; nothing at all is touched while every switch of the process's side is off: no
 * reflection, no thread, no hook. Hot reload is not used: a second install pass does nothing.
 *
 * <p>Where this meets upstream's launcher rules (none of the upstream rules below is shown or on by default today):
 * <ul>
 *   <li>Dock hiding ({@code HideDock}, {@code SlideUpOnlyShowDock}): same classes ({@code GestureTouchEventTracker},
 *       {@code DockGestureHelper}), different methods than {@code gestures_no_dock}. {@code HideDock} wants the dock hidden
 *       too, so both on is fine. {@code SlideUpOnlyShowDock} wants it shown: with another launcher as home the dock views are
 *       gone and the follow-gesture check is false, so ours wins and that hook never has a dock to show.</li>
 *   <li>Dock style ({@code home_dock_unlock_style}, HyperOS 4 only): invisible once the dock is hidden, so ours wins.</li>
 *   <li>Drawer blur ({@code home_drawer_blur}): MiuiHome's drawer is never bound while another launcher is home
 *       ({@code gestures_light_desktop}), so the blur has nothing to blur: ours wins; as home again the process restarts.</li>
 *   <li>Recents rules (memory info, card animation, corner size, animation rates): they hook other methods (recents
 *       decorations, swipe helpers, corner radius, spring response); ours observe {@code RectFSpringAnim.onUpdate} and
 *       replace none of them, so both work together.</li>
 * </ul>
 */
public final class GestureEntry {
    private static final String TAG = "HyperTweaks.Gestures";
    private static final AtomicBoolean INSTALLED = new AtomicBoolean();
    private static volatile LookGuard guard;

    private GestureEntry() {
    }

    /** Never throws into the app. */
    public static void install(XposedModule xposed, String processName, String pkg, File filesDir, ClassLoader loader) {
        try {
            Side side = GestureGroups.sideOf(pkg);
            if (side == null || !pkg.equals(processName)) return; // only the app's main process
            Set<String> run = GestureGroups.runnable(side, GestureEntry::on);
            List<String> blocked = GestureGroups.blocked(side, GestureEntry::on);
            if (run.isEmpty() && blocked.isEmpty()) return; // everything off: nothing is touched
            if (!INSTALLED.compareAndSet(false, true)) return; // a second pass (hot reload) installs nothing
            for (String key : blocked) Log.w(TAG, key + " is on but something it needs is off: not installed");
            if (run.isEmpty() || !allowed(pkg)) {
                for (GestureGroups.Group g : GestureGroups.all()) if (g.side() == side) GestureReport.off(g.key());
                return;
            }
            String stopped = crashGuardStop(pkg, filesDir);
            if (stopped != null) { // crash loop: no home screen or recents is worse than no gestures
                Log.e(TAG, "gestures stay off in " + pkg + " (" + stopped + "): re-arm them in the HyperTweaks app");
                for (GestureGroups.Group g : GestureGroups.all()) if (g.side() == side) GestureReport.skipped(g.key(), stopped);
                return;
            }
            if (side == Side.MIUI_HOME) {
                MiuiHomeSide.install(xposed, pkg, loader, run);
            } else {
                IconSync.installLauncher(xposed, pkg, run);
            }
        } catch (Throwable t) {
            Log.e(TAG, "gestures not installed in " + pkg, t);
        }
    }

    /**
     * The crash guard (see {@link GestureGuard}): null when the groups may install, else why not. Counts this start in the
     * process's own files folder; a main-thread task a minute from now, which only runs if the process stayed responsive that
     * long, takes the count away. Two starts in a row that never got that far, or two crashes seen by system_server, stop all
     * groups in this process until the user re-arms.
     */
    private static String crashGuardStop(String pkg, File filesDir) {
        try {
            // The app's re-arm (non-root): clear this process's markers before they are read. system_server clears the property.
            if (filesDir != null) {
                LookGuard mine = GestureGuard.processGuard(filesDir.toPath());
                GuardLink.applyRearm(GuardChannel.GESTURES, filesDir.toPath(), mine::rearm);
            }
            if (CrashWatch.isTripped(PropUtils.getProp(GestureGuard.TRIP_PROPERTY, ""), pkg)) return reported(pkg, "tripped:crash-watch");
            if (filesDir == null) return null;
            LookGuard g = GestureGuard.processGuard(filesDir.toPath());
            if (g.onStart(android.os.Process.myPid(), earlier -> com.sevtinge.hyperceiler.libhook.look.LookEngine.exitCountsAsFailure(pkg, earlier)) == LookGuard.Outcome.TRIPPED) return reported(pkg, "tripped:in-process");
            guard = g;
            new Handler(Looper.getMainLooper()).postDelayed(() -> {
                Thread t = new Thread(GestureEntry::deliberateExit, "HyperTweaksGesturesGuard"); // the file is not touched on the main thread
                t.setDaemon(true);
                t.start();
            }, LookGuard.CLEAR_AFTER_MS);
        } catch (Throwable t) {
            Log.w(TAG, "crash guard unavailable in " + pkg + ": " + t);
        }
        return null;
    }

    /** Tells the app that the guard stopped the gestures here (no root needed to show it), and hands the reason back. */
    private static String reported(String pkg, String reason) {
        GuardLink.reportTripped(GuardChannel.GESTURES, pkg, reason);
        return reason;
    }

    /** This start is known good, or about to end on purpose (a restart this module asks for): it must not count as a crash. */
    static void deliberateExit() {
        LookGuard g = guard;
        if (g == null) return;
        try {
            g.clear();
        } catch (Throwable t) {
            Log.w(TAG, "crash guard count not cleared", t);
        }
    }

    /** Safe mode and modified-app checks, as every rule gets them from the module matcher. */
    private static boolean allowed(String pkg) {
        DataBase any = new DataBase(pkg, -1, -1, -1F, -1F, ModuleMatcher.DEVICE_ALL);
        ModuleMatcher matcher = new ModuleMatcher(ModuleMatcher.MatchContext.builder()
            .exactMatch(true)
            .debugMode(PrefsBridge.getBoolean("development_debug_mode"))
            .build());
        return matcher.shouldLoad(any, pkg);
    }

    /** One read per switch, literal keys so the key scanner sees them. */
    private static boolean on(String key) {
        return switch (key) {
            case GestureGroups.DEFAULT_HOME -> PrefsBridge.getBoolean("gestures_default_home");
            case GestureGroups.STAYS_ALIVE -> PrefsBridge.getBoolean("gestures_stays_alive");
            case GestureGroups.APP_THREAD -> PrefsBridge.getBoolean("gestures_app_thread");
            case GestureGroups.TRACKING -> PrefsBridge.getBoolean("gestures_tracking");
            case GestureGroups.LAUNCHER_LIFECYCLE -> PrefsBridge.getBoolean("gestures_launcher_lifecycle");
            case GestureGroups.HOME_HANDOFF -> PrefsBridge.getBoolean("gestures_home_handoff");
            case GestureGroups.LEAVING_RECENTS -> PrefsBridge.getBoolean("gestures_leaving_recents");
            case GestureGroups.GESTURE_SETTING -> PrefsBridge.getBoolean("gestures_setting");
            case GestureGroups.ICON_TARGET -> PrefsBridge.getBoolean("gestures_icon_target");
            case GestureGroups.FLOATING_ICON -> PrefsBridge.getBoolean("gestures_floating_icon");
            case GestureGroups.ICON_SLOT -> PrefsBridge.getBoolean("gestures_icon_slot");
            case GestureGroups.WALLPAPER_ZOOM -> PrefsBridge.getBoolean("gestures_wallpaper_zoom");
            case GestureGroups.PICTURE_TOUCHES -> PrefsBridge.getBoolean("gestures_picture_touches");
            case GestureGroups.LIGHT_DESKTOP -> PrefsBridge.getBoolean("gestures_light_desktop");
            case GestureGroups.NO_DOCK -> PrefsBridge.getBoolean("gestures_no_dock");
            case GestureGroups.LAUNCHER_ICONS -> PrefsBridge.getBoolean("gestures_launcher_icons");
            case GestureGroups.LAUNCHER_HANDOVER -> PrefsBridge.getBoolean("gestures_launcher_handover");
            case GestureGroups.LAUNCHER_WALLPAPER -> PrefsBridge.getBoolean("gestures_launcher_wallpaper");
            default -> false;
        };
    }
}
