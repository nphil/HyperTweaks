package com.sevtinge.hyperceiler.features.look;

import com.sevtinge.hyperceiler.features.GuardRule;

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
 * own files folder: its pid and the time. The record is cleared only by a task that ran on the process's main thread some seconds
 * later, so a process that crashes or freezes at once leaves it behind. Finding {@link GuardRule#TRIP_COUNT} or more earlier
 * starts left behind, within {@link GuardRule#WINDOW_MS}, whose process really failed (by {@link GuardRule#countsAsExit}, not merely
 * stopped by the user or the system) means two starts in a row never got that far: apply nothing and leave the {@code tripped}
 * marker until the user re-arms. The rule itself lives in {@link GuardRule}.
 */
public final class LookGuard {
    /** Delay before the main-thread task clears the counter. */
    public static final long CLEAR_AFTER_MS = 60_000;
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
     * A start. The counter file lists the pids (and start times) of earlier starts that never reached "proved" (first frame and idle).
     * Such a start is not necessarily a failure: the user's force-stop, the low-memory killer and a restart of the app all end a process
     * before its first frame. Only those whose recorded exit {@code countsAsFailure} (see {@link GuardRule#countsAsExit}) and that began
     * within {@link GuardRule#WINDOW_MS} are kept and counted; the rest are dropped. A pid the system has no exit record for is dropped
     * too (a reboot leaves such pids), the other line of the guard (system_server) still sees crashes.
     *
     * @param pid this process's pid, recorded until the start is cleared
     * @param countsAsFailure true when the earlier process with that pid died of a real failure
     */
    public Outcome onStart(int pid, IntPredicate countsAsFailure) throws IOException {
        return onStart(pid, System.currentTimeMillis(), countsAsFailure);
    }

    /** {@link #onStart(int, IntPredicate)} at a given time. */
    public Outcome onStart(int pid, long nowMs, IntPredicate countsAsFailure) throws IOException {
        if (isTripped()) {
            return Outcome.TRIPPED;
        }
        StringBuilder kept = new StringBuilder();
        int failures = 0;
        for (long[] earlier : readStarts()) {
            int earlierPid = (int) earlier[0];
            if (earlierPid != pid && GuardRule.inWindow(earlier[1], nowMs) && countsAsFailure.test(earlierPid)) {
                failures++;
                kept.append(earlierPid).append(' ').append(earlier[1]).append('\n');
            }
        }
        if (GuardRule.trips(failures)) {
            write(trippedFile, "uncleared=" + failures + "\n");
            return Outcome.TRIPPED;
        }
        write(counterFile, kept.append(pid).append(' ').append(nowMs).append('\n').toString());
        return Outcome.APPLY;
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

    /** The recorded starts, each as {pid, time}. A line of another shape (damaged, or the older pid-only form) names no start. */
    private List<long[]> readStarts() {
        List<long[]> starts = new ArrayList<>();
        try {
            for (String line : Files.readAllLines(dir.resolve(counterFile), StandardCharsets.UTF_8)) {
                String[] p = line.trim().split(" ");
                try {
                    if (p.length == 2) starts.add(new long[]{Integer.parseInt(p[0]), Long.parseLong(p[1])});
                } catch (NumberFormatException damaged) {
                    // names no process
                }
            }
        } catch (IOException missing) {
            // no earlier start
        }
        return starts;
    }

    private void write(String name, String text) throws IOException {
        Files.createDirectories(dir);
        Path tmp = dir.resolve(name + ".tmp");
        Files.writeString(tmp, text, StandardCharsets.UTF_8);
        Files.move(tmp, dir.resolve(name), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
    }
}
