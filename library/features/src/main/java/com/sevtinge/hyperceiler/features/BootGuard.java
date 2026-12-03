package com.sevtinge.hyperceiler.features;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/**
 * Boot-loop guard for {@code system_server}. Every start of the process bumps a counter on disk;
 * the counter is cleared when Android reports that boot finished. A start that finds that the
 * previous {@link #MAX_FAILED_BOOTS} boots never finished loads nothing and leaves a {@code tripped}
 * marker that stays until the user re-arms the guard. It never throws into the caller's boot path
 * except as {@link IOException}, which the caller must treat as "do not load".
 */
public final class BootGuard {
    /** Directory in {@code system_server}'s data area; also holds that process's status file. */
    public static final String DIR = "/data/system/hypertweaks";
    public static final String COUNTER_FILE = "boot_counter";
    public static final String TRIPPED_FILE = "tripped";
    /** Boots that may start and never finish before the guard stops the module loading. */
    public static final int MAX_FAILED_BOOTS = 2;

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
        Files.createDirectories(dir);
        if (isTripped()) {
            return Outcome.TRIPPED;
        }
        int starts = readCounter() + 1;
        write(COUNTER_FILE, Integer.toString(starts));
        if (starts > MAX_FAILED_BOOTS) {
            write(TRIPPED_FILE, "starts=" + starts + "\n");
            return Outcome.TRIPPED;
        }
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

    private int readCounter() {
        try {
            return Math.max(0, Integer.parseInt(
                Files.readString(dir.resolve(COUNTER_FILE), StandardCharsets.UTF_8).trim()));
        } catch (IOException | NumberFormatException missingOrDamaged) {
            // A damaged counter counts as a fresh start; the next write replaces it.
            return 0;
        }
    }

    private void write(String name, String text) throws IOException {
        Path tmp = dir.resolve(name + ".tmp");
        Files.writeString(tmp, text, StandardCharsets.UTF_8);
        Files.move(tmp, dir.resolve(name), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
    }
}
