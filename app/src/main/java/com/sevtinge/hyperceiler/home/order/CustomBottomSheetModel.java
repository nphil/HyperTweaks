package com.sevtinge.hyperceiler.home.order;

import android.widget.FrameLayout;

import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentActivity;
import androidx.fragment.app.FragmentTransaction;

import com.sevtinge.hyperceiler.R;

import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;

public class CustomBottomSheetModel extends BottomSheetDialog {

    public Fragment mFragment = null;
    public FragmentActivity mActivity;

    public CustomBottomSheetModel(FragmentActivity activity) {
        super(activity);
        mActivity = activity;
        init();
    }

    public final void init() {
        setContentView(R.layout.bottom_sheet_fragment_container);
        BottomSheetBehavior<FrameLayout> behavior = getBehavior();
        behavior.setState(BottomSheetBehavior.STATE_EXPANDED);
        behavior.setDraggable(true);
        behavior.setSkipCollapsed(true);
        behavior.setFitToContents(false);
        applyBottomSheetStyle(behavior);
    }

    protected void applyBottomSheetStyle(BottomSheetBehavior<FrameLayout> behavior) {}

    public void setFragment(Fragment fragment, String tag, boolean addToBackStack) {
        mFragment = fragment;
        if (fragment != null) {
            FragmentTransaction beginTransaction = mActivity.getSupportFragmentManager().beginTransaction();
            if (addToBackStack) {
                beginTransaction.addToBackStack(tag);
            }
            beginTransaction.replace(R.id.fragment_container, mFragment, tag);
            beginTransaction.commitAllowingStateLoss();
        }
    }

    public void removeFragment() {
        if (mFragment != null) {
            FragmentTransaction beginTransaction = mActivity.getSupportFragmentManager().beginTransaction();
            beginTransaction.remove(mFragment);
            beginTransaction.commitAllowingStateLoss();
            mFragment = null;
        }
    }

    public void release() {
        mActivity = null;
    }
}
