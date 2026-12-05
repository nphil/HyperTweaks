package com.sevtinge.hyperceiler.hypertweaks;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.preference.Preference;
import androidx.preference.PreferenceScreen;
import androidx.preference.SwitchPreference;

import com.sevtinge.hyperceiler.R;
import com.sevtinge.hyperceiler.dashboard.DashboardFragment;
import com.sevtinge.hyperceiler.dashboard.SettingsPreferenceFragment;
import com.sevtinge.hyperceiler.features.Feature;
import com.sevtinge.hyperceiler.features.FeatureStatus;
import com.sevtinge.hyperceiler.features.FeatureVisibility;
import com.sevtinge.hyperceiler.features.OsGate;
import com.sevtinge.hyperceiler.home.SubSettingLauncher;
import com.sevtinge.hyperceiler.home.safemode.SafeModeFragment;
import com.sevtinge.hyperceiler.search.SearchHelper;

/**
 * One section of the home page. It lists the registry's features for that section: a feature with a
 * single plain switch is drawn as that switch (text taken from upstream's own screen), anything
 * else opens the upstream screen, which hides the rows the registry does not allow.
 */
public class FeatureSectionFragment extends SettingsPreferenceFragment {
    /** Header extra naming the section id. */
    public static final String ARG_SECTION = SectionPane.ARG_SECTION;
    private static final String STATUS_SECTION = "status";
    private static final String PREFIX = "prefs_key_";

    @Override
    public int getPreferenceScreenResId() {
        return 0;
    }

    @Override
    public void onCreatePreferencesBefore(Bundle savedInstanceState, String rootKey) {
        super.onCreatePreferencesBefore(savedInstanceState, rootKey);
        Context context = getPrefContext();
        PreferenceScreen screen = getPreferenceManager().createPreferenceScreen(context);
        setPreferenceScreen(screen);

        String sectionId = requireArguments().getString(ARG_SECTION);
        if (STATUS_SECTION.equals(sectionId)) {
            buildStatus(screen, context);
        } else {
            buildFeatures(screen, context, sectionId);
        }
    }

    private void buildFeatures(PreferenceScreen screen, Context context, String sectionId) {
        FeatureRuntime runtime = FeatureRuntime.get(context);
        FeatureVisibility visibility = runtime.visibility();
        boolean any = false;
        for (Feature feature : runtime.registry().inSection(sectionId)) {
            FeatureVisibility.State state = visibility.stateOf(feature);
            if (feature.isAppSurface() || state == FeatureVisibility.State.HIDDEN) {
                continue;
            }
            if (!runtime.hasXml(feature.screen().xml())) {
                android.util.Log.e("HyperTweaks", "feature " + feature.id() + " skipped: preference XML not packaged: " + feature.screen().xml());
                continue;
            }
            Preference row = runtime.kindOf(feature) == Feature.Kind.SWITCH
                ? switchRow(runtime, context, feature)
                : screenRow(runtime, context, feature);
            if (state == FeatureVisibility.State.DISABLED_OS) {
                row.setEnabled(false);
                row.setSummary(getString(R.string.hypertweaks_needs_os, feature.os().describe()));
            }
            screen.addPreference(row);
            any = true;
        }
        if (!any) {
            Preference empty = new Preference(context);
            empty.setPersistent(false);
            empty.setSelectable(false);
            empty.setSummary(R.string.hypertweaks_section_empty);
            screen.addPreference(empty);
        }
    }

    private SwitchPreference switchRow(FeatureRuntime runtime, Context context, Feature feature) {
        ScreenXml.Row text = runtime.screenXml(feature.screen().xml()).row(feature.primaryKey());
        if (text == null) {
            throw new IllegalStateException("Registry key missing from its screen: " + feature.primaryKey());
        }
        SwitchPreference row = new SwitchPreference(context);
        row.setKey(PREFIX + feature.primaryKey());
        row.setTitle(text.title);
        row.setSummary(withStatusNote(text.summary, feature));
        row.setDefaultValue(text.defaultValue);
        return row;
    }

    private Preference screenRow(FeatureRuntime runtime, Context context, Feature feature) {
        Preference row = new Preference(context);
        row.setKey("hypertweaks_feature_" + feature.id());
        row.setPersistent(false);
        row.setTitle(feature.title());
        row.setSummary(withStatusNote(null, feature));
        row.setOnPreferenceClickListener(p -> {
            SubSettingLauncher launcher = new SubSettingLauncher(requireContext())
                .setTitleText(feature.title())
                .setIsSecondLayerPage(true);
            String fragment = feature.screen().fragment();
            if (fragment != null) {
                launcher.setDestination(fragment);
            } else {
                launcher.setDestination(DashboardFragment.class.getName())
                    .setInflatedXml(runtime.xmlResId(feature.screen().xml()));
            }
            launcher.launch();
            return true;
        });
        return row;
    }

    private CharSequence withStatusNote(CharSequence summary, Feature feature) {
        if (feature.status() != FeatureStatus.UNTESTED && feature.status() != FeatureStatus.UNTESTABLE) {
            return summary;
        }
        String reason = feature.note();
        String note = feature.status() == FeatureStatus.UNTESTABLE
            ? (reason == null || reason.isEmpty() ? getString(R.string.hypertweaks_untestable_note) : reason)
            : getString(R.string.hypertweaks_untested_note);
        return summary == null || summary.length() == 0 ? note : summary + "\n" + note;
    }

    private void updateGuardRow(Preference row) {
        if (!isAdded()) return;
        row.setSummary(GuardState.isTripped()
            ? R.string.hypertweaks_guard_summary_tripped
            : R.string.hypertweaks_guard_summary_armed);
    }

    private void updateLookOthersRow(Preference row) {
        if (!isAdded()) return;
        java.util.List<String> others = LookOtherModulesState.others();
        row.setVisible(!others.isEmpty());
        if (!others.isEmpty()) {
            row.setSummary(getString(R.string.hypertweaks_look_others_summary, String.join(", ", others)));
        }
    }

    private void updateLookGuardRow(Preference row) {
        if (!isAdded()) return;
        row.setSummary(LookGuardState.isTripped()
            ? R.string.hypertweaks_look_guard_summary_tripped
            : R.string.hypertweaks_look_guard_summary_armed);
    }

    private void updateGestureGuardRow(Preference row) {
        if (!isAdded()) return;
        row.setSummary(GestureGuardState.isTripped()
            ? R.string.hypertweaks_gestures_guard_summary_tripped
            : R.string.hypertweaks_gestures_guard_summary_armed);
    }

    private void buildStatus(PreferenceScreen screen, Context context) {
        FeatureRuntime runtime = FeatureRuntime.get(context);

        SwitchPreference showUntested = new SwitchPreference(context);
        showUntested.setKey(PREFIX + FeatureRuntime.SHOW_UNTESTED_KEY);
        showUntested.setTitle(R.string.hypertweaks_show_untested_title);
        showUntested.setSummary(R.string.hypertweaks_show_untested_summary);
        showUntested.setDefaultValue(false);
        showUntested.setOnPreferenceChangeListener((p, value) -> {
            runtime.reconcileAsync((Boolean) value);
            SearchHelper.initIndex(context.getApplicationContext(), true);
            return true;
        });
        screen.addPreference(showUntested);

        SwitchPreference unverifiedOs = new SwitchPreference(context);
        unverifiedOs.setKey(PREFIX + OsGate.RUN_UNVERIFIED_KEY);
        unverifiedOs.setTitle(R.string.hypertweaks_run_unverified_title);
        unverifiedOs.setSummary(R.string.hypertweaks_run_unverified_summary);
        unverifiedOs.setDefaultValue(false);
        screen.addPreference(unverifiedOs);

        Preference guard = new Preference(context);
        guard.setKey("hypertweaks_status_guard");
        guard.setPersistent(false);
        guard.setTitle(R.string.hypertweaks_guard_title);
        guard.setSummary(R.string.hypertweaks_guard_summary_checking);
        guard.setOnPreferenceClickListener(p -> {
            if (GuardState.isTripped()) {
                GuardState.rearmAsync(ok -> {
                    updateGuardRow(guard);
                    if (!ok && isAdded()) {
                        Toast.makeText(requireContext(), R.string.hypertweaks_guard_rearm_failed, Toast.LENGTH_LONG).show();
                    }
                });
            }
            return true;
        });
        screen.addPreference(guard);
        GuardState.refreshAsync(() -> updateGuardRow(guard));

        Preference lookGuard = new Preference(context);
        lookGuard.setKey("hypertweaks_status_look_guard");
        lookGuard.setPersistent(false);
        lookGuard.setTitle(R.string.hypertweaks_look_guard_title);
        lookGuard.setSummary(R.string.hypertweaks_guard_summary_checking);
        lookGuard.setOnPreferenceClickListener(p -> {
            if (LookGuardState.isTripped()) {
                LookGuardState.rearmAsync(context.getApplicationContext(), ok -> {
                    updateLookGuardRow(lookGuard);
                    if (!ok && isAdded()) {
                        Toast.makeText(requireContext(), R.string.hypertweaks_guard_rearm_failed, Toast.LENGTH_LONG).show();
                    }
                });
            }
            return true;
        });
        screen.addPreference(lookGuard);
        LookGuardState.refreshAsync(context.getApplicationContext(), () -> updateLookGuardRow(lookGuard));

        // Other modules scoped to a process the look themes can change the same screens; shown only when Vector lists one.
        Preference lookOthers = new Preference(context);
        lookOthers.setKey("hypertweaks_status_look_others");
        lookOthers.setPersistent(false);
        lookOthers.setVisible(false);
        lookOthers.setTitle(R.string.hypertweaks_look_others_title);
        screen.addPreference(lookOthers);
        LookOtherModulesState.refreshAsync(context.getPackageName(), () -> updateLookOthersRow(lookOthers));

        Preference gestureGuard = new Preference(context);
        gestureGuard.setKey("hypertweaks_status_gestures_guard");
        gestureGuard.setPersistent(false);
        gestureGuard.setTitle(R.string.hypertweaks_gestures_guard_title);
        gestureGuard.setSummary(R.string.hypertweaks_guard_summary_checking);
        gestureGuard.setOnPreferenceClickListener(p -> {
            if (GestureGuardState.isTripped()) {
                GestureGuardState.rearmAsync(context.getApplicationContext(), ok -> {
                    updateGestureGuardRow(gestureGuard);
                    if (!ok && isAdded()) {
                        Toast.makeText(requireContext(), R.string.hypertweaks_guard_rearm_failed, Toast.LENGTH_LONG).show();
                    }
                });
            }
            return true;
        });
        screen.addPreference(gestureGuard);
        GestureGuardState.refreshAsync(context.getApplicationContext(), () -> updateGestureGuardRow(gestureGuard));

        Preference safeMode = new Preference(context);
        safeMode.setKey("hypertweaks_status_safe_mode");
        safeMode.setPersistent(false);
        safeMode.setTitle(R.string.hypertweaks_status_safe_mode);
        safeMode.setOnPreferenceClickListener(p -> {
            new SubSettingLauncher(requireContext())
                .setDestination(SafeModeFragment.class.getName())
                .setTitleRes(R.string.hypertweaks_status_safe_mode)
                .setIsSecondLayerPage(true)
                .launch();
            return true;
        });
        screen.addPreference(safeMode);

    }
}
