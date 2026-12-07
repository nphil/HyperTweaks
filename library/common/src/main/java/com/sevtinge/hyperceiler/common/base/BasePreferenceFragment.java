package com.sevtinge.hyperceiler.common.base;

import android.app.Activity;
import android.content.Context;
import android.os.Bundle;
import android.os.Looper;
import android.text.TextUtils;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.preference.Preference;
import androidx.preference.PreferenceFragmentCompat;
import androidx.preference.PreferenceGroup;
import androidx.preference.PreferenceScreen;
import androidx.preference.PreferenceGroupAdapter;
import androidx.recyclerview.widget.RecyclerView;
import android.view.LayoutInflater;
import android.view.ViewGroup;
import com.sevtinge.hyperceiler.common.R;
import com.sevtinge.hyperceiler.common.prefs.ColorPickerPreference;
import com.sevtinge.hyperceiler.common.prefs.ColorPickerPreferenceDialogFragmentCompat;
import com.sevtinge.hyperceiler.common.prefs.SeekBarPreferenceCompat;
import com.sevtinge.hyperceiler.common.prefs.SeekBarPreferenceDialogFragmentCompat;
import com.sevtinge.hyperceiler.common.ui.HtPreferenceAdapter;

import com.sevtinge.hyperceiler.common.utils.PrefsConfigurator;


public abstract class BasePreferenceFragment extends PreferenceFragmentCompat {

    /** Material 3 Expressive settings list: rounded grouped cards on the page colour. */
    @Override
    public RecyclerView onCreateRecyclerView(LayoutInflater inflater, ViewGroup parent, Bundle savedInstanceState) {
        RecyclerView list = super.onCreateRecyclerView(inflater, parent, savedInstanceState);
        int side = getResources().getDimensionPixelSize(R.dimen.ht_page_margin);
        float density = getResources().getDisplayMetrics().density;
        list.setPadding(side, Math.round(4 * density), side, Math.round(24 * density));
        list.setClipToPadding(false);
        list.setOverScrollMode(View.OVER_SCROLL_NEVER);
        return list;
    }

    @Override
    protected RecyclerView.Adapter onCreateAdapter(PreferenceScreen preferenceScreen) {
        return new HtPreferenceAdapter(preferenceScreen);
    }

    @Override
    public void onDisplayPreferenceDialog(Preference preference) {
        if (getParentFragmentManager().findFragmentByTag("androidx.preference.PreferenceFragment.DIALOG") != null) {
            return;
        }
        androidx.fragment.app.DialogFragment dialog;
        if (preference instanceof SeekBarPreferenceCompat) {
            dialog = SeekBarPreferenceDialogFragmentCompat.newInstance(preference.getKey());
        } else if (preference instanceof ColorPickerPreference) {
            dialog = ColorPickerPreferenceDialogFragmentCompat.newInstance(preference.getKey());
        } else {
            super.onDisplayPreferenceDialog(preference);
            return;
        }
        dialog.setTargetFragment(this, 0);
        dialog.show(getParentFragmentManager(), "androidx.preference.PreferenceFragment.DIALOG");
    }

    /** Context that carries the preference theme (needed when rows are made in code). */
    protected final Context getThemedContext() {
        return getPreferenceManager().getContext();
    }


    public int getThemeRes() {
        return 0;
    }

    public abstract int getPreferenceScreenResId();

    @Override
    public void onCreatePreferences(@Nullable Bundle savedInstanceState, @Nullable String rootKey) {
        onCreatePreferencesBefore(savedInstanceState, rootKey);
        onCreatePreferencesAfter(savedInstanceState, rootKey);
    }

    public void initPrefs() {}

    public void onCreatePreferencesBefore(Bundle savedInstanceState, String rootKey) {
        PrefsConfigurator.setup(this);
        if (getPreferenceScreenResId() != 0) {
            setPreferencesFromResource(getPreferenceScreenResId(), rootKey);
            initPrefs();
        }
    }

    public void onCreatePreferencesAfter(Bundle savedInstanceState, String rootKey) {

    }

    public void setTitle(int titleResId) {
        setTitle(getResources().getString(titleResId));
    }

    public void setTitle(String title) {
        if (!TextUtils.isEmpty(title)) {
            getActivity().setTitle(title);
        }
    }

    public String getFragmentName(Fragment fragment) {
        return fragment.getClass().getName();
    }

    public String getPreferenceTitle(Preference preference) {
        return preference.getTitle().toString();
    }

    public String getPreferenceKey(Preference preference) {
        return preference.getKey();
    }

    public void finish() {
        getActivity().finish();
    }

    protected final Context getPrefContext() {
        return getPreferenceManager().getContext();
    }

    protected final boolean isActivityAlive() {
        Activity activity = getActivity();
        return activity != null && !activity.isFinishing() && !activity.isDestroyed();
    }

    protected final boolean isFragmentContextAvailable() {
        return isAdded() && getContext() != null && isActivityAlive();
    }

    protected final boolean isFragmentUiAvailable() {
        return isFragmentContextAvailable() && getView() != null;
    }

    @Nullable
    protected final Context getSafeContext() {
        return isFragmentContextAvailable() ? getContext() : null;
    }

    protected final void runOnUiThreadIfAlive(@NonNull Runnable action) {
        if (!isFragmentContextAvailable()) {
            return;
        }
        Activity activity = getActivity();
        if (activity == null) {
            return;
        }
        if (Looper.myLooper() == Looper.getMainLooper()) {
            if (isFragmentContextAvailable()) {
                action.run();
            }
            return;
        }
        activity.runOnUiThread(() -> {
            if (isFragmentContextAvailable()) {
                action.run();
            }
        });
    }

    protected final void postIfViewAlive(@Nullable View view, @NonNull Runnable action) {
        if (view == null) {
            return;
        }
        view.post(() -> {
            if (isFragmentUiAvailable()) {
                action.run();
            }
        });
    }

    /** Scrolls to a row and flashes its ripple once, so a search hit is easy to spot. */
    public void requestHighlight(String key) {
        if (key == null) return;
        scrollToPreference(key);
        androidx.recyclerview.widget.RecyclerView list = getListView();
        if (list == null) return;
        list.postDelayed(() -> {
            androidx.preference.Preference p = findPreference(key);
            if (p == null) return;
            androidx.preference.PreferenceGroupAdapter adapter = (androidx.preference.PreferenceGroupAdapter) list.getAdapter();
            if (adapter == null) return;
            int pos = adapter.getPreferenceAdapterPosition(p);
            androidx.recyclerview.widget.RecyclerView.ViewHolder vh = pos < 0 ? null : list.findViewHolderForAdapterPosition(pos);
            if (vh == null) return;
            vh.itemView.setPressed(true);
            vh.itemView.postDelayed(() -> vh.itemView.setPressed(false), 700L);
        }, 350L);
    }
}
