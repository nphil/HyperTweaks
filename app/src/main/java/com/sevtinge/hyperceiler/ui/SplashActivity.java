/*
 * This file is part of HyperCeiler.
 *
 * HyperCeiler is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as
 * published by the Free Software Foundation, either version 3 of the
 * License.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU Affero General Public License for more details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 *
 * Copyright (C) 2023-2026 HyperCeiler Contributions
 */
package com.sevtinge.hyperceiler.ui;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;

import androidx.annotation.Nullable;

import com.sevtinge.hyperceiler.home.safemode.AppCrashStore;
import com.sevtinge.hyperceiler.common.utils.AppLanguageHelper;

import com.sevtinge.hyperceiler.common.ui.HtActivity;
import fan.provision.OobeUtils;

public class SplashActivity extends HtActivity {

    @Override
    protected void attachBaseContext(Context newBase) {
        super.attachBaseContext(com.sevtinge.hyperceiler.utils.LanguageHelper.wrapContext(newBase));
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (AppCrashStore.hasPendingCrash(this)) {
            startActivity(AppCrashStore.createIntent(this));
            finish();
            return;
        }

        // HYPERTWEAKS: no first-run guide. It would fetch the terms text from GitHub and check
        // the network before letting the user go on, so provisioning is completed here exactly
        // as the guide's last step does (locale frozen, provisioned flag set, hooks allowed).
        if (!OobeUtils.isProvisioned(this)) {
            AppLanguageHelper.freezeCurrentLocaleIfUnset(this);
            OobeUtils.setProvisioned(this, true);
        }
        startActivity(new Intent(this, HomePageActivity.class));
        // 3. 必须 finish，否则用户按返回键会回到空白的 Splash 页面
        finish();
    }
}
