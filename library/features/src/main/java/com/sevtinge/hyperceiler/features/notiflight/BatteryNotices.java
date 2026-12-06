package com.sevtinge.hyperceiler.features.notiflight;

/**
 * Battery messages from the system and Xiaomi's Security app ask for the light too (their channel
 * turns lights on). The battery lights have their own switches and effects on the Notification
 * light page, so these never light the LED themselves.
 */
public final class BatteryNotices {
    private BatteryNotices() {
    }

    public static boolean is(String pkg, String channelId) {
        if (pkg == null || channelId == null) {
            return false;
        }
        boolean system = pkg.equals("android") || pkg.equals("com.android.systemui")
            || pkg.equals("com.miui.securitycenter") || pkg.equals("com.miui.powerkeeper")
            || pkg.equals("com.miui.powercenter");
        if (!system) {
            return false;
        }
        return channelId.equals("BAT") || channelId.equals("batteryNoticeNew")
            || channelId.startsWith("com.miui.powercenter");
    }
}
