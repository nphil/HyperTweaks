package com.sevtinge.hyperceiler.features.look;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/**
 * Crash guard S2, line (a), inside one themed process. Before applying, the process bumps a counter in its
 * own files folder. The counter is cleared only by a task that ran on the process's main thread some seconds
 * later, so a process that crashes or freezes at once leaves it behind. Finding the counter at
 * {@link #MAX_UNCLEARED} or more at the next start means two starts in a row never got that far: apply nothing
 * and leave the {@code tripped} marker until the user re-arms.
 */
public final class LookGuard {
    public static final int MAX_UNCLEARED = 2;
    /** Delay before the main-thread task clears the counter. Settings is often killed within a minute, so this is short. */
    public static final long CLEAR_AFTER_MS = 10_000;
    public static final String COUNTER_FILE = "look-guard";
    public static final String TRIPPED_FILE = "look-tripped";

    public enum Outcome {
        APPLY,
        TRIPPED
    }

    private final Path dir;

    public LookGuard(Path dir) {
        this.dir = dir;
    }

    public Outcome onStart() throws IOException {
        if (isTripped()) {
            return Outcome.TRIPPED;
        }
        int before = readCounter();
        if (before >= MAX_UNCLEARED) {
            write(TRIPPED_FILE, "uncleared=" + before + "\n");
            return Outcome.TRIPPED;
        }
        write(COUNTER_FILE, Integer.toString(before + 1));
        return Outcome.APPLY;
    }

    /** Called by the main-thread task: this start survived. */
    public void clear() throws IOException {
        Files.deleteIfExists(dir.resolve(COUNTER_FILE));
    }

    public boolean isTripped() {
        return Files.exists(dir.resolve(TRIPPED_FILE));
    }

    /** Marker written by the other line (the system_server crash watcher) is shared through a system property; see {@link CrashWatch}. */
    public void rearm() throws IOException {
        Files.deleteIfExists(dir.resolve(TRIPPED_FILE));
        Files.deleteIfExists(dir.resolve(COUNTER_FILE));
    }

    /** Root shell command that re-arms a process's folder (the app cannot write into another app's data). */
    public static String rearmShellCommand(String filesDir) {
        return "rm -f " + filesDir + "/" + TRIPPED_FILE + " " + filesDir + "/" + COUNTER_FILE;
    }

    private int readCounter() {
        try {
            return Math.max(0, Integer.parseInt(Files.readString(dir.resolve(COUNTER_FILE), StandardCharsets.UTF_8).trim()));
        } catch (IOException | NumberFormatException missingOrDamaged) {
            return 0;
        }
    }

    private void write(String name, String text) throws IOException {
        Files.createDirectories(dir);
        Path tmp = dir.resolve(name + ".tmp");
        Files.writeString(tmp, text, StandardCharsets.UTF_8);
        Files.move(tmp, dir.resolve(name), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
    }
}
