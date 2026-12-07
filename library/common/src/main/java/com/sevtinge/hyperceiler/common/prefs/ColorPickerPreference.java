package com.sevtinge.hyperceiler.common.prefs;

import android.content.Context;
import android.content.res.TypedArray;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.preference.DialogPreference;
import androidx.preference.PreferenceViewHolder;

import com.google.android.material.color.MaterialColors;
import com.sevtinge.hyperceiler.common.R;

/** ARGB colour setting: a swatch at the end of the row, tapping opens the colour dialog. Stores one int. */
public class ColorPickerPreference extends DialogPreference {
    private int mColor = -1;

    public ColorPickerPreference(@NonNull Context context) {
        this(context, null);
    }

    public ColorPickerPreference(@NonNull Context context, @Nullable AttributeSet attrs) {
        this(context, attrs, androidx.preference.R.attr.dialogPreferenceStyle);
    }

    public ColorPickerPreference(@NonNull Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        setWidgetLayoutResource(R.layout.ht_widget_color);
        setDialogLayoutResource(R.layout.ht_dialog_color);
    }

    @Override
    public void onBindViewHolder(@NonNull PreferenceViewHolder holder) {
        super.onBindViewHolder(holder);
        View swatch = holder.findViewById(R.id.ht_color_swatch);
        if (swatch == null) return;
        Context c = swatch.getContext();
        GradientDrawable shape = new GradientDrawable();
        shape.setShape(GradientDrawable.OVAL);
        shape.setColor(mColor);
        shape.setStroke(Math.round(1.5f * c.getResources().getDisplayMetrics().density),
            MaterialColors.getColor(c, com.google.android.material.R.attr.colorOutline, Color.GRAY));
        swatch.setBackground(shape);
    }

    public void setColor(int color) {
        mColor = color;
        persistInt(color);
        notifyChanged();
    }

    public int getColor() {
        return mColor;
    }

    @Nullable
    @Override
    protected Object onGetDefaultValue(@NonNull TypedArray a, int index) {
        return a.getInt(index, -1);
    }

    @Override
    protected void onSetInitialValue(@Nullable Object defaultValue) {
        int fallback = defaultValue instanceof Integer ? (Integer) defaultValue : -1;
        mColor = getPersistedInt(fallback);
    }
}
