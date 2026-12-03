package com.sevtinge.hyperceiler.features;

import java.util.Locale;

public enum FeatureStatus {
    /** Tested on the tablet; always shown. */
    VERIFIED,
    /** Not tested yet; shown only while "Show untested" is on. */
    UNTESTED,
    /** Known not to work on supported devices; never shown. */
    DROPPED,
    /** Checked on the tablet: the hook attaches but has no visible effect (or cannot attach on this build); never shown. */
    BROKEN,
    /** No effect can be observed on the device (for example it only acts after a reboot); handled like UNTESTED, with its own note. */
    UNTESTABLE;

    /** True for statuses that are never shown, whatever "Show untested" says. */
    public boolean neverShown() {
        return this == DROPPED || this == BROKEN;
    }

    static FeatureStatus parse(String value) {
        try {
            return valueOf(value.toUpperCase(Locale.ROOT));
        } catch (RuntimeException e) {
            throw new IllegalArgumentException("unknown status '" + value + "'");
        }
    }
}
