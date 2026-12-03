package com.sevtinge.hyperceiler.hypertweaks;

import android.content.Context;
import android.content.res.TypedArray;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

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

    public interface OnSelect {
        void onSelect(String sectionId);
    }

    private SectionPane() {
    }

    public static String titleOf(Context context, String sectionId) {
        return FeatureRuntime.get(context).sectionTitle(context.getResources(), sectionId);
    }

    public static void attach(ViewGroup container, String selectedId, OnSelect listener) {
        Context context = container.getContext();
        float dp = context.getResources().getDisplayMetrics().density;
        List<Section> sections = new ArrayList<>(FeatureRuntime.get(context).registry().sections());
        sections.sort((a, b) -> Integer.compare(a.order(), b.order()));

        LinearLayout list = new LinearLayout(context);
        list.setOrientation(LinearLayout.VERTICAL);
        int pad = Math.round(12 * dp);
        list.setPadding(pad, pad, pad, pad);

        List<TextView> rows = new ArrayList<>();
        List<String> ids = new ArrayList<>();
        for (Section section : sections) {
            TextView row = new TextView(context);
            row.setText(titleOf(context, section.id()));
            row.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setMinHeight(Math.round(56 * dp));
            row.setPadding(Math.round(16 * dp), Math.round(8 * dp), Math.round(16 * dp), Math.round(8 * dp));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = Math.round(4 * dp);
            list.addView(row, lp);
            rows.add(row);
            ids.add(section.id());
        }

        Runnable[] paint = new Runnable[1];
        String[] current = {selectedId};
        paint[0] = () -> {
            for (int i = 0; i < rows.size(); i++) {
                boolean on = ids.get(i).equals(current[0]);
                TextView row = rows.get(i);
                GradientDrawable bg = new GradientDrawable();
                bg.setCornerRadius(28 * dp);
                bg.setColor(on ? context.getColor(R.color.ht_pane_selected) : 0);
                row.setBackground(bg);
                row.setTextColor(context.getColor(on ? R.color.ht_pane_text_selected : R.color.ht_pane_text));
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

        ScrollView scroll = new ScrollView(context);
        scroll.setClipToPadding(false);
        scroll.addView(list);
        container.removeAllViews();
        container.addView(scroll, new ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // The action bar floats over the content: keep the list clear of it and of the status bar.
        TypedArray a = context.obtainStyledAttributes(new int[]{android.R.attr.actionBarSize});
        int bar = a.getDimensionPixelSize(0, Math.round(56 * dp));
        a.recycle();
        scroll.setOnApplyWindowInsetsListener((v, insets) -> {
            int top = insets.getInsets(android.view.WindowInsets.Type.systemBars()).top;
            v.setPadding(0, top + bar, 0, 0);
            return insets;
        });
        scroll.requestApplyInsets();
    }
}
