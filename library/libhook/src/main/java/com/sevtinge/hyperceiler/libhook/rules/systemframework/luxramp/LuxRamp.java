package com.sevtinge.hyperceiler.libhook.rules.systemframework.luxramp;

import android.util.Log;

import com.sevtinge.hyperceiler.features.luxramp.DimMap;
import com.sevtinge.hyperceiler.features.luxramp.LuxCurve;
import com.sevtinge.hyperceiler.libhook.base.BaseHook;

import io.github.lingqiqi5211.ezhooktool.xposed.common.HookParam;
import io.github.lingqiqi5211.ezhooktool.xposed.java.IMethodHook;

/**
 * LuxRamp: own auto-brightness curve, finer and dimmer super-dim, and Xiaomi's sunlight band opened by the curve.
 * H1 replaces the lux-to-brightness result, H2 opens Xiaomi's sunlight gate (all its other limits stay: thermal, low power),
 * H3 remaps the value on its way to the panel. With the switch off every hook returns at once.
 */
public class LuxRamp extends BaseHook {
    private static final String TAG = "HyperTweaks";
    private static final String ABC_IMPL = "com.android.server.display.AutomaticBrightnessControllerImpl";
    private static final String ABC = "com.android.server.display.AutomaticBrightnessController";
    private static final String HBM = "com.android.server.display.HighBrightnessModeController";
    private static final String BACKLIGHT = "com.android.server.display.LocalDisplayAdapter$BacklightAdapter";

    @Override
    public void init() {
        // the display service classes (DisplayTransformManager, LocalServices) are only visible through the loader that hooks use
        LuxRampEngine.setServerLoader(getClassLoader());
        // H1: the curve. Result is the system brightness (0..1) for this ambient light.
        findAndHookMethod(ABC_IMPL, "getCustomBrightness", float.class, String.class, int.class, float.class, float.class,
            boolean.class, new IMethodHook() {
                @Override
                public void after(HookParam param) {
                    try {
                        LuxRampPrefs.Config c = LuxRampPrefs.get();
                        if (!c.on) {
                            return;
                        }
                        float lux = (Float) param.getArgs()[0];
                        LuxRampEngine e = LuxRampEngine.get();
                        if (e == null || !(lux >= 0f) || Float.isInfinite(lux)) {
                            return;
                        }
                        LuxRampLearner l = e.learner();
                        if (c.learn) {
                            l.noteLux(lux);
                        }
                        if (!l.shapes(c)) {
                            return;
                        }
                        float nits = l.nits(c, lux);
                        param.setResult(DimMap.brightness(nits, c.floorNits));
                        e.noteLux(lux, nits);
                    } catch (Throwable t) {
                        Log.w(TAG, "luxramp: curve hook failed: " + t);
                    }
                }
            });

        // H2: Xiaomi's sunlight gate (lux >= minimumLux) opens as soon as the curve asks for more than the normal maximum.
        findAndHookMethod(HBM, "onAmbientLuxChange", float.class, new IMethodHook() {
            @Override
            public void before(HookParam param) {
                try {
                    LuxRampPrefs.Config c = LuxRampPrefs.get();
                    LuxRampEngine e = LuxRampEngine.get();
                    if (!c.on || e == null || !e.learner().shapes(c)) {
                        return;
                    }
                    Object data = getObjectField(param.getThisObject(), "mHbmData");
                    if (data == null) {
                        return;
                    }
                    float min = getFloatField(data, "minimumLux");
                    float lux = (Float) param.getArgs()[0];
                    if (lux < min && e.learner().nits(c, lux) > LuxCurve.NITS_NORMAL_MAX) {
                        param.getArgs()[0] = min;
                    }
                } catch (Throwable t) {
                    Log.w(TAG, "luxramp: sunlight hook failed: " + t);
                }
            }
        });

        // H3: the last step before the panel. Only the super-dim zone is touched; above the knee the values pass unchanged.
        findAndHookMethod(BACKLIGHT, "setBacklight", float.class, float.class, float.class, float.class, boolean.class,
            new IMethodHook() {
                @Override
                public void before(HookParam param) {
                    try {
                        LuxRampPrefs.Config c = LuxRampPrefs.get();
                        LuxRampEngine e = LuxRampEngine.get();
                        if (e == null) {
                            return;
                        }
                        Object[] a = param.getArgs();
                        float sdr = (Float) a[0];
                        float sdrNits = (Float) a[1];
                        float b = (Float) a[2];
                        float nits = (Float) a[3];
                        float panel = nits;
                        if (!c.on || !DimMap.zoneActive(c.floorNits)) {
                            e.requestScale(1f);
                            return;
                        }
                        float stock = DimMap.stockNits(b);
                        if (b > 0f && b < DimMap.KNEE && stock > 0f) {
                            float k = DimMap.nits(b, c.floorNits) / stock;
                            a[3] = nits * k;
                            panel = nits * k;
                            a[2] = DimMap.backlight(b, c.floorNits);
                            e.noteRaw((int) (((Float) a[2]) * DimMap.RAW_MAX));
                        } else if (b >= DimMap.KNEE) {
                            e.noteRaw((int) (b * DimMap.RAW_MAX));
                        }
                        if (sdr > 0f && sdr < DimMap.KNEE && DimMap.stockNits(sdr) > 0f) {
                            a[1] = sdrNits * DimMap.nits(sdr, c.floorNits) / DimMap.stockNits(sdr);
                            a[0] = DimMap.backlight(sdr, c.floorNits);
                        }
                        e.notePanel(panel);
                        e.requestScale(DimMap.scale(b, c.floorNits));
                    } catch (Throwable t) {
                        Log.w(TAG, "luxramp: backlight hook failed: " + t);
                    }
                }
            });

        hookLearning();

        // Start the engine (settings reader) as soon as system_server has a context.
        Thread starter = new Thread(() -> {
            for (int i = 0; i < 240; i++) {
                try {
                    if (LuxRampEngine.get() != null) {
                        return;
                    }
                    Thread.sleep(500);
                } catch (Throwable t) {
                    return;
                }
            }
        }, "HyperTweaks-luxramp-start");
        starter.setDaemon(true);
        starter.start();
    }

    /**
     * Smart learning hooks. Capture: the one place the controller is told the user moved the slider in auto mode
     * ({@code configure} with userChangedBrightness), so the move is held at once and recorded when the slider settles.
     * Neutralising Android's own learning, only while ours is on: the controller no longer teaches Xiaomi's per-user model
     * ({@code setScreenBrightnessByUser}) nor the stock mapper's user data point ({@code addUserDataPoint}), so the curve
     * the user sees is ours alone and nothing else bends it in the background.
     */
    private void hookLearning() {
        try {
            hookAllMethods(ABC, "configure", new IMethodHook() {
                @Override
                public void before(HookParam param) {
                    try {
                        Object[] a = param.getArgs();
                        if (a.length != 10 || !(a[0] instanceof Integer) || (Integer) a[0] != 1 || !Boolean.TRUE.equals(a[3])) {
                            return;
                        }
                        LuxRampPrefs.Config c = LuxRampPrefs.get();
                        LuxRampEngine e = LuxRampEngine.get();
                        Object self = param.getThisObject();
                        if (!c.on || e == null || !getBooleanField(self, "mAmbientLuxValid")) {
                            return;
                        }
                        e.learner().onUserMove(c, getFloatField(self, "mAmbientLux"), (Float) a[2]);
                    } catch (Throwable t) {
                        Log.w(TAG, "luxramp: capture hook failed: " + t);
                    }
                }
            });
        } catch (Throwable t) {
            Log.w(TAG, "luxramp: capture hook not installed: " + t);
        }
        skipWhileLearning(ABC_IMPL, "setScreenBrightnessByUser");
        skipWhileLearning("com.android.server.display.BrightnessMappingStrategy$PhysicalMappingStrategy", "addUserDataPoint");
        skipWhileLearning("com.android.server.display.BrightnessMappingStrategy$SimpleMappingStrategy", "addUserDataPoint");
    }

    private void skipWhileLearning(String className, String method) {
        try {
            hookAllMethods(className, method, new IMethodHook() {
                @Override
                public void before(HookParam param) {
                    try {
                        if (LuxRampPrefs.get().learn) {
                            param.setResult(null);
                        }
                    } catch (Throwable t) {
                        Log.w(TAG, "luxramp: " + method + " hook failed: " + t);
                    }
                }
            });
        } catch (Throwable t) {
            Log.w(TAG, "luxramp: " + className + "." + method + " not hooked: " + t);
        }
    }
}
