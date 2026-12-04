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

package com.sevtinge.hyperceiler.libhook.rules.systemframework.display;

import android.content.ContentResolver;
import android.content.Context;
import android.provider.Settings;

import com.sevtinge.hyperceiler.features.DynamicRefreshCeiling;
import com.sevtinge.hyperceiler.libhook.base.BaseHook;

import io.github.lingqiqi5211.ezhooktool.xposed.common.HookParam;
import io.github.lingqiqi5211.ezhooktool.xposed.java.IMethodHook;

/**
 * HYPERTWEAKS: 144 Hz as the top rate of the default (dynamic) refresh-rate mode.
 *
 * <p>system_server votes a render range (0, stored rate) for the display; in dynamic mode the stored
 * rate is the device's "smart fps" value (120). This raises the upper end of that one range to the
 * panel's highest rate, and only when the range is open at the bottom (a fixed 120-120 vote is left alone). SurfaceFlinger still lowers the rate when the screen is idle, and custom
 * modes, scene limits and thermal limits are untouched. Runs only when the switch is on; never throws.
 */
public class Dynamic144Hz extends BaseHook {
    private static final String SMART_FPS = "smart_fps_value";
    private static final String MAX_FPS = "support_max_fps";

    private volatile boolean deviceValuesRead;
    private volatile float smartValue;
    private volatile float panelMax;

    @Override
    public void init() {
        findAndHookMethod("com.android.server.display.mode.DisplayModeDirectorImpl", "getMiuiRefreshRateRange", new IMethodHook() {
            @Override
            public void after(HookParam param) {
                try {
                    raise(param);
                } catch (Throwable ignored) {
                    // a failed lookup leaves the system's own range in place
                }
            }
        });
    }

    private void raise(HookParam param) throws Throwable {
        Object range = param.getResult();
        if (range == null) {
            return;
        }
        if (!deviceValuesRead) {
            smartValue = deviceInt(SMART_FPS);
            panelMax = deviceInt(MAX_FPS);
            deviceValuesRead = true;
        }
        Context context = (Context) getObjectField(param.getThisObject(), "mContext");
        ContentResolver resolver = context.getContentResolver();
        boolean dynamic = Settings.System.getInt(resolver, "is_smart_fps", 1) == 1;
        float stored = Settings.Secure.getFloat(resolver, "miui_refresh_rate", 0f);
        float min = getFloatField(range, "min");
        float max = getFloatField(range, "max");
        float raised = DynamicRefreshCeiling.ceiling(min, max, dynamic, stored, smartValue, panelMax);
        if (raised != max) {
            setFloatField(range, "max", raised);
        }
    }

    private float deviceInt(String key) throws Throwable {
        Class<?> parser = findClass("miui.util.FeatureParser");
        return (Integer) parser.getMethod("getInteger", String.class, int.class).invoke(null, key, 0);
    }
}
