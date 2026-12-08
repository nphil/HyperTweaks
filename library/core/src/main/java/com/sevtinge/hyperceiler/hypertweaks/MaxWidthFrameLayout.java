package com.sevtinge.hyperceiler.hypertweaks;

import android.content.Context;
import android.util.AttributeSet;
import android.widget.FrameLayout;

/** HYPERTWEAKS: page content frame. Pages fill the pane (24 dp margins); only long text wraps shorter. */
public class MaxWidthFrameLayout extends FrameLayout {
    public MaxWidthFrameLayout(Context context) {
        super(context);
    }

    public MaxWidthFrameLayout(Context context, AttributeSet attrs) {
        super(context, attrs);
    }
}
