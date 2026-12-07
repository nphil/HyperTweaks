package com.sevtinge.hyperceiler.hypertweaks;

import android.content.Context;

import androidx.preference.Preference;
import androidx.preference.PreferenceGroup;
import androidx.recyclerview.widget.RecyclerView;

import com.sevtinge.hyperceiler.features.FeatureRegistry;
import com.sevtinge.hyperceiler.features.FeatureVisibility;
import com.sevtinge.hyperceiler.features.ReentryGuard;
import com.sevtinge.hyperceiler.prefs.RecommendPreference;
import com.sevtinge.hyperceiler.prefs.XmlPreference;

import androidx.preference.PreferenceFragmentCompat;

import java.util.ArrayList;
import java.util.List;

/**
 * Hides, on an upstream screen, every row the registry does not allow. Rows are hidden, never
 * removed: upstream fragments look rows up by key without null checks. It only ever hides, so a row
 * the fragment hid itself stays hidden.
 */
public final class FeatureFilter {
    private FeatureFilter() {
    }

    public static void apply(PreferenceFragmentCompat fragment) {
        Context context = fragment.getContext();
        if (context == null || fragment.getPreferenceScreen() == null) {
            return;
        }
        FeatureVisibility visibility = FeatureRuntime.get(context).visibility();
        filter(fragment.getPreferenceScreen(), visibility);
    }

    /**
     * Keeps a screen filtered. A fragment's own logic can show a hidden row again after setup, so the
     * filter runs again whenever the screen's list changes. Our own hiding raises the same change;
     * the guard stops that from nesting, and a second pass changes nothing, so it settles.
     */
    public static final class Watcher {
        private final PreferenceFragmentCompat fragment;
        private final ReentryGuard guard = new ReentryGuard();
        private final RecyclerView.AdapterDataObserver observer = new RecyclerView.AdapterDataObserver() {
            @Override
            public void onChanged() {
                reapply();
            }

            @Override
            public void onItemRangeChanged(int positionStart, int itemCount) {
                reapply();
            }

            @Override
            public void onItemRangeInserted(int positionStart, int itemCount) {
                reapply();
            }

            @Override
            public void onItemRangeRemoved(int positionStart, int itemCount) {
                reapply();
            }
        };
        private RecyclerView.Adapter<?> adapter;

        private Watcher(PreferenceFragmentCompat fragment) {
            this.fragment = fragment;
        }

        private void reapply() {
            guard.run(() -> apply(fragment));
        }

        /** Call when the fragment's view is gone. */
        public void stop() {
            if (adapter != null) {
                adapter.unregisterAdapterDataObserver(observer);
                adapter = null;
            }
        }
    }

    /** Starts watching a fragment's list; call from {@code onViewCreated}, and {@code stop()} from {@code onDestroyView}. */
    public static Watcher watch(PreferenceFragmentCompat fragment) {
        Watcher watcher = new Watcher(fragment);
        RecyclerView list = fragment.getListView();
        if (list != null && list.getAdapter() != null) {
            watcher.adapter = list.getAdapter();
            watcher.adapter.registerAdapterDataObserver(watcher.observer);
        }
        return watcher;
    }

    /** @return whether the group still shows something the user can act on */
    private static boolean filter(PreferenceGroup group, FeatureVisibility visibility) {
        boolean anyContent = false;
        List<Preference> keyless = new ArrayList<>();
        for (int i = 0; i < group.getPreferenceCount(); i++) {
            Preference child = group.getPreference(i);
            if (child instanceof PreferenceGroup nested) {
                boolean content = filter(nested, visibility);
                if (!content) {
                    nested.setVisible(false);
                }
                anyContent |= content && nested.isVisible();
            } else if (child instanceof RecommendPreference
                || (child.getKey() == null && (child.getFragment() != null || child instanceof XmlPreference))) {
                // Shortcuts to other screens, keyed by nothing: they would sidestep the registry.
                child.setVisible(false);
            } else if (child.getKey() == null) {
                keyless.add(child);
            } else {
                FeatureVisibility.State state = visibility.stateOfKey(FeatureRegistry.stripPrefix(child.getKey()));
                if (state == FeatureVisibility.State.HIDDEN) {
                    child.setVisible(false);
                } else {
                    if (state == FeatureVisibility.State.DISABLED_OS) {
                        child.setEnabled(false);
                    }
                    anyContent |= child.isVisible();
                }
            }
        }
        // Notes and dividers only make sense next to something that is shown.
        if (!anyContent) {
            for (Preference p : keyless) {
                p.setVisible(false);
            }
        }
        return anyContent;
    }
}
