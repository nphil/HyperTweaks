package com.sevtinge.hyperceiler.common.ui;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.sevtinge.hyperceiler.common.R;

/**
 * Base for the home pages. A page builds its content in {@link #onInflateView}; this class puts it
 * under a Material large top app bar (unless {@link #useScaffold()} says no), hosts the page's
 * toolbar menu and calls {@link #onViewInflated} once the view exists.
 */
public abstract class HtFragment extends Fragment {
    private HtScaffoldLayout mScaffold;

    protected boolean useScaffold() {
        return true;
    }

    @Nullable
    public View onInflateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return null;
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View content = onInflateView(inflater, container, savedInstanceState);
        if (content == null || !useScaffold()) return content;
        mScaffold = new HtScaffoldLayout(inflater.getContext());
        if (HtEmbedding.isEmbedded(requireActivity())) {
            // A pane of Xiaomi Settings: small bar with a back arrow, no large title.
            mScaffold.setCompact(true);
            mScaffold.getToolbar().setNavigationIcon(R.drawable.ht_ic_back);
            mScaffold.getToolbar().setNavigationOnClickListener(v -> requireActivity().getOnBackPressedDispatcher().onBackPressed());
        }
        mScaffold.addView(content, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        return mScaffold;
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        if (mScaffold != null) {
            Menu menu = mScaffold.getToolbar().getMenu();
            if (onCreateOptionsMenu(menu)) {
                mScaffold.getToolbar().setOnMenuItemClickListener(this::onOptionsItemSelected);
            }
        }
        onViewInflated(view, savedInstanceState);
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        mScaffold = null;
    }

    public void onViewInflated(@NonNull View view, @Nullable Bundle savedInstanceState) {
    }

    /** Fill the page's toolbar menu; return true when it has items. */
    public boolean onCreateOptionsMenu(Menu menu) {
        return false;
    }

    public MenuInflater getMenuInflater() {
        return new MenuInflater(requireContext());
    }

    @Nullable
    public HtScaffoldLayout getScaffold() {
        return mScaffold;
    }

    public HtBarCompat getActionBar() {
        return new HtBarCompat(requireContext(), () -> mScaffold);
    }
}
