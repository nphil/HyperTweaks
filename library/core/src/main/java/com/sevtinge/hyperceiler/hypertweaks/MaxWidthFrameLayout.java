package com.sevtinge.hyperceiler.hypertweaks;

import android.content.Context;
import android.util.AttributeSet;
import android.view.View;
import android.widget.FrameLayout;

import com.sevtinge.hyperceiler.core.R;

/**
 * HYPERTWEAKS: keeps page content at a comfortable reading width on wide screens. Wider than
 * {@code ht_content_max_width} it measures at that width; its parent centres it.
 */
public class MaxWidthFrameLayout extends FrameLayout {
    private final int maxWidth;

    public MaxWidthFrameLayout(Context context) {
        this(context, null);
    }

    public MaxWidthFrameLayout(Context context, AttributeSet attrs) {
        super(context, attrs);
        maxWidth = context.getResources().getDimensionPixelSize(R.dimen.ht_content_max_width);
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int size = View.MeasureSpec.getSize(widthMeasureSpec);
        if (size > maxWidth) {
            int mode = View.MeasureSpec.getMode(widthMeasureSpec);
            widthMeasureSpec = View.MeasureSpec.makeMeasureSpec(maxWidth,
                mode == View.MeasureSpec.UNSPECIFIED ? View.MeasureSpec.AT_MOST : View.MeasureSpec.EXACTLY);
        }
        super.onMeasure(widthMeasureSpec, heightMeasureSpec);
    }
}
