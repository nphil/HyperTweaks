package com.sevtinge.hyperceiler.hooker.framework;

import static com.sevtinge.hyperceiler.sub.SubPickerActivity.CALLBACK_MODE;

import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.preference.Preference;
import androidx.preference.PreferenceGroup;

import com.sevtinge.hyperceiler.core.R;
import com.sevtinge.hyperceiler.dashboard.DashboardFragment;
import com.sevtinge.hyperceiler.dashboard.SubSettings;
import com.sevtinge.hyperceiler.features.notiflight.LedEffect;
import com.sevtinge.hyperceiler.features.notiflight.LightRules;
import com.sevtinge.hyperceiler.features.notiflight.Presets;
import com.sevtinge.hyperceiler.sub.LightAppRules;
import com.sevtinge.hyperceiler.sub.LightEffectEditor;
import com.sevtinge.hyperceiler.sub.LightEffectStore;
import com.sevtinge.hyperceiler.sub.SubPickerActivity;
import com.sevtinge.hyperceiler.utils.SettingLauncherHelper;

import java.util.ArrayList;
import java.util.List;

/** The Notification light page: the settings, the effect rows (each opens the effect editor) and the per-app rules. */
public class NotificationLightSettings extends DashboardFragment {
    private static final String PREFIX = "prefs_key_system_notification_light_";

    private final List<Preference> appRows = new ArrayList<>();
    private PreferenceGroup appGroup;
    private Preference defaultRow;
    private Preference chargingRow;
    private Preference fullRow;
    private Preference lowRow;

    private final ActivityResultLauncher<Intent> appPicker =
        registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
            if (result.getResultCode() == 1 && result.getData() != null) {
                String pkg = result.getData().getStringExtra("appPackageName");
                if (pkg != null && !pkg.isEmpty()) {
                    // an app starts with a slow breathe so it is clear the rule works; its page opens to change it
                    if (LightEffectStore.rules().get(LightRules.app(pkg)) == null) {
                        LightEffectStore.save(LightRules.app(pkg), Presets.builtIn("slow_breathe"));
                    }
                    openApp(pkg);
                }
            }
        });

    @Override
    public int getPreferenceScreenResId() {
        return R.xml.notification_light;
    }

    @Override
    public void initPrefs() {
        defaultRow = effectRow("open_default", LightRules.DEFAULT, R.string.nl_fx_default_title);
        chargingRow = effectRow("open_charging", LightEffectStore.CHARGING, R.string.nl_fx_charging_title);
        fullRow = effectRow("open_full", LightEffectStore.FULL, R.string.nl_fx_full_title);
        lowRow = effectRow("open_low", LightEffectStore.LOW, R.string.nl_fx_low_title);

        Preference add = findPreference(PREFIX + "add_app");
        if (add != null) {
            appGroup = add.getParent();
            add.setOnPreferenceClickListener(p -> {
                Intent intent = new Intent(requireActivity(), SubPickerActivity.class);
                intent.putExtra("mode", CALLBACK_MODE);
                intent.putExtra("key", "system_notification_light_apps");
                appPicker.launch(intent);
                return true;
            });
        }
        Preference test = findPreference(PREFIX + "test");
        if (test != null) {
            test.setOnPreferenceClickListener(p -> {
                LightEffectStore.preview(Presets.builtIn("rainbow"));
                Toast.makeText(requireContext(), R.string.nl_test_sent, Toast.LENGTH_SHORT).show();
                return true;
            });
        }
        refresh();
    }

    @Override
    public void onResume() {
        super.onResume();
        if (appGroup != null) {
            refresh();
        }
    }

    private Preference effectRow(String key, String target, int titleRes) {
        Preference row = findPreference(PREFIX + key);
        if (row != null) {
            row.setOnPreferenceClickListener(p -> {
                Bundle args = new Bundle();
                args.putString("key", target);
                SettingLauncherHelper.onStartSettingsForArguments(requireContext(), SubSettings.class,
                    LightEffectEditor.class.getName(), args, getString(titleRes));
                return true;
            });
        }
        return row;
    }

    private void refresh() {
        LightRules rules = LightEffectStore.rules();
        if (defaultRow != null) {
            defaultRow.setSummary(LightEffectStore.describe(requireContext(), rules.get(LightRules.DEFAULT) == null
                ? LedEffect.APP : rules.get(LightRules.DEFAULT)));
        }
        if (chargingRow != null) {
            chargingRow.setSummary(LightEffectStore.describe(requireContext(), LightEffectStore.load(LightEffectStore.CHARGING)));
        }
        if (fullRow != null) {
            fullRow.setSummary(LightEffectStore.describe(requireContext(), LightEffectStore.load(LightEffectStore.FULL)));
        }
        if (lowRow != null) {
            lowRow.setSummary(LightEffectStore.describe(requireContext(), LightEffectStore.load(LightEffectStore.LOW)));
        }
        if (appGroup == null) {
            return;
        }
        for (Preference old : appRows) {
            appGroup.removePreference(old);
        }
        appRows.clear();
        PackageManager pm = requireContext().getPackageManager();
        for (String pkg : rules.packages()) {
            Preference row = new Preference(requireContext());
            row.setPersistent(false);
            row.setTitle(LightEffectStore.appLabel(pm, pkg));
            row.setIcon(icon(pm, pkg));
            int contacts = rules.names("C", pkg).size();
            int groups = rules.names("G", pkg).size();
            row.setSummary(getString(R.string.nl_app_row_summary,
                LightEffectStore.describe(requireContext(), rules.get(LightRules.app(pkg))), contacts, groups));
            row.setOnPreferenceClickListener(p -> {
                openApp(pkg);
                return true;
            });
            appGroup.addPreference(row);
            appRows.add(row);
        }
    }

    private void openApp(String pkg) {
        Bundle args = new Bundle();
        args.putString("key", pkg);
        SettingLauncherHelper.onStartSettingsForArguments(requireContext(), SubSettings.class,
            LightAppRules.class.getName(), args, LightEffectStore.appLabel(requireContext().getPackageManager(), pkg));
    }

    private static Drawable icon(PackageManager pm, String pkg) {
        try {
            return pm.getApplicationIcon(pkg);
        } catch (PackageManager.NameNotFoundException e) {
            return null;
        }
    }
}
