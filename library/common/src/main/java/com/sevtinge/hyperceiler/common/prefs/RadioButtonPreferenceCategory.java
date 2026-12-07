package com.sevtinge.hyperceiler.common.prefs;

import android.content.Context;
import android.util.AttributeSet;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.preference.Preference;
import androidx.preference.PreferenceCategory;
import androidx.preference.PreferenceGroup;

import com.sevtinge.hyperceiler.common.R;
import com.sevtinge.hyperceiler.common.ui.HtPreferenceAdapter;

/** A heading-less group in which only one {@link RadioButtonPreference} is checked at a time. */
public class RadioButtonPreferenceCategory extends PreferenceCategory implements HtPreferenceAdapter.HtInlineGroup {
    public RadioButtonPreferenceCategory(@NonNull Context context) {
        this(context, null);
    }

    public RadioButtonPreferenceCategory(@NonNull Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        setLayoutResource(R.layout.ht_preference_category_inline);
    }

    /** Called by a radio row that just became checked. */
    void onChecked(RadioButtonPreference checked) {
        uncheckOthers(this, checked);
    }

    private static void uncheckOthers(PreferenceGroup group, RadioButtonPreference keep) {
        for (int i = 0; i < group.getPreferenceCount(); i++) {
            Preference p = group.getPreference(i);
            if (p instanceof RadioButtonPreference && p != keep) {
                ((RadioButtonPreference) p).setChecked(false);
            } else if (p instanceof PreferenceGroup) {
                uncheckOthers((PreferenceGroup) p, keep);
            }
        }
    }

    @Nullable
    public Preference getCheckedPreference() {
        return findChecked(this);
    }

    private static Preference findChecked(PreferenceGroup group) {
        for (int i = 0; i < group.getPreferenceCount(); i++) {
            Preference p = group.getPreference(i);
            if (p instanceof RadioButtonPreference && ((RadioButtonPreference) p).isChecked()) return p;
            if (p instanceof PreferenceGroup) {
                Preference inner = findChecked((PreferenceGroup) p);
                if (inner != null) return inner;
            }
        }
        return null;
    }

    public void setCheckedPreference(@Nullable Preference preference) {
        if (preference instanceof RadioButtonPreference) ((RadioButtonPreference) preference).setChecked(true);
        else uncheckOthers(this, null);
    }

    public int getCheckedPosition() {
        Preference checked = getCheckedPreference();
        for (int i = 0; i < getPreferenceCount(); i++) {
            if (getPreference(i) == checked) return i;
        }
        return -1;
    }

    public void setCheckedPosition(int position) {
        setCheckedPreference(getPreference(position));
    }
}
