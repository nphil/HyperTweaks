/* SPDX-License-Identifier: AGPL-3.0-or-later */
package com.sevtinge.hyperceiler.features.gestures;

import java.util.Map;
import java.util.Set;

/**
 * The launcher side remembers which home-screen folder an app was last opened from. What was saved earlier is read in the
 * background some time after start, by which time a tap may already have taught a newer position. The newer one stays.
 */
public final class FolderMemory {
    private FolderMemory() {
    }

    /**
     * Adds what was saved ({@code disk}) to what is known now ({@code memory}), except for apps whose position was learned since
     * the start ({@code learnedSinceStart}): their newer position is kept. Returns how many saved entries were taken.
     */
    public static <V> int mergeSaved(Map<String, V> memory, Map<String, V> disk, Set<String> learnedSinceStart) {
        int taken = 0;
        for (Map.Entry<String, V> e : disk.entrySet()) {
            if (learnedSinceStart.contains(e.getKey())) continue;
            memory.put(e.getKey(), e.getValue());
            taken++;
        }
        return taken;
    }
}
