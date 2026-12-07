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
        if (liveGroup != null) {
            live = new LuxLiveView(requireContext());
            liveGroup.addPreference(new LayoutPreference(requireContext(), live));
        }
        if (curveGroup != null) {
            chart = new LuxChartView(requireContext());
            chart.setOnChange(this::syncSeekBars);
            curveGroup.addPreference(new LayoutPreference(requireContext(), chart));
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

    private void syncSeekBars() {
        SeekBarPreferenceCompat offset = findPreference(PREFIX + "offset");
        if (offset != null) {
            offset.setValue(PrefsBridge.getInt("system_luxramp_offset", 0));
        }
        SeekBarPreferenceCompat floor = findPreference(PREFIX + "floor");
        if (floor != null) {
            floor.setValue(PrefsBridge.getInt("system_luxramp_floor", 200));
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
