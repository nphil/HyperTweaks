package com.sevtinge.hyperceiler.hypertweaks;

import android.content.Context;
import android.content.Intent;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.google.android.material.color.MaterialColors;
import com.sevtinge.hyperceiler.common.ui.HtRows;
import com.sevtinge.hyperceiler.core.R;
import com.sevtinge.hyperceiler.dashboard.base.SettingsBaseActivity;
import com.sevtinge.hyperceiler.features.Section;

import java.util.ArrayList;
import java.util.List;

/**
 * The page HyperTweaks opens when it is a pane of Xiaomi Settings: Settings' own list is the navigation, so this is one
 * single-pane list of the sections as grouped Material rows with chevrons. A row opens its section full width in the
 * same pane (see {@link SettingsBaseActivity#openSection}).
 */
public class SectionListFragment extends Fragment {
    private static final String HOME_ACTIVITY = "com.sevtinge.hyperceiler.ui.HomePageActivity";

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        Context context = inflater.getContext();
        float dp = context.getResources().getDisplayMetrics().density;
        List<Section> sections = new ArrayList<>(FeatureRuntime.get(context).registry().sections());
        sections.sort((a, b) -> Integer.compare(a.order(), b.order()));

        LinearLayout list = new LinearLayout(context);
        list.setOrientation(LinearLayout.VERTICAL);
        // 16 dp here plus the pane's 8 dp makes the 24 dp page margin.
        list.setPadding(Math.round(16 * dp), Math.round(8 * dp), Math.round(16 * dp), Math.round(24 * dp));

        List<Section> tweaks = new ArrayList<>(sections);
        List<Section> module = new ArrayList<>();
        if (tweaks.size() > 1) module.add(tweaks.remove(tweaks.size() - 1));

        addGroup(list, dp, 0, List.of(
            new Item(R.string.search, com.sevtinge.hyperceiler.common.R.drawable.ht_ic_search, null,
                v -> startActivity(new Intent().setClassName(context, HOME_ACTIVITY).putExtra(SectionPane.EXTRA_SEARCH, true)))));
        addGroup(list, dp, R.string.ht_pane_group_tweaks, items(context, tweaks));
        if (!module.isEmpty()) addGroup(list, dp, R.string.ht_pane_group_module, items(context, module));
        addGroup(list, dp, R.string.ht_pane_group_more, List.of(
            new Item(R.string.ht_pane_restart, android.R.drawable.ic_menu_rotate, null,
                v -> com.sevtinge.hyperceiler.utils.DialogHelper.showRestartDialog(context)),
            new Item(R.string.ht_pane_app_settings, android.R.drawable.ic_menu_preferences, null,
                v -> startActivity(new Intent().setClassName(context, HOME_ACTIVITY).putExtra(SectionPane.EXTRA_PAGE, 1))),
            new Item(R.string.ht_pane_about, android.R.drawable.ic_menu_info_details, null,
                v -> startActivity(new Intent().setClassName(context, HOME_ACTIVITY).putExtra(SectionPane.EXTRA_PAGE, 2)))));

        ScrollView scroll = new ScrollView(context);
        scroll.setClipToPadding(false);
        scroll.setFillViewport(true);
        scroll.addView(list, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return scroll;
    }

    private record Item(int title, int icon, CharSequence titleText, View.OnClickListener click) {
    }

    private List<Item> items(Context context, List<Section> sections) {
        List<Item> items = new ArrayList<>();
        for (Section section : sections) {
            int icon = context.getResources().getIdentifier("ht_ic_section_" + section.id(), "drawable", context.getPackageName());
            items.add(new Item(0, icon, SectionPane.titleOf(context, section.id()), v -> {
                if (requireActivity() instanceof SettingsBaseActivity host) host.openSection(section.id());
            }));
        }
        return items;
    }

    private void addGroup(LinearLayout list, float dp, int headingRes, List<Item> items) {
        Context context = list.getContext();
        if (headingRes != 0) {
            TextView heading = new TextView(context);
            heading.setText(headingRes);
            heading.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
            heading.setTextColor(MaterialColors.getColor(context, android.R.attr.colorPrimary, 0));
            heading.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            heading.setGravity(Gravity.CENTER_VERTICAL);
            heading.setMinHeight(Math.round(48 * dp));
            heading.setPadding(Math.round(16 * dp), Math.round(8 * dp), Math.round(16 * dp), 0);
            list.addView(heading);
        }
        int onSurface = MaterialColors.getColor(context, com.google.android.material.R.attr.colorOnSurface, 0);
        int onVariant = MaterialColors.getColor(context, com.google.android.material.R.attr.colorOnSurfaceVariant, 0);
        for (int i = 0; i < items.size(); i++) {
            Item item = items.get(i);
            LinearLayout row = new LinearLayout(context);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setMinimumHeight(Math.round(72 * dp));
            row.setPadding(Math.round(16 * dp), Math.round(8 * dp), Math.round(16 * dp), Math.round(8 * dp));
            row.setBackground(HtRows.background(context, i == 0, i == items.size() - 1));
            row.setClickable(true);
            row.setFocusable(true);
            row.setOnClickListener(item.click());
            if (item.icon() != 0) {
                Drawable icon = context.getDrawable(item.icon()).mutate();
                icon.setTint(onVariant);
                ImageView iv = new ImageView(context);
                iv.setImageDrawable(icon);
                LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(Math.round(24 * dp), Math.round(24 * dp));
                ilp.setMarginEnd(Math.round(16 * dp));
                row.addView(iv, ilp);
            }
            TextView title = new TextView(context);
            title.setText(item.titleText() != null ? item.titleText() : context.getText(item.title()));
            title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
            title.setTextColor(onSurface);
            title.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            row.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            ImageView chevron = new ImageView(context);
            chevron.setImageResource(com.sevtinge.hyperceiler.common.R.drawable.ht_ic_chevron_end);
            row.addView(chevron, new LinearLayout.LayoutParams(Math.round(24 * dp), Math.round(24 * dp)));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.topMargin = Math.round(2 * dp);
            list.addView(row, lp);
        }
        View gap = new View(context);
        list.addView(gap, new LinearLayout.LayoutParams(1, Math.round(12 * dp)));
    }
}
