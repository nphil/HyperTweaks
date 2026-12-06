package com.sevtinge.hyperceiler.libhook.look

import android.view.View
import com.sevtinge.hyperceiler.features.look.HookRegistrar
import io.github.lingqiqi5211.ezhooktool.xposed.dsl.createHook
import java.lang.reflect.Field

/**
 * HYPERTWEAKS: the one hook point for items that restyle a Settings preference row when it binds (LOOK hook point ROW_BOUND): after
 * `miuix.preference.PreferenceGroupAdapter.onBindViewHolder`, once per row on scroll, never per frame. Each item gives a handler that runs
 * on the main thread with the row view, the adapter and the position; a handler does no heavy work and throws nothing it does not catch.
 */
internal object LookBind {
    private const val ADAPTER = "miuix.preference.PreferenceGroupAdapter"
    private const val PVH = "androidx.preference.PreferenceViewHolder"

    fun interface Handler {
        fun onRow(view: View, adapter: Any, position: Int)
    }

    /** Hooks the bind for [handler]; false when the bind method is not where this build has it. */
    fun after(cl: ClassLoader, handler: Handler): Boolean {
        HookRegistrar.require("ROW_BOUND")
        val adapter = Class.forName(LookNames.cls(ADAPTER), false, cl)
        val pvh = Class.forName(LookNames.cls(PVH), false, cl)
        val itemView: Field = pvh.getField("itemView")
        val bind = adapter.declaredMethods.firstOrNull {
            it.name == LookNames.member(ADAPTER, "onBindViewHolder") && it.parameterTypes.size == 2 && it.parameterTypes[0] == pvh && it.parameterTypes[1] == Int::class.javaPrimitiveType
        } ?: return false
        bind.createHook {
            after { param ->
                val v = itemView.get(param.args[0]) as? View ?: return@after
                handler.onRow(v, param.thisObject, param.args[1] as Int)
            }
        }
        return true
    }
}
