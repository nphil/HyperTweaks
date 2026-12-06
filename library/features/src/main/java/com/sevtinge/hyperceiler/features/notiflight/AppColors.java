package com.sevtinge.hyperceiler.features.notiflight;

import java.util.Collections;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * The user's per-app light colours, stored as one string: {@code package=RRGGBB;package=off}.
 * An app that is not listed uses its own colour. {@code off} means that app never lights the LED.
 */
public final class AppColors {
    /** Value for an app that must not light the LED. */
    public static final int NO_LIGHT = -1;

    private final TreeMap<String, Integer> map;

    private AppColors(TreeMap<String, Integer> map) {
        this.map = map;
    }

    public static AppColors empty() {
        return new AppColors(new TreeMap<>());
    }

    /** Reads a stored string; entries that cannot be read are skipped. */
    public static AppColors parse(String stored) {
        TreeMap<String, Integer> map = new TreeMap<>();
        if (stored != null) {
            for (String entry : stored.split(";")) {
                int eq = entry.indexOf('=');
                if (eq <= 0) {
                    continue;
                }
                String pkg = entry.substring(0, eq).trim();
                String value = entry.substring(eq + 1).trim();
                if (!validPackage(pkg)) {
                    continue;
                }
                if (value.equals("off")) {
                    map.put(pkg, NO_LIGHT);
                } else if (value.length() == 6) {
                    try {
                        map.put(pkg, Integer.parseInt(value, 16));
                    } catch (NumberFormatException ignored) {
                        // skipped
                    }
                }
            }
        }
        return new AppColors(map);
    }

    private static boolean validPackage(String pkg) {
        if (pkg.isEmpty()) {
            return false;
        }
        for (int i = 0; i < pkg.length(); i++) {
            char c = pkg.charAt(i);
            if (!(Character.isLetterOrDigit(c) || c == '.' || c == '_')) {
                return false;
            }
        }
        return true;
    }

    /** @return an 0xRRGGBB colour, {@link #NO_LIGHT}, or null when the app has no override */
    public Integer get(String pkg) {
        return map.get(pkg);
    }

    public Set<String> packages() {
        return Collections.unmodifiableSet(map.keySet());
    }

    public int size() {
        return map.size();
    }

    /** A copy with {@code pkg} set to a colour (0xRRGGBB) or {@link #NO_LIGHT}. */
    public AppColors with(String pkg, int rgbOrNoLight) {
        TreeMap<String, Integer> copy = new TreeMap<>(map);
        copy.put(pkg, rgbOrNoLight < 0 ? NO_LIGHT : rgbOrNoLight & 0xFFFFFF);
        return new AppColors(copy);
    }

    /** A copy where {@code pkg} uses its own colour again. */
    public AppColors without(String pkg) {
        TreeMap<String, Integer> copy = new TreeMap<>(map);
        copy.remove(pkg);
        return new AppColors(copy);
    }

    public String serialize() {
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, Integer> e : map.entrySet()) {
            if (sb.length() > 0) {
                sb.append(';');
            }
            sb.append(e.getKey()).append('=');
            if (e.getValue() == NO_LIGHT) {
                sb.append("off");
            } else {
                sb.append(String.format("%06X", e.getValue()));
            }
        }
        return sb.toString();
    }
}
