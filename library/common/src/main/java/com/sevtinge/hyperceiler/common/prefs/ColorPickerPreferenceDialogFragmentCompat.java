package com.sevtinge.hyperceiler.common.prefs;

import android.graphics.Color;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.EditText;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.graphics.ColorUtils;
import androidx.preference.PreferenceDialogFragmentCompat;

import com.google.android.material.slider.Slider;
import com.sevtinge.hyperceiler.common.R;

import java.util.Locale;

/** Colour dialog: hue, saturation, lightness and opacity sliders plus a hex field kept in step. */
public class ColorPickerPreferenceDialogFragmentCompat extends PreferenceDialogFragmentCompat {
    private static final String STATE_COLOR = "ColorPickerDialogFragmentCompat.color";

    private int mColor;
    private boolean mUpdating;
    private View mPreview;
    private EditText mHex;
    private Slider mH, mS, mL, mA;

    @NonNull
    public static ColorPickerPreferenceDialogFragmentCompat newInstance(@NonNull String key) {
        ColorPickerPreferenceDialogFragmentCompat fragment = new ColorPickerPreferenceDialogFragmentCompat();
        Bundle b = new Bundle(1);
        b.putString(ARG_KEY, key);
        fragment.setArguments(b);
        return fragment;
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        mColor = savedInstanceState == null
            ? ((ColorPickerPreference) getPreference()).getColor()
            : savedInstanceState.getInt(STATE_COLOR);
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt(STATE_COLOR, mColor);
    }

    @Override
    protected void onBindDialogView(@NonNull View view) {
        super.onBindDialogView(view);
        mPreview = view.findViewById(R.id.ht_color_preview);
        mHex = view.findViewById(R.id.ht_color_hex);
        mH = view.findViewById(R.id.ht_color_h);
        mS = view.findViewById(R.id.ht_color_s);
        mL = view.findViewById(R.id.ht_color_l);
        mA = view.findViewById(R.id.ht_color_a);
        Slider.OnChangeListener fromSliders = (slider, value, fromUser) -> {
            if (!fromUser || mUpdating) return;
            float[] hsl = {mH.getValue(), mS.getValue() / 100f, mL.getValue() / 100f};
            mColor = ColorUtils.setAlphaComponent(ColorUtils.HSLToColor(hsl), Math.round(mA.getValue()));
            render(false);
        };
        for (Slider s : new Slider[]{mH, mS, mL, mA}) s.addOnChangeListener(fromSliders);
        mHex.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                if (mUpdating) return;
                try {
                    String text = s.toString().trim();
                    if (!text.startsWith("#")) text = "#" + text;
                    if (text.length() != 7 && text.length() != 9) return;
                    mColor = Color.parseColor(text);
                    render(true);
                } catch (IllegalArgumentException ignored) {
                }
            }
        });
        render(true);
    }

    private void render(boolean updateHex) {
        mUpdating = true;
        float[] hsl = new float[3];
        ColorUtils.colorToHSL(mColor, hsl);
        mH.setValue(clamp(hsl[0], 0, 360));
        mS.setValue(clamp(hsl[1] * 100f, 0, 100));
        mL.setValue(clamp(hsl[2] * 100f, 0, 100));
        mA.setValue(Color.alpha(mColor));
        mPreview.setBackgroundColor(mColor);
        if (updateHex) {
            String hex = String.format(Locale.ROOT, "#%08X", mColor);
            mHex.setText(hex);
            mHex.setSelection(hex.length());
        }
        mUpdating = false;
    }

    private static float clamp(float v, float lo, float hi) {
        return Math.round(Math.max(lo, Math.min(hi, v)));
    }

    @Override
    public void onDialogClosed(boolean positiveResult) {
        if (!positiveResult) return;
        ColorPickerPreference preference = (ColorPickerPreference) getPreference();
        if (preference.callChangeListener(mColor)) preference.setColor(mColor);
    }
}
