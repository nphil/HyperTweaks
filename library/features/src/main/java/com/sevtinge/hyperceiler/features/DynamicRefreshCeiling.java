package com.sevtinge.hyperceiler.features;

/**
 * Raises the top refresh rate of HyperOS's default (dynamic) mode to the panel's maximum.
 *
 * <p>In dynamic mode the system caps the render range at the device's "smart fps" value (120 Hz on
 * the Xiaomi Pad 8 Pro) although the panel can do more. The decision is pure so it is tested on the
 * host; the hook only feeds it the numbers.
 */
public final class DynamicRefreshCeiling {
    private static final float TOLERANCE = 0.5f;

    private DynamicRefreshCeiling() {
    }

    /**
     * @param min          lower end of the same range; the dynamic-mode vote is open at the bottom (0)
     * @param max          upper end of the system's render range for the rate setting
     * @param dynamic      true when the user picked the default "dynamic" refresh-rate mode
     * @param miuiSetting  the stored rate the range was built from (0 when unknown)
     * @param smartValue   the device's dynamic-mode ceiling (0 when unknown)
     * @param panelMax     the panel's highest rate (0 when unknown)
     * @return the render range's new upper end: {@code panelMax} only when the range is exactly the
     * dynamic-mode default that the panel can exceed (open below, capped at the smart value), otherwise {@code max} unchanged. A
     * range with a floor, such as a fixed 120-120 vote, is somebody's chosen rate and is never widened.
     */
    public static float ceiling(float min, float max, boolean dynamic, float miuiSetting, float smartValue, float panelMax) {
        if (!dynamic || smartValue <= 0f || panelMax <= smartValue + TOLERANCE) {
            return max;
        }
        if (min > TOLERANCE) {
            return max;
        }
        if (Math.abs(max - smartValue) > TOLERANCE || Math.abs(miuiSetting - smartValue) > TOLERANCE) {
            return max;
        }
        return panelMax;
    }
}
