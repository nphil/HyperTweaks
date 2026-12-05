package com.sevtinge.hyperceiler.hypertweaks;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import com.sevtinge.hyperceiler.common.utils.ShellUtils;
import com.sevtinge.hyperceiler.features.GuardChannel;
import com.sevtinge.hyperceiler.features.look.CrashWatch;
import com.sevtinge.hyperceiler.features.look.LookGuard;

import com.sevtinge.hyperceiler.libhook.provider.GuardStore;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

/**
 * App side of the look's crash guard (S2). The state comes from what the themed processes and system_server reported to the app (no root,
 * see {@link GuardChannel}); the root shell is only a fallback for markers that no report covers. Always off the main thread.
 */
public final class LookGuardState {
    /** The files folders of the apps that show the look; each holds its own guard markers. */
    private static final String[] FILES = {
        "/data/user_de/0/com.android.settings/files",
        "/data/user_de/0/com.android.systemui/files"
    };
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

    private static boolean readTripped(Context context) {
        if (GuardStore.isTripped(context, GuardChannel.LOOK)) return true;
        StringBuilder cmd = new StringBuilder("[ -n \"$(getprop " + CrashWatch.TRIP_PROPERTY + ")\" ]");
        for (String dir : FILES) {
            cmd.append(" || [ -e ").append(dir).append("/").append(LookGuard.TRIPPED_FILE).append(" ]");
        }
        return ShellUtils.execCommand(cmd.toString(), true).result == 0;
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
            GuardStore.rearm(context, GuardChannel.LOOK); // the processes clear their own markers at their next start
            StringBuilder cmd = new StringBuilder(CrashWatch.rearmShellCommand());
            for (String dir : FILES) {
                cmd.append("; ").append(LookGuard.rearmShellCommand(dir));
            }
            ShellUtils.execCommand(cmd.toString(), true); // fallback where the app has root: clears the markers now
            tripped = readTripped(context);
            boolean ok = !tripped;
            MAIN.post(() -> onDone.accept(ok));
        });
    }
}
