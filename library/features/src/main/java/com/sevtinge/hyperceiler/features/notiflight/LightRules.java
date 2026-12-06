package com.sevtinge.hyperceiler.features.notiflight;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * The user's effect rules for notifications. A notification gets the effect of its contact, else
 * of its group chat, else of its app, else the default for all apps (else the app's own request).
 * Stored as one text, one rule per line: {@code D|effect}, {@code A|package|effect},
 * {@code C|package|contact|effect}, {@code G|package|group|effect}.
 *
 * <p>A target is the part of a line before the effect, e.g. {@code A|com.whatsapp} or
 * {@code C|com.whatsapp|Alice}; {@link #DEFAULT} is the target of the default rule.
 */
public final class LightRules {
    public static final String DEFAULT = "D";

    private static final class Entry {
        final String name;
        final LedEffect effect;

        Entry(String name, LedEffect effect) {
            this.name = name;
            this.effect = effect;
        }
    }

    private static final LightRules EMPTY = new LightRules(new TreeMap<>());

    /** Key: "D", "A|pkg", "C|pkg|normalised name", "G|pkg|normalised name". */
    private final TreeMap<String, Entry> rules;

    private LightRules(TreeMap<String, Entry> rules) {
        this.rules = rules;
    }

    public static LightRules empty() {
        return EMPTY;
    }

    public static String app(String pkg) {
        return "A|" + pkg;
    }

    public static String contact(String pkg, String name) {
        return "C|" + pkg + "|" + name.trim();
    }

    public static String group(String pkg, String name) {
        return "G|" + pkg + "|" + name.trim();
    }

    /** Names are compared without case, spacing at the ends or doubled spaces. */
    static String normalise(String name) {
        return name == null ? "" : name.trim().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
    }

    private static String key(String target) {
        String[] f = target.split("\\|", 3);
        if (f.length == 3) {
            return f[0] + "|" + f[1] + "|" + normalise(f[2]);
        }
        return target;
    }

    private static String nameOf(String target) {
        String[] f = target.split("\\|", 3);
        return f.length == 3 ? f[2].trim() : "";
    }

    public static LightRules parse(String stored) {
        if (stored == null || stored.isEmpty()) {
            return EMPTY;
        }
        TreeMap<String, Entry> map = new TreeMap<>();
        for (String line : stored.split("\n")) {
            String[] f = line.split("\\|", -1);
            for (int i = 0; i < f.length; i++) {
                f[i] = unescape(f[i]);
            }
            String target;
            LedEffect fx;
            if (f.length == 2 && f[0].equals("D")) {
                target = DEFAULT;
                fx = LedEffect.parse(f[1], null);
            } else if (f.length == 3 && f[0].equals("A") && !f[1].isEmpty()) {
                target = app(f[1]);
                fx = LedEffect.parse(f[2], null);
            } else if (f.length == 4 && (f[0].equals("C") || f[0].equals("G")) && !f[1].isEmpty() && !f[2].trim().isEmpty()) {
                target = (f[0].equals("C") ? contact(f[1], f[2]) : group(f[1], f[2]));
                fx = LedEffect.parse(f[3], null);
            } else {
                continue;
            }
            if (fx != null) {
                map.put(key(target), new Entry(nameOf(target), fx));
            }
        }
        return map.isEmpty() ? EMPTY : new LightRules(map);
    }

    public String serialize() {
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, Entry> e : rules.entrySet()) {
            if (sb.length() > 0) {
                sb.append('\n');
            }
            String[] f = e.getKey().split("\\|", 3);
            sb.append(f[0]);
            if (f.length > 1) {
                sb.append('|').append(escape(f[1]));
            }
            if (f.length > 2) {
                sb.append('|').append(escape(e.getValue().name));
            }
            sb.append('|').append(e.getValue().effect.serialize());
        }
        return sb.toString();
    }

    private static String escape(String s) {
        return s.replace("%", "%25").replace("|", "%7C").replace("\n", "%0A").replace("\r", "%0D");
    }

    private static String unescape(String s) {
        return s.replace("%0D", "\r").replace("%0A", "\n").replace("%7C", "|").replace("%25", "%");
    }

    public LedEffect get(String target) {
        Entry e = rules.get(key(target));
        return e == null ? null : e.effect;
    }

    public LightRules with(String target, LedEffect effect) {
        TreeMap<String, Entry> copy = new TreeMap<>(rules);
        copy.put(key(target), new Entry(nameOf(target), effect));
        return new LightRules(copy);
    }

    public LightRules without(String target) {
        if (!rules.containsKey(key(target))) {
            return this;
        }
        TreeMap<String, Entry> copy = new TreeMap<>(rules);
        copy.remove(key(target));
        return copy.isEmpty() ? EMPTY : new LightRules(copy);
    }

    /** The rule for a notification: contact, then group, then app, then the default for all apps; null when none applies. */
    public LedEffect resolve(String pkg, String contact, String group) {
        if (contact != null && !contact.trim().isEmpty()) {
            LedEffect fx = get(contact(pkg, contact));
            if (fx != null) {
                return fx;
            }
        }
        if (group != null && !group.trim().isEmpty()) {
            LedEffect fx = get(group(pkg, group));
            if (fx != null) {
                return fx;
            }
        }
        LedEffect fx = get(app(pkg));
        return fx != null ? fx : get(DEFAULT);
    }

    /** True when {@code pkg} has contact or group rules, so its notifications are worth reading for names. */
    public boolean hasPeopleRules(String pkg) {
        String c = "C|" + pkg + "|";
        String g = "G|" + pkg + "|";
        for (String k : rules.keySet()) {
            if (k.startsWith(c) || k.startsWith(g)) {
                return true;
            }
        }
        return false;
    }

    /** Apps with any rule of their own (an app rule, or contacts and groups). */
    public List<String> packages() {
        TreeSet<String> out = new TreeSet<>();
        for (String k : rules.keySet()) {
            String[] f = k.split("\\|", 3);
            if (f.length >= 2) {
                out.add(f[1]);
            }
        }
        return new ArrayList<>(out);
    }

    /** Display names of this app's contact rules ({@code kind} "C") or group rules ("G"), sorted. */
    public List<String> names(String kind, String pkg) {
        String prefix = kind + "|" + pkg + "|";
        List<String> out = new ArrayList<>();
        for (Map.Entry<String, Entry> e : rules.entrySet()) {
            if (e.getKey().startsWith(prefix)) {
                out.add(e.getValue().name);
            }
        }
        Collections.sort(out, String.CASE_INSENSITIVE_ORDER);
        return out;
    }

    /** Removes every rule of an app (its own, its contacts and its groups). */
    public LightRules withoutApp(String pkg) {
        TreeMap<String, Entry> copy = new TreeMap<>(rules);
        copy.keySet().removeIf(k -> {
            String[] f = k.split("\\|", 3);
            return f.length >= 2 && f[1].equals(pkg);
        });
        return copy.isEmpty() ? EMPTY : new LightRules(copy);
    }

    public boolean isEmpty() {
        return rules.isEmpty();
    }
}
