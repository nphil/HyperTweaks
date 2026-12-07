package com.sevtinge.hyperceiler.common.ui;

import android.app.Activity;
import android.content.Context;
import android.view.ActionMode;
import android.view.Menu;
import android.view.MenuInflater;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.PopupMenu;

import androidx.activity.ComponentActivity;
import androidx.activity.OnBackPressedCallback;

import java.util.ArrayList;
import java.util.List;

/**
 * In-page search: the search pill of a page turns into a live text field, and the system back
 * gesture (predictive back) closes it. Replaces the old overlay search mode; callbacks keep the
 * ActionMode shape so the page code that reacts to opening and closing stays as it was.
 */
public final class HtSearchMode extends ActionMode {

    public interface Callback extends ActionMode.Callback {
    }

    public interface AnimationListener {
        default void onStart(boolean enter) {
        }

        default void onUpdate(boolean enter, float fraction) {
        }

        default void onStop(boolean enter) {
        }
    }

    private final Activity mActivity;
    private final Callback mCallback;
    private final List<AnimationListener> mListeners = new ArrayList<>();
    private final Menu mMenu;
    private View mAnchor;
    private OnBackPressedCallback mBack;
    private boolean mFinished;

    private HtSearchMode(Activity activity, Callback callback) {
        mActivity = activity;
        mCallback = callback;
        mMenu = new PopupMenu(activity, null).getMenu();
    }

    /** Opens search for {@code callback}; returns null when the callback refuses. */
    public static HtSearchMode start(Activity activity, Callback callback) {
        HtSearchMode mode = new HtSearchMode(activity, callback);
        if (!callback.onCreateActionMode(mode, mode.mMenu)) return null;
        callback.onPrepareActionMode(mode, mode.mMenu);
        mode.activate();
        return mode;
    }

    private void activate() {
        EditText input = getSearchInput();
        if (activity() instanceof ComponentActivity componentActivity) {
            mBack = new OnBackPressedCallback(true) {
                @Override
                public void handleOnBackPressed() {
                    finish();
                }
            };
            componentActivity.getOnBackPressedDispatcher().addCallback(componentActivity, mBack);
        }
        for (AnimationListener l : new ArrayList<>(mListeners)) {
            l.onStart(true);
            l.onUpdate(true, 1.0f);
        }
        if (input != null) {
            input.setFocusable(true);
            input.setFocusableInTouchMode(true);
            input.setCursorVisible(true);
            input.requestFocus();
            InputMethodManager imm = (InputMethodManager) input.getContext().getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null) imm.showSoftInput(input, 0);
        }
        for (AnimationListener l : new ArrayList<>(mListeners)) l.onStop(true);
    }

    private Activity activity() {
        return mActivity;
    }

    // --- surface the page callbacks use ---------------------------------------------------

    public void setAnchorView(View anchor) {
        mAnchor = anchor;
    }

    public void setAnimateView(View view) {
    }

    public void setResultView(View view) {
    }

    public void setSearchMaskAlwaysHidden(boolean hidden) {
    }

    public void setAnchorApplyExtraPaddingByUser(boolean byUser) {
    }

    public void addAnimationListener(AnimationListener listener) {
        mListeners.add(listener);
    }

    public EditText getSearchInput() {
        View root = mAnchor != null ? mAnchor : mActivity.findViewById(android.R.id.content);
        return root == null ? null : root.findViewById(android.R.id.input);
    }

    // --- ActionMode -----------------------------------------------------------------------

    @Override
    public void finish() {
        if (mFinished) return;
        mFinished = true;
        EditText input = getSearchInput();
        for (AnimationListener l : new ArrayList<>(mListeners)) {
            l.onStart(false);
            l.onUpdate(false, 0.0f);
        }
        if (input != null) {
            input.setText("");
            input.clearFocus();
            input.setFocusable(false);
            input.setCursorVisible(false);
            InputMethodManager imm = (InputMethodManager) input.getContext().getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null) imm.hideSoftInputFromWindow(input.getWindowToken(), 0);
        }
        if (mBack != null) mBack.remove();
        for (AnimationListener l : new ArrayList<>(mListeners)) l.onStop(false);
        mCallback.onDestroyActionMode(this);
    }

    @Override
    public void setTitle(CharSequence title) {
    }

    @Override
    public void setTitle(int resId) {
    }

    @Override
    public void setSubtitle(CharSequence subtitle) {
    }

    @Override
    public void setSubtitle(int resId) {
    }

    @Override
    public void setCustomView(View view) {
    }

    @Override
    public void invalidate() {
    }

    @Override
    public Menu getMenu() {
        return mMenu;
    }

    @Override
    public CharSequence getTitle() {
        return null;
    }

    @Override
    public CharSequence getSubtitle() {
        return null;
    }

    @Override
    public View getCustomView() {
        return null;
    }

    @Override
    public MenuInflater getMenuInflater() {
        return new MenuInflater(mActivity);
    }
}
