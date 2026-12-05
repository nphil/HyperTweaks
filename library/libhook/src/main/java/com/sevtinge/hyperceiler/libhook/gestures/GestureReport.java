/* SPDX-License-Identifier: AGPL-3.0-or-later */
package com.sevtinge.hyperceiler.libhook.gestures;

import com.sevtinge.hyperceiler.features.gestures.GestureGroups;
import com.sevtinge.hyperceiler.libhook.base.HookStatus;

/** Hook status of the gesture groups: one rule id per group, so each shows its own state. Never throws. */
final class GestureReport {
    private static volatile String current;

    private GestureReport() {
    }

    /** A group that is switched off, or cannot run because something it needs is off. */
    static void off(String key) {
        HookStatus.ruleEvent(GestureGroups.ruleId(key), "NOT_APPLICABLE");
    }

    /** The group starts installing; hooks made until {@link #end} count for it. */
    static void begin(String key) {
        current = key;
        HookStatus.ruleEvent(GestureGroups.ruleId(key), "INITIALIZING");
    }

    /** A hook of the group being installed. */
    static void hooked() {
        String key = current;
        if (key != null) hooked(key);
    }

    static void hooked(String key) {
        HookStatus.ruleEvent(GestureGroups.ruleId(key), "INSTALLED");
    }

    static void end(String key, boolean ok) {
        HookStatus.ruleEvent(GestureGroups.ruleId(key), ok ? "INITIALIZED" : "FAILED");
        if (key.equals(current)) current = null;
    }
}
