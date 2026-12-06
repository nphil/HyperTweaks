package com.sevtinge.hyperceiler.features.look;

/** The lock screen clock's text, split for the stacked clock (hour over minute). Pure, so it is tested on the host. */
public final class LockClockText {
    private LockClockText() {
    }

    /**
     * Splits a clock text of exactly two numbers with a separator between them ("05:35", "5:35") into {hour, minute}; null for anything
     * else (a 12-hour suffix, one number, an empty text), which the clock then draws as one ordinary line. Digits of any script count.
     */
    public static String[] twoNumbers(CharSequence t) {
        if (t == null) {
            return null;
        }
        int n = t.length();
        int i = 0;
        while (i < n && !Character.isDigit(t.charAt(i))) {
            i++;
        }
        int j = i;
        while (j < n && Character.isDigit(t.charAt(j))) {
            j++;
        }
        int k = j;
        while (k < n && !Character.isDigit(t.charAt(k))) {
            k++;
        }
        int m = k;
        while (m < n && Character.isDigit(t.charAt(m))) {
            m++;
        }
        if (i != 0 || j == i || k == j || m == k || m != n) {
            return null;
        }
        return new String[]{t.subSequence(i, j).toString(), t.subSequence(k, m).toString()};
    }

    /**
     * The owner's lock screen message from the lines of the signature Xiaomi's lock screen editor keeps (up to three): the non-blank lines,
     * trimmed, in order, joined with a dot. Empty when there is nothing to show.
     */
    public static String message(CharSequence... lines) {
        StringBuilder sb = new StringBuilder();
        if (lines != null) {
            for (CharSequence line : lines) {
                String t = line == null ? "" : line.toString().trim();
                if (t.isEmpty()) {
                    continue;
                }
                if (sb.length() > 0) {
                    sb.append(" \u00b7 ");
                }
                sb.append(t);
            }
        }
        return sb.toString();
    }
}
