package com.sevtinge.hyperceiler.features.look;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.function.IntPredicate;

/**
 * Crash guard S2, line (a), inside one themed process. Before applying, the process bumps a counter in its
 * own files folder: its pid. The record is cleared only by a task that ran on the process's main thread some seconds
 * later, so a process that crashes or freezes at once leaves it behind. Finding {@link #MAX_UNCLEARED} or more earlier
 * starts left behind whose process really failed (not merely stopped by the user or the system) means two starts in a row never got that far: apply nothing
 * and leave the {@code tripped} marker until the user re-arms.
 */
public final class LookGuard {
    public static final int MAX_UNCLEARED = 2;
    /** Delay before the main-thread task clears the counter. */
    public static final long CLEAR_AFTER_MS = 60_000;
    // android.app.ApplicationExitInfo reasons (constant values are API).
    private static final int REASON_CRASH = 4;
    private static final int REASON_CRASH_NATIVE = 5;
    private static final int REASON_ANR = 6;
    private static final int REASON_INITIALIZATION_FAILURE = 7;
    public static final String COUNTER_FILE = "look-guard";
    public static final String TRIPPED_FILE = "look-tripped";

    public enum Outcome {
        APPLY,
        TRIPPED
    }

    private final Path dir;
    private final String counterFile;
    private final String trippedFile;

    public LookGuard(Path dir) {
        this(dir, COUNTER_FILE, TRIPPED_FILE);
    }

    /** The same guard under other file names, for another feature that must not trip or clear this one's (the gestures). */
    public LookGuard(Path dir, String counterFile, String trippedFile) {
        this.dir = dir;
        this.counterFile = counterFile;
        this.trippedFile = trippedFile;
    }

    /**
     * A start. The counter file lists the pids of earlier starts that never reached "proved" (first frame and idle). Such a start is
     * not necessarily a failure: the user's force-stop, the low-memory killer and a restart of the app all end a process before its
     * first frame. Only those whose recorded exit {@code countsAsFailure} (a Java or native crash, a "not responding", an
     * initialisation failure; see {@link #countsAsExit}) are kept and counted; the rest are dropped. A pid the system has no exit
     * record for is dropped too (a reboot leaves such pids), the other line of the guard (system_server) still sees crashes.
     *
     * @param pid this process's pid, recorded until the start is cleared
     * @param countsAsFailure true when the earlier process with that pid died of a real failure
     */
    public Outcome onStart(int pid, IntPredicate countsAsFailure) throws IOException {
        if (isTripped()) {
            return Outcome.TRIPPED;
        }
        StringBuilder kept = new StringBuilder();
        int failures = 0;
        for (int earlier : readPids()) {
            if (earlier != pid && countsAsFailure.test(earlier)) {
                failures++;
                kept.append(earlier).append('\n');
            }
        }
        if (failures >= MAX_UNCLEARED) {
            write(trippedFile, "uncleared=" + failures + "\n");
            return Outcome.TRIPPED;
        }
        write(counterFile, kept.append(pid).append('\n').toString());
        return Outcome.APPLY;
    }

    /** Whether a process exit of this {@code ApplicationExitInfo} reason is a real failure: crash, native crash, ANR, initialisation failure. */
    public static boolean countsAsExit(int reason) {
        return reason == REASON_CRASH || reason == REASON_CRASH_NATIVE || reason == REASON_ANR || reason == REASON_INITIALIZATION_FAILURE;
    }

    /** Called by the main-thread task: this start survived. */
    public void clear() throws IOException {
        Files.deleteIfExists(dir.resolve(counterFile));
    }

    public boolean isTripped() {
        return Files.exists(dir.resolve(trippedFile));
    }

    /** Marker written by the other line (the system_server crash watcher) is shared through a system property; see {@link CrashWatch}. */
    public void rearm() throws IOException {
        Files.deleteIfExists(dir.resolve(trippedFile));
        Files.deleteIfExists(dir.resolve(counterFile));
    }

    /** Root shell command that re-arms a process's folder (the app cannot write into another app's data). */
    public static String rearmShellCommand(String filesDir) {
        return rearmShellCommand(filesDir, COUNTER_FILE, TRIPPED_FILE);
    }

    public static String rearmShellCommand(String filesDir, String counterFile, String trippedFile) {
        return "rm -f " + filesDir + "/" + trippedFile + " " + filesDir + "/" + counterFile;
    }

    private List<Integer> readPids() {
        List<Integer> pids = new ArrayList<>();
        try {
            for (String line : Files.readAllLines(dir.resolve(counterFile), StandardCharsets.UTF_8)) {
                try {
                    pids.add(Integer.parseInt(line.trim()));
                } catch (NumberFormatException damaged) {
                    // a damaged or old-format line names no process
                }
            }
        } catch (IOException missing) {
            // no earlier start
        }
        return pids;
    }

    private void write(String name, String text) throws IOException {
        Files.createDirectories(dir);
        Path tmp = dir.resolve(name + ".tmp");
        Files.writeString(tmp, text, StandardCharsets.UTF_8);
        Files.move(tmp, dir.resolve(name), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
    }
}
