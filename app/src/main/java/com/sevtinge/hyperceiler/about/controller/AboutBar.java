package com.sevtinge.hyperceiler.about.controller;

import android.content.Context;
import android.view.View;

/**
 * HYPERTWEAKS: the About page used to drive the old action bar's title while it scrolled. The page
 * title now belongs to the app bar of the page frame, so this stands in with off-screen views
 * and a zero height; the logo area alone sets the effect bounds.
 */
public final class AboutBar {
    private final View mBar;
    private final View mTitle;

    public AboutBar(Context context) {
        mBar = new View(context);
        mTitle = new View(context);
    }

    public View getActionBarView() {
        return mBar;
    }

    public View getTitleView(int index) {
        return mTitle;
    }

    public int getHeight() {
        return 0;
    }
}
