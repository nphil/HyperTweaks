package com.sevtinge.hyperceiler.common.prefs;

import android.content.Context;
import android.util.AttributeSet;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.preference.PreferenceCategory;

import com.sevtinge.hyperceiler.common.R;
import com.sevtinge.hyperceiler.common.ui.HtPreferenceAdapter;

/** Sub-group inside a {@link RadioButtonPreferenceCategory}; its radio rows take part in the same choice. */
public class RadioSetPreferenceCategory extends PreferenceCategory implements HtPreferenceAdapter.HtInlineGroup {
    public RadioSetPreferenceCategory(@NonNull Context context) {
        this(context, null);
    }

    public RadioSetPreferenceCategory(@NonNull Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        setLayoutResource(R.layout.ht_preference_category_inline);
    }
}
