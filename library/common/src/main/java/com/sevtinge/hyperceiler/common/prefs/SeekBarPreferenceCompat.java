package com.sevtinge.hyperceiler.common.prefs;

import android.content.Context;
import android.content.res.TypedArray;
import android.os.Parcel;
import android.os.Parcelable;
import android.text.TextUtils;
import android.util.AttributeSet;
import android.widget.SeekBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.preference.DialogPreference;
import androidx.preference.PreferenceViewHolder;

import com.google.android.material.slider.Slider;
import com.sevtinge.hyperceiler.common.R;

import java.util.IllegalFormatException;

/**
 * Number setting shown as a Material slider. The stored value is an int; the shown value is
 * (stored - negativeShift) / dividerValue formatted with {@code format}. Tapping the row opens a
 * dialog to type the number. Same attributes and Java API as the earlier Miuix widget.
 */
public class SeekBarPreferenceCompat extends DialogPreference {
    private int mMinValue;
    private int mMaxValue;
    private int mStepValue;
    private int mDefaultValue;
    private int mNegativeShift;
    private int mDisplayDividerValue;
    private boolean mUseDisplayDividerValue;
    private boolean mShowPlus;
    private boolean mShowValue = true;
    private String mFormat;
    private String mNote;
    private String mDefaultValueTitle;
    private int mCurrentValue;
    private int mSteppedMinValue;
    private int mSteppedMaxValue;

    private TextView mValue;
    private Slider mSlider;
    private SeekBar.OnSeekBarChangeListener mOnChangeListener;

    public SeekBarPreferenceCompat(@NonNull Context context) {
        this(context, null);
    }

    public SeekBarPreferenceCompat(@NonNull Context context, @Nullable AttributeSet attrs) {
        this(context, attrs, androidx.preference.R.attr.dialogPreferenceStyle);
    }

    public SeekBarPreferenceCompat(@NonNull Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        TypedArray layout = context.obtainStyledAttributes(attrs, new int[]{android.R.attr.layout});
        if (!layout.hasValue(0)) setLayoutResource(R.layout.ht_preference_seekbar);
        layout.recycle();
        setWidgetLayoutResource(0);
        TypedArray a = context.obtainStyledAttributes(attrs, R.styleable.SeekBarPreferenceCompat);
        mMinValue = a.getInt(R.styleable.SeekBarPreferenceCompat_minValue, 0);
        mMaxValue = a.getInt(R.styleable.SeekBarPreferenceCompat_maxValue, 10);
        mStepValue = a.getInt(R.styleable.SeekBarPreferenceCompat_stepValue, 1);
        mDefaultValue = a.getInt(R.styleable.SeekBarPreferenceCompat_defaultValue, 0);
        mNegativeShift = a.getInt(R.styleable.SeekBarPreferenceCompat_negativeShift, 0);
        mShowPlus = a.getBoolean(R.styleable.SeekBarPreferenceCompat_showplus, false);
        mShowValue = a.getBoolean(R.styleable.SeekBarPreferenceCompat_showSeekBarValue, true);
        if (a.hasValue(R.styleable.SeekBarPreferenceCompat_dividerValue)) {
            mUseDisplayDividerValue = true;
            mDisplayDividerValue = a.getInt(R.styleable.SeekBarPreferenceCompat_dividerValue, 1);
        } else {
            mUseDisplayDividerValue = false;
            mDisplayDividerValue = 1;
        }
        if (mMinValue < 0) mMinValue = 0;
        if (mMaxValue <= mMinValue) mMaxValue = mMinValue + 1;
        if (mDefaultValue < mMinValue) mDefaultValue = mMinValue;
        else if (mDefaultValue > mMaxValue) mDefaultValue = mMaxValue;
        if (mStepValue <= 0) mStepValue = 1;
        mFormat = a.getString(R.styleable.SeekBarPreferenceCompat_format);
        mNote = a.getString(R.styleable.SeekBarPreferenceCompat_note);
        mDefaultValueTitle = a.getString(R.styleable.SeekBarPreferenceCompat_defaultValueTitle);
        a.recycle();
        updateSteps();
        setDialogLayoutResource(R.layout.ht_dialog_seekbar);
    }

    private void updateSteps() {
        mSteppedMinValue = Math.round((float) mMinValue / mStepValue);
        mSteppedMaxValue = Math.round((float) mMaxValue / mStepValue);
    }

    @Override
    public void onBindViewHolder(@NonNull PreferenceViewHolder holder) {
        super.onBindViewHolder(holder);
        holder.itemView.setClickable(true);
        TextView note = (TextView) holder.findViewById(android.R.id.text1);
        if (note != null) {
            if (TextUtils.isEmpty(mNote)) {
                note.setVisibility(android.view.View.GONE);
            } else {
                note.setVisibility(android.view.View.VISIBLE);
                note.setText(mNote);
            }
        }
        mValue = (TextView) holder.findViewById(R.id.ht_seek_value);
        mSlider = (Slider) holder.findViewById(R.id.ht_seek_slider);
        if (mValue != null && !mShowValue) mValue.setVisibility(android.view.View.GONE);
        mSlider.clearOnChangeListeners();
        mSlider.clearOnSliderTouchListeners();
        mSlider.setValueFrom(0f);
        mSlider.setValueTo(getMaxProgress());
        mSlider.setStepSize(1f);
        mSlider.setTickVisible(getMaxProgress() <= 10);
        mSlider.setValue(getProgressFromValue(mCurrentValue));
        mSlider.setEnabled(isEnabled());
        mSlider.setLabelFormatter(progress -> displayText(getValueFromProgress(Math.round(progress))));
        updateValueDisplay(mCurrentValue);
        mSlider.addOnChangeListener((slider, progress, fromUser) -> {
            if (mOnChangeListener != null) {
                mOnChangeListener.onProgressChanged(null, Math.round(progress), fromUser);
            }
            if (fromUser) updateValueDisplay(getValueFromProgress(Math.round(progress)));
        });
        mSlider.addOnSliderTouchListener(new Slider.OnSliderTouchListener() {
            @Override
            public void onStartTrackingTouch(@NonNull Slider slider) {
                if (mOnChangeListener != null) mOnChangeListener.onStartTrackingTouch(null);
            }

            @Override
            public void onStopTrackingTouch(@NonNull Slider slider) {
                int value = getValueFromProgress(Math.round(slider.getValue()));
                updateValueDisplay(value);
                if (callChangeListener(value)) {
                    setCurrentValue(value);
                }
                if (mOnChangeListener != null) mOnChangeListener.onStopTrackingTouch(null);
            }
        });
    }

    /** The seek bar argument of the callbacks is always null; use the progress argument. */
    public void setOnSeekBarChangeListener(SeekBar.OnSeekBarChangeListener listener) {
        mOnChangeListener = listener;
    }

    public int getCurrentValue() {
        return mCurrentValue;
    }

    public void setCurrentValue(int value) {
        value = getBoundedValue(value);
        if (value != mCurrentValue) {
            mCurrentValue = value;
            persistInt(value);
            syncValueToBoundViews();
        }
    }

    public int getMinValue() {
        return mMinValue;
    }

    public void setMinValue(int value) {
        mMinValue = value;
        updateAllValues();
    }

    public int getMaxValue() {
        return mMaxValue;
    }

    public void setMaxValue(int value) {
        mMaxValue = value;
        updateAllValues();
    }

    public int getStepValue() {
        return mStepValue;
    }

    public void setStepValue(int value) {
        mStepValue = value;
        updateAllValues();
    }

    public String getFormat() {
        return mFormat;
    }

    public void setFormat(int formatResId) {
        mFormat = getContext().getResources().getString(formatResId);
        updateValueDisplay(mCurrentValue);
    }

    public void setDisplayDividerValue(int dividerValue) {
        mDisplayDividerValue = dividerValue;
        mUseDisplayDividerValue = dividerValue > 1;
        updateValueDisplay(mCurrentValue);
    }

    private void updateAllValues() {
        int bounded;
        if (mMaxValue <= mMinValue) mMaxValue = mMinValue + 1;
        updateSteps();
        bounded = getBoundedValue(mCurrentValue);
        if (bounded != mCurrentValue) setCurrentValue(bounded);
        else syncValueToBoundViews();
    }

    public int getBoundedValue(int value) {
        int stepped = Math.round((float) value / mStepValue);
        if (stepped < mSteppedMinValue) stepped = mSteppedMinValue;
        if (stepped > mSteppedMaxValue) stepped = mSteppedMaxValue;
        return stepped * mStepValue;
    }

    public void updateSeekBarProgress() {
        syncValueToBoundViews();
    }

    private void syncValueToBoundViews() {
        if (mSlider == null && mValue == null) {
            notifyChanged();
            return;
        }
        if (mSlider != null) {
            mSlider.setValueTo(getMaxProgress());
            mSlider.setValue(Math.max(0, Math.min(getMaxProgress(), getProgressFromValue(mCurrentValue))));
        }
        updateValueDisplay(mCurrentValue);
    }

    private void updateValueDisplay(int value) {
        if (mValue == null) return;
        String text = displayText(value);
        if (!text.contentEquals(mValue.getText())) mValue.setText(text);
    }

    private String displayText(int value) {
        String text = getFormattedValue(value);
        if (mShowPlus && value > 0 && !text.startsWith("+")) text = "+" + text;
        return text;
    }

    private String getFormattedValue(int value) {
        if (value == mDefaultValue && mDefaultValueTitle != null) return mDefaultValueTitle;
        int displayValue = value;
        if (mNegativeShift > 0) displayValue -= mNegativeShift;
        if (TextUtils.isEmpty(mFormat)) return String.valueOf(value);
        try {
            if (mUseDisplayDividerValue && mDisplayDividerValue > 1) {
                float divided = (float) displayValue / mDisplayDividerValue;
                if (mFormat.contains("%f") || mFormat.contains("%.")) {
                    return String.format(mFormat, divided);
                }
                return String.format(mFormat, Math.round(divided));
            }
            return String.format(mFormat, displayValue);
        } catch (IllegalFormatException e) {
            return String.valueOf(displayValue);
        }
    }

    public boolean shouldShowPlus() {
        return mShowPlus;
    }

    private int getProgressFromValue(int value) {
        return (getBoundedValue(value) / mStepValue) - mSteppedMinValue;
    }

    private int getValueFromProgress(int progress) {
        return (progress + mSteppedMinValue) * mStepValue;
    }

    public int getMaxProgress() {
        return mSteppedMaxValue - mSteppedMinValue;
    }

    public boolean isShowDividerValue() {
        return mUseDisplayDividerValue;
    }

    public int getDividerValue() {
        return mDisplayDividerValue;
    }

    public int getNegativeShift() {
        return mNegativeShift;
    }

    public int getDefaultValue() {
        return mDefaultValue;
    }

    /** Text of a stored value as the user sees it, for the dialog's range hint. */
    public String formatForDisplay(int value) {
        return getFormattedValue(value);
    }

    @Override
    protected void onSetInitialValue(Object defaultValue) {
        if (defaultValue instanceof Integer) {
            mCurrentValue = getPersistedInt((Integer) defaultValue);
        } else {
            mCurrentValue = getPersistedInt(mDefaultValue);
        }
    }

    @Override
    protected Object onGetDefaultValue(TypedArray a, int index) {
        return a.getInt(index, mDefaultValue);
    }

    @Nullable
    @Override
    protected Parcelable onSaveInstanceState() {
        Parcelable superState = super.onSaveInstanceState();
        if (isPersistent()) return superState;
        SavedState state = new SavedState(superState);
        state.value = mCurrentValue;
        return state;
    }

    @Override
    protected void onRestoreInstanceState(@Nullable Parcelable state) {
        if (state == null || !state.getClass().equals(SavedState.class)) {
            super.onRestoreInstanceState(state);
            return;
        }
        SavedState saved = (SavedState) state;
        super.onRestoreInstanceState(saved.getSuperState());
        mCurrentValue = saved.value;
        syncValueToBoundViews();
    }

    private static class SavedState extends BaseSavedState {
        public static final Creator<SavedState> CREATOR = new Creator<>() {
            @Override
            public SavedState createFromParcel(Parcel in) {
                return new SavedState(in);
            }

            @Override
            public SavedState[] newArray(int size) {
                return new SavedState[size];
            }
        };
        int value;

        SavedState(Parcel source) {
            super(source);
            value = source.readInt();
        }

        SavedState(Parcelable superState) {
            super(superState);
        }

        @Override
        public void writeToParcel(Parcel dest, int flags) {
            super.writeToParcel(dest, flags);
            dest.writeInt(value);
        }
    }
}
