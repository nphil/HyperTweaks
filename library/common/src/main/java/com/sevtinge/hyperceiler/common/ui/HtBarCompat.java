package com.sevtinge.hyperceiler.common.ui;

import android.content.Context;

import androidx.annotation.StringRes;

import java.util.function.Supplier;

/** Small stand-in for the old action bar object: pages set their title through it. */
public final class HtBarCompat {
    private final Context mContext;
    private final Supplier<HtScaffoldLayout> mScaffold;

    HtBarCompat(Context context, Supplier<HtScaffoldLayout> scaffold) {
        mContext = context;
        mScaffold = scaffold;
    }

    public void setTitle(CharSequence title) {
        HtScaffoldLayout s = mScaffold.get();
        if (s != null) s.setTitle(title);
    }

    public void setTitle(@StringRes int title) {
        setTitle(mContext.getText(title));
    }
}
