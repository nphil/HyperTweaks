package com.sevtinge.hyperceiler.hooker.framework;

import static com.sevtinge.hyperceiler.sub.SubPickerActivity.CALLBACK_MODE;

import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.drawable.Drawable;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.preference.Preference;
import androidx.preference.PreferenceGroup;

import com.sevtinge.hyperceiler.common.utils.PrefsBridge;
import com.sevtinge.hyperceiler.core.R;
import com.sevtinge.hyperceiler.dashboard.DashboardFragment;
import com.sevtinge.hyperceiler.features.notiflight.AppColors;
import com.sevtinge.hyperceiler.sub.SubPickerActivity;

import java.util.ArrayList;
import java.util.List;

import fan.appcompat.app.AlertDialog;

/** The Notification light page: the settings rows, the per-app colours and the rainbow test. */
public class NotificationLightSettings extends DashboardFragment {
    private static final String APPS = "system_notification_light_apps";
    private static final String TEST = "system_notification_light_test";
    private static final String PREFIX = "prefs_key_";
    private static final int[] COLORS = {
        0xFF0000, 0xFF5000, 0xFFD000, 0x00FF00, 0x00FFFF, 0x0000FF, 0x8000FF, 0xFF2090, 0xFFFFFF};

    private final List<Preference> appRows = new ArrayList<>();
    private PreferenceGroup colorGroup;

    private final ActivityResultLauncher<Intent> appPicker =
        registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
            if (result.getResultCode() == 1 && result.getData() != null) {
                String pkg = result.getData().getStringExtra("appPackageName");
                if (pkg != null && !pkg.isEmpty()) {
                    chooseColor(pkg);
                }
            }
        });

    @Override
    public int getPreferenceScreenResId() {
        return R.xml.notification_light;
    }

    @Override
    public void initPrefs() {
        Preference add = findPreference(PREFIX + APPS);
        if (add != null) {
            colorGroup = add.getParent();
            add.setOnPreferenceClickListener(p -> {
                Intent intent = new Intent(requireActivity(), SubPickerActivity.class);
                intent.putExtra("mode", CALLBACK_MODE);
                intent.putExtra("key", APPS);
                appPicker.launch(intent);
                return true;
            });
        }
        Preference test = findPreference(PREFIX + TEST);
        if (test != null) {
            test.setOnPreferenceClickListener(p -> {
                PrefsBridge.putLong(TEST, System.currentTimeMillis());
                Toast.makeText(requireContext(), R.string.nl_test_sent, Toast.LENGTH_SHORT).show();
                return true;
            });
        }
        refreshAppRows();
    }

    private AppColors apps() {
        return AppColors.parse(PrefsBridge.getString(APPS, ""));
    }

    private void refreshAppRows() {
        if (colorGroup == null) {
            return;
        }
        for (Preference old : appRows) {
            colorGroup.removePreference(old);
        }
        appRows.clear();
        PackageManager pm = requireContext().getPackageManager();
        AppColors apps = apps();
        for (String pkg : apps.packages()) {
            Preference row = new Preference(requireContext());
            row.setPersistent(false);
            row.setTitle(label(pm, pkg));
            row.setIcon(icon(pm, pkg));
            row.setSummary(describe(apps.get(pkg)));
            row.setOnPreferenceClickListener(p -> {
                chooseColor(pkg);
                return true;
            });
            colorGroup.addPreference(row);
            appRows.add(row);
        }
    }

    private String describe(int value) {
        if (value == AppColors.NO_LIGHT) {
            return getString(R.string.nl_summary_no_light);
        }
        String[] names = getResources().getStringArray(R.array.nl_color_names);
        for (int i = 0; i < COLORS.length; i++) {
            if (COLORS[i] == value) {
                return names[i];
            }
        }
        return getString(R.string.nl_color_custom);
    }

    private void chooseColor(String pkg) {
        PackageManager pm = requireContext().getPackageManager();
        String[] colorNames = getResources().getStringArray(R.array.nl_color_names);
        String[] items = new String[colorNames.length + 2];
        items[0] = getString(R.string.nl_own_color);
        items[1] = getString(R.string.nl_no_light);
        System.arraycopy(colorNames, 0, items, 2, colorNames.length);
        new AlertDialog.Builder(requireContext())
            .setTitle(getString(R.string.nl_pick_title, label(pm, pkg)))
            .setItems(items, (dialog, which) -> {
                AppColors apps = apps();
                if (which == 0) {
                    apps = apps.without(pkg);
                } else if (which == 1) {
                    apps = apps.with(pkg, AppColors.NO_LIGHT);
                } else {
                    apps = apps.with(pkg, COLORS[which - 2]);
                }
                PrefsBridge.putString(APPS, apps.serialize());
                refreshAppRows();
            })
            .show();
    }

    private static String label(PackageManager pm, String pkg) {
        try {
            return pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString();
        } catch (PackageManager.NameNotFoundException e) {
            return pkg;
        }
    }

    private static Drawable icon(PackageManager pm, String pkg) {
        try {
            return pm.getApplicationIcon(pkg);
        } catch (PackageManager.NameNotFoundException e) {
            return null;
        }
    }
}
