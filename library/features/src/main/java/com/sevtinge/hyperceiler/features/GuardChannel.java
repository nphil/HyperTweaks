/* SPDX-License-Identifier: AGPL-3.0-or-later */
package com.sevtinge.hyperceiler.features;

import com.sevtinge.hyperceiler.features.gestures.GestureGroups;
import com.sevtinge.hyperceiler.features.look.LookSwitches;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

/**
 * How the crash guards (look, gestures) talk to the HyperTweaks app without root. The app cannot read another app's files or
 * its own markers' system property, so the processes talk to it through the module's own channels:
 * <ul>
 *   <li>trip reports, hooked process or {@code system_server} to app: a {@code call} on the app's exported provider
 *       ({@link #METHOD_REPORT}); the app keeps them in its own preferences and shows them;</li>
 *   <li>re-arm, app to hooks: the app writes {@link #rearmKey} (a time) into the module's remote preferences, which every
 *       hooked process can read. A process clears its own markers at its next start when the time is newer than the one it
 *       last acted on ({@link #consumeRearm}); {@code system_server} clears the trip property when the time changes.</li>
 * </ul>
 * The root shell commands stay as a fallback for a device where the app has root. This class holds the rules only, no Android.
 */
public final class GuardChannel {
    public static final String LOOK = "look";
    public static final String GESTURES = "gestures";
    public static final String METHOD_REPORT = "guard_report";
    public static final String EXTRA_GUARD = "guard";
    public static final String EXTRA_PKG = "pkg";
    public static final String EXTRA_REASON = "reason";
    /** The uid of {@code system_server}, which reports for the packages it watches. */
    public static final int SYSTEM_UID = 1000;
    private static final int MAX_REASON = 80;
    private static final String STATE_PREFIX = "tripped.";

    private GuardChannel() {
    }

    public static boolean isGuard(String guard) {
        return LOOK.equals(guard) || GESTURES.equals(guard);
    }

    /** Module preference (as {@code PrefsBridge} names it) that carries the time of the user's last re-arm. */
    public static String rearmKey(String guard) {
        return "guard_rearm_" + guard;
    }

    /** Key under which the app stores one package's trip for one guard. */
    public static String stateKey(String guard, String pkg) {
        return STATE_PREFIX + guard + "." + pkg;
    }

    /** Whether a package is one the guard looks after. */
    public static boolean watches(String guard, String pkg) {
        if (pkg == null) return false;
        if (LOOK.equals(guard)) return LookSwitches.hasSurface(pkg);
        if (GESTURES.equals(guard)) return GestureGroups.sideOf(pkg) != null;
        return false;
    }

    /**
     * Whether a report is believed. The provider is exported without a permission (the hooked apps hold none of ours), so the caller
     * must be {@code system_server} or the very package it reports for, and the package must be one the guard watches.
     */
    public static boolean acceptReport(String guard, String pkg, int callerUid, List<String> callerPackages) {
        if (!isGuard(guard) || !watches(guard, pkg)) return false;
        return callerUid == SYSTEM_UID || (callerPackages != null && callerPackages.contains(pkg));
    }

    /** Value stored for a trip: a short reason, never empty. */
    public static String storedReason(String reason) {
        String r = reason == null ? "" : reason.trim();
        if (r.isEmpty()) r = "tripped";
        return r.length() > MAX_REASON ? r.substring(0, MAX_REASON) : r;
    }

    /** Whether the stored trips (the app's preferences) show this guard as tripped for any package. */
    public static boolean isTripped(Map<String, ?> stored, String guard) {
        String prefix = STATE_PREFIX + guard + ".";
        for (Map.Entry<String, ?> e : stored.entrySet()) {
            if (e.getKey().startsWith(prefix) && e.getValue() != null) return true;
        }
        return false;
    }

    /** The stored keys of one guard, for the app's re-arm to clear. */
    public static List<String> storedKeys(Map<String, ?> stored, String guard) {
        String prefix = STATE_PREFIX + guard + ".";
        return stored.keySet().stream().filter(k -> k.startsWith(prefix)).toList();
    }

    /** A re-arm is pending when the app's time is newer than the one this process or watcher last acted on. */
    public static boolean rearmDue(long requested, long seen) {
        return requested > seen;
    }

    /** What a clearing step does for {@link #consumeRearm}. */
    @FunctionalInterface
    public interface Clear {
        void run() throws IOException;
    }

    /**
     * Acts on the app's re-arm in a process's own files folder: when {@code requested} is newer than the time stored in
     * {@code dir/<guard>-rearm-seen}, runs {@code clear} (markers and counter) and stores the new time. Returns whether it cleared.
     */
    public static boolean consumeRearm(Path dir, String guard, long requested, Clear clear) throws IOException {
        if (requested <= 0) return false; // never re-armed: nothing to read at every start
        Path seenFile = dir.resolve(guard + "-rearm-seen");
        long seen = 0;
        try {
            seen = Long.parseLong(Files.readString(seenFile, StandardCharsets.UTF_8).trim());
        } catch (IOException | NumberFormatException missingOrDamaged) {
            seen = 0;
        }
        if (!rearmDue(requested, seen)) return false;
        clear.run();
        Files.createDirectories(dir);
        Files.writeString(seenFile, Long.toString(requested), StandardCharsets.UTF_8);
        return true;
    }
}
