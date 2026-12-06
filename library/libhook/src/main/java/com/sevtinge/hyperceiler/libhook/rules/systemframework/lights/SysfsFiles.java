package com.sevtinge.hyperceiler.libhook.rules.systemframework.lights;

import com.sevtinge.hyperceiler.features.notiflight.SysfsLedDriver;

import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

/** Writes the LED's sysfs files. Runs on the engine's own thread. */
final class SysfsFiles implements SysfsLedDriver.Writer {
    private static final String BASE = "/sys/class/leds/";
    // The kernel creates delay_on/delay_off when the timer trigger is set; the system only gets write
    // permission on them a moment later, so a first write can be refused.
    private static final int DELAY_FILE_TRIES = 40;
    private static final long DELAY_FILE_WAIT_MS = 25;

    @Override
    public void write(String channel, String file, String value) throws IOException {
        int tries = file.startsWith("delay_") ? DELAY_FILE_TRIES : 1;
        for (int i = 1; ; i++) {
            try (FileOutputStream out = new FileOutputStream(BASE + channel + "/" + file)) {
                out.write(value.getBytes(StandardCharsets.US_ASCII));
                return;
            } catch (FileNotFoundException e) {
                if (i >= tries) {
                    throw e;
                }
            }
            try {
                Thread.sleep(DELAY_FILE_WAIT_MS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IOException("interrupted while waiting for " + file, e);
            }
        }
    }
}
