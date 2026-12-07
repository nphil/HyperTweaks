package com.sevtinge.hyperceiler.provision.utils;

import android.content.Context;
import android.view.View;
import android.view.animation.Interpolator;
import android.view.animation.PathInterpolator;

import androidx.annotation.Nullable;

/**
 * Entrance animations of the first-run pages, on the standard Material 3 Expressive curves
 * (emphasized decelerate) instead of the old Folme springs.
 */
public class AnimHelper {
    public static final String TAG = "AnimHelper";

    private static final Interpolator EMPHASIZED_DECELERATE = new PathInterpolator(0.05f, 0.7f, 0.1f, 1.0f);
    private static final Interpolator STANDARD = new PathInterpolator(0.2f, 0.0f, 0.0f, 1.0f);

    public static int dp2px(Context context, float f) {
        return (int) ((f * context.getResources().getDisplayMetrics().density) + 0.5f);
    }

    public static void startPageTextAnim(View view) {
        rise(view, dp2px(view.getContext(), 100.0f), 1500L, 300L, null);
    }

    public static void startPageBtnEnabledAnim(View target) {
        startPageBtnAnim(target, () -> {
            if (target != null) target.setEnabled(true);
        });
    }

    /** Fades and scales a button in after the logo; {@code onEnd} runs when it is fully shown. */
    public static void startPageBtnAnim(@Nullable View target, @Nullable Runnable onEnd) {
        if (target == null) return;
        target.setScaleX(0.9f);
        target.setScaleY(0.9f);
        target.setAlpha(0.0f);
        target.animate().alpha(1.0f).scaleX(1.0f).scaleY(1.0f)
            .setInterpolator(STANDARD).setDuration(450L).setStartDelay(1200L)
            .withEndAction(onEnd).start();
    }

    public static void centerPageAnim(View view) {
        rise(view, dp2px(view.getContext(), 30.0f), 500L, 0L, null);
    }

    public static void endPageAnim(View view) {
        rise(view, dp2px(view.getContext(), 20.0f), 1050L, 0L, null);
    }

    public static void startPageLogoAnim(@Nullable View view) {
        if (view == null) return;
        view.setScaleX(0.5f);
        view.setScaleY(0.5f);
        view.setAlpha(0.0f);
        view.animate().alpha(1.0f).scaleX(1.0f).scaleY(1.0f)
            .setInterpolator(EMPHASIZED_DECELERATE).setDuration(1100L).setStartDelay(60L).start();
    }

    /** Slides a view up by {@code fromY} px while fading it in. */
    public static void rise(View view, float fromY, long duration, long delay, @Nullable Runnable onEnd) {
        view.setTranslationY(fromY);
        view.setAlpha(0.0f);
        view.animate().translationY(0.0f).alpha(1.0f)
            .setInterpolator(EMPHASIZED_DECELERATE).setDuration(duration).setStartDelay(delay)
            .withEndAction(onEnd).start();
    }

    /** Fades a view out and shrinks it slightly (leaving the page). */
    public static void leave(@Nullable View view) {
        if (view == null) return;
        view.animate().alpha(0.0f).scaleX(0.8f).scaleY(0.8f)
            .setInterpolator(STANDARD).setDuration(360L).start();
    }
}
