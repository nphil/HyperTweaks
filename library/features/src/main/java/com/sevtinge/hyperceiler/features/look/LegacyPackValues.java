package com.sevtinge.hyperceiler.features.look;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The painter values of pack {@value LookRecordSet#LEGACY_PACK} as they were when packs came in (what {@link PackValues#deliver} gives for
 * the pack file and the framework colours of OS3.0.304.0.WPYMIXM). A verified record written before packs carries no values; the process
 * that starts before the app has replaced it uses these, which are the numbers the engine drew with at that time. Frozen on purpose: a
 * later change to the pack reaches users through a new record, never through this table. Remove it with the legacy path of
 * {@link LookRecordSet} once no installed version writes records without a pack.
 */
final class LegacyPackValues {
    static final Map<String, String> MATERIAL3E = of(
            "card.radius.outer", "20dp",
            "dialog.button.radius", "20dp",
            "switch.thumb.size", "24dp",
            "card.fill", "0x01060073|0x0106009e",
            "text.primary", "0x0106006d|0x01060098",
            "text.secondary", "0x01060076|0x010600a1",
            "accent", "0x01060060|0x0106008b",
            "search.fill", "0x0106006f|0x0106009a",
            "switch.thumb.on", "0x01060061|0x0106008c",
            "switch.thumb.off", "0x01060077|0x010600a2",
            "switch.track.stroke", "0x01060077|0x010600a2",
            "cc.tile.corner", "25.7dp",
            "card.radius.joint", "4dp",
            "card.gap", "2dp",
            "rowstate.radius", "28dp",
            "rowstate.inset.x", "8dp",
            "rowstate.inset.y", "4dp",
            "rowstate.pressed", "0x01060071|0x0106009c",
            "rowstate.selected", "0x01060070|0x0106009b",
            "search.radius", "40dp",
            "search.stroke.width", "1dp",
            "search.stroke", "0x010600c0|0x010600c1",
            "switch.glyph.on", "0x01060060|0x0106008b",
            "switch.glyph.off", "0x01060072|0x0106009d",
            "switch.disabled.alpha", "97",
            "switch.track.stroke.width", "2dp",
            "dialog.button.disabled.alpha", "97",
            "dialog.button.ripple.alpha", "31",
            "header.size", "14sp",
            "header.weight", "500",
            "title.size", "36sp",
            "title.weight", "500",
            "details.size", "24dp",
            "icon.circle.size", "40dp",
            "icon.glyph.size", "24dp",
            "icon.page.circle", "0x0106005e|0x01060089",
            "icon.page.glyph", "0x0106005f|0x0106008a",
            "cc.tile.width", "136dp",
            "cc.tile.height", "72dp",
            "cc.glyph.size", "24dp",
            "cc.glyph.padStart", "16dp",
            "cc.label.gap", "8dp",
            "cc.label.padEnd", "8dp",
            "cc.cell.width", "144dp",
            "cc.media.width", "280dp",
            "cc.label.top.fallback", "4dp",
            "panel.backdrop.alpha", "242",
            "panel.backdrop.blend", "3",
            "panel.backdrop.surface", "0x01060097|0x01060097",
            "pane.left.bg", "0x01060074|0x0106009f",
            "volume.track", "0x01060072|0x0106009d",
            "volume.fill", "0x01060060|0x0106008b",
            "volume.icon", "0x01060072|0x0106009d",
            "lock.clock.color", "0x0106004c|0x0106003a",
            "lock.date.color", "0x0106004c|0x0106003a",
            "lock.message.color", "0x01060076|0x010600a1",
            "lock.clock.weight", "500",
            "lock.clock.width", "100",
            "lock.clock.round", "100",
            "lock.date.weight", "500",
            "lock.clock.gap", "10",
            "unlock.pin.key.fill", "0x01060071|0x0106009c",
            "unlock.pin.key.pressed", "0x01060060|0x0106008b",
            "unlock.pin.digit.color", "0x0106006d|0x01060098",
            "unlock.pin.digit.pressed", "0x01060061|0x0106008c",
            "unlock.pin.digit.weight", "500",
            "recents.header.title.size", "14sp",
            "recents.clear.height", "48dp",
            "recents.clear.radius", "28dp",
            "recents.clear.text.size", "14sp",
            "recents.icon.size", "48dp",
            "recents.clear.fill", "0x01060073|0x0106009e",
            "recents.text", "0x0106006d|0x01060098",
            "share.sheet.radius", "28dp",
            "share.sheet.fill", "0x0106006e|0x01060099",
            "battery.width", "20.6dp",
            "battery.height", "12dp",
            "battery.low", "0x01060078|0x010600a3",
            "battery.saver", "0x01060068|0x01060093",
            "motion.spatial.fast.damping", "600",
            "motion.spatial.fast.stiffness", "800",
            "motion.spatial.default.damping", "800",
            "motion.spatial.default.stiffness", "380",
            "motion.spatial.slow.damping", "800",
            "motion.spatial.slow.stiffness", "200",
            "motion.effects.fast.damping", "1000",
            "motion.effects.fast.stiffness", "3800",
            "motion.effects.default.damping", "1000",
            "motion.effects.default.stiffness", "1600",
            "motion.effects.slow.damping", "1000",
            "motion.effects.slow.stiffness", "800",
            "motion.tile.damping", "1000",
            "motion.tile.stiffness", "1500"
    );

    private LegacyPackValues() {
    }

    private static Map<String, String> of(String... keyValue) {
        Map<String, String> out = new LinkedHashMap<>();
        for (int i = 0; i < keyValue.length; i += 2) {
            out.put(keyValue[i], keyValue[i + 1]);
        }
        return Collections.unmodifiableMap(out);
    }
}
