/* SPDX-License-Identifier: AGPL-3.0-or-later */
package com.sevtinge.hyperceiler.libhook.base;

import android.content.pm.ApplicationInfo;
import android.os.Process;
import android.os.SystemClock;

import androidx.annotation.Nullable;

import com.google.gson.JsonObject;
import com.sevtinge.hyperceiler.features.HookStatusFile;
import com.sevtinge.hyperceiler.features.HookStatusModel;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * What this process's hook rules did, published as a JSON file for the app and the test scripts.
 * Events come from {@link HookDiagnostics}; the file is written on a private background thread,
 * debounced, and only once the target (and so the directory) is known. Nothing here may throw
 * into the hooked app, block its threads, or do anything when no event arrives.
 */
public final class HookStatus {
    private static final long DEBOUNCE_MS = 500;
    private static final HookStatusModel MODEL = new HookStatusModel();
    private static final AtomicBoolean SCHEDULED = new AtomicBoolean();
    private static final Object LOCK = new Object();

    private static volatile File sDir;
    private static volatile String sProcess = "";
    private static volatile String sPackage = "";
    private static volatile String sModuleApk = "";
    private static ScheduledExecutorService sExecutor;
    // HYPERTWEAKS: the Google look's rows (layer states, skip reason, read-back values); written under "look".
    private static final java.util.Map<String, String> LOOK = new java.util.concurrent.ConcurrentHashMap<>();

    private HookStatus() {
    }

    /** Where this process writes its status. {@code dir} is created on first write. */
    public static void setTarget(String process, String pkg, File dir, @Nullable String moduleApk) {
        sProcess = process == null ? "" : process;
        sPackage = pkg == null ? "" : pkg;
        sDir = dir;
        sModuleApk = moduleApk == null ? "" : moduleApk;
        schedule();
    }

    /** The private files directory of an app process (device-protected storage, always available). */
    @Nullable
    public static File appDir(@Nullable ApplicationInfo info) {
        if (info == null) return null;
        String base = info.deviceProtectedDataDir != null ? info.deviceProtectedDataDir : info.dataDir;
        return base == null ? null : new File(base, "files");
    }

    /** From {@link HookDiagnostics#event}: cheap and exception-free. */
    static void onEvent(String id, String phase, String code) {
        try {
            MODEL.record(id, phase, code);
            schedule();
        } catch (Throwable ignored) {
            // Observation only.
        }
    }

    /** HYPERTWEAKS: one row of the look report (state, reason, style_init_ms, or a read-back colour). */
    public static void look(String key, String value) {
        try {
            LOOK.put(key, value);
            schedule();
        } catch (Throwable ignored) {
            // Observation only.
        }
    }

    /** HYPERTWEAKS: a rule-style event for a look class, so its registry feature shows a state. */
    public static void ruleEvent(String id, String phase) {
        onEvent(id, phase, "");
    }

    /** HYPERTWEAKS: a rule was left out on purpose (for example a hook it needs did not install); shown as {@code skipped:<reason>}. */
    public static void ruleSkipped(String id, String reason) {
        onEvent(id, "SKIPPED", reason);
    }

    @Nullable
    public static String moduleApk() {
        return sModuleApk.isEmpty() ? null : sModuleApk;
    }

    /** This process loads nothing, for the given reason. */
    public static void skipped(String reason) {
        try {
            MODEL.skip(reason);
            schedule();
        } catch (Throwable ignored) {
            // Observation only.
        }
    }

    private static void schedule() {
        if (sDir == null || !SCHEDULED.compareAndSet(false, true)) return;
        try {
            executor().schedule(HookStatus::write, DEBOUNCE_MS, TimeUnit.MILLISECONDS);
        } catch (Throwable t) {
            SCHEDULED.set(false);
        }
    }

    private static ScheduledExecutorService executor() {
        synchronized (LOCK) {
            if (sExecutor == null) {
                sExecutor = Executors.newSingleThreadScheduledExecutor(r -> {
                    Thread t = new Thread(r, "hypertweaks-status");
                    t.setDaemon(true);
                    return t;
                });
            }
            return sExecutor;
        }
    }

    private static void write() {
        // Cleared first: an event that arrives while writing schedules the next write.
        SCHEDULED.set(false);
        try {
            File dir = sDir;
            if (dir == null) return;
            long apkMtime = 0;
            if (!sModuleApk.isEmpty()) apkMtime = new File(sModuleApk).lastModified();
            JsonObject root = HookStatusFile.build(MODEL, sProcess, sPackage, Process.myPid(),
                Process.getStartElapsedRealtime(), bootId(), sModuleApk, apkMtime,
                System.currentTimeMillis());
            // HYPERTWEAKS: ht-pminstall.sh / ht-reinstall.sh tell a system_server that refuses hot reloads from an older one by this.
            root.addProperty("refusesHotReload", HotReloadCompatibility.refusesHotReload());
            if (!LOOK.isEmpty()) {
                JsonObject look = new JsonObject();
                for (java.util.Map.Entry<String, String> e : new java.util.TreeMap<>(LOOK).entrySet()) {
                    look.addProperty(e.getKey(), e.getValue());
                }
                root.add("look", look);
            }
            String json = root.toString();
            if (!dir.isDirectory() && !dir.mkdirs() && !dir.isDirectory()) return;
            File target = new File(dir, HookStatusFile.fileName(sProcess));
            File tmp = new File(dir, target.getName() + ".tmp");
            Files.write(tmp.toPath(), json.getBytes(StandardCharsets.UTF_8));
            Files.move(tmp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING);
        } catch (Throwable ignored) {
            // Storage may be locked this early in boot; the next event writes again.
        }
    }

    private static String bootId() {
        try {
            return new String(Files.readAllBytes(new File("/proc/sys/kernel/random/boot_id").toPath()),
                StandardCharsets.UTF_8).trim();
        } catch (Throwable unavailable) {
            return "";
        }
    }
}
