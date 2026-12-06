package com.sevtinge.hyperceiler.features.look;

import com.sevtinge.hyperceiler.features.GuardRule;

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
 * report of a process, including native crashes that the process itself cannot report, and only those: the rule is
 * {@link GuardRule}'s. Two incidents of the same process ({@code com.android.settings} and {@code com.android.settings:remote} are two)
 * within {@link GuardRule#WINDOW_MS} while the look is on for it trip its package: it is added to the
 * trip list, which the module publishes in a system property that the themed process reads at its next start.
 * Times are persisted so that a restart of {@code system_server} does not forget them.
 *
 * <p>One incident often arrives more than once (a native crash is filed under its own drop box tag and again as a tombstone,
 * the second one seconds to minutes later). Reports are therefore matched by incident, not by arrival time: a process instance
 * (its pid) dies once, so {@code crash:<pid>} names the crash whichever entry (drop box or the app error hook) reports it. A report without an incident always
 * counts.
 */
public final class CrashWatch {
    public static final String FILE = "look-crashes";
    /** System property carrying the tripped packages, comma separated. */
    public static final String TRIP_PROPERTY = "persist.sys.hypertweaks.look.tripped";

    private static final String COUNTED = "c";
    private static final String TRIPPED = "t";
    private static final String NONE = "-";

    /** Lines of "process time incident state": state is counted, or tripped (kept so that a late duplicate of the incident that tripped does not count again). */
    private final Path file;
    private final List<String[]> reports = new ArrayList<>();

    public CrashWatch(Path dir) {
        this(dir, FILE);
    }

    /** The same watcher keeping its own list in another file, for another feature (the gestures). */
    public CrashWatch(Path dir, String fileName) {
        this.file = dir.resolve(fileName);
        try {
            for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
                String[] p = line.split(" ");
                if (p.length == 4) {
                    Long.parseLong(p[1]);
                    reports.add(p);
                }
            }
        } catch (IOException | NumberFormatException missingOrDamaged) {
            reports.clear();
        }
    }

    /**
     * One crash or not-responding report. Returns true when this report trips the process (the caller trips its package).
     *
     * @param process the reporting process's name, as {@link #processOfReport} gives it
     * @param incident what the report is about (see {@link #incidentOfReport}), or null when unknown
     * @param lookOn whether the look is switched on for this package right now
     */
    public synchronized boolean onReport(String process, String incident, long nowMs, boolean lookOn) {
        reports.removeIf(r -> !GuardRule.inWindow(Long.parseLong(r[1]), nowMs));
        if (!lookOn) {
            persist();
            return false;
        }
        String id = incident == null || incident.isEmpty() ? NONE : incident;
        if (!NONE.equals(id)) {
            for (String[] r : reports) {
                if (r[0].equals(process) && r[2].equals(id)) {
                    return false;
                }
            }
        }
        reports.add(new String[]{process, Long.toString(nowMs), id, COUNTED});
        int n = 0;
        for (String[] r : reports) {
            if (r[0].equals(process) && COUNTED.equals(r[3])) {
                n++;
            }
        }
        if (GuardRule.trips(n)) {
            for (String[] r : reports) {
                if (r[0].equals(process)) {
                    r[3] = TRIPPED;
                }
            }
            persist();
            return true;
        }
        persist();
        return false;
    }

    private void persist() {
        try {
            Files.createDirectories(file.getParent());
            StringBuilder sb = new StringBuilder();
            for (String[] r : reports) {
                sb.append(r[0]).append(' ').append(r[1]).append(' ').append(r[2]).append(' ').append(r[3]).append('\n');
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
     * The process behind a drop box entry of an ANR or a native crash, or null when the entry is of another kind. Tags:
     * data_app_* and system_app_* (an ANR or native crash of a system app such as Settings) carry a "Process:" header line, SYSTEM_TOMBSTONE the ">>> name <<<" line.
     */
    public static String processOfReport(String tag, String text) {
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
        return m.find() ? m.group(1) : null;
    }

    /** The package behind a drop box entry (see {@link #processOfReport}): a process name with a colon belongs to the package before it. */
    public static String packageOfReport(String tag, String text) {
        String process = processOfReport(tag, text);
        return process == null ? null : GuardRule.packageOf(process);
    }

    private static final java.util.regex.Pattern PID_HEADER = java.util.regex.Pattern.compile("(?m)^PID: (\\d+)");
    private static final java.util.regex.Pattern PID_TOMBSTONE = java.util.regex.Pattern.compile("(?m)^pid: (\\d+),");
    private static final java.util.regex.Pattern TIMESTAMP = java.util.regex.Pattern.compile("(?m)^Timestamp: (\\S+) (\\S+)");

    /**
     * The incident a drop box entry reports, to count it once whichever entries carry it: {@code crash:<pid>} for a native crash
     * (its own tag and the tombstone both name the dead process instance), {@code anr:<pid>:<timestamp>} for an ANR (without a
     * timestamp line: one per process). Null when the entry does not say which process.
     */
    public static String incidentOfReport(String tag, String text) {
        if (tag == null || text == null) {
            return null;
        }
        boolean anr;
        java.util.regex.Matcher m;
        switch (tag) {
            case "data_app_anr", "system_app_anr" -> {
                anr = true;
                m = PID_HEADER.matcher(text);
            }
            case "data_app_native_crash", "system_app_native_crash" -> {
                anr = false;
                m = PID_HEADER.matcher(text);
            }
            case "SYSTEM_TOMBSTONE" -> {
                anr = false;
                m = PID_TOMBSTONE.matcher(text);
            }
            default -> {
                return null;
            }
        }
        if (!m.find()) {
            return null;
        }
        String pid = m.group(1);
        if (!anr) {
            return "crash:" + pid;
        }
        java.util.regex.Matcher t = TIMESTAMP.matcher(text);
        return t.find() ? "anr:" + pid + ":" + t.group(1) + "T" + t.group(2) : "anr:" + pid;
    }
}
