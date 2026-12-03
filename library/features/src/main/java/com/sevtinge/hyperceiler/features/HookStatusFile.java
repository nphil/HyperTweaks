package com.sevtinge.hyperceiler.features;

import com.google.gson.JsonObject;

/** The status file a hooked process writes about itself, and where it goes. */
public final class HookStatusFile {
    public static final int VERSION = 1;
    public static final String PREFIX = "hypertweaks-status-";
    public static final String SUFFIX = ".json";

    private HookStatusFile() {
    }

    /** File name for one process; ':' and other odd characters of process names become '_'. */
    public static String fileName(String process) {
        return PREFIX + process.replaceAll("[^A-Za-z0-9._-]", "_") + SUFFIX;
    }

    /**
     * Header plus the model's content. {@code startElapsedMs}, {@code bootId} and the module build
     * let a reader tell a file from an earlier process or boot from a current one.
     */
    public static JsonObject build(HookStatusModel model, String process, String pkg, int pid,
                                   long startElapsedMs, String bootId, String moduleApk,
                                   long moduleApkMtime, long writtenAtMs) {
        JsonObject root = new JsonObject();
        root.addProperty("version", VERSION);
        root.addProperty("process", process);
        root.addProperty("package", pkg);
        root.addProperty("pid", pid);
        root.addProperty("startElapsedMs", startElapsedMs);
        root.addProperty("bootId", bootId);
        root.addProperty("moduleApk", moduleApk);
        root.addProperty("moduleApkMtime", moduleApkMtime);
        root.addProperty("writtenAtMs", writtenAtMs);
        model.toJson().entrySet().forEach(e -> root.add(e.getKey(), e.getValue()));
        return root;
    }
}
