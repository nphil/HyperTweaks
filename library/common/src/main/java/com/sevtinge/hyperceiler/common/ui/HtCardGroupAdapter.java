package com.sevtinge.hyperceiler.common.ui;

import androidx.recyclerview.widget.RecyclerView;

/**
 * List adapter whose rows form groups: neighbours with the same group id share one card (20 dp
 * outer corners, 4 dp inner, 2 dp gap). A negative group id marks a row that is not a card.
 */
public abstract class HtCardGroupAdapter<VH extends RecyclerView.ViewHolder> extends RecyclerView.Adapter<VH> {
    public abstract int getItemViewGroup(int position);

    /** Groups are read per row while drawing, so there is nothing to recompute. */
    public void updateGroupInfo() {
    }

    public void setNeedItemPressEffect(boolean enabled) {
    }

    /** Stable ids are on for adapters that call this. */
    public void setHasStableIds() {
        setHasStableIds(true);
    }
}
