package com.sevtinge.hyperceiler.features;

import java.util.Locale;

public enum FeatureStatus {
    /** Tested on the tablet; always shown. */
    VERIFIED,
    /** Not tested yet; shown only while "Show untested" is on. */
    UNTESTED,
    /** Known not to work on supported devices; never shown. */
    DROPPED;

    static FeatureStatus parse(String value) {
        try {
            return valueOf(value.toUpperCase(Locale.ROOT));
        } catch (RuntimeException e) {
            throw new IllegalArgumentException("unknown status '" + value + "'");
        }
    }
}
