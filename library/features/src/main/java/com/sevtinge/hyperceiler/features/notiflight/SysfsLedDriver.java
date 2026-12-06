package com.sevtinge.hyperceiler.features.notiflight;

import java.io.IOException;

/**
 * Writes the RGB LED's brightness files and nothing else: the LED is never given a kernel trigger,
 * every effect is a series of brightness values made by {@link LedAnimator}. Writes only what changes.
 */
public final class SysfsLedDriver {
    public interface Writer {
        void write(String channel, String file, String value) throws IOException;
    }

    private static final String[] CHANNELS = {"red", "green", "blue"};

    private final Writer writer;
    private final int[] brightness = {-1, -1, -1};
    private final boolean[] detached = new boolean[3];

    public SysfsLedDriver(Writer writer) {
        this.writer = writer;
    }

    /** Puts every channel into the known "off, no trigger" state, whatever it held. */
    public void reset() throws IOException {
        for (int c = 0; c < 3; c++) {
            writer.write(CHANNELS[c], "trigger", "none");
            writer.write(CHANNELS[c], "brightness", "0");
            detached[c] = true;
            brightness[c] = 0;
        }
    }

    public void off() throws IOException {
        solid(0);
    }

    /** Shows the channel levels in {@code rgb} (0xRRGGBB, 0..255 each); 0 is dark. */
    public void solid(int rgb) throws IOException {
        for (int c = 0; c < 3; c++) {
            int v = value(rgb, c);
            if (!detached[c]) {
                writer.write(CHANNELS[c], "trigger", "none");
                detached[c] = true;
                brightness[c] = -1;
            }
            if (brightness[c] != v) {
                writer.write(CHANNELS[c], "brightness", Integer.toString(v));
                brightness[c] = v;
            }
        }
    }

    private static int value(int rgb, int channel) {
        return channel == 0 ? LedColor.red(rgb) : channel == 1 ? LedColor.green(rgb) : LedColor.blue(rgb);
    }
}
