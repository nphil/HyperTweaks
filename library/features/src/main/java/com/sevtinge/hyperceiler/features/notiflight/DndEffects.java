package com.sevtinge.hyperceiler.features.notiflight;

/**
 * HYPERTWEAKS: Android's Do Not Disturb drops the light of an intercepted notification through the notification's
 * "suppressed visual effects" bits (NotificationAttentionHelper.canShowLightsLocked tests SUPPRESSED_EFFECT_LIGHTS), not through
 * the intercepted flag. "Ignore Do Not Disturb" therefore clears that one bit while the light check reads it.
 */
public final class DndEffects {
    /** NotificationManager.Policy.SUPPRESSED_EFFECT_LIGHTS. */
    public static final int SUPPRESSED_EFFECT_LIGHTS = 1 << 3;

    private DndEffects() {
    }

    /** The suppressed-effects bits as the light check should see them: the lights bit cleared when the user ignores Do Not Disturb. */
    public static int forLightCheck(int suppressedVisualEffects, boolean ignoreDnd) {
        return ignoreDnd ? suppressedVisualEffects & ~SUPPRESSED_EFFECT_LIGHTS : suppressedVisualEffects;
    }
}
