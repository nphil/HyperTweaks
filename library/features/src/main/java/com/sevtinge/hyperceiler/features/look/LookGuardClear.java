package com.sevtinge.hyperceiler.features.look;

/**
 * When the crash guard's counter of one start may be cleared (LOOK S2a, changed 2026-12-04). The start has proved itself once its first
 * window has drawn a frame AND the main thread has then gone idle (a frozen screen never gets there), or after {@link LookGuard#CLEAR_AFTER_MS}
 * for a process that never shows a window. Pure state: the caller reports what happened, on the main thread, and clears the counter when told to.
 * Each event answers "clear now?" and only the first yes is given, so the counter is cleared once.
 */
public final class LookGuardClear {
    private boolean frameDrawn;
    private boolean cleared;

    /** The first window drew its first frame. Never clears by itself: the main thread must also go idle afterwards. */
    public boolean onFrameDrawn() {
        frameDrawn = true;
        return false;
    }

    /** The main thread went idle. Clears only when a frame was drawn before. */
    public boolean onIdle() {
        return frameDrawn && take();
    }

    /** {@link LookGuard#CLEAR_AFTER_MS} passed. */
    public boolean onTimeout() {
        return take();
    }

    private boolean take() {
        if (cleared) {
            return false;
        }
        cleared = true;
        return true;
    }
}
