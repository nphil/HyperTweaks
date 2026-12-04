package com.sevtinge.hyperceiler.hypertweaks;

import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.os.Build;
import android.util.Log;

import com.sevtinge.hyperceiler.common.utils.PrefsBridge;
import com.sevtinge.hyperceiler.features.look.LookGate;
import com.sevtinge.hyperceiler.features.look.LookSwitches;
import com.sevtinge.hyperceiler.features.look.StyleTable;

import java.io.File;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * S1 half (a): while the look is switched on, hashes the target APKs of this build's style table on a background thread and
 * stores the ready bundle (fingerprint plus finished resource table) that the hooked process maps without any other work.
 * Runs on enable, on a change of the look switches, after boot and when a package is replaced; does nothing while the look is off.
 * No table for this OS build, or any digest that differs, stores an empty bundle: nothing is applied.
 */
public final class LookVerifier {
    private static final String TAG = "HyperTweaks.LookVerify";
    /** The apps that show the look; each has one or more tables (SystemUI: itself and the plugin APK it hosts). */
    private static final List<String> HOSTS = List.of(LookSwitches.SETTINGS, LookSwitches.SYSTEMUI);
    private static final ExecutorService POOL = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "hypertweaks-look-verify");
        t.setDaemon(true);
        t.setPriority(Thread.MIN_PRIORITY);
        return t;
    });
    private static SharedPreferences.OnSharedPreferenceChangeListener listener;
    private static boolean packageWatch;

    private LookVerifier() {
    }

    /** Called once per app process: starts the verification if the look is on and watches for later changes. */
    public static void start(Context context) {
        Context app = context.getApplicationContext() != null ? context.getApplicationContext() : context;
        POOL.execute(() -> {
            try {
                SharedPreferences prefs = PrefsBridge.getSharedPreferences();
                synchronized (LookVerifier.class) {
                    if (listener == null && prefs != null) {
                        listener = (p, key) -> {
                            if (key != null && key.contains("look_") && !key.contains(LookSwitches.RECORD_PREFIX)) {
                                verifyIfOn(app);
                            }
                        };
                        prefs.registerOnSharedPreferenceChangeListener(listener);
                    }
                    if (!packageWatch) {
                        packageWatch = true;
                        IntentFilter f = new IntentFilter(Intent.ACTION_PACKAGE_REPLACED);
                        f.addDataScheme("package");
                        app.registerReceiver(new android.content.BroadcastReceiver() {
                            @Override
                            public void onReceive(Context c, Intent i) {
                                if (i.getData() != null && isTargetPackage(i.getData().getSchemeSpecificPart())) {
                                    verifyIfOn(app);
                                }
                            }
                        }, f);
                    }
                }
            } catch (Throwable err) {
                Log.w(TAG, "could not watch the look switches", err);
            }
        });
        verifyIfOn(app);
    }

    /** Entry for the boot and module-update receiver (it has no application context set up). */
    public static void verifyIfOn(Context context) {
        POOL.execute(() -> run(context));
    }

    private static boolean isTargetPackage(String pkg) {
        for (String host : HOSTS) {
            for (LookSwitches.Target t : LookSwitches.targets(host)) {
                if (t.apkPackage().equals(pkg)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static void run(Context context) {
        for (String host : HOSTS) {
            try {
                Set<String> layers = LookSwitches.activeLayers(host, PrefsBridge::getBoolean);
                if (layers.isEmpty()) {
                    continue;
                }
                Set<String> surfaces = LookSwitches.activeSurfaces(host, PrefsBridge::getBoolean);
                for (LookSwitches.Target t : LookSwitches.targets(host, surfaces)) {
                    store(context, t, layers, surfaces);
                }
            } catch (Throwable err) {
                Log.w(TAG, "could not store the bundle of " + host, err);
            }
        }
    }

    private static void store(Context context, LookSwitches.Target t, Set<String> layers, Set<String> surfaces) {
        String key = LookSwitches.recordKey(t.table());
        String json = "";
        try {
            json = prepare(context, t, layers, surfaces);
        } catch (Throwable noTableOrUnreadable) {
            Log.w(TAG, "verify failed", noTableOrUnreadable);
        }
        if (!json.equals(PrefsBridge.getString(key, ""))) {
            PrefsBridge.putByApp(key, json);
        }
        Log.i(TAG, t.table() + " bundle " + (json.isEmpty() ? "empty" : "stored, " + json.length() + " chars"));
    }

    private static String prepare(Context context, LookSwitches.Target t, Set<String> layers, Set<String> surfaces) throws Exception {
        PackageInfo pi = context.getPackageManager().getPackageInfo(t.apkPackage(), 0);
        ApplicationInfo ai = pi.applicationInfo;
        List<String> installed = new ArrayList<>();
        installed.add(ai.sourceDir);
        if (ai.splitSourceDirs != null) {
            installed.addAll(List.of(ai.splitSourceDirs));
        }
        String os = Build.VERSION.INCREMENTAL;
        try (InputStreamReader r = new InputStreamReader(
            context.getAssets().open("hypertweaks/look/" + os + "-" + t.table() + ".json"), StandardCharsets.UTF_8)) {
            StyleTable table = StyleTable.parse(r);
            String v = LookGate.prepare(table, layers, surfaces, path -> new File(path).toPath(), installed, pi.lastUpdateTime);
            return v == null ? "" : v;
        }
    }
}
