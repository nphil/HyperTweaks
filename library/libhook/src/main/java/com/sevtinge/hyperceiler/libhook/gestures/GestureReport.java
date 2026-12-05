/* SPDX-License-Identifier: AGPL-3.0-or-later */
package com.sevtinge.hyperceiler.libhook.gestures;

import com.sevtinge.hyperceiler.features.gestures.GestureGroups;
import com.sevtinge.hyperceiler.libhook.base.HookStatus;

/** Hook status of the gesture groups: one rule id per group, so each shows its own state. Never throws. */
final class GestureReport {
    private GestureReport() {
    }

    /** A group that is switched off, or cannot run because something it needs is off. */
    static void off(String key) {
        HookStatus.ruleEvent(GestureGroups.ruleId(key), "NOT_APPLICABLE");
    }

    /** The group is left out because a group it needs did not install ({@code reason} says which), or because a crash guard tripped. */
    static void skipped(String key, String reason) {
        HookStatus.ruleSkipped(GestureGroups.ruleId(key), reason);
    }

    /** The group starts installing. */
    static void begin(String key) {
        HookStatus.ruleEvent(GestureGroups.ruleId(key), "INITIALIZING");
    }

    /** A hook of the group went in. */
    static void hooked(String key) {
        HookStatus.ruleEvent(GestureGroups.ruleId(key), "INSTALLED");
    }

    static void end(String key, boolean ok) {
        HookStatus.ruleEvent(GestureGroups.ruleId(key), ok ? "INITIALIZED" : "FAILED");
    }
}
