package com.sevtinge.hyperceiler.sub;

import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.EditText;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.preference.Preference;
import androidx.preference.PreferenceCategory;
import androidx.preference.SwitchPreference;

import com.sevtinge.hyperceiler.common.utils.PrefsBridge;
import com.sevtinge.hyperceiler.core.R;
import com.sevtinge.hyperceiler.dashboard.SettingsPreferenceFragment;
import com.sevtinge.hyperceiler.features.notiflight.Curve;
import com.sevtinge.hyperceiler.features.notiflight.LedEffect;
import com.sevtinge.hyperceiler.features.notiflight.Presets;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.TreeMap;

import androidx.appcompat.app.AlertDialog;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.sevtinge.hyperceiler.common.prefs.ColorPickerPreference;
import com.sevtinge.hyperceiler.common.prefs.DropDownPreference;
import com.sevtinge.hyperceiler.common.prefs.SeekBarPreferenceCompat;

/**
 * The effect editor: one effect (for all notifications, an app, a contact, a group chat or a battery
 * state) with its type, colours, speed, brightness, easing and repeats, a live preview on the real
 * LED, and presets. Every change is saved at once.
 */
public class LightEffectEditor extends SettingsPreferenceFragment implements Preference.OnPreferenceChangeListener {
    private static final String P = "prefs_key_nlfx_";
    private static final int[] SLOT_DEFAULTS = {LedEffect.DEFAULT_COLOR, 0xFF4000, 0x00FF80, 0xFF00FF};
    private static final long PREVIEW_DELAY_MS = 150;

    private final Handler main = new Handler(Looper.getMainLooper());
    private String target;
    private LedEffect fx = LedEffect.APP;
    private final int[] cols = SLOT_DEFAULTS.clone();
    private int count = 2;
    private boolean loading;
    private boolean previewed;

    private DropDownPreference preset;
    private DropDownPreference type;
    private DropDownPreference source;
    private DropDownPreference curve;
    private SeekBarPreferenceCompat colorCount;
    private SeekBarPreferenceCompat brightness;
    private SeekBarPreferenceCompat period;
    private SeekBarPreferenceCompat on;
    private SeekBarPreferenceCompat off;
    private SeekBarPreferenceCompat strobe;
    private SeekBarPreferenceCompat repeat;
    private final ColorPickerPreference[] colors = new ColorPickerPreference[4];
    private SwitchPreference live;
    private Preference previewButton;
    private Preference save;
    private Preference delete;
    private Preference reset;
    private PreferenceCategory look;
    private PreferenceCategory timing;

    private final Runnable livePreview = () -> {
        if (live != null && live.isChecked() && isLit(fx)) {
            sendPreview();
        }
    };

    @Override
    public int getPreferenceScreenResId() {
        return R.xml.light_effect_editor;
    }

    @Override
    public void initPrefs() {
        Bundle args = getArguments();
        target = args == null ? null : args.getString("key");
        if (target == null) {
            finish();
            return;
        }
        preset = findPreference(P + "preset");
        type = findPreference(P + "type");
        source = findPreference(P + "source");
        curve = findPreference(P + "curve");
        colorCount = findPreference(P + "color_count");
        brightness = findPreference(P + "brightness");
        period = findPreference(P + "period");
        on = findPreference(P + "on");
        off = findPreference(P + "off");
        strobe = findPreference(P + "strobe");
        repeat = findPreference(P + "repeat");
        for (int i = 0; i < 4; i++) {
            colors[i] = findPreference(P + "color" + (i + 1));
        }
        live = findPreference(P + "live");
        previewButton = findPreference(P + "preview");
        save = findPreference(P + "save");
        delete = findPreference(P + "delete");
        reset = findPreference(P + "reset");
        look = findPreference(P + "look");
        timing = findPreference(P + "timing");

        LedEffect stored = LightEffectStore.load(target);
        useEffect(stored == null ? LedEffect.APP : stored);
        fillTypeAndSource();
        fillPresets();

        for (Preference p : new Preference[]{preset, type, source, curve, colorCount, brightness, period, on, off, strobe, repeat}) {
            p.setOnPreferenceChangeListener(this);
        }
        for (ColorPickerPreference c : colors) {
            c.setOnPreferenceChangeListener(this);
        }
        live.setOnPreferenceChangeListener(this);
        previewButton.setOnPreferenceClickListener(p -> {
            if (!PrefsBridge.getBoolean("system_notification_light", false)) {
                Toast.makeText(requireContext(), R.string.nl_ed_preview_off, Toast.LENGTH_LONG).show();
            } else {
                sendPreview();
            }
            return true;
        });
        save.setOnPreferenceClickListener(p -> {
            askName();
            return true;
        });
        delete.setOnPreferenceClickListener(p -> {
            askDelete();
            return true;
        });
        reset.setOnPreferenceClickListener(p -> {
            LightEffectStore.clear(target);
            LedEffect again = LightEffectStore.load(target);
            useEffect(again == null ? LedEffect.APP : again);
            refresh();
            schedulePreview();
            return true;
        });
        refresh();
    }

    @Override
    public void onPause() {
        super.onPause();
        main.removeCallbacks(livePreview);
        if (previewed) {
            previewed = false;
            LightEffectStore.stopPreview();
        }
    }

    // ---- state -----------------------------------------------------------------------------

    private static boolean isLit(LedEffect e) {
        return e.type != LedEffect.Type.NONE && e.type != LedEffect.Type.APP;
    }

    private void useEffect(LedEffect e) {
        fx = e;
        count = Math.max(e.type == LedEffect.Type.CROSSFADE ? 2 : 1, e.colorCount());
        for (int i = 0; i < 4; i++) {
            cols[i] = i < e.colorCount() ? e.color(i) : SLOT_DEFAULTS[i];
        }
    }

    private LedEffect.Builder edit() {
        return fx.edit().colors(Arrays.copyOf(cols, count));
    }

    private void changed(LedEffect.Builder b) {
        fx = b.build();
        LightEffectStore.save(target, fx);
        refresh();
        schedulePreview();
    }

    private void schedulePreview() {
        main.removeCallbacks(livePreview);
        if (live != null && live.isChecked()) {
            main.postDelayed(livePreview, PREVIEW_DELAY_MS);
        }
    }

    private void sendPreview() {
        previewed = true;
        LightEffectStore.preview(fx);
    }

    // ---- widgets ---------------------------------------------------------------------------

    private void fillTypeAndSource() {
        String[] names = getResources().getStringArray(R.array.nl_type_names);
        boolean battery = LightEffectStore.isBattery(target);
        List<CharSequence> entries = new ArrayList<>();
        List<CharSequence> values = new ArrayList<>();
        // the order of the list: as the app asks, no light, then the effects
        LedEffect.Type[] order = {LedEffect.Type.APP, LedEffect.Type.NONE, LedEffect.Type.SOLID, LedEffect.Type.BLINK,
            LedEffect.Type.BREATHE, LedEffect.Type.FADE_IN, LedEffect.Type.FADE_OUT, LedEffect.Type.CROSSFADE,
            LedEffect.Type.RAINBOW, LedEffect.Type.STROBE};
        for (LedEffect.Type t : order) {
            if (battery && (t == LedEffect.Type.APP || t == LedEffect.Type.NONE)) {
                continue;
            }
            entries.add(names[t.ordinal()]);
            values.add(t.name().toLowerCase(Locale.ROOT));
        }
        type.setEntries(entries.toArray(new CharSequence[0]));
        type.setEntryValues(values.toArray(new CharSequence[0]));

        source.setEntries(new CharSequence[]{
            getString(battery ? R.string.nl_source_standard : R.string.nl_source_own),
            getString(R.string.nl_source_fixed),
            getString(R.string.nl_source_palette)});
        source.setEntryValues(new CharSequence[]{"own", "fixed", "palette"});
    }

    private TreeMap<String, LedEffect> savedPresets() {
        return Presets.parseSaved(PrefsBridge.getString(LightEffectStore.PRESETS, ""));
    }

    private void fillPresets() {
        String[] names = getResources().getStringArray(R.array.nl_preset_names);
        List<CharSequence> entries = new ArrayList<>();
        List<CharSequence> values = new ArrayList<>();
        entries.add(getString(R.string.nl_ed_preset_choose));
        values.add("");
        for (int i = 0; i < Presets.BUILT_IN.length; i++) {
            entries.add(names[i]);
            values.add("b:" + Presets.BUILT_IN[i]);
        }
        for (String name : savedPresets().keySet()) {
            entries.add(getString(R.string.nl_ed_preset_saved, name));
            values.add("s:" + name);
        }
        preset.setEntries(entries.toArray(new CharSequence[0]));
        preset.setEntryValues(values.toArray(new CharSequence[0]));
        preset.setValue("");
        delete.setVisible(!savedPresets().isEmpty());
    }

    /** Puts the current effect into the widgets and shows only the controls that matter for its type. */
    private void refresh() {
        loading = true;
        LedEffect.Type t = fx.type;
        type.setValue(t.name().toLowerCase(Locale.ROOT));
        source.setValue(fx.source.name().toLowerCase(Locale.ROOT));
        curve.setValue(fx.curve.id());
        colorCount.setCurrentValue(Math.max(2, count));
        for (int i = 0; i < 4; i++) {
            colors[i].setColor(0xFF000000 | cols[i]);
        }
        brightness.setCurrentValue(Math.max(1, Math.round(fx.brightness * 100f / 255f)));
        period.setCurrentValue(fx.periodMs);
        on.setCurrentValue(fx.onMs);
        off.setCurrentValue(fx.offMs);
        strobe.setCurrentValue(fx.strobeCount);
        repeat.setCurrentValue(fx.repeat);

        boolean lit = isLit(fx);
        boolean rainbow = t == LedEffect.Type.RAINBOW;
        boolean cross = t == LedEffect.Type.CROSSFADE;
        boolean fixed = lit && !rainbow && fx.source == LedEffect.Source.FIXED;
        look.setVisible(lit);
        timing.setVisible(lit);
        source.setVisible(lit && !rainbow);
        colorCount.setVisible(fixed && cross);
        for (int i = 0; i < 4; i++) {
            colors[i].setVisible(fixed && i < (cross ? count : 1));
        }
        brightness.setVisible(lit);
        period.setVisible(lit && t != LedEffect.Type.SOLID && t != LedEffect.Type.BLINK);
        on.setVisible(t == LedEffect.Type.BLINK);
        off.setVisible(t == LedEffect.Type.BLINK);
        strobe.setVisible(t == LedEffect.Type.STROBE);
        curve.setVisible(t == LedEffect.Type.BLINK || t == LedEffect.Type.BREATHE || t == LedEffect.Type.FADE_IN
            || t == LedEffect.Type.FADE_OUT || t == LedEffect.Type.CROSSFADE);
        repeat.setVisible(lit && t != LedEffect.Type.SOLID);
        previewButton.setVisible(lit);
        save.setVisible(lit);
        delete.setVisible(!savedPresets().isEmpty());
        loading = false;
    }

    @Override
    public boolean onPreferenceChange(@NonNull Preference preference, Object value) {
        if (loading) {
            return true;
        }
        if (preference == live) {
            if (!(Boolean) value) {
                main.removeCallbacks(livePreview);
                if (previewed) {
                    previewed = false;
                    LightEffectStore.stopPreview();
                }
            } else {
                main.postDelayed(livePreview, PREVIEW_DELAY_MS);
            }
            return true;
        }
        if (preference == preset) {
            applyPreset((String) value);
            return false;
        }
        LedEffect.Builder b = edit();
        if (preference == type) {
            LedEffect.Type t = LedEffect.Type.parse((String) value, fx.type);
            if (t == LedEffect.Type.CROSSFADE && count < 2) {
                count = 2;
                b.colors(Arrays.copyOf(cols, count));
            }
            b.type(t);
        } else if (preference == source) {
            b.source(LedEffect.Source.parse((String) value, fx.source));
        } else if (preference == curve) {
            b.curve(Curve.parse((String) value, fx.curve));
        } else if (preference == colorCount) {
            count = (Integer) value;
            b.colors(Arrays.copyOf(cols, count));
        } else if (preference == brightness) {
            b.brightness(Math.round((Integer) value * 255f / 100f));
        } else if (preference == period) {
            b.period((Integer) value);
        } else if (preference == on) {
            b.on((Integer) value);
        } else if (preference == off) {
            b.off((Integer) value);
        } else if (preference == strobe) {
            b.strobe((Integer) value);
        } else if (preference == repeat) {
            b.repeat((Integer) value);
        } else {
            for (int i = 0; i < 4; i++) {
                if (preference == colors[i]) {
                    cols[i] = ((Integer) value) & 0xFFFFFF;
                    b.colors(Arrays.copyOf(cols, count));
                }
            }
        }
        changed(b);
        return true;
    }

    private void applyPreset(String value) {
        LedEffect chosen = null;
        if (value != null && value.startsWith("b:")) {
            chosen = Presets.builtIn(value.substring(2));
        } else if (value != null && value.startsWith("s:")) {
            chosen = savedPresets().get(value.substring(2));
        }
        if (chosen == null) {
            return;
        }
        useEffect(chosen);
        fx = chosen;
        LightEffectStore.save(target, fx);
        refresh();
        loading = true;
        preset.setValue("");
        loading = false;
        schedulePreview();
    }

    // ---- presets ---------------------------------------------------------------------------

    private void askName() {
        View view = LayoutInflater.from(requireContext()).inflate(R.layout.edit_dialog, null);
        EditText input = view.findViewById(R.id.title);
        input.setHint(R.string.nl_ed_save_hint);
        new MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.nl_ed_save_title)
            .setView(view)
            .setPositiveButton(android.R.string.ok, (dialog, which) -> {
                String name = input.getText().toString().trim();
                if (!name.isEmpty()) {
                    TreeMap<String, LedEffect> saved = savedPresets();
                    saved.put(name, fx);
                    PrefsBridge.putString(LightEffectStore.PRESETS, Presets.serializeSaved(saved));
                    fillPresets();
                    Toast.makeText(requireContext(), getString(R.string.nl_ed_saved, name), Toast.LENGTH_SHORT).show();
                }
                dialog.dismiss();
            })
            .setNegativeButton(android.R.string.cancel, (dialog, which) -> dialog.dismiss())
            .show();
    }

    private void askDelete() {
        TreeMap<String, LedEffect> saved = savedPresets();
        String[] names = saved.keySet().toArray(new String[0]);
        if (names.length == 0) {
            return;
        }
        new MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.nl_ed_delete_title)
            .setItems(names, (dialog, which) -> {
                saved.remove(names[which]);
                PrefsBridge.putString(LightEffectStore.PRESETS, Presets.serializeSaved(saved));
                fillPresets();
            })
            .show();
    }
}
