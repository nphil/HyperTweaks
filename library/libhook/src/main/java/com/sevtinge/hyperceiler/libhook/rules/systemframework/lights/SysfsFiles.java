package com.sevtinge.hyperceiler.libhook.rules.systemframework.lights;

import com.sevtinge.hyperceiler.features.notiflight.SysfsLedDriver;

import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

/** Writes the LED's sysfs files. */
final class SysfsFiles implements SysfsLedDriver.Writer {
    private static final String BASE = "/sys/class/leds/";

    @Override
    public void write(String channel, String file, String value) throws IOException {
        try (FileOutputStream out = new FileOutputStream(BASE + channel + "/" + file)) {
            out.write(value.getBytes(StandardCharsets.US_ASCII));
        }
    }
}
