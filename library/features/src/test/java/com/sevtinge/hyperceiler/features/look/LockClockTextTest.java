package com.sevtinge.hyperceiler.features.look;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

public class LockClockTextTest {
    @Test
    public void twoNumbersAreSplit() {
        assertArrayEquals(new String[]{"05", "35"}, LockClockText.twoNumbers("05:35"));
        assertArrayEquals(new String[]{"5", "07"}, LockClockText.twoNumbers("5:07"));
        assertArrayEquals(new String[]{"\u0660\u0665", "\u0663\u0665"}, LockClockText.twoNumbers("\u0660\u0665:\u0663\u0665"));
    }

    @Test
    public void anythingElseStaysOneLine() {
        assertNull(LockClockText.twoNumbers(null));
        assertNull(LockClockText.twoNumbers(""));
        assertNull(LockClockText.twoNumbers("05"));
        assertNull(LockClockText.twoNumbers("05:"));
        assertNull(LockClockText.twoNumbers(":35"));
        assertNull(LockClockText.twoNumbers("05:35 PM"));
        assertNull(LockClockText.twoNumbers("05:35:10"));
        assertNull(LockClockText.twoNumbers("AM 05:35"));
    }
}
