package com.sevtinge.hyperceiler.common.ui;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.activity.EdgeToEdge;
import androidx.annotation.LayoutRes;
import androidx.annotation.Nullable;
import androidx.appcompat.app.ActionBar;
import androidx.appcompat.app.AppCompatActivity;

/**
 * Base of every HyperTweaks screen: stock AppCompat plus the Material 3 Expressive page frame
 * ({@link HtScaffoldLayout}). Whatever a screen passes to setContentView becomes the page body, the
 * activity title becomes the large collapsing title.
 */
public class HtActivity extends AppCompatActivity {
    private HtScaffoldLayout mScaffold;

    /** False for screens that draw their own frame (they may still call {@link #attachScaffold}). */
    protected boolean useScaffold() {
        return true;
    }

    /** Back arrow in the app bar. Top-level screens turn it off. */
    protected boolean showUpButton() {
        return true;
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        EdgeToEdge.enable(this);
        super.onCreate(savedInstanceState);
        // M3 dialogs: surface-container-high panel, 28 dp corners, 32% scrim, for every DialogFragment (preference pickers included).
        getSupportFragmentManager().registerFragmentLifecycleCallbacks(
            new androidx.fragment.app.FragmentManager.FragmentLifecycleCallbacks() {
                @Override
                public void onFragmentStarted(androidx.fragment.app.FragmentManager fm, androidx.fragment.app.Fragment f) {
                    if (!(f instanceof androidx.fragment.app.DialogFragment)) return;
                    android.app.Dialog d = ((androidx.fragment.app.DialogFragment) f).getDialog();
                    if (d == null || d.getWindow() == null) return;
                    android.view.Window w = d.getWindow();
                    w.setBackgroundDrawable(d.getContext().getDrawable(com.sevtinge.hyperceiler.common.R.drawable.ht_dialog_bg));
                    w.addFlags(android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND);
                    w.setDimAmount(0.32f);
                }
            }, true);
    }

    @Override
    public void setContentView(@LayoutRes int layoutResID) {
        if (!useScaffold()) {
            super.setContentView(layoutResID);
            return;
        }
        HtScaffoldLayout scaffold = ensureScaffold();
        scaffold.getContentFrame().removeAllViews();
        LayoutInflater.from(this).inflate(layoutResID, scaffold.getContentFrame(), true);
    }

    @Override
    public void setContentView(View view) {
        setContentView(view, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT));
    }

    @Override
    public void setContentView(View view, ViewGroup.LayoutParams params) {
        if (!useScaffold()) {
            super.setContentView(view, params);
            return;
        }
        HtScaffoldLayout scaffold = ensureScaffold();
        scaffold.getContentFrame().removeAllViews();
        scaffold.getContentFrame().addView(view, params);
    }

    private HtScaffoldLayout ensureScaffold() {
        if (mScaffold == null) {
            HtScaffoldLayout scaffold = new HtScaffoldLayout(this);
            super.setContentView(scaffold, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            attachScaffold(scaffold);
        }
        return mScaffold;
    }

    /** Uses an existing frame (one pane of a two-pane screen) as this activity's app bar. */
    protected void attachScaffold(HtScaffoldLayout scaffold) {
        mScaffold = scaffold;
        setSupportActionBar(scaffold.getToolbar());
        ActionBar bar = getSupportActionBar();
        if (bar != null) {
            bar.setDisplayShowTitleEnabled(false);
            bar.setDisplayHomeAsUpEnabled(showUpButton());
        }
        scaffold.setTitle(getTitle());
    }

    @Nullable
    public HtBarCompat getAppCompatActionBar() {
        return new HtBarCompat(this, this::getScaffold);
    }

    public HtScaffoldLayout getScaffold() {
        return mScaffold;
    }

    @Override
    protected void onTitleChanged(CharSequence title, int color) {
        super.onTitleChanged(title, color);
        if (mScaffold != null) mScaffold.setTitle(title);
    }

    @Override
    public boolean onSupportNavigateUp() {
        getOnBackPressedDispatcher().onBackPressed();
        return true;
    }

    @Override
    public android.view.ActionMode onWindowStartingActionMode(android.view.ActionMode.Callback callback) {
        if (callback instanceof HtSearchMode.Callback search) {
            return HtSearchMode.start(this, search);
        }
        return super.onWindowStartingActionMode(callback);
    }

    public android.view.ActionMode startSearchMode(HtSearchMode.Callback callback) {
        return HtSearchMode.start(this, callback);
    }
}
