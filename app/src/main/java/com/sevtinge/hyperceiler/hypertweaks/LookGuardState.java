package com.sevtinge.hyperceiler.hypertweaks;

import android.os.Handler;
import android.os.Looper;

import com.sevtinge.hyperceiler.common.utils.ShellUtils;
import com.sevtinge.hyperceiler.features.look.CrashWatch;
import com.sevtinge.hyperceiler.features.look.LookGuard;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

/** App side of the look's crash guard (S2): reads and clears both markers through the root shell, off the main thread. */
public final class LookGuardState {
    private static final String SETTINGS_FILES = "/data/user_de/0/com.android.settings/files";
    private static final ExecutorService IO = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "hypertweaks-look-guard");
        t.setDaemon(true);
        return t;
    });
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static volatile boolean tripped;

    private LookGuardState() {
    }

    public static boolean isTripped() {
        return tripped;
    }

    private static boolean readTripped() {
        String cmd = "[ -n \"$(getprop " + CrashWatch.TRIP_PROPERTY + ")\" ] || [ -e " + SETTINGS_FILES + "/" + LookGuard.TRIPPED_FILE + " ]";
        return ShellUtils.execCommand(cmd, true).result == 0;
    }

    public static void refreshAsync(Runnable onDone) {
        IO.execute(() -> {
            tripped = readTripped();
            MAIN.post(onDone);
        });
    }

    /** Clears both lines' markers, then reports whether the guard is armed again. */
    public static void rearmAsync(Consumer<Boolean> onDone) {
        IO.execute(() -> {
            boolean done = ShellUtils.execCommand(CrashWatch.rearmShellCommand() + "; " + LookGuard.rearmShellCommand(SETTINGS_FILES), true).result == 0;
            tripped = readTripped();
            boolean ok = done && !tripped;
            MAIN.post(() -> onDone.accept(ok));
        });
    }
}
