package com.sevtinge.hyperceiler.features;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;

/**
 * Boot-loop guard for {@code system_server}, the boot-phase form of {@link GuardRule}. Every start of the process records its time
 * on disk; the record is cleared when Android reports that boot finished, so a failed boot is one that never got there. A start that
 * finds {@link GuardRule#TRIP_COUNT} earlier boots, within {@link GuardRule#WINDOW_MS}, that never finished loads nothing and leaves a
 * {@code tripped} marker that stays until the user re-arms the guard. A crash or kill of {@code system_server} after boot completed
 * leaves nothing behind. It never throws into the caller's boot path except as {@link IOException}, which the caller must treat as
 * "do not load".
 */
public final class BootGuard {
    /** Directory in {@code system_server}'s data area; also holds that process's status file. */
    public static final String DIR = "/data/system/hypertweaks";
    /** One line per start that never reached boot-complete: its time in milliseconds. */
    public static final String COUNTER_FILE = "boot_counter";
    public static final String TRIPPED_FILE = "tripped";

    public enum Outcome {
        LOAD,
        TRIPPED
    }

    private final Path dir;

    public BootGuard(Path dir) {
        this.dir = dir;
    }

    /** First thing in {@code system_server}: count this start and decide whether to load. */
    public Outcome onStart() throws IOException {
        return onStart(System.currentTimeMillis());
    }

    /** {@link #onStart()} at a given time. */
    public Outcome onStart(long nowMs) throws IOException {
        Files.createDirectories(dir);
        if (isTripped()) {
            return Outcome.TRIPPED;
        }
        List<Long> recent = new ArrayList<>();
        for (long earlier : readStarts()) {
            if (GuardRule.inWindow(earlier, nowMs)) recent.add(earlier);
        }
        if (GuardRule.trips(recent.size())) {
            write(TRIPPED_FILE, "failed_boots=" + recent.size() + "\n");
            return Outcome.TRIPPED;
        }
        recent.add(nowMs);
        StringBuilder lines = new StringBuilder();
        for (long t : recent) lines.append(t).append('\n');
        write(COUNTER_FILE, lines.toString());
        return Outcome.LOAD;
    }

    /** Boot finished: forget the earlier starts. A tripped marker is left alone. */
    public void bootCompleted() throws IOException {
        Files.deleteIfExists(dir.resolve(COUNTER_FILE));
    }

    /** User action: clear the marker and the counter so the module loads again at the next start. */
    public void rearm() throws IOException {
        Files.deleteIfExists(dir.resolve(TRIPPED_FILE));
        Files.deleteIfExists(dir.resolve(COUNTER_FILE));
    }

    public boolean isTripped() {
        return Files.exists(dir.resolve(TRIPPED_FILE));
    }

    /** The same as {@link #rearm()} for a root shell (the app cannot touch {@code /data/system}). */
    public static String rearmShellCommand() {
        return "rm -f " + DIR + "/" + TRIPPED_FILE + " " + DIR + "/" + COUNTER_FILE;
    }

    /** Root shell test that exits 0 when the guard is tripped. */
    public static String trippedShellCommand() {
        return "test -e " + DIR + "/" + TRIPPED_FILE;
    }

    private List<Long> readStarts() {
        List<Long> starts = new ArrayList<>();
        try {
            for (String line : Files.readAllLines(dir.resolve(COUNTER_FILE), StandardCharsets.UTF_8)) {
                try {
                    starts.add(Long.parseLong(line.trim()));
                } catch (NumberFormatException damaged) {
                    // A damaged line names no start; the next write replaces the file.
                }
            }
        } catch (IOException missing) {
            // no earlier start
        }
        return starts;
    }

    private void write(String name, String text) throws IOException {
        Path tmp = dir.resolve(name + ".tmp");
        Files.writeString(tmp, text, StandardCharsets.UTF_8);
        Files.move(tmp, dir.resolve(name), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
    }
}
