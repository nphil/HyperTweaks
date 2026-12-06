package com.sevtinge.hyperceiler.features.notiflight;

import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

/**
 * HYPERTWEAKS: asks for a system service only once the service is registered. A Context remembers a failed lookup of a service for good
 * (it marks the service "not found" the first time the service manager has no binder for it), so the engine's start in system_server,
 * which runs before the power service is registered, would get null on every retry for the rest of the boot and the LED engine would
 * never run. The registration is checked first through the service manager; the Context is asked only after that, once.
 */
public final class ServiceGate<T> {
    private final BooleanSupplier registered;
    private final Supplier<T> lookup;
    private final int maxTries;
    private int tries;

    public ServiceGate(BooleanSupplier registered, Supplier<T> lookup, int maxTries) {
        this.registered = registered;
        this.lookup = lookup;
        this.maxTries = maxTries;
    }

    /** The service, or null while it is not registered yet (call again later) or when the gate has run out of tries. */
    public T poll() {
        if (tries >= maxTries) {
            return null;
        }
        if (!registered.getAsBoolean()) {
            tries++;
            return null;
        }
        return lookup.get();
    }

    /** True once the tries are used up: the caller logs and stops. */
    public boolean exhausted() {
        return tries >= maxTries;
    }
}
