package com.sevtinge.hyperceiler.features;

import com.google.gson.JsonObject;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeMap;

/**
 * Per-process record of what each hook rule did, built from the module's diagnostic events. Pure
 * logic: the Android side only feeds events in and writes {@link #toJson} to a file.
 *
 * <p>Rule states: {@code attached} (init finished, at least one hook installed, nothing failed),
 * {@code no-op} (init finished but nothing was installed), {@code failed}, {@code off} (the rule's
 * condition was false), {@code waiting} (needs DexKit and was declined), {@code pending} (started,
 * not finished). A rule can be {@code skipped:<reason>} (it was left out on purpose, e.g. something it needs did not install),
 * and a whole process can instead be {@code skipped:<reason>}.
 */
public final class HookStatusModel {
    public static final String ATTACHED = "attached";
    public static final String NO_OP = "no-op";
    public static final String FAILED = "failed";
    public static final String OFF = "off";
    public static final String WAITING = "waiting";
    public static final String PENDING = "pending";
    /** Feature state when none of its rules reported anything in this process. */
    public static final String NOT_REGISTERED = "skipped:not-registered";

    private static final class Rule {
        boolean begun;
        boolean initialized;
        boolean notApplicable;
        boolean waiting;
        boolean failed;
        boolean executed;
        String skipped;
        int installs;

        String state() {
            if (failed) {
                return FAILED;
            }
            if (skipped != null) {
                return "skipped:" + skipped;
            }
            if (initialized) {
                return installs > 0 ? ATTACHED : NO_OP;
            }
            if (waiting) {
                return WAITING;
            }
            if (notApplicable) {
                return OFF;
            }
            return PENDING;
        }
    }

    private final Map<String, Rule> rules = new TreeMap<>();
    private String skipReason;

    /** The rule an event id belongs to, or null for module-level ids that are not rules. */
    static String ruleOf(String id) {
        if (id == null || id.isEmpty() || id.startsWith("module.") || id.startsWith("java.")) {
            return null;
        }
        int slash = id.indexOf('/');
        return slash < 0 ? id : id.substring(0, slash);
    }

    /** Feed one diagnostic event. Events that are not about a rule are ignored. */
    public synchronized void record(String id, String phase, String code) {
        String name = ruleOf(id);
        if (name == null || phase == null) {
            return;
        }
        Rule rule = rules.computeIfAbsent(name, k -> new Rule());
        switch (phase) {
            case "INITIALIZING" -> rule.begun = true;
            case "INITIALIZED" -> rule.initialized = true;
            case "NOT_APPLICABLE" -> rule.notApplicable = true;
            case "WAITING" -> {
                if ("DEXKIT_DECLINED".equals(code)) {
                    rule.waiting = true;
                }
            }
            case "INSTALLED" -> rule.installs++;
            case "EXECUTED" -> rule.executed = true;
            case "FAILED", "DEGRADED" -> rule.failed = true;
            case "SKIPPED" -> rule.skipped = code == null || code.isEmpty() ? "unknown" : code;
            default -> {
            }
        }
    }

    /** The whole process loads nothing, for this reason (os, guard, safe-mode, ...). */
    public synchronized void skip(String reason) {
        skipReason = reason;
    }

    public synchronized String skipReason() {
        return skipReason;
    }

    /** Rule class to state, in name order. */
    public synchronized Map<String, String> ruleStates() {
        Map<String, String> out = new LinkedHashMap<>();
        rules.forEach((name, rule) -> out.put(name, rule.state()));
        return out;
    }

    /** JSON for the status file: header fields are added by the caller. */
    public synchronized JsonObject toJson() {
        JsonObject root = new JsonObject();
        root.addProperty("state", skipReason == null ? "loaded" : "skipped");
        if (skipReason != null) {
            root.addProperty("skipReason", skipReason);
        }
        JsonObject ruleJson = new JsonObject();
        rules.forEach((name, rule) -> {
            JsonObject r = new JsonObject();
            r.addProperty("state", rule.state());
            r.addProperty("installs", rule.installs);
            r.addProperty("executed", rule.executed);
            ruleJson.add(name, r);
        });
        root.add("rules", ruleJson);
        return root;
    }

    /**
     * One state for a feature that is implemented by several hook rules. A skipped process wins;
     * otherwise failed beats attached beats no-op beats waiting beats off beats pending.
     *
     * @param hooks      the feature's rule classes
     * @param ruleStates what {@link #ruleStates()} reported for the process
     * @param skipReason the process's skip reason, or null
     */
    public static String featureState(Collection<String> hooks, Map<String, String> ruleStates, String skipReason) {
        if (skipReason != null) {
            return "skipped:" + skipReason;
        }
        String[] order = {FAILED, ATTACHED, NO_OP, WAITING, "skipped:", OFF, PENDING};
        for (String wanted : order) {
            for (String hook : hooks) {
                String state = ruleStates.get(hook);
                if (state == null) {
                    continue;
                }
                if (wanted.equals(state) || (wanted.endsWith(":") && state.startsWith(wanted))) {
                    return state;
                }
            }
        }
        return NOT_REGISTERED;
    }
}
