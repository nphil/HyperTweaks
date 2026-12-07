package com.sevtinge.hyperceiler.home.widget;

import android.content.Context;
import android.util.AttributeSet;
import android.view.Menu;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.android.material.navigation.NavigationBarView;

/**
 * HYPERTWEAKS: the home navigation, now a Material 3 navigation bar. Keeps the small API the
 * home screen already used (positions, menu ids, silent selection).
 */
public class SwitchView extends BottomNavigationView {

    private OnSwitchChangeListener mListener;
    private boolean mSilent;

    public SwitchView(@NonNull Context context) {
        this(context, null);
    }

    public SwitchView(@NonNull Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        setLabelVisibilityMode(NavigationBarView.LABEL_VISIBILITY_LABELED);
        super.setOnItemSelectedListener(item -> {
            if (!mSilent && mListener != null) {
                mListener.onSwitchChange(getPositionById(item.getItemId()), item.getItemId());
            }
            return true;
        });
    }

    /** Both old styles map to the one Material bar. */
    public void updateStyle(NavigationStyle style) {
        setLabelVisibilityMode(NavigationBarView.LABEL_VISIBILITY_LABELED);
    }

    public void setSelectedTab(int position, boolean notify) {
        Menu menu = getMenu();
        if (position < 0 || position >= menu.size()) return;
        boolean old = mSilent;
        mSilent = !notify;
        setSelectedItemId(menu.getItem(position).getItemId());
        mSilent = old;
    }

    public int getPositionById(int itemId) {
        Menu menu = getMenu();
        for (int i = 0; i < menu.size(); i++) {
            if (menu.getItem(i).getItemId() == itemId) return i;
        }
        return -1;
    }

    public void setOnSwitchChangeListener(OnSwitchChangeListener listener) {
        mListener = listener;
    }
}
