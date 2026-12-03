// HYPERTWEAKS: new file. English names for the three Camera "Experimental features" rows that the
// Camera app only ships in Chinese. Matched on the exact Chinese title, so a Camera update that
// renames its resources cannot put the wrong text on a row; Chinese system languages keep the original.
package com.sevtinge.hyperceiler.libhook.rules.camera

import android.content.Context
import com.sevtinge.hyperceiler.common.log.XposedLog
import com.sevtinge.hyperceiler.libhook.R
import com.sevtinge.hyperceiler.libhook.base.BaseHook
import com.sevtinge.hyperceiler.libhook.utils.hookapi.tool.AppsTool
import io.github.lingqiqi5211.ezhooktool.core.findMethod
import io.github.lingqiqi5211.ezhooktool.xposed.dsl.createHook

object LabOptionsText : BaseHook() {
    private class Entry(val title: Int, val summary: Int)

    private val entries = mapOf(
        "录像中定时拍照" to Entry(R.string.camera_lab_repeat_capture, R.string.camera_lab_repeat_capture_desc),
        "录像中拍照 DUMP NDD" to Entry(R.string.camera_lab_dump_ndd, R.string.camera_lab_dump_ndd_desc),
        "延长触摸对焦超时时间" to Entry(R.string.camera_lab_touch_focus_delay, R.string.camera_lab_touch_focus_delay_desc),
    )

    override fun init() {
        findClass("androidx.preference.Preference")
            .findMethod { name("setTitle"); params(CharSequence::class.java) }
            .createHook {
                before { param ->
                    try {
                        val title = param.args[0] as? CharSequence ?: return@before
                        val entry = entries[title.toString()] ?: return@before
                        val preference = param.thisObject
                        val context = preference.javaClass.getMethod("getContext").invoke(preference) as? Context
                            ?: return@before
                        if (context.resources.configuration.locales[0].language == "zh") return@before
                        val res = AppsTool.getModuleRes(context)
                        param.args[0] = res.getString(entry.title)
                        preference.javaClass.getMethod("setSummary", CharSequence::class.java)
                            .invoke(preference, res.getString(entry.summary))
                    } catch (t: Throwable) {
                        XposedLog.e(TAG, "LabOptionsText failed", t)
                    }
                }
            }
    }
}
