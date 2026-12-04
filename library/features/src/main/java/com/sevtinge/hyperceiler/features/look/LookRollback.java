package com.sevtinge.hyperceiler.features.look;

import java.util.ArrayList;
import java.util.List;

/**
 * S3 rollback for the changes a look makes in a process besides its resource loaders (the font, the Control Center's static switch, the
 * hooks of the items). Each change registers how to undo it right after it is made; {@link #revoke} undoes them newest first, once, and
 * from then on {@link #live} is false, so a callback that was queued before the rollback (a font swap waiting on the main thread) or a hook
 * that cannot be removed does nothing. A change that arrives after the rollback is refused and never made.
 */
public final class LookRollback {
    private final List<Runnable> undo = new ArrayList<>();
    private volatile boolean revoked;

    /** True until {@link #revoke}; item hooks and queued callbacks check it first. */
    public boolean live() {
        return !revoked;
    }

    /**
     * Registers the undo of a change that has just been made.
     *
     * @return false when the look was already rolled back: the undo has run at once and the caller must not keep the change
     */
    public synchronized boolean onRevoke(Runnable undoAction) {
        if (revoked) {
            runQuietly(undoAction);
            return false;
        }
        undo.add(undoAction);
        return true;
    }

    /** Undoes every registered change, newest first; later calls do nothing. */
    public synchronized void revoke() {
        if (revoked) {
            return;
        }
        revoked = true;
        for (int i = undo.size() - 1; i >= 0; i--) {
            runQuietly(undo.get(i));
        }
        undo.clear();
    }

    private static void runQuietly(Runnable action) {
        try {
            action.run();
        } catch (Throwable ignored) {
            // an undo that fails must not stop the others, nor reach the host app
        }
    }
}
