package com.sevtinge.hyperceiler.hypertweaks;

import android.content.Context;
import android.content.res.Resources;

import com.sevtinge.hyperceiler.common.utils.PrefsBridge;
import com.sevtinge.hyperceiler.features.Feature;
import com.sevtinge.hyperceiler.features.FeatureKind;
import com.sevtinge.hyperceiler.features.FeatureReconciler;
import com.sevtinge.hyperceiler.features.FeatureRegistry;
import com.sevtinge.hyperceiler.features.FeatureVisibility;
import com.sevtinge.hyperceiler.features.HookKeyIndex;
import com.sevtinge.hyperceiler.libhook.utils.api.DeviceHelper;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * The app process's view of the feature registry: which features exist, which the user may see, and
 * the upstream screens they point at. The registry and hook-key list are packaged assets; if either
 * is unreadable that is a broken build, so loading fails loudly instead of showing everything.
 */
public final class FeatureRuntime {
    /** Preference (without prefix) behind "Show untested features". App-only: no hook reads it. */
    public static final String SHOW_UNTESTED_KEY = "hypertweaks_show_untested";

    private static final String REGISTRY_ASSET = "hypertweaks/features.json";
    private static final String HOOK_KEYS_ASSET = "hypertweaks/hook_keys.json";

    // One thread, so two reconciles (app start, then a flip of "Show untested") never interleave.
    private static final ExecutorService RECONCILER = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "hypertweaks-reconcile");
        t.setDaemon(true);
        return t;
    });

    private static FeatureRuntime sInstance;

    private final Context appContext;
    private final FeatureRegistry registry;
    private final HookKeyIndex hookKeys;
    private final Map<Integer, ScreenXml> screens = new ConcurrentHashMap<>();

    private FeatureRuntime(Context appContext) {
        this.appContext = appContext;
        this.registry = FeatureRegistry.parse(asset(appContext, REGISTRY_ASSET));
        this.hookKeys = HookKeyIndex.parse(asset(appContext, HOOK_KEYS_ASSET));
    }

    public static synchronized FeatureRuntime get(Context context) {
        if (sInstance == null) {
            sInstance = new FeatureRuntime(context.getApplicationContext());
        }
        return sInstance;
    }

    private static Reader asset(Context context, String name) {
        try {
            InputStream in = context.getAssets().open(name);
            return new InputStreamReader(in, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException("Missing packaged asset " + name, e);
        }
    }

    public FeatureRegistry registry() {
        return registry;
    }

    public boolean showUntested() {
        return PrefsBridge.getBoolean(SHOW_UNTESTED_KEY, false);
    }

    public FeatureVisibility visibility() {
        return visibility(showUntested());
    }

    public FeatureVisibility visibility(boolean showUntested) {
        return new FeatureVisibility(registry, showUntested, DeviceHelper.System.getHyperOSVersion(),
            this::isPackageEnabled);
    }

    /** False when the package is missing or disabled; read on every call so unfreezing shows its features again. */
    private boolean isPackageEnabled(String pkg) {
        try {
            return appContext.getPackageManager().getApplicationInfo(pkg, 0).enabled;
        } catch (android.content.pm.PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    /** Resource id of an upstream preference XML by name, e.g. {@code home_recent}. */
    public int xmlResId(String name) {
        int id = appContext.getResources().getIdentifier(name, "xml", appContext.getPackageName());
        if (id == 0) {
            throw new IllegalStateException("Registry names a preference XML that is not packaged: " + name);
        }
        return id;
    }

    /** True when the preference XML is packaged; a section page skips a feature whose XML is missing. */
    public boolean hasXml(String name) {
        return name != null && appContext.getResources().getIdentifier(name, "xml", appContext.getPackageName()) != 0;
    }

    public ScreenXml screenXml(String name) {
        int id = xmlResId(name);
        return screens.computeIfAbsent(id, k -> ScreenXml.parse(appContext.getResources(), k));
    }

    public Feature.Kind kindOf(Feature feature) {
        return FeatureKind.of(feature, screenXml(feature.screen().xml()).index(), registry);
    }

    /** Title of a section, from the string resource named in the registry. */
    public String sectionTitle(Resources res, String sectionId) {
        String name = registry.sections().stream().filter(s -> s.id().equals(sectionId)).findFirst()
            .orElseThrow(() -> new IllegalArgumentException("Unknown section " + sectionId)).title();
        int id = res.getIdentifier(name, "string", appContext.getPackageName());
        if (id == 0) {
            throw new IllegalStateException("Section title string is not packaged: " + name);
        }
        return res.getString(id);
    }

    /**
     * Brings the stored settings in line with what is visible (hidden means off). Runs off the main
     * thread. {@code showUntested} is passed in because the switch calls this before it is stored.
     */
    public void reconcileAsync(boolean showUntested) {
        RECONCILER.execute(() -> FeatureReconciler.reconcile(
            visibility(showUntested), hookKeys, new PrefsBridgeStore(), new DisplacedPrefs(appContext)));
    }
}
