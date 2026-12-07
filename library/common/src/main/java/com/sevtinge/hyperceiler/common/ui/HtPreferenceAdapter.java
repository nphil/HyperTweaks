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
        bindChevron(holder, preference);
    }

    /** Rows that open another page end in a chevron (only when they have no widget of their own). */
    private static void bindChevron(PreferenceViewHolder holder, Preference preference) {
        android.view.View frame = holder.findViewById(android.R.id.widget_frame);
        if (!(frame instanceof android.view.ViewGroup group)) return;
        boolean opens = preference.getFragment() != null
            || (preference instanceof androidx.preference.PreferenceScreen)
            || ((preference.getIntent() != null || preference.getOnPreferenceClickListener() != null)
                && !(preference instanceof androidx.preference.TwoStatePreference));
        android.view.View mark = group.findViewWithTag("ht_chevron");
        if (opens && (group.getChildCount() == 0 || mark != null)) {
            if (mark == null) {
                android.widget.ImageView chevron = new android.widget.ImageView(group.getContext());
                chevron.setTag("ht_chevron");
                chevron.setImageResource(com.sevtinge.hyperceiler.common.R.drawable.ht_ic_chevron_end);
                chevron.setImageTintList(com.google.android.material.color.MaterialColors.getColorStateList(group.getContext(),
                    com.google.android.material.R.attr.colorOnSurfaceVariant, null));
                chevron.setImportantForAccessibility(android.view.View.IMPORTANT_FOR_ACCESSIBILITY_NO);
                group.addView(chevron, new android.view.ViewGroup.LayoutParams(
                    android.view.ViewGroup.LayoutParams.WRAP_CONTENT, android.view.ViewGroup.LayoutParams.WRAP_CONTENT));
            }
            group.setVisibility(android.view.View.VISIBLE);
        } else if (mark != null) {
            group.removeView(mark);
        }
    }

    /** Marker for preferences that draw their own surface (banners, previews). */
    public interface HtUncarded {
    }

    /** Marker for a group without a heading: its rows belong to the card around it. */
    public interface HtInlineGroup {
    }
}
