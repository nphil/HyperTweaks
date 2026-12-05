package com.sevtinge.hyperceiler.libhook.look

import com.sevtinge.hyperceiler.common.log.XposedLog
import com.sevtinge.hyperceiler.features.look.HookRegistrar
import com.sevtinge.hyperceiler.libhook.base.HookStatus
import io.github.lingqiqi5211.ezhooktool.xposed.dsl.createHook
import java.lang.reflect.Field
import java.lang.reflect.Method

/**
 * HYPERTWEAKS: LOOK item 4, the power menu as Android's own.
 *
 * Xiaomi's power key menu is a plugin (slide to power off, its views built in code), so a table cannot restyle it. SystemUI also
 * carries the stock Android menu (`GlobalActionsDialogLite`, a grid of round buttons) compiled in with its own colour names; the plugin
 * simply never shows it. This replaces the one place that chooses: `GlobalActionsComponent.handleShowGlobalActionsMenu()` (once per
 * power key long press) runs Xiaomi's own three lines with the stock menu in place of the plugin's. The stock menu's colours are named
 * resources, so the SystemUI table (surface `power`, switched by this item alone) gives them palette values. A failure anywhere before the menu is asked to
 * show leaves the plugin menu to show as before (S3).
 */
internal object LookPower {
    private const val TAG = "HyperTweaks.Look"
    private const val COMPONENT = "com.android.systemui.globalactions.GlobalActionsComponent"
    private const val KEYGUARD = "com.android.systemui.statusbar.phone.StatusBarKeyguardViewManager"
    private const val ACTIONS = "com.android.systemui.plugins.GlobalActions"

    @Volatile
    private var off = false

    fun install(host: ClassLoader): Boolean {
        val component = Class.forName(COMPONENT, false, host)
        val actions = Class.forName(ACTIONS, false, host)
        val keyguard = Class.forName(KEYGUARD, false, host)
        val show = component.getDeclaredMethod("handleShowGlobalActionsMenu")
        val provider: Field = component.getDeclaredField("mGlobalActionsProvider")
        val kg: Field = component.getDeclaredField("mStatusBarKeyguardViewManager")
        val visible: Field = keyguard.getDeclaredField("mGlobalActionsVisible")
        val update: Method = keyguard.getDeclaredMethod("updateStates")
        val get: Method = provider.type.getMethod("get")
        // The nested manager interface is not looked up by name: the build strips the nesting records, so declaredClasses is empty.
        val display: Method = actions.methods.firstOrNull { it.name == "showGlobalActions" && it.parameterCount == 1 } ?: return false
        if (!display.parameterTypes[0].isAssignableFrom(component)) return false
        if (kg.type != keyguard || visible.type != java.lang.Boolean.TYPE) return false
        provider.isAccessible = true
        kg.isAccessible = true
        visible.isAccessible = true
        update.isAccessible = true
        HookRegistrar.require("POWER_ROUTE")
        show.createHook {
            before { param ->
                if (off || !LookEngine.live()) return@before
                try {
                    val menu = get.invoke(provider.get(param.thisObject)) ?: return@before
                    val k = kg.get(param.thisObject)
                    visible.setBoolean(k, true)
                    update.invoke(k)
                    display.invoke(menu, param.thisObject)
                    param.result = null
                    HookStatus.look("power", "shown")
                } catch (t: Throwable) {
                    // Nothing was shown yet: Xiaomi's menu runs as it always did.
                    off = true
                    XposedLog.e(TAG, "power menu failed", t)
                    HookStatus.look("power", "failed:" + t.javaClass.simpleName)
                }
            }
        }
        HookStatus.look("power", "applied")
        return true
    }
}
