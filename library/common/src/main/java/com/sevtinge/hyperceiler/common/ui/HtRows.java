package com.sevtinge.hyperceiler.common.ui;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;

import com.google.android.material.color.MaterialColors;
import com.sevtinge.hyperceiler.common.R;

/**
 * Backgrounds of grouped rows (settings-ref section 3): SurfaceBright cards, 20 dp outer corners,
 * 4 dp where two rows meet, the 2 dp gap comes from the row margins.
 */
public final class HtRows {
    private HtRows() {
    }

    public static Drawable background(Context context, boolean first, boolean last) {
        float outer = context.getResources().getDimension(R.dimen.ht_corner_outer);
        float inner = context.getResources().getDimension(R.dimen.ht_corner_inner);
        float top = first ? outer : inner;
        float bottom = last ? outer : inner;
        return card(context,
            new float[]{top, top, top, top, bottom, bottom, bottom, bottom},
            MaterialColors.getColor(context, com.google.android.material.R.attr.colorSurfaceBright, Color.WHITE));
    }

    public static Drawable card(Context context, float[] radii, int fill) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(fill);
        shape.setCornerRadii(radii);
        GradientDrawable mask = new GradientDrawable();
        mask.setColor(Color.BLACK);
        mask.setCornerRadii(radii);
        int ripple = MaterialColors.compositeARGBWithAlpha(
            MaterialColors.getColor(context, com.google.android.material.R.attr.colorOnSurface, Color.BLACK), 31);
        return new RippleDrawable(ColorStateList.valueOf(ripple), shape, mask);
    }

    public static Drawable card(Context context, float radiusDp, int fill) {
        float r = radiusDp * context.getResources().getDisplayMetrics().density;
        return card(context, new float[]{r, r, r, r, r, r, r, r}, fill);
    }
}
