package com.sevtinge.hyperceiler.common.ui;

import android.app.Activity;
import android.graphics.Rect;

import androidx.window.embedding.ActivityEmbeddingController;

/**
 * Is this screen one pane of another app's split (Xiaomi Settings embeds HyperTweaks beside its own list)?
 * Asked again whenever an activity is created; a split that opens or closes changes the window size, which
 * recreates the activity, so the answer is never stale.
 */
public final class HtEmbedding {
    private HtEmbedding() {
    }

    public static boolean isEmbedded(Activity activity) {
        if (activity == null || activity.isInPictureInPictureMode()) return false;
        try {
            if (ActivityEmbeddingController.getInstance(activity).isActivityEmbedded(activity)) return true;
        } catch (RuntimeException | LinkageError e) {
            // No embedding extension on this device: fall through to the window size.
        }
        // A window clearly narrower than the screen but as tall as it: a side-by-side pane.
        Rect now = activity.getWindowManager().getCurrentWindowMetrics().getBounds();
        Rect max = activity.getWindowManager().getMaximumWindowMetrics().getBounds();
        return now.width() < 0.9f * max.width() && now.height() >= 0.9f * max.height();
    }
}
