package com.sevtinge.hyperceiler.features;

/**
 * Decides, on the hook side, whether any hook may load on this OS build. Outside the verified table
 * ({@link OsSupport}) nothing loads in any app unless the user turned on "run on unverified OS".
 */
public final class OsGate {
    /** Setting (without the {@code prefs_key_} prefix) behind "Run on unverified OS". Default off. */
    public static final String RUN_UNVERIFIED_KEY = "hypertweaks_run_unverified_os";
    /** Skip reason reported in the hook status. */
    public static final String SKIP_REASON = "os";

    /** {@code skipReason} is null when hooks may load. */
    public record Decision(boolean load, String skipReason) {
    }

    private OsGate() {
    }

    /** {@code incremental} is the build incremental string; major and minor must both match. */
    public static Decision decide(int sdk, String incremental, boolean runOnUnverified) {
        if (runOnUnverified || OsSupport.isVerified(sdk, OsSupport.parseHyperOs(incremental))) {
            return new Decision(true, null);
        }
        return new Decision(false, SKIP_REASON);
    }
}
