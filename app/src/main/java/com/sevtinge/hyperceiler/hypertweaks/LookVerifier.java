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
import com.sevtinge.hyperceiler.features.look.DesignPack;
import com.sevtinge.hyperceiler.features.look.LookGate;
import com.sevtinge.hyperceiler.features.look.LookRecordSet;
import com.sevtinge.hyperceiler.features.look.LookSwitches;
import com.sevtinge.hyperceiler.features.look.PackValues;
import com.sevtinge.hyperceiler.features.look.PulldownStrength;
import com.sevtinge.hyperceiler.features.look.SlotList;
import com.sevtinge.hyperceiler.features.look.StyleTable;
import com.sevtinge.hyperceiler.features.look.TableComposer;

import org.json.JSONObject;

import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * S1 half (a): while the look is switched on, hashes the target APKs of this build's style table on a background thread and
 * stores the ready bundles (fingerprint plus finished resource table of every table of a process, as one record set) that the hooked
 * process maps without any other work.
 * Runs on enable, on a change of the look switches, after boot and when a package is replaced; does nothing while the look is off.
 * No table for this OS build, or any digest that differs, stores an empty bundle: nothing is applied.
 *
 * The table is composed here from the build's name map (which of Xiaomi's resources carry which slot) and the chosen design pack (the
 * slot's value); the pack's painter values travel in the bundle (LOOK section 11). The pack's expected values are also written to
 * {@code pack-expect.json} in the app's files, for the check scripts.
 */
public final class LookVerifier {
    private static final String TAG = "HyperTweaks.LookVerify";
    /** The apps that show the look; each has one or more tables (SystemUI: itself and the plugin APK it hosts). */
    private static final List<String> HOSTS = List.of(LookSwitches.SETTINGS, LookSwitches.SYSTEMUI, LookSwitches.HOME, LookSwitches.SECURITY, LookSwitches.CHOOSER);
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
        boolean any = false;
        for (String host : HOSTS) {
            try {
                Set<String> layers = LookSwitches.activeLayers(host, PrefsBridge::getBoolean);
                if (layers.isEmpty()) {
                    continue;
                }
                any = true;
                Set<String> surfaces = LookSwitches.activeSurfaces(host, PrefsBridge::getBoolean);
                store(context, host, layers, surfaces);
            } catch (Throwable err) {
                Log.w(TAG, "could not store the bundle of " + host, err);
            }
        }
        if (any) {
            try {
                writeExpect(context);
            } catch (Throwable err) {
                Log.w(TAG, "could not write pack-expect.json", err);
            }
        }
    }

    /** The pack the user chose ({@link LookSwitches#DEFAULT_PACK} until they choose another). */
    private static String packId() {
        return PrefsBridge.getString("look_pack", LookSwitches.DEFAULT_PACK);
    }

    private static DesignPack loadPack(Context context, String id) throws IOException {
        try (InputStreamReader r = new InputStreamReader(
            context.getAssets().open("hypertweaks/look/packs/" + id + "/pack.json"), StandardCharsets.UTF_8)) {
            return DesignPack.parse(r);
        }
    }

    /**
     * What the pack says the screen shows (row height, radii, text sizes, Control Center sizes), as numbers in dp, sp and px-free units, so
     * the check scripts compare the tablet against the pack instead of numbers of their own. Written only when it changed; a slot the
     * build's name maps do not name is listed under {@code unnamed} (reported, not an error).
     */
    private static void writeExpect(Context context) throws Exception {
        String id = packId();
        DesignPack pack = loadPack(context, id);
        String os = Build.VERSION.INCREMENTAL;
        List<StyleTable> maps = new ArrayList<>();
        for (String host : HOSTS) {
            for (LookSwitches.Target t : LookSwitches.targets(host)) {
                try (InputStreamReader r = new InputStreamReader(
                    context.getAssets().open("hypertweaks/look/" + os + "-" + t.table() + ".json"), StandardCharsets.UTF_8)) {
                    maps.add(StyleTable.parse(r));
                }
            }
        }
        JSONObject out = new JSONObject();
        out.put("pack", pack.id);
        out.put("name", pack.name);
        out.put("os", os);
        out.put("expect", JSONObject.wrap(pack.resolvedExpect(SlotList.ENGINE)));
        List<String> unnamed = TableComposer.unnamed(SlotList.ENGINE, maps);
        out.put("unnamed", JSONObject.wrap(unnamed));
        if (!unnamed.isEmpty()) {
            Log.i(TAG, "slots with no name on this build: " + unnamed);
        }
        File dir = context.createDeviceProtectedStorageContext().getFilesDir();
        File file = new File(dir, "pack-expect.json");
        String text = out.toString(1) + "\n";
        if (file.isFile() && new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8).equals(text)) {
            return;
        }
        if (!dir.isDirectory() && !dir.mkdirs()) {
            return;
        }
        File tmp = new File(dir, "pack-expect.json.tmp");
        Files.write(tmp.toPath(), text.getBytes(StandardCharsets.UTF_8));
        if (!tmp.renameTo(file)) {
            tmp.delete();
        }
    }

    /** The record set of one host: every table of its process, composed from one pack and stored as a single value. */
    private static void store(Context context, String host, Set<String> layers, Set<String> surfaces) {
        List<LookSwitches.Target> targets = LookSwitches.targets(host, surfaces);
        String json = "";
        try {
            json = prepareSet(context, targets, layers, surfaces);
        } catch (Throwable noTableOrUnreadable) {
            Log.w(TAG, "verify failed", noTableOrUnreadable);
        }
        String key = LookSwitches.setKey(host);
        if (!json.equals(PrefsBridge.getString(key, ""))) {
            PrefsBridge.putByApp(key, json);
        }
        // Records of earlier versions (one per table, no pack): the set replaces them, and a process never reads both.
        for (LookSwitches.Target t : LookSwitches.targets(host)) {
            if (!PrefsBridge.getString(LookSwitches.recordKey(t.table()), "").isEmpty()) {
                PrefsBridge.putByApp(LookSwitches.recordKey(t.table()), "");
            }
        }
        Log.i(TAG, host + " records " + (json.isEmpty() ? "empty" : "stored, " + json.length() + " chars"));
    }

    private static String asset(Context context, String path) throws IOException {
        try (java.io.InputStream in = context.getAssets().open(path)) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    /**
     * Composes and verifies every table of the host and returns them as one record set; empty when any table is missing, the pack does not
     * fit this build, or any APK differs (nothing is then applied in that process). The revision stored with the tables is a checksum of
     * everything they were composed from.
     */
    private static String prepareSet(Context context, List<LookSwitches.Target> targets, Set<String> layers, Set<String> surfaces) throws Exception {
        String os = Build.VERSION.INCREMENTAL;
        String packId = packId();
        String packText = asset(context, "hypertweaks/look/packs/" + packId + "/pack.json");
        String frameworkText = asset(context, "hypertweaks/look/" + os + "-framework.json");
        java.util.zip.CRC32 revision = new java.util.zip.CRC32();
        // B12g: the pull-down sliders change the pack's numbers; the checksum carries them so a change of a slider is a new record.
        boolean pulldown = PrefsBridge.getBoolean(LookSwitches.ITEM_PULLDOWN) && (surfaces.contains("shade") || surfaces.contains("cc"));
        int blur = pulldown ? PulldownStrength.clamp(PrefsBridge.getInt(LookSwitches.PULLDOWN_BLUR, PulldownStrength.DEFAULT)) : PulldownStrength.DEFAULT;
        int tint = pulldown ? PulldownStrength.clamp(PrefsBridge.getInt(LookSwitches.PULLDOWN_TINT, PulldownStrength.DEFAULT)) : PulldownStrength.DEFAULT;
        for (String part : List.of(packId, packText, frameworkText, "pulldown:" + blur + ":" + tint)) {
            revision.update(part.getBytes(StandardCharsets.UTF_8));
        }
        List<String> mapTexts = new ArrayList<>();
        for (LookSwitches.Target t : targets) {
            String text = asset(context, "hypertweaks/look/" + os + "-" + t.table() + ".json");
            mapTexts.add(text);
            revision.update(text.getBytes(StandardCharsets.UTF_8));
        }
        String gen = Long.toHexString(revision.getValue());
        DesignPack pack = DesignPack.parse(new StringReader(packText));
        Map<String, String> framework = TableComposer.parseFramework(new StringReader(frameworkText));
        List<String> problems = pack.validate(SlotList.ENGINE, framework);
        if (!problems.isEmpty()) {
            Log.w(TAG, "pack " + packId + " does not fit this build, nothing is applied: " + problems);
            return "";
        }
        if (pulldown) {
            PulldownStrength.apply(pack, blur, tint);
        }
        PackValues painterValues = PackValues.deliver(pack, SlotList.ENGINE, framework);
        Map<String, String> bundles = new LinkedHashMap<>();
        for (int i = 0; i < targets.size(); i++) {
            LookSwitches.Target t = targets.get(i);
            StyleTable table = StyleTable.parse(new StringReader(mapTexts.get(i)));
            problems = TableComposer.compose(table, pack, SlotList.ENGINE, framework);
            if (!problems.isEmpty()) {
                Log.w(TAG, t.table() + ": pack " + packId + " does not fit this build, nothing is applied: " + problems);
                return "";
            }
            String bundle = bundle(context, t, table, layers, surfaces, packId, painterValues, gen);
            if (bundle == null) {
                return "";
            }
            bundles.put(t.table(), bundle);
        }
        return LookRecordSet.encode(packId, gen, bundles);
    }

    private static String bundle(Context context, LookSwitches.Target t, StyleTable table, Set<String> layers, Set<String> surfaces,
                                 String packId, PackValues painterValues, String gen) throws Exception {
        PackageInfo pi = context.getPackageManager().getPackageInfo(t.apkPackage(), 0);
        ApplicationInfo ai = pi.applicationInfo;
        List<String> installed = new ArrayList<>();
        installed.add(ai.sourceDir);
        if (ai.splitSourceDirs != null) {
            installed.addAll(List.of(ai.splitSourceDirs));
        }
        return LookGate.prepare(table, layers, surfaces, path -> new File(path).toPath(), installed, pi.lastUpdateTime, packId, painterValues, gen);
    }
}
