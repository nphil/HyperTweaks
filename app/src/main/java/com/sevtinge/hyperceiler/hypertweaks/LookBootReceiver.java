package com.sevtinge.hyperceiler.hypertweaks;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import com.sevtinge.hyperceiler.common.utils.PrefsBridge;

/** Re-checks the look's verified bundle after boot and after this app is updated (only does work while the look is on). */
public final class LookBootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        PrefsBridge.initForApp(context);
        LookVerifier.verifyIfOn(context);
    }
}
