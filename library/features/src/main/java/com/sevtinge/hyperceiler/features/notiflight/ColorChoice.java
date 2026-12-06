package com.sevtinge.hyperceiler.features.notiflight;

/** Which colour a notification gets on the LED when no rule chose one. */
public final class ColorChoice {
    private ColorChoice() {
    }

    /**
     * Order: the colour the app asked for, else the icon's dominant colour, else the accent.
     *
     * @param requested      the colour on the notification or its channel
     * @param systemDefault  the colour Android gives a notification that did not ask for one
     * @param icon           the dominant colour of the app icon, 0 when it has none (grey icon)
     * @param accent         the palette accent
     * @return 0xFFRRGGBB; a request with no colour at all is returned as it came
     */
    public static int choose(int requested, int systemDefault, int icon, int accent) {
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
