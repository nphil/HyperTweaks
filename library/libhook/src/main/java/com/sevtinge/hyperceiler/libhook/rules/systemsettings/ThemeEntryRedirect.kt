// HYPERTWEAKS: new file. Settings rows that open the (frozen) Theme Manager go to a wallpaper picker.
package com.sevtinge.hyperceiler.libhook.rules.systemsettings

import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import com.sevtinge.hyperceiler.common.log.XposedLog
import com.sevtinge.hyperceiler.libhook.base.BaseHook
import io.github.lingqiqi5211.ezhooktool.core.findMethod
import io.github.lingqiqi5211.ezhooktool.xposed.common.HookParam
import io.github.lingqiqi5211.ezhooktool.xposed.java.IMethodHook

/**
 * The Settings "Personalization" and "Wallpaper" rows start Theme Manager activities. When Theme
 * Manager is frozen or removed the tap does nothing, so the start is pointed at the default
 * launcher's wallpaper picker, or at the system "set wallpaper" chooser when the launcher has none.
 */
object ThemeEntryRedirect : BaseHook() {
    private const val THEME_MANAGER = "com.android.thememanager"

    override fun init() {
        // hookMethod (not the DSL createHook) so the install is counted in the hook status file
        val target = Activity::class.java.findMethod {
            name("startActivityForResult")
            paramCount(3)
        }
        hookMethod(target, object : IMethodHook {
            override fun before(param: HookParam) {
                try {
                    val intent = param.args[0] as? Intent ?: return
                    if (intent.component?.packageName != THEME_MANAGER) return
                    val activity = param.thisObject as Activity
                    if (isThemeManagerUsable(activity.packageManager)) return
                    param.args[0] = wallpaperIntent(activity.packageManager)
                } catch (t: Throwable) {
                    XposedLog.e(TAG, "ThemeEntryRedirect failed", t)
                }
            }
        })
    }

    private fun isThemeManagerUsable(pm: PackageManager): Boolean = try {
        pm.getApplicationInfo(THEME_MANAGER, 0).enabled
    } catch (_: PackageManager.NameNotFoundException) {
        false
    }

    private fun wallpaperIntent(pm: PackageManager): Intent {
        val base = Intent(Intent.ACTION_SET_WALLPAPER)
        val launcher = pm.resolveActivity(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME),
            PackageManager.MATCH_DEFAULT_ONLY
        )?.activityInfo?.packageName
        if (launcher != null && launcher != "android") {
            val own = Intent(base).setPackage(launcher)
            if (pm.resolveActivity(own, 0) != null) return own.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return Intent.createChooser(base, "Choose wallpaper").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}
