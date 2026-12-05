package com.sevtinge.hyperceiler.hypertweaks;

import android.os.Handler;
import android.os.Looper;

import com.sevtinge.hyperceiler.common.utils.ShellUtils;
import com.sevtinge.hyperceiler.features.look.LookOtherModules;

import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * App side of the warning about other Xposed modules that are scoped to Settings or the system UI (LOOK section 11): asks Vector's command
 * line, through the root shell and off the main thread, which modules are enabled and what each is scoped to. Anything that fails (no root,
 * no command line, another manager) gives no finding.
 */
public final class LookOtherModulesState {
    private static final String CLI = "/data/adb/lspd/cli";
    private static final ExecutorService IO = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "hypertweaks-look-others");
        t.setDaemon(true);
        return t;
    });
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static volatile List<String> found = List.of();

    private LookOtherModulesState() {
    }

    /** The packages of the other enabled modules that hold a process the look themes, as of the last refresh. */
    public static List<String> others() {
        return found;
    }

    public static void refreshAsync(String ownPackage, Runnable onDone) {
        IO.execute(() -> {
            found = read(ownPackage);
            MAIN.post(onDone);
        });
    }

    /** The shell joins the lines of an answer without a separator: each line is ended with a bar here and turned back into a line break. */
    private static String lines(String command) {
        ShellUtils.CommandResult r = ShellUtils.execCommand(command + " 2>&1 | sed 's/$/|/'", true);
        return r.successMsg == null ? null : r.successMsg.replace('|', '\n');
    }

    private static List<String> read(String ownPackage) {
        try {
            return LookOtherModules.conflicts(lines(CLI + " modules ls -e"), pkg ->
                pkg.matches("[A-Za-z][\\w]*(\\.[A-Za-z][\\w]*)+") ? lines(CLI + " scope ls " + pkg) : null, ownPackage);
        } catch (Throwable t) {
            return List.of();
        }
    }
}
