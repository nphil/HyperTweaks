package com.sevtinge.hyperceiler.features.notiflight;

/** Which colour a notification gets on the LED. */
public final class ColorChoice {
    /** Returned when the app must not light the LED. */
    public static final int NO_LIGHT = 0;

    private ColorChoice() {
    }

    /**
     * Order: the user's colour for the app, else the colour the app asked for, else the icon's
     * dominant colour, else the accent.
     *
     * @param override       the user's setting for this app (colour, {@link AppColors#NO_LIGHT}) or null
     * @param requested      the colour on the notification or its channel
     * @param systemDefault  the colour Android gives a notification that did not ask for one
     * @param icon           the dominant colour of the app icon, 0 when it has none (grey icon)
     * @param accent         the palette accent
     * @return 0xFFRRGGBB, or {@link #NO_LIGHT}; a request with no colour at all is returned as it came
     */
    public static int choose(Integer override, int requested, int systemDefault, int icon, int accent) {
        if (override != null) {
            return override == AppColors.NO_LIGHT ? NO_LIGHT : 0xFF000000 | override;
        }
        if ((requested & 0xFFFFFF) == 0) {
            return requested;
        }
        if ((requested & 0xFFFFFF) != (systemDefault & 0xFFFFFF)) {
            return 0xFF000000 | requested;
        }
        if ((icon & 0xFFFFFF) != 0) {
            return 0xFF000000 | icon;
        }
        return 0xFF000000 | accent;
    }
}
