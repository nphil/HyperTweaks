package com.sevtinge.hyperceiler.hooker.framework;

import androidx.preference.Preference;
import androidx.preference.PreferenceGroup;

import com.sevtinge.hyperceiler.core.R;
import com.sevtinge.hyperceiler.dashboard.DashboardFragment;
import com.sevtinge.hyperceiler.prefs.LayoutPreference;
import com.sevtinge.hyperceiler.sub.luxramp.LuxRampPage;

/**
 * The LuxRamp page. The screen XML keeps the feature's real rows so the registry and the quick-restart menu still know them, but they are
 * hidden: the page is {@link LuxRampPage}, drawn like the LuxRamp app, and it writes the same preference keys.
 */
public class LuxRampSettings extends DashboardFragment {
    private LuxRampPage page;

    @Override
    public int getPreferenceScreenResId() {
        return R.xml.luxramp;
    }

    @Override
    public void initPrefs() {
        hideAll(getPreferenceScreen());
        page = new LuxRampPage(requireContext());
        LayoutPreference host = new LayoutPreference(requireContext(), page.view());
        // a keyed row the feature owns, or the registry filter would hide it
        host.setKey("prefs_key_system_luxramp_page");
        getPreferenceScreen().addPreference(host);
    }

    private static void hideAll(PreferenceGroup group) {
        for (int i = 0; i < group.getPreferenceCount(); i++) {
            Preference p = group.getPreference(i);
            p.setVisible(false);
            if (p instanceof PreferenceGroup) {
                hideAll((PreferenceGroup) p);
            }
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        if (page != null) {
            page.start();
        }
    }

    @Override
    public void onPause() {
        super.onPause();
        if (page != null) {
            page.stop();
        }
    }
}
