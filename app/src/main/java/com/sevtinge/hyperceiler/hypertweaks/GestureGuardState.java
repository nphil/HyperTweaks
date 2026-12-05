/* SPDX-License-Identifier: AGPL-3.0-or-later */
package com.sevtinge.hyperceiler.hypertweaks;

import android.os.Handler;
import android.os.Looper;

import com.sevtinge.hyperceiler.common.utils.ShellUtils;
import com.sevtinge.hyperceiler.features.gestures.GestureGuard;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

/** App side of the gestures' crash guard: reads and clears the markers through the root shell, off the main thread. */
public final class GestureGuardState {
    private static final ExecutorService IO = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "hypertweaks-gestures-guard");
        t.setDaemon(true);
        return t;
    });
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static volatile boolean tripped;

    private GestureGuardState() {
    }

    public static boolean isTripped() {
        return tripped;
    }

    private static boolean readTripped() {
        return ShellUtils.execCommand(GestureGuard.trippedShellCommand(), true).result == 0;
    }

    public static void refreshAsync(Runnable onDone) {
        IO.execute(() -> {
            tripped = readTripped();
            MAIN.post(onDone);
        });
    }

    /** Clears every marker and counter, then reports whether the guard is armed again. */
    public static void rearmAsync(Consumer<Boolean> onDone) {
        IO.execute(() -> {
            boolean done = ShellUtils.execCommand(GestureGuard.rearmShellCommand(), true).result == 0;
            tripped = readTripped();
            boolean ok = done && !tripped;
            MAIN.post(() -> onDone.accept(ok));
        });
    }
}
