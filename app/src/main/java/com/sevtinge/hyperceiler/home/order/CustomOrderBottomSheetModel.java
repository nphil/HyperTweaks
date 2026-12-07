package com.sevtinge.hyperceiler.home.order;

import android.widget.FrameLayout;

import androidx.fragment.app.FragmentActivity;

import com.google.android.material.bottomsheet.BottomSheetBehavior;

public class CustomOrderBottomSheetModel extends CustomBottomSheetModel {


    public CustomOrderBottomSheetModel(FragmentActivity activity) {
        super(activity);
    }

    @Override
    protected void applyBottomSheetStyle(BottomSheetBehavior<FrameLayout> behavior) {
        setCanceledOnTouchOutside(false);
        //setDragHandleViewEnabled(false);
        behavior.setDraggable(false);
        behavior.setState(BottomSheetBehavior.STATE_EXPANDED);

    }
}
