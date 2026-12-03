package com.sevtinge.hyperceiler.features;

/**
 * The upstream preference screen that holds a feature's rows.
 * {@code fragment} is the hosting fragment class, or null for the generic dashboard fragment;
 * {@code xml} is the name of the {@code res/xml} file.
 */
public final class ScreenRef {
    private final String fragment;
    private final String xml;

    ScreenRef(String fragment, String xml) {
        this.fragment = fragment;
        this.xml = xml;
    }

    public String fragment() {
        return fragment;
    }

    public String xml() {
        return xml;
    }
}
