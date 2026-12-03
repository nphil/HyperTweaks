package com.sevtinge.hyperceiler.features;

/**
 * Lets a callback run once at a time on one thread: a call made while the callback is already
 * running (because the callback's own work triggered the same notification) is dropped, not nested.
 * Not thread-safe; used on the main thread only.
 */
public final class ReentryGuard {
    private boolean running;

    /** @return whether {@code action} ran; false if a run was already in progress. */
    public boolean run(Runnable action) {
        if (running) {
            return false;
        }
        running = true;
        try {
            action.run();
        } finally {
            running = false;
        }
        return true;
    }
}
