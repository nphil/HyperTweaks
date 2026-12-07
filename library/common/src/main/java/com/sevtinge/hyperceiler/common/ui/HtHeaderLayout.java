package com.sevtinge.hyperceiler.common.ui;

import android.content.Context;
import android.content.res.TypedArray;
import android.util.AttributeSet;
import android.view.View;
import android.widget.LinearLayout;

import com.sevtinge.hyperceiler.common.R;

/**
 * Column of a header (the search pill), an optional sticky row and one scrollable area that takes
 * the rest. Children are ordered by the {@code headerView}, {@code stickyView} and
 * {@code scrollableView} references, whatever order the XML lists them in.
 */
public class HtHeaderLayout extends LinearLayout {
    private final int mHeaderId;
    private final int mStickyId;
    private final int mScrollableId;
    private boolean mInSearch;

    public HtHeaderLayout(Context context, AttributeSet attrs) {
        super(context, attrs);
        setOrientation(VERTICAL);
        TypedArray a = context.obtainStyledAttributes(attrs, R.styleable.HtHeaderLayout);
        mHeaderId = a.getResourceId(R.styleable.HtHeaderLayout_headerView, NO_ID);
        mStickyId = a.getResourceId(R.styleable.HtHeaderLayout_stickyView, NO_ID);
        mScrollableId = a.getResourceId(R.styleable.HtHeaderLayout_scrollableView, NO_ID);
        a.recycle();
    }

    @Override
    protected void onFinishInflate() {
        super.onFinishInflate();
        View header = mHeaderId == NO_ID ? null : findViewById(mHeaderId);
        View sticky = mStickyId == NO_ID ? null : findViewById(mStickyId);
        View scrollable = mScrollableId == NO_ID ? null : findViewById(mScrollableId);
        if (header != null) {
            removeView(header);
            addView(header, 0);
        }
        if (sticky != null) {
            removeView(sticky);
            addView(sticky, header != null ? 1 : 0);
        }
        if (scrollable != null) {
            LayoutParams lp = new LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f);
            scrollable.setLayoutParams(lp);
        }
    }

    public View getScrollableView() {
        return mScrollableId == NO_ID ? null : findViewById(mScrollableId);
    }

    /** While searching, the sticky row (filters, tabs) steps out of the way. */
    public void setInSearchMode(boolean inSearch) {
        mInSearch = inSearch;
        View sticky = mStickyId == NO_ID ? null : findViewById(mStickyId);
        if (sticky != null) sticky.setVisibility(inSearch ? GONE : VISIBLE);
    }

    public boolean isInSearchMode() {
        return mInSearch;
    }
}
