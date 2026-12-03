package com.sevtinge.hyperceiler.features;

/** Decides how a feature is rendered on its section page. */
public final class FeatureKind {
    private FeatureKind() {
    }

    /**
     * A feature is a plain switch when it is exactly one key, that key is a {@code SwitchPreference},
     * nothing disables it and nothing that the user can see depends on it. Dependants that no
     * visible feature can show (unlisted or dropped) do not count. Everything else opens the
     * upstream screen. A registry {@code kind} overrides the derivation.
     */
    public static Feature.Kind of(Feature feature, ScreenIndex screen, FeatureRegistry registry) {
        if (feature.kindOverride() != null) {
            return feature.kindOverride();
        }
        if (feature.keys().size() != 1 || screen == null) {
            return Feature.Kind.SCREEN;
        }
        PrefNode node = screen.find(feature.primaryKey());
        if (node == null || !node.isSwitch() || !node.dependencies().isEmpty()) {
            return Feature.Kind.SCREEN;
        }
        for (PrefNode dependant : screen.dependantsOf(feature.primaryKey())) {
            Feature owner = registry.byKey(dependant.key());
            if (owner != null && owner.status() != FeatureStatus.DROPPED) {
                return Feature.Kind.SCREEN;
            }
        }
        return Feature.Kind.SWITCH;
    }
}
