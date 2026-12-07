package com.sevtinge.hyperceiler.hooker.framework;

import androidx.preference.Preference;
import androidx.preference.PreferenceGroup;

import com.sevtinge.hyperceiler.common.utils.PrefsBridge;
import com.sevtinge.hyperceiler.core.R;
import com.sevtinge.hyperceiler.dashboard.DashboardFragment;
import com.sevtinge.hyperceiler.prefs.LayoutPreference;
import com.sevtinge.hyperceiler.sub.LuxChartView;
import com.sevtinge.hyperceiler.sub.LuxLiveView;

import fan.preference.SeekBarPreferenceCompat;

/** The LuxRamp page: master switch, live readout, the draggable curve, tuning sliders and the ambient colour option. */
public class LuxRampSettings extends DashboardFragment {
    private static final String PREFIX = "prefs_key_system_luxramp_";

    private LuxLiveView live;
    private LuxChartView chart;

    @Override
    public int getPreferenceScreenResId() {
        return R.xml.luxramp;
    }

    @Override
    public void initPrefs() {
        PreferenceGroup liveGroup = findPreference(PREFIX + "live_group");
        PreferenceGroup curveGroup = findPreference(PREFIX + "curve_group");
        // a category with no rows is hidden by the preference screen, so each holds a slot row that the custom card replaces
        if (liveGroup != null) {
            live = new LuxLiveView(requireContext());
            liveGroup.addPreference(card("live_card", live));
            removeSlot(liveGroup, PREFIX + "live_slot");
        }
        if (curveGroup != null) {
            chart = new LuxChartView(requireContext());
            chart.setOnChange(this::syncSeekBars);
            curveGroup.addPreference(card("curve_card", chart));
            removeSlot(curveGroup, PREFIX + "curve_slot");
        }
        Preference reset = findPreference(PREFIX + "reset");
        if (reset != null) {
            reset.setOnPreferenceClickListener(p -> {
                PrefsBridge.putInt("system_luxramp_offset", 0);
                PrefsBridge.putInt("system_luxramp_floor", 200);
                syncSeekBars();
                return true;
            });
        }
    }

    /** A card needs a key the feature owns, or the registry filter hides keyless rows that have no keyed neighbour. */
    private LayoutPreference card(String key, android.view.View view) {
        LayoutPreference p = new LayoutPreference(requireContext(), view);
        p.setKey(PREFIX + key);
        return p;
    }

    private static void removeSlot(PreferenceGroup group, String key) {
        Preference slot = group.findPreference(key);
        if (slot != null) {
            group.removePreference(slot);
        }
    }

    private void syncSeekBars() {
        setSeek("offset", PrefsBridge.getInt("system_luxramp_offset", 0));
        setSeek("floor", PrefsBridge.getInt("system_luxramp_floor", 200));
    }

    /** The preference library's slider has no stable public setter name across builds, so the one that exists is looked up. */
    private void setSeek(String key, int value) {
        SeekBarPreferenceCompat p = findPreference(PREFIX + key);
        if (p == null) {
            return;
        }
        for (String name : new String[] {"setValue", "setProgress"}) {
            try {
                p.getClass().getMethod(name, int.class).invoke(p, value);
                return;
            } catch (ReflectiveOperationException ignored) {
                // try the next name
            }
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        if (live != null) {
            live.start();
        }
        if (chart != null) {
            chart.refresh();
        }
    }

    @Override
    public void onPause() {
        super.onPause();
        if (live != null) {
            live.stop();
        }
    }
}
