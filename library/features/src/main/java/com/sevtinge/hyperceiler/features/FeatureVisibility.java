package com.sevtinge.hyperceiler.features;

/** Decides what the user may see, for one value of "Show untested" and one HyperOS version. */
public final class FeatureVisibility {
    public enum State {
        /** Not shown. Its keys are forced off by the reconciler. */
        HIDDEN,
        /** Shown, but disabled because the device's HyperOS is outside the feature's range. */
        DISABLED_OS,
        VISIBLE
    }

    private final FeatureRegistry registry;
    private final boolean showUntested;
    private final float hyperOs;

    public FeatureVisibility(FeatureRegistry registry, boolean showUntested, float hyperOs) {
        this.registry = registry;
        this.showUntested = showUntested;
        this.hyperOs = hyperOs;
    }

    public FeatureRegistry registry() {
        return registry;
    }

    public State stateOf(Feature f) {
        if (f.isAppSurface()) {
            return State.VISIBLE;
        }
        switch (f.status()) {
            case VERIFIED:
                break;
            case UNTESTED:
            case UNTESTABLE:
                if (!showUntested) {
                    return State.HIDDEN;
                }
                break;
            default:
                return State.HIDDEN;
        }
        return f.os().contains(hyperOs) ? State.VISIBLE : State.DISABLED_OS;
    }

    /** State for a preference key; a key no feature lists is HIDDEN. */
    public State stateOfKey(String key) {
        Feature f = registry.byKey(FeatureRegistry.stripPrefix(key));
        return f == null ? State.HIDDEN : stateOf(f);
    }
}
