package com.sevtinge.hyperceiler.common.prefs;

import android.content.Context;
import android.content.res.TypedArray;
import android.util.AttributeSet;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.preference.ListPreference;
import androidx.preference.PreferenceViewHolder;

import com.sevtinge.hyperceiler.common.R;

/** Pick-one setting: the chosen entry shows at the end of the row, tapping opens a Material list dialog. */
public class DropDownPreference extends ListPreference {

    public DropDownPreference(@NonNull Context context) {
        this(context, null);
    }

    public DropDownPreference(@NonNull Context context, @Nullable AttributeSet attrs) {
        this(context, attrs, androidx.preference.R.attr.dialogPreferenceStyle);
    }

    public DropDownPreference(@NonNull Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        TypedArray a = context.obtainStyledAttributes(attrs, new int[]{android.R.attr.widgetLayout});
        if (!a.hasValue(0)) setWidgetLayoutResource(R.layout.ht_widget_value);
        a.recycle();
    }

    @Override
    public void onBindViewHolder(@NonNull PreferenceViewHolder holder) {
        super.onBindViewHolder(holder);
        TextView value = (TextView) holder.findViewById(R.id.ht_value);
        if (value != null) value.setText(getEntry());
    }

    public int getValueIndex() {
        return findIndexOfValue(getValue());
    }
}
