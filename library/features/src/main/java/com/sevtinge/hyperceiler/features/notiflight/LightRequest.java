package com.sevtinge.hyperceiler.features.notiflight;

/** A notification's light request as Android makes it. */
public final class LightRequest {
    public final int rgb;
    /** True when the request blinks (flash mode TIMED). */
    public final boolean timed;
    public final int onMs;
    public final int offMs;

    public LightRequest(int color, boolean timed, int onMs, int offMs) {
        this.rgb = color & 0xFFFFFF;
        this.timed = timed;
        this.onMs = onMs;
        this.offMs = offMs;
    }
}
