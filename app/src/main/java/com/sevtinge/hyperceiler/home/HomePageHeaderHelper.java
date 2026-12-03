package com.sevtinge.hyperceiler.home;

import android.content.Context;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;

import com.sevtinge.hyperceiler.home.adapter.ProxyHeaderViewAdapter;
import com.sevtinge.hyperceiler.home.banner.HomePageBannerHelper;

import java.util.List;

public class HomePageHeaderHelper {

    public static void refreshAll(Context context, ProxyHeaderViewAdapter adapter, View.OnClickListener listener) {
        if (context == null || adapter == null) {
            return;
        }

        refreshHeaderViews(context, adapter, listener);
    }

    private static void refreshHeaderViews(Context context, ProxyHeaderViewAdapter adapter, View.OnClickListener listener) {
        View oldView = adapter.getRemoveHintView();
        LinearLayout masterContainer;
        boolean isNewContainer = false;
        if (oldView instanceof LinearLayout linearLayout) {
            masterContainer = linearLayout;
            masterContainer.removeAllViews();
        } else {
            masterContainer = new LinearLayout(context);
            masterContainer.setOrientation(LinearLayout.VERTICAL);
            masterContainer.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ));
            isNewContainer = true;
        }

        List<View> bannerViews = HomePageBannerHelper.getBannerViews(context, listener);
        for (View view : bannerViews) {
            removeFromParent(view);
            masterContainer.addView(view);
        }

        if (masterContainer.getChildCount() > 0) {
            if (isNewContainer) {
                if (oldView != null) {
                    adapter.removeRemovableHintView(oldView);
                }
                adapter.addRemovableHintView(masterContainer);
            } else {
                masterContainer.requestLayout();
                masterContainer.invalidate();
            }
            return;
        }

        if (oldView != null) {
            adapter.removeRemovableHintView(oldView);
        }
    }

    private static void removeFromParent(View view) {
        if (view != null && view.getParent() instanceof ViewGroup group) {
            group.removeView(view);
        }
    }
}
