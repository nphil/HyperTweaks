package com.sevtinge.hyperceiler.sub;

import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.provider.ContactsContract;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.EditText;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.preference.Preference;
import androidx.preference.PreferenceCategory;

import com.sevtinge.hyperceiler.common.utils.PrefsBridge;
import com.sevtinge.hyperceiler.core.R;
import com.sevtinge.hyperceiler.dashboard.SettingsPreferenceFragment;
import com.sevtinge.hyperceiler.dashboard.SubSettings;
import com.sevtinge.hyperceiler.features.notiflight.LightRules;
import com.sevtinge.hyperceiler.features.notiflight.Presets;
import com.sevtinge.hyperceiler.utils.SettingLauncherHelper;

import java.util.ArrayList;
import java.util.List;

import androidx.appcompat.app.AlertDialog;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

/** One app's light rules: its own effect, and effects for single contacts and for group chats in it. */
public class LightAppRules extends SettingsPreferenceFragment {
    private static final String P = "prefs_key_nlapp_";

    private String pkg;
    private Preference appRow;
    private PreferenceCategory contacts;
    private PreferenceCategory groups;
    private final List<Preference> dynamic = new ArrayList<>();

    private final ActivityResultLauncher<Void> contactPicker =
        registerForActivityResult(new ActivityResultContracts.PickContact(), uri -> {
            String name = uri == null ? null : displayName(uri);
            if (name != null && !name.trim().isEmpty()) {
                addRule(LightRules.contact(pkg, name), name);
            }
        });

    @Override
    public int getPreferenceScreenResId() {
        return R.xml.light_app_rules;
    }

    @Override
    public void initPrefs() {
        Bundle args = getArguments();
        pkg = args == null ? null : args.getString("key");
        if (pkg == null) {
            finish();
            return;
        }
        appRow = findPreference(P + "effect");
        contacts = findPreference(P + "contacts");
        groups = findPreference(P + "groups");
        appRow.setOnPreferenceClickListener(p -> {
            open(LightRules.app(pkg), LightEffectStore.appLabel(requireContext().getPackageManager(), pkg));
            return true;
        });
        findPreference(P + "add_contact").setOnPreferenceClickListener(p -> {
            addContact();
            return true;
        });
        findPreference(P + "add_group").setOnPreferenceClickListener(p -> {
            askName(R.string.nl_app_add_group_title, name -> addRule(LightRules.group(pkg, name), name));
            return true;
        });
        findPreference(P + "remove").setOnPreferenceClickListener(p -> {
            PrefsBridge.putString(LightEffectStore.RULES, LightEffectStore.rules().withoutApp(pkg).serialize());
            finish();
            return true;
        });
        refresh();
    }

    @Override
    public void onResume() {
        super.onResume();
        if (pkg != null) {
            refresh();
        }
    }

    private void refresh() {
        LightRules rules = LightEffectStore.rules();
        appRow.setSummary(LightEffectStore.describe(requireContext(), rules.get(LightRules.app(pkg))));
        for (Preference old : dynamic) {
            old.getParent().removePreference(old);
        }
        dynamic.clear();
        for (String name : rules.names("C", pkg)) {
            addRow(contacts, LightRules.contact(pkg, name), name, rules);
        }
        for (String name : rules.names("G", pkg)) {
            addRow(groups, LightRules.group(pkg, name), name, rules);
        }
    }

    private void addRow(PreferenceCategory category, String target, String name, LightRules rules) {
        Preference row = new Preference(requireContext());
        row.setPersistent(false);
        row.setTitle(name);
        row.setSummary(LightEffectStore.describe(requireContext(), rules.get(target)));
        row.setOnPreferenceClickListener(p -> {
            askRowAction(target, name);
            return true;
        });
        category.addPreference(row);
        dynamic.add(row);
    }

    /** Tapping a saved contact or group: edit its effect, or remove it. */
    private void askRowAction(String target, String name) {
        new MaterialAlertDialogBuilder(requireContext())
            .setTitle(name)
            .setItems(new CharSequence[]{getString(R.string.nl_app_edit), getString(R.string.nl_app_remove_one)}, (dialog, which) -> {
                if (which == 0) {
                    open(target, name);
                } else {
                    PrefsBridge.putString(LightEffectStore.RULES, LightEffectStore.rules().without(target).serialize());
                    refresh();
                }
            })
            .show();
    }

    private void addContact() {
        new MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.nl_app_add_contact_title)
            .setItems(new CharSequence[]{getString(R.string.nl_app_type_name), getString(R.string.nl_app_pick_contact)}, (dialog, which) -> {
                if (which == 0) {
                    askName(R.string.nl_app_add_contact_title, name -> addRule(LightRules.contact(pkg, name), name));
                } else {
                    contactPicker.launch(null);
                }
            })
            .show();
    }

    /** A new contact or group starts with a slow breathe so it is clear that it works; the editor opens to change it. */
    private void addRule(String target, String name) {
        LightEffectStore.save(target, Presets.builtIn("slow_breathe"));
        refresh();
        open(target, name);
    }

    private void open(String target, String title) {
        Bundle args = new Bundle();
        args.putString("key", target);
        SettingLauncherHelper.onStartSettingsForArguments(requireContext(), SubSettings.class,
            LightEffectEditor.class.getName(), args, title);
    }

    private interface NameHandler {
        void onName(String name);
    }

    private void askName(int titleRes, NameHandler handler) {
        View view = LayoutInflater.from(requireContext()).inflate(R.layout.edit_dialog, null);
        EditText input = view.findViewById(R.id.title);
        new MaterialAlertDialogBuilder(requireContext())
            .setTitle(titleRes)
            .setView(view)
            .setPositiveButton(android.R.string.ok, (dialog, which) -> {
                String name = input.getText().toString().trim();
                if (!name.isEmpty()) {
                    handler.onName(name);
                }
                dialog.dismiss();
            })
            .setNegativeButton(android.R.string.cancel, (dialog, which) -> dialog.dismiss())
            .show();
    }

    private String displayName(Uri uri) {
        try (Cursor c = requireContext().getContentResolver().query(uri,
            new String[]{ContactsContract.Contacts.DISPLAY_NAME}, null, null, null)) {
            return c != null && c.moveToFirst() ? c.getString(0) : null;
        } catch (RuntimeException e) {
            return null;
        }
    }
}
