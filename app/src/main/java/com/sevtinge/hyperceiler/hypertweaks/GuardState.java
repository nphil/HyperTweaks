package com.sevtinge.hyperceiler.hypertweaks;

import android.os.Handler;
import android.os.Looper;

import com.sevtinge.hyperceiler.common.utils.ShellUtils;
import com.sevtinge.hyperceiler.features.BootGuard;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

/**
 * App side of the boot-loop guard. The marker lives in {@code system_server}'s data area, so it is
 * read and cleared through the root shell, always off the main thread. The cached answer is what the
 * banner and the status page read.
 */
public final class GuardState {
    private static final ExecutorService IO = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "hypertweaks-guard");
        t.setDaemon(true);
        return t;
    });
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private static volatile boolean tripped;

    private GuardState() {
    }

    public static boolean isTripped() {
        return tripped;
    }

    /** Reads the marker, then calls {@code onDone} on the main thread. */
    public static void refreshAsync(Runnable onDone) {
        IO.execute(() -> {
            tripped = ShellUtils.execCommand(BootGuard.trippedShellCommand(), true).result == 0;
            MAIN.post(onDone);
        });
    }

    /**
     * Clears the marker and counter, then calls {@code onDone(success)} on the main thread. The
     * cached state follows what the marker really is afterwards, so a failed delete (no root, no
     * permission) leaves the guard shown as tripped.
     */
    public static void rearmAsync(Consumer<Boolean> onDone) {
        IO.execute(() -> {
            boolean deleted = ShellUtils.execCommand(BootGuard.rearmShellCommand(), true).result == 0;
            boolean stillTripped = ShellUtils.execCommand(BootGuard.trippedShellCommand(), true).result == 0;
            tripped = stillTripped;
            boolean ok = deleted && !stillTripped;
            MAIN.post(() -> onDone.accept(ok));
        });
    }
}
