package com.sevtinge.hyperceiler.features.look;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

public class FontNamesTest {
    @Test
    public void namesXiaomiAndAospAskForMapToTheirWeight() {
        assertEquals(Integer.valueOf(400), FontNames.weightFor("sans-serif"));
        assertEquals(Integer.valueOf(500), FontNames.weightFor("sans-serif-medium"));
        assertEquals(Integer.valueOf(500), FontNames.weightFor("mipro-medium"));
        assertEquals(Integer.valueOf(700), FontNames.weightFor("mipro-bold"));
        assertEquals(Integer.valueOf(600), FontNames.weightFor("mipro-demibold"));
        assertEquals(Integer.valueOf(200), FontNames.weightFor("mipro-extralight"));
        assertEquals(Integer.valueOf(100), FontNames.weightFor("miui-thin"));
        assertEquals(Integer.valueOf(900), FontNames.weightFor("sans-serif-black"));
        assertEquals(Integer.valueOf(300), FontNames.weightFor("sans-serif-condensed-light"));
    }

    @Test
    public void otherFamiliesAreLeftAlone() {
        assertNull(FontNames.weightFor("serif"));
        assertNull(FontNames.weightFor("monospace"));
        assertNull(FontNames.weightFor("sans-serif-monospace"));
        assertNull(FontNames.weightFor("roboto-flex"));
        assertNull(FontNames.weightFor("cursive"));
    }
}
