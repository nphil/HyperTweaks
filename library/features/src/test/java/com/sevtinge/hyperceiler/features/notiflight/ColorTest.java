package com.sevtinge.hyperceiler.features.notiflight;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;

public class ColorTest {
    private static final int DEFAULT_BLUE = 0xFF0000FF;

    @Test
    public void theAppsColourWinsThenTheIconThenTheAccent() {
        assertEquals(0xFFFF8000, ColorChoice.choose(0xFF8000, DEFAULT_BLUE, 0x112233, 0x445566));
        assertEquals(0xFF112233, ColorChoice.choose(DEFAULT_BLUE, DEFAULT_BLUE, 0x112233, 0x445566));
        assertEquals(0xFF445566, ColorChoice.choose(DEFAULT_BLUE, DEFAULT_BLUE, 0, 0x445566));
        assertEquals(0, ColorChoice.choose(0, DEFAULT_BLUE, 0x112233, 0x445566));
    }

    @Test
    public void batteryMessagesFromTheSystemNeverDriveTheLight() {
        // Xiaomi Security's low-battery notice asks for a light with no colour; it must not beat our red blink
        assertTrue(BatteryNotices.is("com.miui.securitycenter", "batteryNoticeNew"));
        assertTrue(BatteryNotices.is("com.android.systemui", "BAT"));
        assertTrue(BatteryNotices.is("com.miui.powerkeeper", "com.miui.powercenter.low"));
        assertFalse(BatteryNotices.is("com.whatsapp", "batteryNoticeNew"));
        assertFalse(BatteryNotices.is("com.miui.securitycenter", "other"));
        assertFalse(BatteryNotices.is(null, "BAT"));
    }

    @Test
    public void dominantColourIsTheStrongestHueNotTheBiggestGrey() {
        int[] px = new int[100];
        Arrays.fill(px, 0xFFFFFFFF);
        for (int i = 0; i < 20; i++) px[i] = 0xFF2040C0;
        for (int i = 20; i < 25; i++) px[i] = 0xFFC02020;
        int c = DominantColor.of(px);
        assertTrue("blue wins: " + Integer.toHexString(c), LedColor.blue(c) == 255 && LedColor.red(c) < 128);
    }

    @Test
    public void greyAndTransparentIconsHaveNoDominantColour() {
        int[] grey = new int[64];
        Arrays.fill(grey, 0xFF808080);
        assertEquals(0, DominantColor.of(grey));
        int[] clear = new int[64];
        Arrays.fill(clear, 0x00FF0000);
        assertEquals(0, DominantColor.of(clear));
        assertEquals(0, DominantColor.of(new int[0]));
    }

    @Test
    public void vividKeepsHueAndMaxesStrength() {
        assertEquals(0xFF0000, LedColor.vivid(0x802020));
        assertEquals(0x0000FF, LedColor.vivid(0x303080));
        assertEquals(0xFF8000, LedColor.fromHsv(30f, 1f, 1f));
    }

    @Test
    public void scalingNeverLeavesTheRange() {
        assertEquals(0x000000, LedColor.scale(0xFFA000, -1f));
        assertEquals(0xFFA000, LedColor.scale(0xFFA000, 2f));
        assertEquals(0x805000, LedColor.scale(0xFFA000, 0.5f));
    }
}
