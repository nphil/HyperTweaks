/*
 * This file is part of HyperCeiler.

 * HyperCeiler is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as
 * published by the Free Software Foundation, either version 3 of the
 * License.

 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU Affero General Public License for more details.

 * You should have received a copy of the GNU Affero General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.

 * Copyright (C) 2023-2026 HyperCeiler Contributions
 */
package com.sevtinge.hyperceiler.dashboard.base;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.Menu;
import android.view.MenuItem;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.sevtinge.hyperceiler.common.ui.HtEmbedding;
import com.sevtinge.hyperceiler.common.utils.AppLanguageHelper;
import com.sevtinge.hyperceiler.core.R;
import com.sevtinge.hyperceiler.hypertweaks.SectionPane;

import com.sevtinge.hyperceiler.common.ui.HtActivity;

public class SettingsBaseActivity extends HtActivity implements ActivityCallback {

    @Override
    protected void attachBaseContext(Context newBase) {
        super.attachBaseContext(AppLanguageHelper.wrapContext(newBase));
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        //PageDecorator.applyGrayScaleFilter(this);
        //registerObserver(getApplicationContext());
        createUiFromIntent(savedInstanceState, getIntent());
    }

    private static final String STATE_SECTION = "hypertweaks_selected_section";
    private String mSelectedSection;

    /** HYPERTWEAKS: on wide screens only the right pane has the app bar (see layout-w840dp/settings_sub). */
    @Override
    protected boolean useScaffold() {
        return getResources().getConfiguration().screenWidthDp < 840;
    }

    protected void createUiFromIntent(Bundle savedInstanceState, Intent intent) {
        setContentView(R.layout.settings_sub);
        com.sevtinge.hyperceiler.common.ui.HtScaffoldLayout pane = findViewById(R.id.pane_scaffold);
        if (pane != null) attachScaffold(pane);
        String initialFragmentName = getInitialFragmentName(intent);
        if (TextUtils.isEmpty(initialFragmentName)) return;
        Bundle args = getArguments(intent);
        boolean list = SectionPane.LIST_FRAGMENT.equals(initialFragmentName);
        boolean embedded = HtEmbedding.isEmbedded(this);
        ViewGroup sectionsPane = findViewById(R.id.frame_sections);
        if (embedded && getScaffold() != null) {
            // A pane of Xiaomi Settings: its list is the navigation. No sidebar, no large title: a small bar and 24 dp margins.
            getScaffold().setCompact(true);
            if (getSupportActionBar() != null) getSupportActionBar().setDisplayShowTitleEnabled(true);
            if (sectionsPane != null) sectionsPane.setVisibility(android.view.View.GONE);
        }
        String sectionArg = args == null ? null : args.getString(SectionPane.ARG_SECTION);
        if (list || (embedded && sectionArg != null)) {
            if (embedded || sectionsPane == null) {
                // One pane: the section list, a section opens full width on top of it with a back arrow.
                startSinglePane(savedInstanceState, sectionArg);
                return;
            }
            // The list page reached full width again (the split closed): back to the two-pane view on a section.
            String start = sectionArg != null ? sectionArg : SectionPane.startSection(this);
            initialFragmentName = SectionPane.SECTION_FRAGMENT;
            args = new Bundle();
            args.putString(SectionPane.ARG_SECTION, start);
            args.putString(":fragment:show_title", SectionPane.titleOf(this, start));
        }
        if (savedInstanceState != null) {
            // Pages pushed while this was a pane of Settings do not belong to the two-pane view.
            getSupportFragmentManager().popBackStackImmediate(null, androidx.fragment.app.FragmentManager.POP_BACK_STACK_INCLUSIVE);
        }
        if (!TextUtils.isEmpty(initialFragmentName)) {
            Fragment targetFragment = getTargetFragment(this, initialFragmentName, savedInstanceState);
            if (targetFragment != null) {
                targetFragment.setArguments(args);
                // HYPERTWEAKS: on wide screens a section page gets the section list beside it.
                ViewGroup sections = findViewById(R.id.frame_sections);
                String sectionId = args == null ? null : args.getString(SectionPane.ARG_SECTION);
                if (sections != null && sectionId == null) {
                    // A sub-page: the detail fills the whole width.
                    sections.setVisibility(android.view.View.GONE);
                }
                if (sections != null && sectionId != null) {
                    // List pane: 360 dp, or 30% of the width when that is smaller.
                    ViewGroup.LayoutParams slp = sections.getLayoutParams();
                    slp.width = Math.min(Math.round(360 * getResources().getDisplayMetrics().density),
                        Math.round(0.3f * getResources().getDisplayMetrics().widthPixels));
                    sections.setLayoutParams(slp);
                    mSelectedSection = savedInstanceState != null
                        ? savedInstanceState.getString(STATE_SECTION, sectionId) : sectionId;
                    SectionPane.remember(this, mSelectedSection);
                    SectionPane.attach(sections, mSelectedSection, this::showSection);
                    if (getSupportActionBar() != null) getSupportActionBar().setDisplayHomeAsUpEnabled(false);
                    // HYPERTWEAKS: BACK on any other section goes to the first one; only there it leaves the app.
                    final ViewGroup sectionList = sections;
                    getOnBackPressedDispatcher().addCallback(this, new androidx.activity.OnBackPressedCallback(true) {
                        @Override
                        public void handleOnBackPressed() {
                            String first = SectionPane.firstSection(SettingsBaseActivity.this);
                            Object select = sectionList.getTag();
                            if (first != null && !first.equals(mSelectedSection) && select instanceof java.util.function.Consumer) {
                                @SuppressWarnings("unchecked")
                                java.util.function.Consumer<String> c = (java.util.function.Consumer<String>) select;
                                c.accept(first);
                            } else {
                                setEnabled(false);
                                getOnBackPressedDispatcher().onBackPressed();
                            }
                        }
                    });
                    if (!sectionId.equals(mSelectedSection)) {
                        showSection(mSelectedSection);
                        return;
                    }
                }
                setFragment(targetFragment);
            }
        }
    }

    /** The section list as the pane's first page; sections are pushed on top of it. */
    private void startSinglePane(Bundle savedInstanceState, String sectionId) {
        androidx.fragment.app.FragmentManager fm = getSupportFragmentManager();
        String open = sectionId != null ? sectionId
            : savedInstanceState != null ? savedInstanceState.getString(STATE_SECTION) : null;
        fm.popBackStackImmediate(null, androidx.fragment.app.FragmentManager.POP_BACK_STACK_INCLUSIVE);
        fm.beginTransaction().setReorderingAllowed(true)
            .replace(R.id.frame_content, new com.sevtinge.hyperceiler.hypertweaks.SectionListFragment()).commitNow();
        fm.addOnBackStackChangedListener(this::updateSinglePaneBar);
        mSelectedSection = null;
        updateSinglePaneBar();
        if (open != null) openSection(open);
    }

    /** Opens a section full width on top of the section list (single-pane mode); BACK or the arrow returns to the list. */
    public void openSection(String sectionId) {
        mSelectedSection = sectionId;
        SectionPane.remember(this, sectionId);
        Fragment fragment = Fragment.instantiate(this, SectionPane.SECTION_FRAGMENT);
        Bundle args = new Bundle();
        args.putString(SectionPane.ARG_SECTION, sectionId);
        args.putString(":fragment:show_title", SectionPane.titleOf(this, sectionId));
        fragment.setArguments(args);
        getSupportFragmentManager().beginTransaction().setReorderingAllowed(true)
            .replace(R.id.frame_content, fragment).addToBackStack(null).commit();
        setTitle(SectionPane.titleOf(this, sectionId));
        if (getSupportActionBar() != null) getSupportActionBar().setDisplayHomeAsUpEnabled(true);
    }

    private void updateSinglePaneBar() {
        boolean onSection = getSupportFragmentManager().getBackStackEntryCount() > 0;
        if (!onSection) mSelectedSection = null;
        setTitle(onSection && mSelectedSection != null ? SectionPane.titleOf(this, mSelectedSection)
            : getApplicationInfo().loadLabel(getPackageManager()));
        if (getSupportActionBar() != null) getSupportActionBar().setDisplayHomeAsUpEnabled(onSection);
    }

    private void showSection(String sectionId) {
        mSelectedSection = sectionId;
        SectionPane.remember(this, sectionId);
        Fragment fragment = Fragment.instantiate(this, SectionPane.SECTION_FRAGMENT);
        Bundle args = new Bundle();
        args.putString(SectionPane.ARG_SECTION, sectionId);
        args.putString(":fragment:show_title", SectionPane.titleOf(this, sectionId));
        fragment.setArguments(args);
        setFragment(fragment);
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        if (mSelectedSection != null) outState.putString(STATE_SECTION, mSelectedSection);
    }

    public void setFragment(Fragment fragment) {
        getSupportFragmentManager()
            .beginTransaction()
            .setReorderingAllowed(true)
            .replace(R.id.frame_content, fragment)
            .commitNow();
    }

    @Override
    public boolean onCreateOptionsMenu(@NonNull Menu menu) {
        return super.onCreateOptionsMenu(menu);
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        return super.onOptionsItemSelected(item);
    }
}
