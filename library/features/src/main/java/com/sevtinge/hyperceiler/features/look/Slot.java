package com.sevtinge.hyperceiler.features.look;

/**
 * One named design decision the engine asks a pack for (LOOK section 11). A slot has a type; a dimension also has the unit the pack must
 * give it in. {@code named} slots reach Xiaomi's resources through the per-build name maps; {@code painter} slots are delivered to the
 * pack's painters in the hooked process instead (a slot can be both).
 */
public record Slot(String name, Type type, String unit, boolean named, boolean painter) {
    public enum Type {
        DIMEN, INT, COLOR, DECIMAL
    }

    public static Slot dimen(String name, String unit, boolean named, boolean painter) {
        return new Slot(name, Type.DIMEN, unit, named, painter);
    }

    public static Slot integer(String name, boolean named, boolean painter) {
        return new Slot(name, Type.INT, null, named, painter);
    }

    /** A plain number with a fraction (Xiaomi's float resources, such as a split ratio). */
    public static Slot decimal(String name, boolean named, boolean painter) {
        return new Slot(name, Type.DECIMAL, null, named, painter);
    }

    public static Slot color(String name, boolean named, boolean painter) {
        return new Slot(name, Type.COLOR, null, named, painter);
    }
}
