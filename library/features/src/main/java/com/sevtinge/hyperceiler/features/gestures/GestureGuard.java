/* SPDX-License-Identifier: AGPL-3.0-or-later */
package com.sevtinge.hyperceiler.features.gestures;

import com.sevtinge.hyperceiler.features.look.CrashWatch;
import com.sevtinge.hyperceiler.features.look.LookGuard;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;

/**
 * Crash guard for the home-screen gestures. A crash loop in MiuiHome leaves no home screen and no recents, and in the default
 * launcher no home screen, so the gestures must switch themselves off there. This is the look's guard under the gestures' own
 * names, so neither can trip or clear the other:
 * <ul>
 *   <li>in the process: a start counter ({@link LookGuard}) that only a main-thread task a minute later clears; two starts
 *       in a row that never got that far trip it, and every gesture group stays off in that process until re-armed;</li>
 *   <li>in {@code system_server}: a watcher ({@link CrashWatch}) that sees crashes, not-responding reports and native crashes,
 *       and trips the package when two come within ten minutes while a gesture switch is on for it. It publishes the tripped
 *       packages in {@link #TRIP_PROPERTY}, which the process reads at its next start.</li>
 * </ul>
 * The app shows one marker for both and re-arms them together.
 */
public final class GestureGuard {
    public static final String COUNTER_FILE = "gestures-guard";
    public static final String TRIPPED_FILE = "gestures-tripped";
    public static final String CRASH_FILE = "gestures-crashes";
    /** System property carrying the tripped packages, comma separated. */
    public static final String TRIP_PROPERTY = "persist.sys.hypertweaks.gestures.tripped";

    private GestureGuard() {
    }

    /** The in-process counter, in the process's own files folder. */
    public static LookGuard processGuard(Path filesDir) {
        return new LookGuard(filesDir, COUNTER_FILE, TRIPPED_FILE);
    }

    /** The system_server side's list of recent crashes, in {@code dir}. */
    public static CrashWatch watcher(Path dir) {
        return new CrashWatch(dir, CRASH_FILE);
    }

    /** The files folders (device protected storage) of every process the guard looks after, in a fixed order. */
    public static List<String> filesDirs() {
        TreeSet<String> pkgs = new TreeSet<>(GestureGroups.HOST_PACKAGES);
        pkgs.addAll(GestureGroups.LAUNCHER_PACKAGES);
        List<String> dirs = new ArrayList<>();
        for (String pkg : pkgs) dirs.add("/data/user_de/0/" + pkg + "/files");
        return dirs;
    }

    /** Root shell test that succeeds when the guard has tripped anywhere: the property is set or a process left its marker. */
    public static String trippedShellCommand() {
        StringBuilder cmd = new StringBuilder("[ -n \"$(getprop " + TRIP_PROPERTY + ")\" ]");
        for (String dir : filesDirs()) cmd.append(" || [ -e ").append(dir).append("/").append(TRIPPED_FILE).append(" ]");
        return cmd.toString();
    }

    /** Root shell command that re-arms both lines everywhere (the app cannot write into another app's data). */
    public static String rearmShellCommand() {
        StringBuilder cmd = new StringBuilder("setprop " + TRIP_PROPERTY + " ''");
        for (String dir : filesDirs()) cmd.append("; ").append(LookGuard.rearmShellCommand(dir, COUNTER_FILE, TRIPPED_FILE));
        return cmd.toString();
    }
}
