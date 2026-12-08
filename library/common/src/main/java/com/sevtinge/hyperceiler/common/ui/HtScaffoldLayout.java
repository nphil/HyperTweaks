package com.sevtinge.hyperceiler.common.ui;

import android.content.Context;
import android.util.AttributeSet;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.coordinatorlayout.widget.CoordinatorLayout;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.google.android.material.appbar.AppBarLayout;
import com.google.android.material.appbar.CollapsingToolbarLayout;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.color.MaterialColors;
import com.sevtinge.hyperceiler.common.R;

import java.util.ArrayList;
import java.util.List;

/**
 * Page frame of the Material 3 Expressive look: a transparent large top app bar over a page body that
 * sits on the page colour (SurfaceContainer). Children written in XML go into the body. The frame
 * takes the system bar insets itself, so a page may be a full-screen activity or one pane of two.
 */
public class HtScaffoldLayout extends CoordinatorLayout {
    private final AppBarLayout mAppBar;
    private final CollapsingToolbarLayout mCollapsing;
    private final MaterialToolbar mToolbar;
    private final FrameLayout mContent;
    private boolean mInflated;
    private boolean mEmbedded;

    public HtScaffoldLayout(@NonNull Context context) {
        this(context, null);
    }

    public HtScaffoldLayout(@NonNull Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        LayoutInflater.from(context).inflate(R.layout.ht_scaffold, this, true);
        mAppBar = findViewById(R.id.ht_app_bar);
        mCollapsing = findViewById(R.id.ht_collapsing);
        mToolbar = findViewById(R.id.ht_toolbar);
        mContent = findViewById(R.id.ht_content);
        if (getBackground() == null) {
            setBackgroundColor(MaterialColors.getColor(this, com.google.android.material.R.attr.colorSurfaceContainer));
        }
        if (getBackground() instanceof android.graphics.drawable.ColorDrawable cd) {
            mAppBar.setBackgroundColor(cd.getColor());
        }
        mInflated = true;
        ViewCompat.setOnApplyWindowInsetsListener(mContent, (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.navigationBars()
                | WindowInsetsCompat.Type.displayCutout() | WindowInsetsCompat.Type.ime());
            int top = mEmbedded ? insets.getInsets(WindowInsetsCompat.Type.statusBars()).top : 0;
            v.setPadding(bars.left, top, bars.right, bars.bottom);
            return insets;
        });
    }

    @Override
    protected void onFinishInflate() {
        super.onFinishInflate();
        // Children from the XML that declared this frame belong to the body.
        List<View> own = new ArrayList<>();
        for (int i = 0; i < getChildCount(); i++) {
            View child = getChildAt(i);
            if (child != mAppBar && child != mContent) own.add(child);
        }
        for (View child : own) {
            removeView(child);
            mContent.addView(child);
        }
    }

    @Override
    public void addView(View child, int index, ViewGroup.LayoutParams params) {
        if (mInflated && child != mAppBar && child != mContent) {
            mContent.addView(child, index < 0 ? index : Math.min(index, mContent.getChildCount()), params);
            return;
        }
        super.addView(child, index, params);
    }

    public AppBarLayout getAppBar() {
        return mAppBar;
    }

    public CollapsingToolbarLayout getCollapsing() {
        return mCollapsing;
    }

    public MaterialToolbar getToolbar() {
        return mToolbar;
    }

    public FrameLayout getContentFrame() {
        return mContent;
    }

    public void setTitle(@Nullable CharSequence title) {
        mCollapsing.setTitle(title);
        mToolbar.setTitle(title);
    }

    /** Embedded in another app's pane (Xiaomi Settings): no app bar of our own, only the page content below the status bar. */
    public void setEmbedded(boolean embedded) {
        mAppBar.setVisibility(embedded ? GONE : VISIBLE);
        mEmbedded = embedded;
        ViewCompat.requestApplyInsets(mContent);
    }

    /** Pages without a large title keep the bar at toolbar height. */
    public void setLargeTitle(boolean large) {
        if (large) return;
        AppBarLayout.LayoutParams clp = (AppBarLayout.LayoutParams) mCollapsing.getLayoutParams();
        clp.height = ViewGroup.LayoutParams.WRAP_CONTENT;
        clp.setScrollFlags(0);
        mCollapsing.setLayoutParams(clp);
    }
}
