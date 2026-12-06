package com.sevtinge.hyperceiler.libhook.rules.systemframework.lights;

import android.app.Notification;
import android.app.Person;
import android.content.Context;
import android.os.Bundle;
import android.os.Parcelable;
import android.service.notification.StatusBarNotification;

import android.util.Log;
import com.sevtinge.hyperceiler.features.notiflight.BatteryNotices;
import com.sevtinge.hyperceiler.features.notiflight.ColorChoice;
import com.sevtinge.hyperceiler.features.notiflight.DndEffects;
import com.sevtinge.hyperceiler.features.notiflight.LedEffect;
import com.sevtinge.hyperceiler.features.notiflight.LightRules;
import com.sevtinge.hyperceiler.libhook.base.BaseHook;

import java.lang.reflect.Constructor;
import java.util.List;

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

    private static final ThreadLocal<Boolean> IN_CAN_SHOW = new ThreadLocal<>();
    private static final ThreadLocal<Boolean> SCREEN_FLIPPED = new ThreadLocal<>();

    /** The effect chosen for the notification whose light Android is about to set (same thread, right after getLight). */
    private static final class Pending {
        final int rgb;
        final LedEffect effect;

        Pending(int rgb, LedEffect effect) {
            this.rgb = rgb & 0xFFFFFF;
            this.effect = effect;
        }
    }

    private static final ThreadLocal<Pending> PENDING = new ThreadLocal<>();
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
                    Pending pending = PENDING.get();
                    LedEffect effect = id == LIGHT_NOTIFICATION && pending != null
                        && pending.rgb == ((Integer) a[0] & 0xFFFFFF) ? pending.effect : null;
                    engine.submit(id, (Integer) a[0], (Integer) a[1], (Integer) a[2], (Integer) a[3], effect);
                    param.setResult(null);
                } catch (Throwable t) {
                    Log.w(TAG, "notification light: request hook failed: " + t);
                }
            }
        };
        // The system picks one of two light services at boot (an RGB strip device gets the Hyper one); hook both.
        findAndHookMethod(LIGHT_IMPL, "setLightLocked", int.class, int.class, int.class, int.class, int.class, requests);
        findAndHookMethod(LIGHT_IMPL_HYPER, "setLightLocked", int.class, int.class, int.class, int.class, int.class, requests);

        // The engine (and with it the preview listener) must exist before the first light request: start it now.
        startEngineWhenReady();
        // "Ignore Do Not Disturb": Android drops the light of a notification whose suppressed visual effects carry the lights bit
        // (set for an intercepted notification); while canShowLightsLocked reads them, that one bit is cleared.
        try {
            hookAllMethods(ATTENTION, "canShowLightsLocked", new IMethodHook() {
                @Override
                public void before(HookParam param) {
                    IN_CAN_SHOW.set(Boolean.TRUE);
                }

                @Override
                public void after(HookParam param) {
                    IN_CAN_SHOW.remove();
                }
            });
            hookAllMethods(RECORD, "getSuppressedVisualEffects", new IMethodHook() {
                @Override
                public void after(HookParam param) {
                    try {
                        if (IN_CAN_SHOW.get() != null && LightPrefs.master()) {
                            int suppressed = (Integer) param.getResult();
                            int seen = DndEffects.forLightCheck(suppressed, LightPrefs.ignoreDnd());
                            if (seen != suppressed) {
                                param.setResult(seen);
                            }
                        }
                    } catch (Throwable t) {
                        Log.w(TAG, "notification light: dnd hook failed: " + t);
                    }
                }
            });
        } catch (Throwable t) {
            Log.w(TAG, "notification light: cannot hook the Do Not Disturb check: " + t);
        }

        // Each notification's effect: the rule for its contact, group or app, else the app's own request.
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

    /** system_server has no system context while its services are still being created: try again until it has. */
    private static void startEngineWhenReady() {
        Thread t = new Thread(() -> {
            for (int i = 0; i < 240; i++) {
                try {
                    if (LedEngine.get() != null) {
                        return;
                    }
                    Thread.sleep(500);
                } catch (InterruptedException e) {
                    return;
                } catch (Throwable e) {
                    Log.w(TAG, "notification light: engine start failed: " + e);
                    return;
                }
            }
        }, "HyperTweaks-led-start");
        t.setDaemon(true);
        t.start();
    }

    private static void recolor(HookParam param) throws Throwable {
        PENDING.remove();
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
        // Battery messages must not light the LED: the battery switches own the battery lights.
        android.app.NotificationChannel channel = (android.app.NotificationChannel)
            param.getThisObject().getClass().getMethod("getChannel").invoke(param.getThisObject());
        String channelId = channel == null ? null : channel.getId();
        if (BatteryNotices.is(pkg, channelId)) {
            param.setResult(null);
            return;
        }
        LightRules rules = LightPrefs.rules();
        LedEffect effect;
        if (rules.hasPeopleRules(pkg)) {
            Notification n = sbn.getNotification();
            Bundle extras = n == null ? null : n.extras;
            effect = rules.resolve(pkg, extras == null ? null : contactOf(n, extras), extras == null ? null : groupOf(extras));
        } else {
            effect = rules.resolve(pkg, null, null);
        }
        if (effect != null && effect.type == LedEffect.Type.NONE) {
            param.setResult(null); // "No light" for this one: Android then never asks for it
            return;
        }
        int requested = getIntField(light, "color");
        int systemDefault = IconColors.systemDefault();
        // The icon is only looked at when nothing before it in the order decided the colour.
        boolean ownColour = effect == null || effect.source == LedEffect.Source.OWN || effect.type == LedEffect.Type.APP;
        int icon = ownColour && (requested & 0xFFFFFF) == (systemDefault & 0xFFFFFF)
            ? IconColors.dominant(context, pkg) : 0;
        int chosen = ColorChoice.choose(requested, systemDefault, icon, IconColors.accent(context));
        if (effect != null) {
            PENDING.set(new Pending(chosen, effect));
        }
        if (chosen == requested) {
            return;
        }
        param.setResult(newLight(light, chosen, getIntField(light, "onMs"), getIntField(light, "offMs")));
    }

    /** Who a message is from: the last message's sender, else the first person on the notification, else a chat's title. */
    private static String contactOf(Notification n, Bundle extras) {
        try {
            Parcelable[] messages = extras.getParcelableArray(Notification.EXTRA_MESSAGES);
            if (messages != null && messages.length > 0) {
                List<Notification.MessagingStyle.Message> list =
                    Notification.MessagingStyle.Message.getMessagesFromBundleArray(messages);
                for (int i = list.size() - 1; i >= 0; i--) {
                    Person p = list.get(i).getSenderPerson();
                    CharSequence name = p != null ? p.getName() : list.get(i).getSender();
                    if (name != null && name.length() > 0) {
                        return name.toString();
                    }
                }
            }
            List<Parcelable> people = extras.getParcelableArrayList(Notification.EXTRA_PEOPLE_LIST);
            if (people != null) {
                for (Parcelable item : people) {
                    if (item instanceof Person) {
                        CharSequence name = ((Person) item).getName();
                        if (name != null && name.length() > 0) {
                            return name.toString();
                        }
                    }
                }
            }
            if (Notification.CATEGORY_MESSAGE.equals(n.category)) {
                CharSequence title = extras.getCharSequence(Notification.EXTRA_TITLE);
                return title == null ? null : title.toString();
            }
        } catch (Throwable t) {
            Log.w(TAG, "notification light: cannot read the sender: " + t);
        }
        return null;
    }

    /** The name of a group chat, when the notification belongs to one. */
    private static String groupOf(Bundle extras) {
        try {
            CharSequence title = extras.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE);
            return title == null ? null : title.toString();
        } catch (Throwable t) {
            return null;
        }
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
