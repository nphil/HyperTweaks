package com.sevtinge.hyperceiler.libhook.rules.systemframework.lights;

import android.content.Context;
import android.service.notification.StatusBarNotification;

import android.util.Log;
import com.sevtinge.hyperceiler.features.notiflight.ColorChoice;
import com.sevtinge.hyperceiler.libhook.base.BaseHook;

import java.lang.reflect.Constructor;

import io.github.lingqiqi5211.ezhooktool.xposed.common.HookParam;
import io.github.lingqiqi5211.ezhooktool.xposed.java.IMethodHook;

/**
 * Notification light: the RGB LED next to the front camera lights for every app's notifications and
 * for the battery. Android's light requests are taken over by {@link LedEngine}; this class only
 * hooks them and picks each notification's colour.
 */
public class NotificationLight extends BaseHook {
    private static final String TAG = "HyperTweaks";
    private static final String LIGHT_IMPL = "com.android.server.lights.MiuiLightsService$LightImpl";
    private static final String LIGHT_IMPL_HYPER = "com.android.server.lights.HyperLightsService$LightImpl";
    private static final String RECORD = "com.android.server.notification.NotificationRecord";
    private static final String ATTENTION = "com.android.server.notification.NotificationAttentionHelper";
    private static final int LIGHT_BATTERY = 3;
    private static final int LIGHT_NOTIFICATION = 4;
    private static final int LIGHT_ATTENTION = 5;

    private static final ThreadLocal<Boolean> SCREEN_FLIPPED = new ThreadLocal<>();
    private static Constructor<?> lightConstructor;
    private static int requestsLogged;

    @Override
    public void init() {
        // Every request for the battery, notification and attention lights goes to the engine.
        IMethodHook requests = new IMethodHook() {
            @Override
            public void before(HookParam param) {
                try {
                    boolean master = LightPrefs.master();
                    if (requestsLogged < 40) {
                        requestsLogged++;
                        Log.i(TAG, "notification light: request id=" + getIntField(param.getThisObject(), "mId")
                            + " color=" + Integer.toHexString((Integer) param.getArgs()[0]) + " master=" + master);
                    }
                    if (!master) {
                        return;
                    }
                    int id = getIntField(param.getThisObject(), "mId");
                    if (id != LIGHT_BATTERY && id != LIGHT_NOTIFICATION && id != LIGHT_ATTENTION) {
                        return;
                    }
                    LedEngine engine = LedEngine.get();
                    if (engine == null) {
                        Log.w(TAG, "notification light: no system context yet, request left to Android");
                        return;
                    }
                    Object[] a = param.getArgs();
                    engine.submit(id, (Integer) a[0], (Integer) a[1], (Integer) a[2], (Integer) a[3]);
                    param.setResult(null);
                } catch (Throwable t) {
                    Log.w(TAG, "notification light: request hook failed: " + t);
                }
            }
        };
        // The system picks one of two light services at boot (an RGB strip device gets the Hyper one); hook both.
        findAndHookMethod(LIGHT_IMPL, "setLightLocked", int.class, int.class, int.class, int.class, int.class, requests);
        findAndHookMethod(LIGHT_IMPL_HYPER, "setLightLocked", int.class, int.class, int.class, int.class, int.class, requests);

        // Each notification's colour: yours for that app, else the app's, else its icon's, else the accent.
        findAndHookMethod(RECORD, "getLight", new IMethodHook() {
            @Override
            public void after(HookParam param) {
                try {
                    if (LightPrefs.master()) {
                        recolor(param);
                    }
                } catch (Throwable t) {
                    Log.w(TAG, "notification light: colour hook failed: " + t);
                }
            }
        });

        // "Also while the screen is on": Android only lights the LED with the screen off.
        findAndHookMethod(ATTENTION, "updateLightsLocked", new IMethodHook() {
            @Override
            public void before(HookParam param) {
                try {
                    Object helper = param.getThisObject();
                    if (LightPrefs.master() && LightPrefs.showWhileScreenOn() && getBooleanField(helper, "mScreenOn")) {
                        setBooleanField(helper, "mScreenOn", false);
                        SCREEN_FLIPPED.set(Boolean.TRUE);
                    }
                } catch (Throwable t) {
                    Log.w(TAG, "notification light: screen hook failed: " + t);
                }
            }

            @Override
            public void after(HookParam param) {
                if (SCREEN_FLIPPED.get() != null) {
                    SCREEN_FLIPPED.remove();
                    setBooleanField(param.getThisObject(), "mScreenOn", true);
                }
            }
        });
    }

    private static void recolor(HookParam param) throws Throwable {
        Object light = param.getResult();
        if (light == null) {
            return;
        }
        StatusBarNotification sbn = (StatusBarNotification) getObjectField(param.getThisObject(), "sbn");
        Context context = LedEngine.systemContext();
        if (sbn == null || context == null) {
            return;
        }
        String pkg = sbn.getPackageName();
        int requested = getIntField(light, "color");
        Integer override = LightPrefs.apps().get(pkg);
        int systemDefault = IconColors.systemDefault();
        // The icon is only looked at when nothing before it in the order decided the colour.
        int icon = override == null && (requested & 0xFFFFFF) == (systemDefault & 0xFFFFFF)
            ? IconColors.dominant(context, pkg) : 0;
        int chosen = ColorChoice.choose(override, requested, systemDefault, icon, IconColors.accent(context));
        if (chosen == requested) {
            return;
        }
        param.setResult(newLight(light, chosen, getIntField(light, "onMs"), getIntField(light, "offMs")));
    }

    private static Object newLight(Object like, int color, int onMs, int offMs) throws Throwable {
        Constructor<?> c = lightConstructor;
        if (c == null) {
            c = like.getClass().getDeclaredConstructor(int.class, int.class, int.class);
            c.setAccessible(true);
            lightConstructor = c;
        }
        return c.newInstance(color, onMs, offMs);
    }
}
