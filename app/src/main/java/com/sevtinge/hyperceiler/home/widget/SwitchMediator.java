package com.sevtinge.hyperceiler.home.widget;

import androidx.annotation.NonNull;

import androidx.viewpager.widget.ViewPager;

public class SwitchMediator {

    private final SwitchManager mManager;
    private final ViewPager mViewPager;
    private final boolean mSmoothScroll;
    private boolean mIsInternalClick = false; // 防止循环触发

    public SwitchMediator(@NonNull SwitchManager manager, @NonNull ViewPager viewPager) {
        this(manager, viewPager, true);
    }

    public SwitchMediator(@NonNull SwitchManager manager, @NonNull ViewPager viewPager, boolean smoothScroll) {
        mManager = manager;
        mViewPager = viewPager;
        mSmoothScroll = smoothScroll;
    }

    public void attach() {
        mManager.setOnSwitchChangeListener((position, itemId) -> {
            mIsInternalClick = true;
            mViewPager.setCurrentItem(position, mSmoothScroll);
            mIsInternalClick = false;
        });
        mViewPager.addOnPageChangeListener(new ViewPager.SimpleOnPageChangeListener() {
            @Override
            public void onPageSelected(int position) {
                if (!mIsInternalClick) {
                    mManager.setSelectedPosition(position, false);
                }
            }
        });
    }
}
