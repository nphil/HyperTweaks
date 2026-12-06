package com.sevtinge.hyperceiler.features.look;

/**
 * HYPERTWEAKS: the one rule that keeps a PIN key's digit on its key. The digit is centred by a draw-time move computed from where the
 * view says its text is; if that reading is wrong (Xiaomi's digit view lays its text out in a layout of 524288 px, so the line's left edge
 * is hundreds of thousands of pixels away) the move would carry the digit far off the key and the pad would show blank keys. A digit is
 * only ever moved by an amount that is plausible for a key: at most half the key's size each way. Anything else leaves it where Xiaomi
 * put it.
 */
public final class KeyCentre {
    private KeyCentre() {
    }

    /** True when moving the digit by (dx, dy) keeps it on a key of this size (it was on the key before: a move can be at most half the key). */
    public static boolean plausible(float dx, float dy, int keyWidth, int keyHeight) {
        if (Float.isNaN(dx) || Float.isNaN(dy) || keyWidth <= 0 || keyHeight <= 0) {
            return false;
        }
        return Math.abs(dx) <= keyWidth / 2f && Math.abs(dy) <= keyHeight / 2f;
    }
}
