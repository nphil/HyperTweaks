package com.sevtinge.hyperceiler.common.ui;

import android.graphics.drawable.Drawable;

import androidx.annotation.NonNull;
import androidx.preference.Preference;
import androidx.preference.PreferenceGroup;
import androidx.preference.PreferenceGroupAdapter;
import androidx.preference.PreferenceViewHolder;

/** Draws a settings list as groups of rounded cards: a category header starts a new group. */
public class HtPreferenceAdapter extends PreferenceGroupAdapter {
    private final Drawable.ConstantState[] mCache = new Drawable.ConstantState[4];

    public HtPreferenceAdapter(@NonNull PreferenceGroup group) {
        super(group);
    }

    /** Rows that stand alone on the page (headers, custom layouts) get no card. */
    protected boolean isRow(Preference preference) {
        return preference != null && !(preference instanceof PreferenceGroup)
            && preference.getLayoutResource() != 0 && !(preference instanceof HtUncarded);
    }

    private Preference neighbour(int position, int step) {
        for (int i = position + step; i >= 0 && i < getItemCount(); i += step) {
            Preference p = getItem(i);
            if (!(p instanceof HtInlineGroup)) return p;
        }
        return null;
    }

    @Override
    public void onBindViewHolder(@NonNull PreferenceViewHolder holder, int position) {
        super.onBindViewHolder(holder, position);
        Preference preference = getItem(position);
        if (!isRow(preference)) return;
        boolean first = !isRow(neighbour(position, -1));
        boolean last = !isRow(neighbour(position, 1));
        int key = (first ? 1 : 0) | (last ? 2 : 0);
        if (mCache[key] == null) {
            mCache[key] = HtRows.background(holder.itemView.getContext(), first, last).getConstantState();
        }
        holder.itemView.setBackground(mCache[key].newDrawable(holder.itemView.getResources()));
    }

    /** Marker for preferences that draw their own surface (banners, previews). */
    public interface HtUncarded {
    }

    /** Marker for a group without a heading: its rows belong to the card around it. */
    public interface HtInlineGroup {
    }
}
