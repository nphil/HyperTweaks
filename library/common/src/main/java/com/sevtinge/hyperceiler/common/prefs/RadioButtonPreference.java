package com.sevtinge.hyperceiler.common.prefs;

import android.content.Context;
import android.util.AttributeSet;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.preference.CheckBoxPreference;
import androidx.preference.PreferenceGroup;

import com.sevtinge.hyperceiler.common.R;

/** One choice of a group (see {@link RadioButtonPreferenceCategory}). */
public class RadioButtonPreference extends CheckBoxPreference {
    public RadioButtonPreference(@NonNull Context context) {
        this(context, null);
    }

    public RadioButtonPreference(@NonNull Context context, @Nullable AttributeSet attrs) {
        this(context, attrs, androidx.preference.R.attr.checkBoxPreferenceStyle);
    }

    public RadioButtonPreference(@NonNull Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        setWidgetLayoutResource(R.layout.ht_widget_radio);
    }

    /** A radio row can only be switched on by tapping it. */
    @Override
    protected void onClick() {
        if (!isChecked()) super.onClick();
    }

    @Override
    public void setChecked(boolean checked) {
        super.setChecked(checked);
        if (!checked) return;
        PreferenceGroup parent = getParent();
        while (parent != null && !(parent instanceof RadioButtonPreferenceCategory)) parent = parent.getParent();
        if (parent != null) ((RadioButtonPreferenceCategory) parent).onChecked(this);
    }
}
