package com.sevtinge.hyperceiler.features;

/**
 * Where the reconciler parks the value it displaced when a feature was hidden, so that showing the
 * feature again brings the old setting back. Same value types as {@link PrefStore}.
 */
public interface DisplacedValues {
    Object get(String key);

    void put(String key, Object value);

    void remove(String key);
}
