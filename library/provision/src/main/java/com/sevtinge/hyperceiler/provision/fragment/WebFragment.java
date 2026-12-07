package com.sevtinge.hyperceiler.provision.fragment;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.google.android.material.bottomsheet.BottomSheetDialog;

public class WebFragment extends Fragment {

    public BottomSheetDialog mBottomSheetModal;

    public void setBottomSheetModal(BottomSheetDialog bottomSheetModal) {
        mBottomSheetModal = bottomSheetModal;
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return new FrameLayout(container.getContext());
    }
}
