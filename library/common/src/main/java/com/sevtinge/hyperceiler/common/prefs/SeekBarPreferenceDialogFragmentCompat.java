package com.sevtinge.hyperceiler.common.prefs;

import android.os.Bundle;
import android.text.TextUtils;
import android.view.View;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.preference.PreferenceDialogFragmentCompat;

import com.sevtinge.hyperceiler.common.R;

/** Type-the-number dialog of {@link SeekBarPreferenceCompat}. */
public class SeekBarPreferenceDialogFragmentCompat extends PreferenceDialogFragmentCompat {
    private EditText mEditText;

    @NonNull
    public static SeekBarPreferenceDialogFragmentCompat newInstance(@NonNull String key) {
        SeekBarPreferenceDialogFragmentCompat fragment = new SeekBarPreferenceDialogFragmentCompat();
        Bundle b = new Bundle(1);
        b.putString(ARG_KEY, key);
        fragment.setArguments(b);
        return fragment;
    }

    private SeekBarPreferenceCompat pref() {
        return (SeekBarPreferenceCompat) getPreference();
    }

    @Override
    protected void onBindDialogView(@NonNull View view) {
        super.onBindDialogView(view);
        SeekBarPreferenceCompat pref = pref();
        TextView message = view.findViewById(android.R.id.message);
        mEditText = view.findViewById(android.R.id.edit);
        if (message != null) {
            message.setText(getString(R.string.ht_seekbar_range_hint, pref.formatForDisplay(pref.getMinValue()),
                pref.formatForDisplay(pref.getMaxValue()), pref.formatForDisplay(pref.getDefaultValue())));
        }
        int value = pref.getCurrentValue();
        if (pref.getNegativeShift() > 0) value -= pref.getNegativeShift();
        String text = pref.getDividerValue() > 1 ? trim((float) value / pref.getDividerValue()) : String.valueOf(value);
        mEditText.setText(text);
        mEditText.setSelection(text.length());
        mEditText.requestFocus();
    }

    private static String trim(float f) {
        return f == (long) f ? String.valueOf((long) f) : String.valueOf(f);
    }

    @Override
    protected boolean needInputMethod() {
        return true;
    }

    @Override
    public void onDialogClosed(boolean positiveResult) {
        if (!positiveResult || mEditText == null) return;
        SeekBarPreferenceCompat pref = pref();
        try {
            String text = mEditText.getText().toString().trim();
            int internal;
            if (TextUtils.isEmpty(text)) {
                internal = pref.getDefaultValue();
            } else if (pref.getDividerValue() > 1) {
                internal = Math.round(Float.parseFloat(text) * pref.getDividerValue());
            } else {
                internal = Integer.parseInt(text);
            }
            if (pref.getNegativeShift() > 0) internal += pref.getNegativeShift();
            int bounded = pref.getBoundedValue(internal);
            if (pref.callChangeListener(bounded)) {
                pref.setCurrentValue(bounded);
                pref.updateSeekBarProgress();
            }
        } catch (NumberFormatException e) {
            Toast.makeText(getContext(), R.string.ht_seekbar_invalid, Toast.LENGTH_SHORT).show();
        }
    }
}
