package com.sevtinge.hyperceiler.features.look;

import com.google.gson.JsonPrimitive;

import java.util.List;
import java.util.Locale;

/**
 * B12g: the two pull-down sliders as a change of the design pack's own numbers, made by the app before the table is composed (so the
 * hooked process does no maths and reads no setting: it only finds other values in its bundle). Blur strength scales the pack's blur
 * radii for the shade and the Control Center (0 = none, 50 = the pack's value, 100 = twice). Tint strength is the opacity of the
 * panel backdrop (0 = clear, 50 = the pack's value, 100 = fully opaque).
 */
public final class PulldownStrength {
    /** The slider value that leaves the pack as it is. */
    public static final int DEFAULT = 50;
    static final List<String> BLUR_SLOTS = List.of("shade.blur.radius", "cc.blur.radius", "cc.blur.secondary");
    static final String TINT_SLOT = "panel.backdrop.alpha";

    private PulldownStrength() {
    }

    public static int clamp(int v) {
        return Math.max(0, Math.min(100, v));
    }

    /** A dp value such as {@code "36.4dp"} scaled by blur/50, with at most two decimals; a text that is not dp is returned unchanged. */
    public static String scaleDp(String dp, int blur) {
        float base = DesignPack.dimension(dp, "dp");
        if (Float.isNaN(base)) {
            return dp;
        }
        float v = Math.round(base * clamp(blur) / (float) DEFAULT * 100f) / 100f;
        String s = String.format(Locale.ROOT, "%.2f", v);
        s = s.contains(".") ? s.replaceAll("0+$", "").replaceAll("\\.$", "") : s;
        return s + "dp";
    }

    /** The backdrop alpha (0 to 255): 0 at 0, the pack's value at 50, 255 at 100, straight lines between. */
    public static int tintAlpha(int packAlpha, int tint) {
        int t = clamp(tint);
        if (t <= DEFAULT) {
            return Math.round(packAlpha * t / (float) DEFAULT);
        }
        return Math.round(packAlpha + (255 - packAlpha) * (t - DEFAULT) / (float) DEFAULT);
    }

    /** Applies both sliders to the pack; a slot the pack does not have is left out (the pack's validation reports missing slots). */
    public static void apply(DesignPack pack, int blur, int tint) {
        for (String slot : BLUR_SLOTS) {
            String v = pack.text(slot);
            if (v != null) {
                pack.slots.put(slot, new JsonPrimitive(scaleDp(v, blur)));
            }
        }
        String a = pack.text(TINT_SLOT);
        if (a != null) {
            pack.slots.put(TINT_SLOT, new JsonPrimitive(String.valueOf(tintAlpha(Integer.parseInt(a), tint))));
        }
    }
}
