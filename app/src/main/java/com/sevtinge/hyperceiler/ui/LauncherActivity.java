package com.sevtinge.hyperceiler.ui;

import android.content.Context;

import com.sevtinge.hyperceiler.utils.LanguageHelper;

import com.sevtinge.hyperceiler.common.ui.HtActivity;

public class LauncherActivity extends HtActivity {

    @Override
    protected void attachBaseContext(Context newBase) {
        super.attachBaseContext(LanguageHelper.wrapContext(newBase));
    }
}
