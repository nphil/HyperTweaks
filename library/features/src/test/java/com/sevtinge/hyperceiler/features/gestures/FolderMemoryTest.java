/* SPDX-License-Identifier: AGPL-3.0-or-later */
package com.sevtinge.hyperceiler.features.gestures;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

public class FolderMemoryTest {
    @Test
    public void savedPositionsFillInWhatIsNotKnown() {
        Map<String, String> memory = new HashMap<>();
        Map<String, String> disk = Map.of("a", "old-a", "b", "old-b");
        assertEquals(2, FolderMemory.mergeSaved(memory, disk, Set.of()));
        assertEquals(Map.of("a", "old-a", "b", "old-b"), memory);
    }

    @Test
    public void aPositionLearnedSinceStartIsNotOverwrittenByTheSavedOne() {
        Map<String, String> memory = new HashMap<>(Map.of("a", "new-a"));
        Map<String, String> disk = Map.of("a", "old-a", "b", "old-b");
        assertEquals(1, FolderMemory.mergeSaved(memory, disk, Set.of("a")));
        assertEquals("new-a", memory.get("a"));
        assertEquals("old-b", memory.get("b"));
    }
}
