package com.sevtinge.hyperceiler.features;

/**
 * Preference keys that belong to the module's own machinery (hook switch, safe mode, debug and
 * logging), not to a user feature. They are never hidden by the registry and never reset.
 */
public final class InfraKeys {
    private InfraKeys() {
    }

    public static boolean isInfra(String key) {
        String k = FeatureRegistry.stripPrefix(key);
        return k.equals("allow_hook")
            || k.equals("log_level_v2")
            || k.startsWith("framework_")
            || k.startsWith("debug_")
            || k.startsWith("development_")
            || k.endsWith("_safe_mode_enable")
            // Notification light: effects, rules and the live-preview request are stored data the editor writes and the
            // hook reads. They are not switches on the screen, so the registry must not reset them as unlisted.
            || k.equals("system_notification_light_rules")
            || k.equals("system_notification_light_preview")
            || k.startsWith("system_notification_light_fx_")
            // LuxRamp learning: the switch, the pause and the undo / reset requests are written by the LuxRamp page, not by rows
            // on the screen; the engine reads them.
            || k.equals("system_luxramp_learn")
            || k.equals("system_luxramp_learn_pause")
            || k.equals("system_luxramp_learn_undo")
            || k.equals("system_luxramp_learn_reset");
    }

    /**
     * The feature whose screen shows a row that stores nothing: the notification light's effect, per-app and test rows only open
     * another screen or play the light. Such a row is shown exactly when its feature is; null for every other key.
     */
    public static String rowOwner(String key) {
        String k = FeatureRegistry.stripPrefix(key);
        if (k.startsWith("system_notification_light_open_") || k.equals("system_notification_light_add_app")
            || k.equals("system_notification_light_test")) {
            return "system_notification_light";
        }
        // LuxRamp: the one row that hosts its whole page stores nothing
        if (k.equals("system_luxramp_page")) {
            return "system_luxramp";
        }
        return null;
    }
}
