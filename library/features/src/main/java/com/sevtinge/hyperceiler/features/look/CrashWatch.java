package com.sevtinge.hyperceiler.features.look;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Crash guard S2, line (b), in the module's {@code system_server} side. It sees every crash and "not responding"
 * report of a process, including native crashes that the process itself cannot report. Two reports of the same
 * themed package within {@link #WINDOW_MS} while the look is on for it trip that package: it is added to the
 * trip list, which the module publishes in a system property that the themed process reads at its next start.
 * Times are persisted so that a restart of {@code system_server} does not forget them.
 */
public final class CrashWatch {
    public static final long WINDOW_MS = 10 * 60 * 1000;
    public static final int TRIP_COUNT = 2;
    /** One incident is often reported twice (crash handler and drop box); reports this close together count once. */
    public static final long DEDUP_MS = 5_000;
    public static final String FILE = "look-crashes";
    /** System property carrying the tripped packages, comma separated. */
    public static final String TRIP_PROPERTY = "persist.service.hypertweaks.look.tripped";

    private final Path file;
    private final List<String[]> reports = new ArrayList<>();

    public CrashWatch(Path dir) {
        this.file = dir.resolve(FILE);
        try {
            for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
                String[] p = line.split(" ");
                if (p.length == 2) {
                    Long.parseLong(p[1]);
                    reports.add(p);
                }
            }
        } catch (IOException | NumberFormatException missingOrDamaged) {
            reports.clear();
        }
    }

    /**
     * One crash or not-responding report. Returns true when this report trips the package.
     *
     * @param lookOn whether the look is switched on for this package right now
     */
    public synchronized boolean onReport(String pkg, long nowMs, boolean lookOn) {
        reports.removeIf(r -> nowMs - Long.parseLong(r[1]) > WINDOW_MS);
        if (!lookOn) {
            persist();
            return false;
        }
        for (String[] r : reports) {
            if (r[0].equals(pkg) && Math.abs(nowMs - Long.parseLong(r[1])) < DEDUP_MS) {
                return false;
            }
        }
        reports.add(new String[]{pkg, Long.toString(nowMs)});
        int n = 0;
        for (String[] r : reports) {
            if (r[0].equals(pkg)) {
                n++;
            }
        }
        persist();
        if (n >= TRIP_COUNT) {
            reports.removeIf(r -> r[0].equals(pkg));
            persist();
            return true;
        }
        return false;
    }

    private void persist() {
        try {
            Files.createDirectories(file.getParent());
            StringBuilder sb = new StringBuilder();
            for (String[] r : reports) {
                sb.append(r[0]).append(' ').append(r[1]).append('\n');
            }
            Files.writeString(file, sb.toString(), StandardCharsets.UTF_8);
        } catch (IOException ignored) {
            // The in-memory list still works until system_server restarts.
        }
    }

    /** New property value after {@code pkg} trips. */
    public static String addTripped(String current, String pkg) {
        Set<String> set = parse(current);
        set.add(pkg);
        return String.join(",", set);
    }

    public static boolean isTripped(String property, String pkg) {
        return parse(property).contains(pkg);
    }

    private static Set<String> parse(String property) {
        Set<String> set = new LinkedHashSet<>();
        if (property != null) {
            for (String s : property.split(",")) {
                if (!s.trim().isEmpty()) {
                    set.add(s.trim());
                }
            }
        }
        return set;
    }

    /** Root shell command that clears the trip list (the user's re-arm). */
    public static String rearmShellCommand() {
        return "setprop " + TRIP_PROPERTY + " ''";
    }

    private static final java.util.regex.Pattern PROCESS_LINE = java.util.regex.Pattern.compile("(?m)^Process: (\\S+)");
    private static final java.util.regex.Pattern TOMBSTONE_LINE = java.util.regex.Pattern.compile(">>> (\\S+) <<<");

    /**
     * The package behind a drop box entry of an ANR or a native crash, or null when the entry is of another kind. Tags:
     * data_app_* and system_app_* (an ANR or native crash of a system app such as Settings) carry a "Process:" header line, SYSTEM_TOMBSTONE the ">>> name <<<" line.
     * A process name with a colon belongs to the package before it.
     */
    public static String packageOfReport(String tag, String text) {
        if (tag == null || text == null) {
            return null;
        }
        java.util.regex.Matcher m;
        switch (tag) {
            case "data_app_anr", "data_app_native_crash", "system_app_anr", "system_app_native_crash" -> m = PROCESS_LINE.matcher(text);
            case "SYSTEM_TOMBSTONE" -> m = TOMBSTONE_LINE.matcher(text);
            default -> {
                return null;
            }
        }
        if (!m.find()) {
            return null;
        }
        String name = m.group(1);
        int colon = name.indexOf(':');
        return colon > 0 ? name.substring(0, colon) : name;
    }
}
