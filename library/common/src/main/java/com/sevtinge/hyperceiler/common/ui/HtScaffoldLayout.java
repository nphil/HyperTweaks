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
    private boolean mCompact;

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
            // Compact pages (a pane of Xiaomi Settings) use 24 dp side margins: the rows bring 16 dp themselves.
            int side = mCompact ? Math.round(8 * getResources().getDisplayMetrics().density) : 0;
            v.setPadding(bars.left + side, 0, bars.right + side, bars.bottom);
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

    /**
     * Embedded in another app's pane (Xiaomi Settings): no large title, only a standard small bar with the page title
     * (the caller adds the back arrow where the page is not the pane's first), and 24 dp side margins.
     */
    public void setCompact(boolean compact) {
        mCompact = compact;
        mCollapsing.setTitleEnabled(!compact);
        AppBarLayout.LayoutParams clp = (AppBarLayout.LayoutParams) mCollapsing.getLayoutParams();
        clp.height = compact ? ViewGroup.LayoutParams.WRAP_CONTENT
            : getResources().getDimensionPixelSize(R.dimen.ht_app_bar_expanded_height);
        clp.setScrollFlags(compact ? 0 : AppBarLayout.LayoutParams.SCROLL_FLAG_SCROLL
            | AppBarLayout.LayoutParams.SCROLL_FLAG_EXIT_UNTIL_COLLAPSED | AppBarLayout.LayoutParams.SCROLL_FLAG_SNAP);
        mCollapsing.setLayoutParams(clp);
        ViewCompat.requestApplyInsets(mContent);
    }

    public boolean isCompact() {
        return mCompact;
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
