package com.sevtinge.hyperceiler.features.notiflight;

/** A notification's light request as Android makes it, plus the effect the user's rules chose for it. */
public final class LightRequest {
    public final int rgb;
    /** True when the request blinks (flash mode TIMED). */
    public final boolean timed;
    public final int onMs;
    public final int offMs;
    /** The rule's effect for this notification's contact, group or app; null when no rule applies. */
    public final LedEffect effect;

    public LightRequest(int color, boolean timed, int onMs, int offMs, LedEffect effect) {
        this.rgb = color & 0xFFFFFF;
        this.timed = timed;
        this.onMs = onMs;
        this.offMs = offMs;
        this.effect = effect;
    }
}
