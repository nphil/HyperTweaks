package com.sevtinge.hyperceiler.features.look;

import static com.sevtinge.hyperceiler.features.look.Slot.color;
import static com.sevtinge.hyperceiler.features.look.Slot.decimal;
import static com.sevtinge.hyperceiler.features.look.Slot.dimen;
import static com.sevtinge.hyperceiler.features.look.Slot.integer;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The engine's typed slot list (LOOK section 11): every value a design pack must give. A pack supplies a value for every slot; the engine
 * never carries a design number of its own. Slots that only some surfaces use are still required, so one pack is complete for the whole look.
 */
public final class SlotList {
    /** The slot list this engine build asks packs for. */
    public static final SlotList ENGINE = new SlotList(List.of(
            dimen("row.minHeight", "dp", true, false),
            dimen("row.padding.vertical", "dp", true, false),
            dimen("text.row.title", "sp", true, false),
            dimen("card.radius.outer", "dp", true, true),
            dimen("page.margin", "dp", true, false),
            dimen("control.radius", "dp", true, false),
            dimen("dialog.radius", "dp", true, false),
            dimen("dialog.button.height", "dp", true, false),
            dimen("dialog.button.radius", "dp", true, true),
            dimen("text.dialog.title", "sp", true, false),
            dimen("text.dialog.body", "sp", true, false),
            dimen("dialog.padding", "dp", true, false),
            dimen("switch.track.width", "dp", true, false),
            dimen("switch.thumb.size", "dp", true, true),
            dimen("page.title.padding", "dp", true, false),
            color("surface.page", true, false),
            color("card.fill", true, true),
            color("text.primary", true, true),
            color("text.secondary", true, true),
            color("text.hint", true, false),
            color("accent", true, true),
            color("search.fill", true, true),
            color("divider", true, false),
            color("dialog.fill", true, false),
            color("connect.fill", true, false),
            color("connect.content", true, false),
            color("theme.light.stroke", true, false),
            color("theme.dark.stroke", true, false),
            color("switch.thumb.on", true, true),
            color("switch.thumb.off", true, true),
            color("switch.track.off", true, false),
            color("switch.track.stroke", true, true),
            color("seekbar.fill", true, false),
            color("seekbar.track", true, false),
            dimen("shade.blur.radius", "dp", true, false),
            integer("shade.blend.mode", true, false),
            color("shade.blend.fill", true, false),
            dimen("cc.blur.radius", "dp", true, false),
            dimen("cc.blur.secondary", "dp", true, false),
            dimen("cc.tile.row1", "dp", true, false),
            dimen("cc.rows2", "dp", true, false),
            dimen("cc.rows4", "dp", true, false),
            dimen("cc.margin", "dp", true, false),
            dimen("cc.tile.corner", "dp", true, true),
            dimen("cc.card.height", "dp", true, false),
            dimen("cc.card.title.size", "dp", true, false),
            dimen("cc.card.subtitle.size", "dp", true, false),
            dimen("cc.tile.icon.marginTop", "dp", true, false),
            dimen("cc.tile.label.height", "dp", true, false),
            dimen("cc.tile.label.size", "dp", true, false),
            decimal("pane.split", true, false),
            integer("pane.split.maxwidth", true, false),
            color("pane.divider", true, false),
            color("pane.left.bg", false, true),
            color("cc.tile.on", true, false),
            color("cc.tile.off", true, false),
            color("cc.entry.external", true, false),
            color("cc.tile.restricted", true, false),
            color("cc.icon.on", true, false),
            color("cc.slider.icon.on", true, false),
            color("cc.icon.off", true, false),
            color("cc.slider.icon", true, false),
            color("cc.entry.text", true, false),
            color("cc.text.disabled", true, false),
            color("cc.header.text", true, false),
            color("cc.header.date", true, false),
            color("cc.content.restricted", true, false),
            dimen("volume.column.width", "dp", true, false),
            dimen("volume.column.height", "dp", true, false),
            dimen("volume.corner", "dp", true, false),
            dimen("volume.blur.radius", "dp", true, false),
            dimen("volume.card.corner", "dp", true, false),
            dimen("volume.card.height", "dp", true, false),
            color("volume.track", true, true),
            color("volume.fill", true, true),
            color("volume.icon", true, true),
            color("volume.card.fill", true, false),
            color("power.fill", true, false),
            color("power.button", true, false),
            color("power.text", true, false),
            dimen("lock.clock.size", "dp", true, false),
            dimen("lock.date.size", "dp", true, false),
            color("lock.clock.color", false, true),
            color("lock.date.color", false, true),
            color("lock.message.color", false, true),
            integer("lock.clock.weight", false, true),
            integer("lock.clock.width", false, true),
            integer("lock.clock.round", false, true),
            integer("lock.date.weight", false, true),
            dimen("lock.clock.notif.size", "dp", true, false),
            integer("lock.clock.gap", false, true),
            dimen("lock.shortcut.size", "dp", true, false),
            dimen("lock.indication.margin", "dp", true, false),
            dimen("unlock.pin.digit.size", "dp", true, false),
            color("unlock.pin.key.fill", false, true),
            color("unlock.pin.key.pressed", false, true),
            color("unlock.pin.digit.color", false, true),
            color("unlock.pin.digit.pressed", false, true),
            integer("unlock.pin.digit.weight", false, true),
            dimen("recents.card.radius", "dp", true, false),
            dimen("recents.header.height", "dp", true, false),
            dimen("recents.header.title.size", "sp", true, true),
            dimen("recents.clear.height", "dp", true, true),
            dimen("recents.clear.radius", "dp", false, true),
            dimen("recents.clear.text.size", "sp", true, true),
            dimen("recents.icon.size", "dp", false, true),
            color("recents.card.fill", true, false),
            color("recents.clear.fill", false, true),
            color("recents.text", true, true),
            dimen("share.sheet.radius", "dp", true, true),
            dimen("share.sheet.width", "dp", true, false),
            color("share.sheet.fill", true, true),
            color("share.action.fill", true, false),
            dimen("battery.width", "dp", false, true),
            dimen("battery.height", "dp", false, true),
            color("battery.low", false, true),
            color("battery.saver", false, true),
            dimen("card.radius.joint", "dp", false, true),
            dimen("card.gap", "dp", false, true),
            dimen("rowstate.radius", "dp", false, true),
            dimen("rowstate.inset.x", "dp", false, true),
            dimen("rowstate.inset.y", "dp", false, true),
            color("rowstate.pressed", false, true),
            color("rowstate.selected", false, true),
            dimen("search.radius", "dp", false, true),
            dimen("search.stroke.width", "dp", false, true),
            color("search.stroke", false, true),
            color("switch.glyph.on", false, true),
            color("switch.glyph.off", false, true),
            integer("switch.disabled.alpha", false, true),
            dimen("switch.track.stroke.width", "dp", false, true),
            integer("dialog.button.disabled.alpha", false, true),
            integer("dialog.button.ripple.alpha", false, true),
            dimen("header.size", "sp", false, true),
            integer("header.weight", false, true),
            dimen("title.size", "sp", false, true),
            integer("title.weight", false, true),
            dimen("details.size", "dp", false, true),
            dimen("icon.circle.size", "dp", false, true),
            dimen("icon.glyph.size", "dp", false, true),
            color("icon.page.circle", false, true),
            color("icon.page.glyph", false, true),
            dimen("cc.tile.width", "dp", false, true),
            dimen("cc.tile.height", "dp", false, true),
            dimen("cc.glyph.size", "dp", false, true),
            dimen("cc.glyph.padStart", "dp", false, true),
            dimen("cc.label.gap", "dp", false, true),
            dimen("cc.label.padEnd", "dp", false, true),
            dimen("cc.cell.width", "dp", false, true),
            dimen("cc.media.width", "dp", false, true),
            dimen("cc.label.top.fallback", "dp", false, true),
            integer("panel.backdrop.alpha", false, true),
            integer("panel.backdrop.blend", false, true),
            color("panel.backdrop.surface", false, true),
            integer("motion.spatial.fast.damping", false, true),
            integer("motion.spatial.fast.stiffness", false, true),
            integer("motion.spatial.default.damping", false, true),
            integer("motion.spatial.default.stiffness", false, true),
            integer("motion.spatial.slow.damping", false, true),
            integer("motion.spatial.slow.stiffness", false, true),
            integer("motion.effects.fast.damping", false, true),
            integer("motion.effects.fast.stiffness", false, true),
            integer("motion.effects.default.damping", false, true),
            integer("motion.effects.default.stiffness", false, true),
            integer("motion.effects.slow.damping", false, true),
            integer("motion.effects.slow.stiffness", false, true),
            integer("motion.tile.damping", false, true),
            integer("motion.tile.stiffness", false, true)
    ));

    private final List<Slot> slots;
    private final Map<String, Slot> byName = new LinkedHashMap<>();

    public SlotList(List<Slot> slots) {
        this.slots = List.copyOf(slots);
        for (Slot s : slots) {
            if (byName.put(s.name(), s) != null) {
                throw new IllegalArgumentException("duplicate slot " + s.name());
            }
        }
    }

    public List<Slot> all() {
        return slots;
    }

    /** The slot with this name, or null. */
    public Slot find(String name) {
        return byName.get(name);
    }
}
