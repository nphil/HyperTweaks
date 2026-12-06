package com.sevtinge.hyperceiler.features.notiflight;

import java.io.IOException;

/**
 * Drives the three LED channels through their sysfs files and remembers what each holds, so it
 * writes only what changes. A steady colour is a brightness write; a blink is the kernel's
 * {@code timer} trigger, which blinks by itself.
 */
public final class SysfsLedDriver {
    /** Writes {@code value} to {@code <channel>/<file>} below the LED class directory. */
    public interface Writer {
        void write(String channel, String file, String value) throws IOException;
    }

    private static final String[] CHANNELS = {"red", "green", "blue"};

    private final Writer writer;
    private final int[] brightness = {-1, -1, -1};
    private final boolean[] timer = new boolean[3];
    private final boolean[] known = new boolean[3];
    private final int[] onMs = new int[3];
    private final int[] offMs = new int[3];

    public SysfsLedDriver(Writer writer) {
        this.writer = writer;
    }

    /** Puts every channel into the known "off, no trigger" state, whatever it held. */
    public void reset() throws IOException {
        for (int c = 0; c < 3; c++) {
            writer.write(CHANNELS[c], "trigger", "none");
            writer.write(CHANNELS[c], "brightness", "0");
            timer[c] = false;
            brightness[c] = 0;
            known[c] = true;
        }
    }

    public void off() throws IOException {
        solid(0);
    }

    /** A steady colour (0xRRGGBB); 0 is off. */
    public void solid(int rgb) throws IOException {
        for (int c = 0; c < 3; c++) {
            channelSolid(c, value(rgb, c));
        }
    }

    /** The colour blinking {@code on} ms on, {@code off} ms off, run by the kernel. */
    public void blink(int rgb, int on, int off) throws IOException {
        for (int c = 0; c < 3; c++) {
            int v = value(rgb, c);
            if (v == 0) {
                channelSolid(c, 0);
                continue;
            }
            if (timer[c] && brightness[c] == v && onMs[c] == on && offMs[c] == off) {
                continue;
            }
            if (timer[c]) {
                writer.write(CHANNELS[c], "trigger", "none");
                timer[c] = false;
            }
            writer.write(CHANNELS[c], "brightness", Integer.toString(v));
            writer.write(CHANNELS[c], "trigger", "timer");
            // From here the kernel owns the LED, even if a delay write below fails: record that first so
            // the next change knows to detach the trigger.
            timer[c] = true;
            brightness[c] = v;
            onMs[c] = -1;
            offMs[c] = -1;
            writer.write(CHANNELS[c], "delay_on", Integer.toString(on));
            writer.write(CHANNELS[c], "delay_off", Integer.toString(off));
            onMs[c] = on;
            offMs[c] = off;
        }
    }

    private void channelSolid(int c, int v) throws IOException {
        if (timer[c] || !known[c]) {
            writer.write(CHANNELS[c], "trigger", "none");
            timer[c] = false;
            known[c] = true;
            brightness[c] = -1;
        }
        if (brightness[c] != v) {
            writer.write(CHANNELS[c], "brightness", Integer.toString(v));
            brightness[c] = v;
        }
    }

    private static int value(int rgb, int channel) {
        return channel == 0 ? LedColor.red(rgb) : channel == 1 ? LedColor.green(rgb) : LedColor.blue(rgb);
    }
}
