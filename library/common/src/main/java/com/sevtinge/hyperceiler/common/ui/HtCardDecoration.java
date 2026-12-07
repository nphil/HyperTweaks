package com.sevtinge.hyperceiler.common.ui;

import android.content.Context;
import android.graphics.Rect;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

/** Lays a list out as grouped rows: card background per row and margins, driven by the adapter's groups. */
public class HtCardDecoration extends RecyclerView.ItemDecoration {
    private final Context mContext;
    private final int mGap;
    private final int mGroupGap;
    private int mMarginStart;
    private int mMarginEnd;
    private int mMarginTop;

    public HtCardDecoration(Context context) {
        mContext = context;
        float d = context.getResources().getDisplayMetrics().density;
        mGap = Math.round(2 * d);
        mGroupGap = Math.round(12 * d);
        mMarginStart = mMarginEnd = Math.round(16 * d);
    }

    public void setCardMarginStart(int margin) {
        mMarginStart = margin;
    }

    public void setCardMarginEnd(int margin) {
        mMarginEnd = margin;
    }

    public void setCardMarginTop(int margin) {
        mMarginTop = margin;
    }

    private int group(RecyclerView.Adapter<?> adapter, int position) {
        if (position < 0 || position >= adapter.getItemCount()) return -1;
        return adapter instanceof HtCardGroupAdapter<?> g ? g.getItemViewGroup(position) : 0;
    }

    @Override
    public void getItemOffsets(@NonNull Rect outRect, @NonNull View view, @NonNull RecyclerView parent,
                               @NonNull RecyclerView.State state) {
        RecyclerView.Adapter<?> adapter = parent.getAdapter();
        int position = parent.getChildAdapterPosition(view);
        if (adapter == null || position == RecyclerView.NO_POSITION) return;
        int g = group(adapter, position);
        if (g < 0) {
            view.setBackground(null);
            return;
        }
        boolean first = group(adapter, position - 1) != g;
        boolean last = group(adapter, position + 1) != g;
        view.setBackground(HtRows.background(mContext, first, last));
        outRect.left = mMarginStart;
        outRect.right = mMarginEnd;
        outRect.top = position == 0 ? mMarginTop : (first ? mGroupGap : mGap);
    }
}
