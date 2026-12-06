package com.sevtinge.hyperceiler.features.notiflight;

/**
 * The editor's preview request as stored: {@code "<wall clock ms>|<effect>"}. An empty effect stops a preview.
 * A preview is shown whatever the screen, Do Not Disturb or the notification state say.
 */
public final class PreviewRequest {
    /** A request older than this is a leftover (for example read back at boot) and is ignored. */
    public static final long FRESH_MS = 30_000;
    public static final long MAX_MS = 15_000;
    public static final long FOREVER_MS = 10_000;

    public final LedEffect effect;
    /** How long the preview stays on the LED. */
    public final long lengthMs;

    private PreviewRequest(LedEffect effect, long lengthMs) {
        this.effect = effect;
        this.lengthMs = lengthMs;
    }

    /** The request to show now, or null when there is none, it is a stop, stale or unreadable. */
    public static PreviewRequest parse(String stored, long nowMs) {
        if (stored == null) {
            return null;
        }
        int bar = stored.indexOf('|');
        if (bar <= 0) {
            return null;
        }
        try {
            long age = nowMs - Long.parseLong(stored.substring(0, bar));
            LedEffect fx = LedEffect.parse(stored.substring(bar + 1), null);
            if (fx == null || age > FRESH_MS) {
                return null;
            }
            long total = fx.totalMs();
            return new PreviewRequest(fx, total >= 0 ? Math.min(MAX_MS, total + 600) : FOREVER_MS);
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
