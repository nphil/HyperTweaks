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
    public void firstSolidClearsTriggersAndWritesOnlyTheColour() throws IOException {
        driver.solid(0xFF0000);
        assertEquals(List.of(
            "red/trigger=none", "red/brightness=255",
            "green/trigger=none", "green/brightness=0",
            "blue/trigger=none", "blue/brightness=0"), log);
    }

    @Test
    public void unchangedColourWritesNothingAndOnlyChangedChannelsAreTouched() throws IOException {
        driver.solid(0x102030);
        log.clear();
        driver.solid(0x102030);
        assertEquals(List.of(), log);
        driver.solid(0x102031);
        assertEquals(List.of("blue/brightness=49"), log);
    }

    @Test
    public void blinkUsesTheTimerTriggerOnLitChannelsOnly() throws IOException {
        driver.solid(0);
        log.clear();
        driver.blink(0x00FF00, 300, 700);
        assertEquals(List.of("green/brightness=255", "green/trigger=timer", "green/delay_on=300", "green/delay_off=700"), log);
        log.clear();
        driver.blink(0x00FF00, 300, 700);
        assertEquals(List.of(), log);
    }

    @Test
    public void leavingABlinkStopsTheTimerBeforeSettingTheLevel() throws IOException {
        driver.solid(0);
        driver.blink(0xFF0000, 500, 500);
        log.clear();
        driver.solid(0xFF0000);
        assertEquals(List.of("red/trigger=none", "red/brightness=255"), log);
        log.clear();
        driver.blink(0xFF0000, 500, 500);
        driver.off();
        assertEquals("red/trigger=none", log.get(log.size() - 2));
        assertEquals("red/brightness=0", log.get(log.size() - 1));
    }

    @Test
    public void resetWritesEverythingOff() throws IOException {
        driver.reset();
        assertEquals(6, log.size());
        log.clear();
        driver.off();
        assertEquals(List.of(), log);
    }

    @Test
    public void breathingStepsOnlyWriteBrightness() throws IOException {
        driver.solid(0);
        log.clear();
        driver.solid(LedColor.scale(0xFFA000, 0.5f));
        driver.solid(LedColor.scale(0xFFA000, 0.6f));
        for (String w : log) {
            assertEquals(false, w.contains("trigger"));
        }
        assertEquals(List.of("red/brightness=128", "green/brightness=80", "red/brightness=153", "green/brightness=96"), log);
    }
}
