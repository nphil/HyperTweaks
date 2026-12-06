package com.sevtinge.hyperceiler.features.notiflight;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

public class SysfsLedDriverTest {
    private final List<String> log = new ArrayList<>();
    private final SysfsLedDriver driver = new SysfsLedDriver((ch, file, v) -> log.add(ch + "/" + file + "=" + v));

    @Test
    public void firstWriteDetachesTriggersThenOnlyBrightnessChanges() throws IOException {
        driver.solid(0xFF0000);
        assertEquals(List.of(
            "red/trigger=none", "red/brightness=255",
            "green/trigger=none", "green/brightness=0",
            "blue/trigger=none", "blue/brightness=0"), log);
        log.clear();
        driver.solid(0xFF0000);
        assertEquals(List.of(), log);
        driver.solid(0xF00010);
        assertEquals(List.of("red/brightness=240", "blue/brightness=16"), log);
    }

    @Test
    public void neverWritesATimerOrDelay() throws IOException {
        driver.solid(0x102030);
        driver.solid(0x405060);
        driver.off();
        for (String w : log) {
            assertEquals(false, w.contains("delay") || w.contains("timer"));
        }
    }

    @Test
    public void offEndsAtZeroOnAllThreeChannels() throws IOException {
        driver.solid(0x336699);
        log.clear();
        driver.off();
        assertEquals(List.of("red/brightness=0", "green/brightness=0", "blue/brightness=0"), log);
    }

    @Test
    public void aFailedWriteIsRetriedNextTime() throws IOException {
        boolean[] fail = {true};
        List<String> done = new ArrayList<>();
        SysfsLedDriver d = new SysfsLedDriver((ch, file, v) -> {
            if (fail[0] && file.equals("brightness")) {
                throw new IOException("denied");
            }
            done.add(ch + "/" + file + "=" + v);
        });
        try {
            d.solid(0x010203);
        } catch (IOException expected) {
            // the engine logs it and carries on
        }
        fail[0] = false;
        d.solid(0x010203);
        assertEquals(true, done.contains("red/brightness=1"));
    }

    @Test
    public void resetWritesEverythingOff() throws IOException {
        driver.reset();
        assertEquals(6, log.size());
        log.clear();
        driver.off();
        assertEquals(List.of(), log);
    }
}
