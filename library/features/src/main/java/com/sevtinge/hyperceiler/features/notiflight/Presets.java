package com.sevtinge.hyperceiler.features.notiflight;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Ready-made effects, and the user's own saved ones. */
public final class Presets {
    /** Ids of the built-in presets, in the order the editor lists them; the names live in the app's strings. */
    public static final String[] BUILT_IN = {
        "steady", "soft_blink", "slow_breathe", "heartbeat", "fade_in", "fade_out", "aurora", "sunset", "rainbow", "strobe"};

    private Presets() {
    }

    /** The built-in preset {@code id} in the notification's own colour, or null for an unknown id. */
    public static LedEffect builtIn(String id) {
        LedEffect.Builder b = new LedEffect.Builder().source(LedEffect.Source.OWN);
        switch (id) {
            case "steady":
                return b.type(LedEffect.Type.SOLID).build();
            case "soft_blink":
                return b.type(LedEffect.Type.BLINK).on(700).off(2300).curve(Curve.SMOOTH).build();
            case "slow_breathe":
                return b.type(LedEffect.Type.BREATHE).period(5000).curve(Curve.SMOOTH).build();
            case "heartbeat":
                return b.type(LedEffect.Type.STROBE).strobe(2).period(1600).build();
            case "fade_in":
                return b.type(LedEffect.Type.FADE_IN).period(2500).curve(Curve.EMPHASIZED).build();
            case "fade_out":
                return b.type(LedEffect.Type.FADE_OUT).period(2500).curve(Curve.STANDARD).build();
            case "aurora":
                return b.type(LedEffect.Type.CROSSFADE).source(LedEffect.Source.FIXED)
                    .colors(0x00FF80, 0x0080FF, 0x8000FF).period(9000).curve(Curve.SMOOTH).build();
            case "sunset":
                return b.type(LedEffect.Type.CROSSFADE).source(LedEffect.Source.FIXED)
                    .colors(0xFF6000, 0xFF2090, 0x8000FF).period(9000).curve(Curve.SMOOTH).build();
            case "rainbow":
                return b.type(LedEffect.Type.RAINBOW).source(LedEffect.Source.FIXED).period(6000).build();
            case "strobe":
                return b.type(LedEffect.Type.STROBE).strobe(3).period(1200).build();
            default:
                return null;
        }
    }

    /** The user's saved presets as one text: one {@code name|effect} per line. */
    public static TreeMap<String, LedEffect> parseSaved(String stored) {
        TreeMap<String, LedEffect> out = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        if (stored != null) {
            for (String line : stored.split("\n")) {
                int bar = line.indexOf('|');
                if (bar <= 0) {
                    continue;
                }
                String name = line.substring(0, bar).replace("%7C", "|").replace("%25", "%").trim();
                LedEffect fx = LedEffect.parse(line.substring(bar + 1), null);
                if (!name.isEmpty() && fx != null) {
                    out.put(name, fx);
                }
            }
        }
        return out;
    }

    public static String serializeSaved(Map<String, LedEffect> saved) {
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, LedEffect> e : saved.entrySet()) {
            if (sb.length() > 0) {
                sb.append('\n');
            }
            sb.append(e.getKey().replace("%", "%25").replace("|", "%7C").replace("\n", " ")).append('|')
                .append(e.getValue().serialize());
        }
        return sb.toString();
    }

    public static List<String> savedNames(String stored) {
        return new ArrayList<>(parseSaved(stored).keySet());
    }
}
