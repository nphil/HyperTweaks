package com.sevtinge.hyperceiler.features;

/** A page of the root menu. {@code title} is the name of a string resource. */
public final class Section {
    private final String id;
    private final String title;
    private final int order;

    Section(String id, String title, int order) {
        this.id = id;
        this.title = title;
        this.order = order;
    }

    public String id() {
        return id;
    }

    public String title() {
        return title;
    }

    public int order() {
        return order;
    }
}
