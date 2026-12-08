package com.sevtinge.hyperceiler.hypertweaks;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.sevtinge.hyperceiler.common.ui.HtRows;
import com.sevtinge.hyperceiler.core.R;
import com.sevtinge.hyperceiler.features.Section;

import java.util.ArrayList;
import java.util.List;

/**
 * The left-hand list of sections on wide screens. Plain views, not a fragment: the layout it sits in
 * only exists on wide screens, and a fragment restored into a layout without its container throws.
 */
public final class SectionPane {
    /** Argument naming the section a section page shows. */
    public static final String ARG_SECTION = "hypertweaks_section";
    /** The page class for one section (lives in the app module). */
    public static final String SECTION_FRAGMENT = "com.sevtinge.hyperceiler.hypertweaks.FeatureSectionFragment";

    /** The single-pane list of sections shown when HyperTweaks is a pane of Xiaomi Settings (lives in this module). */
    public static final String LIST_FRAGMENT = "com.sevtinge.hyperceiler.hypertweaks.SectionListFragment";

    /** Extra on the home activity: open straight into search (used by the Search row of the pane). */
    public static final String EXTRA_SEARCH = "hypertweaks_open_search";
    /** Extra on the home activity: the page to open (0 sections list, 1 app settings, 2 about). */
    public static final String EXTRA_PAGE = "hypertweaks_open_page";
    private static final String HOME_ACTIVITY = "com.sevtinge.hyperceiler.ui.HomePageActivity";
    private static final String UI_PREFS = "hypertweaks_ui";
    private static final String KEY_LAST = "last_section";

    public interface OnSelect {
        void onSelect(String sectionId);
    }

    private SectionPane() {
    }

    /** The section a wide screen opens on: the last one used, else the first. */
    public static String startSection(Context context) {
        List<Section> sections = new ArrayList<>(FeatureRuntime.get(context).registry().sections());
        if (sections.isEmpty()) return null;
        sections.sort((a, b) -> Integer.compare(a.order(), b.order()));
        String last = context.getSharedPreferences(UI_PREFS, Context.MODE_PRIVATE).getString(KEY_LAST, null);
        for (Section section : sections) {
            if (section.id().equals(last)) return last;
        }
        return sections.get(0).id();
    }

    /** The first section (the one BACK returns to). */
    public static String firstSection(Context context) {
        List<Section> sections = new ArrayList<>(FeatureRuntime.get(context).registry().sections());
        if (sections.isEmpty()) return null;
        sections.sort((a, b) -> Integer.compare(a.order(), b.order()));
        return sections.get(0).id();
    }

    public static void remember(Context context, String sectionId) {
        context.getSharedPreferences(UI_PREFS, Context.MODE_PRIVATE).edit().putString(KEY_LAST, sectionId).apply();
    }

    public static String titleOf(Context context, String sectionId) {
        return FeatureRuntime.get(context).sectionTitle(context.getResources(), sectionId);
    }

    private static TextView heading(Context context, int title, float dp) {
        TextView view = new TextView(context);
        view.setText(title);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        view.setTextColor(com.google.android.material.color.MaterialColors.getColor(context, android.R.attr.colorPrimary, 0));
        view.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        view.setMinHeight(Math.round(48 * dp));
        view.setGravity(Gravity.CENTER_VERTICAL);
        view.setPadding(Math.round(16 * dp), Math.round(8 * dp), Math.round(16 * dp), 0);
        return view;
    }

    /** A row that is an action, not a section: never selected. */
    private static TextView plainRow(Context context, float dp, int title, int iconRes, View.OnClickListener click) {
        TextView row = new TextView(context);
        row.setText(title);
        row.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        row.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinHeight(Math.round(56 * dp));
        row.setPadding(Math.round(16 * dp), Math.round(8 * dp), Math.round(16 * dp), Math.round(8 * dp));
        int color = context.getColor(R.color.ht_pane_text);
        row.setTextColor(color);
        Drawable icon = context.getDrawable(iconRes).mutate();
        icon.setTint(color);
        int size = Math.round(24 * dp);
        icon.setBounds(0, 0, size, size);
        row.setCompoundDrawablesRelative(icon, null, null, null);
        row.setCompoundDrawablePadding(Math.round(16 * dp));
        row.setBackground(HtRows.card(context, 28, 0));
        row.setClickable(true);
        row.setFocusable(true);
        row.setOnClickListener(click);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = Math.round(4 * dp);
        row.setLayoutParams(lp);
        return row;
    }

    private static int textColor0(View v) {
        return com.google.android.material.color.MaterialColors.getColor(v, com.google.android.material.R.attr.colorOnSurface);
    }

    private static Drawable mask(float dp) {
        GradientDrawable m = new GradientDrawable();
        m.setColor(android.graphics.Color.BLACK);
        m.setCornerRadius(28 * dp);
        return m;
    }

    public static void attach(ViewGroup container, String selectedId, OnSelect listener) {
        Context context = container.getContext();
        float dp = context.getResources().getDisplayMetrics().density;
        List<Section> sections = new ArrayList<>(FeatureRuntime.get(context).registry().sections());
        sections.sort((a, b) -> Integer.compare(a.order(), b.order()));

        LinearLayout list = new LinearLayout(context);
        list.setOrientation(LinearLayout.VERTICAL);
        int pad = Math.round(12 * dp);
        list.setPadding(pad, Math.round(6 * dp), pad, pad);

        TextView title = new TextView(context);
        title.setText(context.getApplicationInfo().loadLabel(context.getPackageManager()));
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 32);
        title.setTextColor(context.getColor(R.color.ht_pane_text));
        title.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
        title.setPadding(Math.round(16 * dp), Math.round(40 * dp), Math.round(16 * dp), Math.round(16 * dp));
        list.addView(title);

        list.addView(plainRow(context, dp, R.string.search, android.R.drawable.ic_menu_search, v ->
            context.startActivity(new android.content.Intent().setClassName(context, HOME_ACTIVITY).putExtra(EXTRA_SEARCH, true))));

        List<TextView> rows = new ArrayList<>();
        List<String> ids = new ArrayList<>();
        for (Section section : sections) {
            // The last section (module status) sits in its own group.
            boolean moduleGroup = section == sections.get(sections.size() - 1) && sections.size() > 1;
            if (rows.isEmpty() || moduleGroup) {
                list.addView(heading(context, moduleGroup ? R.string.ht_pane_group_module : R.string.ht_pane_group_tweaks, dp));
            }
            TextView row = new TextView(context);
            row.setText(titleOf(context, section.id()));
            row.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
            row.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setMinHeight(Math.round(56 * dp));
            row.setPadding(Math.round(16 * dp), Math.round(8 * dp), Math.round(16 * dp), Math.round(8 * dp));
            int icon = context.getResources().getIdentifier("ht_ic_section_" + section.id(), "drawable", context.getPackageName());
            if (icon != 0) {
                row.setCompoundDrawablePadding(Math.round(16 * dp));
            }
            row.setTag(icon);
            row.setClickable(true);
            row.setFocusable(true);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = Math.round(4 * dp);
            list.addView(row, lp);
            rows.add(row);
            ids.add(section.id());
        }

        list.addView(heading(context, R.string.ht_pane_group_more, dp));
        list.addView(plainRow(context, dp, R.string.ht_pane_restart, android.R.drawable.ic_menu_rotate, v ->
            com.sevtinge.hyperceiler.utils.DialogHelper.showRestartDialog(context)));
        list.addView(plainRow(context, dp, R.string.ht_pane_app_settings, android.R.drawable.ic_menu_preferences, v ->
            context.startActivity(new android.content.Intent().setClassName(context, HOME_ACTIVITY).putExtra(EXTRA_PAGE, 1))));
        list.addView(plainRow(context, dp, R.string.ht_pane_about, android.R.drawable.ic_menu_info_details, v ->
            context.startActivity(new android.content.Intent().setClassName(context, HOME_ACTIVITY).putExtra(EXTRA_PAGE, 2))));

        Runnable[] paint = new Runnable[1];
        String[] current = {selectedId};
        paint[0] = () -> {
            for (int i = 0; i < rows.size(); i++) {
                boolean on = ids.get(i).equals(current[0]);
                TextView row = rows.get(i);
                GradientDrawable bg = new GradientDrawable();
                bg.setCornerRadius(28 * dp);
                bg.setColor(on ? com.google.android.material.color.MaterialColors.getColor(container, com.google.android.material.R.attr.colorSecondaryContainer) : 0);
                row.setBackground(new android.graphics.drawable.RippleDrawable(
                    android.content.res.ColorStateList.valueOf(
                        com.google.android.material.color.MaterialColors.compositeARGBWithAlpha(textColor0(container), 31)),
                    bg, mask(dp)));
                int textColor = (on ? com.google.android.material.color.MaterialColors.getColor(container, com.google.android.material.R.attr.colorOnSecondaryContainer) : context.getColor(R.color.ht_pane_text));
                row.setTextColor(textColor);
                int iconRes = (Integer) row.getTag();
                if (iconRes != 0) {
                    Drawable icon = context.getDrawable(iconRes).mutate();
                    icon.setTint(textColor);
                    int size = Math.round(24 * dp);
                    icon.setBounds(0, 0, size, size);
                    row.setCompoundDrawablesRelative(icon, null, null, null);
                }
                row.setSelected(on);
            }
        };
        for (int i = 0; i < rows.size(); i++) {
            String id = ids.get(i);
            rows.get(i).setOnClickListener(v -> {
                if (id.equals(current[0])) return;
                current[0] = id;
                paint[0].run();
                listener.onSelect(id);
            });
        }
        paint[0].run();
        // HYPERTWEAKS: lets BACK select a section by id (see SettingsBaseActivity).
        container.setTag((java.util.function.Consumer<String>) id -> {
            int i = ids.indexOf(id);
            if (i >= 0) rows.get(i).performClick();
        });

        ScrollView scroll = new ScrollView(context);
        scroll.setClipToPadding(false);
        scroll.addView(list);
        container.removeAllViews();
        container.addView(scroll, new ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // The pane container already starts below the action bar and status bar (measured on the tablet:
        // container top 225px, right pane first card 240px), so the list needs only a small top gap.
    }
}
