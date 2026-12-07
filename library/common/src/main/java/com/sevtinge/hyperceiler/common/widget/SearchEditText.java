package com.sevtinge.hyperceiler.common.widget;

import android.content.Context;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.AttributeSet;
import android.view.MotionEvent;

import androidx.appcompat.widget.AppCompatEditText;

import com.sevtinge.hyperceiler.common.R;

/** Search field with a clear button at its end that appears while there is text. */
public class SearchEditText extends AppCompatEditText {
    private OnSearchListener mOnSearchListener;

    public interface OnSearchListener {
        void onEditClear();
    }

    public SearchEditText(Context context) {
        this(context, null);
    }

    public SearchEditText(Context context, AttributeSet attrs) {
        this(context, attrs, androidx.appcompat.R.attr.editTextStyle);
    }

    public SearchEditText(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                updateClearButton();
            }
        });
        updateClearButton();
    }

    private void updateClearButton() {
        setCompoundDrawablesRelativeWithIntrinsicBounds(null, null,
            length() > 0 ? getContext().getDrawable(R.drawable.ht_ic_clear) : null, null);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (event.getAction() == MotionEvent.ACTION_UP && length() > 0) {
            boolean rtl = getLayoutDirection() == LAYOUT_DIRECTION_RTL;
            int edge = getCompoundPaddingEnd() > 0 ? getCompoundPaddingEnd() : 0;
            boolean onIcon = rtl ? event.getX() <= edge : event.getX() >= getWidth() - edge;
            if (onIcon) {
                setText("");
                if (mOnSearchListener != null) mOnSearchListener.onEditClear();
                return true;
            }
        }
        return super.onTouchEvent(event);
    }

    public void setOnSearchListener(OnSearchListener listener) {
        mOnSearchListener = listener;
    }
}
