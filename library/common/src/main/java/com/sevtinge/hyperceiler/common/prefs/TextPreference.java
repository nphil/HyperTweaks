package com.sevtinge.hyperceiler.common.prefs;

import android.content.Context;
import android.util.AttributeSet;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.preference.Preference;
import androidx.preference.PreferenceViewHolder;

import com.sevtinge.hyperceiler.common.R;

/** A row with a short text at its end (a value, a status). */
public class TextPreference extends Preference {
    public interface TextProvider<T extends TextPreference> {
        CharSequence provideText(T preference);
    }

    private CharSequence mText;
    private TextProvider mProvider;

    public TextPreference(@NonNull Context context) {
        this(context, null);
    }

    public TextPreference(@NonNull Context context, @Nullable AttributeSet attrs) {
        this(context, attrs, androidx.preference.R.attr.preferenceStyle);
    }

    public TextPreference(@NonNull Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        setWidgetLayoutResource(R.layout.ht_widget_value);
    }

    @SuppressWarnings("unchecked")
    @Override
    public void onBindViewHolder(@NonNull PreferenceViewHolder holder) {
        super.onBindViewHolder(holder);
        TextView value = (TextView) holder.findViewById(R.id.ht_value);
        if (value == null) return;
        value.setText(mProvider != null ? mProvider.provideText(this) : mText);
    }

    public void setTextProvider(TextProvider<?> provider) {
        mProvider = provider;
        notifyChanged();
    }

    public TextProvider getTextProvider() {
        return mProvider;
    }

    public void setText(String text) {
        if (!java.util.Objects.equals(mText, text)) {
            mText = text;
            notifyChanged();
        }
    }

    public void setText(@StringRes int resId) {
        setText(getContext().getString(resId));
    }

    public CharSequence getText() {
        return mText;
    }
}
