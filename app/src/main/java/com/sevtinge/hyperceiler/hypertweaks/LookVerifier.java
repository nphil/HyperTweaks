package com.sevtinge.hyperceiler.hypertweaks;

import android.content.Context;
import android.os.Build;
import android.util.Log;

import com.sevtinge.hyperceiler.common.utils.PrefsBridge;
import com.sevtinge.hyperceiler.features.look.LookGate;
import com.sevtinge.hyperceiler.features.look.LookSwitches;
import com.sevtinge.hyperceiler.features.look.StyleTable;

import java.io.File;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

/**
 * S1 half (a): hashes the target APKs of this build's style table on a background thread and stores the
 * "verified" record (path, size, time) that the hooked process compares with, without reading the file.
 * No table for this OS build, or any digest that differs, stores an empty record: nothing is applied.
 */
public final class LookVerifier {
    private static final String TAG = "HyperTweaks.LookVerify";
    private static final String[] SURFACES = {"settings"};

    private LookVerifier() {
    }

    public static void verifyAsync(Context context) {
        Thread t = new Thread(() -> {
            Context app = null;
            for (int i = 0; i < 50 && app == null; i++) {
                app = context.getApplicationContext();
                if (app == null) {
                    try {
                        Thread.sleep(200);
                    } catch (InterruptedException stop) {
                        return;
                    }
                }
            }
            if (app == null) {
                app = context;
            }
            for (String surface : SURFACES) {
                String record = "";
                try {
                    String os = osBuild();
                    try (InputStreamReader r = new InputStreamReader(
                        app.getAssets().open("hypertweaks/look/" + os + "-" + surface + ".json"), StandardCharsets.UTF_8)) {
                        StyleTable table = StyleTable.parse(r);
                        String v = LookGate.verify(table, path -> new File(path).toPath());
                        record = v == null ? "" : v;
                    }
                } catch (Throwable noTableOrUnreadable) {
                    Log.w(TAG, "verify failed", noTableOrUnreadable);
                    Log.w(TAG, "stage: os=" + osBuild());
                    record = "";
                }
                String key = LookSwitches.recordKey(surface);
                try {
                    if (!record.equals(PrefsBridge.getString(key, ""))) {
                        PrefsBridge.putByApp(key, record);
                    }
                    Log.i(TAG, surface + " record " + (record.isEmpty() ? "empty" : "stored"));
                } catch (Throwable err) {
                    Log.w(TAG, "could not store the record", err);
                }
            }
        }, "hypertweaks-look-verify");
        t.setDaemon(true);
        t.setPriority(Thread.MIN_PRIORITY);
        t.start();
    }

    private static String osBuild() {
        return Build.VERSION.INCREMENTAL;
    }
}
