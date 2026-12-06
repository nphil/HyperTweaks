/* SPDX-License-Identifier: AGPL-3.0-or-later */
package com.sevtinge.hyperceiler.features;

/**
 * The one rule every crash guard of the module follows (LOOK section 3, S2): the boot-loop guard of {@code system_server}, the look
 * guard (in-process counter and the {@code system_server} crash watcher), the gesture guard and upstream's safe mode. Nothing else
 * decides what a failure is, how many trip a guard, or in how long. Pure Java, no Android.
 *
 * <ul>
 *   <li>What counts: a Java crash, a native crash, an "application not responding", an initialisation failure; for
 *       {@code system_server} a boot that never reached boot-complete. Nothing else: the user's force-stop, the low-memory killer or
 *       any other kill by the system, a freeze, an app update, a dependency or permission change are not failures
 *       ({@link #countsAsExit}).</li>
 *   <li>How many and when: {@link #TRIP_COUNT} failures of the same process within {@link #WINDOW_MS} trip it ({@link #trips},
 *       {@link #inWindow}).</li>
 *   <li>Windowless processes: a process whose name has a suffix after a colon ({@code com.android.settings:remote}) never draws a
 *       window. The in-process lines (look, gestures) run only in a package's main process, so such a process never takes part in
 *       their "reached its first frame" proof; {@code system_server} still counts its real crashes, per process name, and a trip
 *       is for its package ({@link #packageOf}).</li>
 * </ul>
 */
public final class GuardRule {
    /** Failures of the same process that trip a guard. */
    public static final int TRIP_COUNT = 2;
    /** Failures further apart than this do not add up. */
    public static final long WINDOW_MS = 10 * 60 * 1000;

    // android.app.ApplicationExitInfo reasons (constant values are API).
    private static final int REASON_CRASH = 4;
    private static final int REASON_CRASH_NATIVE = 5;
    private static final int REASON_ANR = 6;
    private static final int REASON_INITIALIZATION_FAILURE = 7;

    private GuardRule() {
    }

    /**
     * Whether a process exit of this {@code ApplicationExitInfo} reason is a real failure. Judged by the reason only: reason 13
     * ("other", used for low-memory and other kills by the system) never counts, whatever its description says; neither does 3
     * (low memory), 10 (user requested, a force-stop), 9 (excessive resource usage), 12 (dependency died), 14 (freezer),
     * 15 (package updated).
     */
    public static boolean countsAsExit(int reason) {
        return reason == REASON_CRASH || reason == REASON_CRASH_NATIVE || reason == REASON_ANR || reason == REASON_INITIALIZATION_FAILURE;
    }

    /** Whether a failure at {@code thenMs} still adds up at {@code nowMs}. A time in the future (a clock that moved back) counts as recent. */
    public static boolean inWindow(long thenMs, long nowMs) {
        return nowMs - thenMs <= WINDOW_MS;
    }

    /** Whether this many failures within the window trip the guard. */
    public static boolean trips(int failuresInWindow) {
        return failuresInWindow >= TRIP_COUNT;
    }

    /** The package a process name belongs to: the name without a {@code :suffix}. */
    public static String packageOf(String process) {
        int colon = process.indexOf(':');
        return colon > 0 ? process.substring(0, colon) : process;
    }
}
