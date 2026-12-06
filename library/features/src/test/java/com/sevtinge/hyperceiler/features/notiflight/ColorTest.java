package com.sevtinge.hyperceiler.features.notiflight;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;

public class ColorTest {
    private static final int DEFAULT_BLUE = 0xFF0000FF;

    @Test
    public void usersColourWinsThenTheAppsThenIconThenAccent() {
        assertEquals(0xFFFF8000, ColorChoice.choose(0xFF8000, 0xFF00FF00, DEFAULT_BLUE, 0x112233, 0x445566));
        assertEquals(0xFF00FF00, ColorChoice.choose(null, 0xFF00FF00, DEFAULT_BLUE, 0x112233, 0x445566));
        assertEquals(0xFF112233, ColorChoice.choose(null, DEFAULT_BLUE, DEFAULT_BLUE, 0x112233, 0x445566));
        assertEquals(0xFF445566, ColorChoice.choose(null, DEFAULT_BLUE, DEFAULT_BLUE, 0, 0x445566));
    }

    @Test
    public void defaultColourIsRecognisedWhateverItsAlpha() {
        assertEquals(0xFF112233, ColorChoice.choose(null, 0x000000FF, DEFAULT_BLUE, 0x112233, 0x445566));
    }

    @Test
    public void noLightOverrideAndColourlessRequestsPassThrough() {
        assertEquals(ColorChoice.NO_LIGHT, ColorChoice.choose(AppColors.NO_LIGHT, 0xFF00FF00, DEFAULT_BLUE, 1, 2));
        assertEquals(0, ColorChoice.choose(null, 0, DEFAULT_BLUE, 0x112233, 0x445566));
    }

    @Test
    public void appColoursRoundTripAndSkipJunk() {
        AppColors c = AppColors.parse("b.app=00FF00;a.app=off;bad entry;x=12;c.app=zzzzzz;=FFFFFF");
        assertEquals(2, c.size());
        assertEquals(Integer.valueOf(0x00FF00), c.get("b.app"));
        assertEquals(Integer.valueOf(AppColors.NO_LIGHT), c.get("a.app"));
        assertNull(c.get("c.app"));
        assertEquals("a.app=off;b.app=00FF00", c.serialize());
        assertEquals("a.app=off;b.app=00FF00;z.app=0000FF", c.with("z.app", 0x0000FF).serialize());
        assertEquals("a.app=off", c.without("b.app").serialize());
        assertEquals(0, AppColors.parse(null).size());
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
