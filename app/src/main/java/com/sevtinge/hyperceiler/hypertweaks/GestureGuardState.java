/* SPDX-License-Identifier: AGPL-3.0-or-later */
package com.sevtinge.hyperceiler.hypertweaks;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import com.sevtinge.hyperceiler.common.utils.ShellUtils;
import com.sevtinge.hyperceiler.features.GuardChannel;
import com.sevtinge.hyperceiler.features.gestures.GestureGuard;
import com.sevtinge.hyperceiler.libhook.provider.GuardStore;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

/**
 * App side of the gestures' crash guard. The state comes from what the hooked processes and system_server reported to the app (no root,
 * see {@link GuardChannel}); the root shell is only a fallback for markers that no report covers. Always off the main thread.
 */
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

    private static boolean readTripped(Context context) {
        return GuardStore.isTripped(context, GuardChannel.GESTURES)
            || ShellUtils.execCommand(GestureGuard.trippedShellCommand(), true).result == 0;
    }

    public static void refreshAsync(Context context, Runnable onDone) {
        IO.execute(() -> {
            tripped = readTripped(context);
            MAIN.post(onDone);
        });
    }

    /** Re-arms through the module (and, where the app has root, the markers directly), then reports whether the guard shows armed. */
    public static void rearmAsync(Context context, Consumer<Boolean> onDone) {
        IO.execute(() -> {
            GuardStore.rearm(context, GuardChannel.GESTURES); // the processes clear their own markers at their next start
            ShellUtils.execCommand(GestureGuard.rearmShellCommand(), true); // fallback where the app has root: clears the markers now
            tripped = readTripped(context);
            boolean ok = !tripped;
            MAIN.post(() -> onDone.accept(ok));
        });
    }
}
