package com.sevtinge.hyperceiler.features.look;

import static org.junit.Assert.assertEquals;

import java.io.StringReader;
import org.junit.Test;

public class PulldownStrengthTest {
    @Test
    public void blurScalesAroundThePackValue() {
        assertEquals("36.4dp", PulldownStrength.scaleDp("36.4dp", 50));
        assertEquals("0dp", PulldownStrength.scaleDp("36.4dp", 0));
        assertEquals("72.8dp", PulldownStrength.scaleDp("36.4dp", 100));
        assertEquals("25dp", PulldownStrength.scaleDp("25dp", 50));
        assertEquals("10dp", PulldownStrength.scaleDp("25dp", 20));
        assertEquals("50dp", PulldownStrength.scaleDp("25dp", 400));
        assertEquals("12sp", PulldownStrength.scaleDp("12sp", 20));
    }

    @Test
    public void tintIsClearAtZeroPackAtFiftyOpaqueAtHundred() {
        assertEquals(0, PulldownStrength.tintAlpha(242, 0));
        assertEquals(242, PulldownStrength.tintAlpha(242, 50));
        assertEquals(255, PulldownStrength.tintAlpha(242, 100));
        assertEquals(121, PulldownStrength.tintAlpha(242, 25));
        assertEquals(255, PulldownStrength.tintAlpha(242, 900));
    }

    @Test
    public void applyChangesOnlyTheNamedSlots() {
        DesignPack p = DesignPack.parse(new StringReader(
            "{\"id\":\"t\",\"slots\":{\"shade.blur.radius\":\"25dp\",\"cc.blur.radius\":\"36.4dp\",\"cc.blur.secondary\":\"24.6dp\","
                + "\"panel.backdrop.alpha\":\"242\",\"volume.blur.radius\":\"24.63dp\"}}"));
        PulldownStrength.apply(p, 100, 0);
        assertEquals("50dp", p.text("shade.blur.radius"));
        assertEquals("72.8dp", p.text("cc.blur.radius"));
        assertEquals("49.2dp", p.text("cc.blur.secondary"));
        assertEquals("0", p.text("panel.backdrop.alpha"));
        assertEquals("24.63dp", p.text("volume.blur.radius"));
    }
}
