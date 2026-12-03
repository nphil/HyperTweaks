package com.sevtinge.hyperceiler.features;

import java.util.List;

/**
 * The OS builds HyperTweaks has been run on. This is information only: outside the table the app
 * stays open and tells the user that the tweaks are unverified. It never closes the app and never
 * disables a tweak.
 */
public final class OsSupport {
    /** One verified OS build: an Android SDK level together with a HyperOS major version. */
    public record Entry(int sdk, float hyperOsMajor, String device) {
    }

    /** Add a row only after the module has really been run on that OS. */
    private static final List<Entry> VERIFIED = List.of(
        new Entry(36, 3.0f, "Xiaomi Pad Pro 8 (piano), HyperOS 3.0")
    );

    private static final float EPSILON = 0.01f;

    private OsSupport() {
    }

    public static boolean isVerified(int sdk, float hyperOsMajor) {
        for (Entry entry : VERIFIED) {
            if (entry.sdk() == sdk && Math.abs(entry.hyperOsMajor() - hyperOsMajor) < EPSILON) {
                return true;
            }
        }
        return false;
    }

    public static List<Entry> verified() {
        return VERIFIED;
    }
}
