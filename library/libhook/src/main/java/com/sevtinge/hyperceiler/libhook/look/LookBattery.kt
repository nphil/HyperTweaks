package com.sevtinge.hyperceiler.libhook.look

import android.graphics.Color
import android.widget.ImageView
import com.sevtinge.hyperceiler.common.log.XposedLog
import com.sevtinge.hyperceiler.features.look.HookRegistrar
import com.sevtinge.hyperceiler.libhook.base.HookStatus
import com.sevtinge.hyperceiler.libhook.look.painter.BatteryGlyph
import com.sevtinge.hyperceiler.libhook.look.painter.BatteryPainter
import io.github.lingqiqi5211.ezhooktool.xposed.dsl.createHook
import java.lang.reflect.Field
import java.lang.reflect.Method
import java.util.WeakHashMap

/**
 * HYPERTWEAKS: B12j, the status bar battery in the reference's shape. Xiaomi's battery view is an ImageView whose own drawing goes
 * through `onDraw` (never hooked here): its legacy mode returns after the plain ImageView draw, so the view is put in that mode once
 * after inflate and handed the pack's drawable. The drawable is updated only when Xiaomi's view reports a new level, charge state,
 * power save state or tint (the four calls below), never per frame. Any failure switches the item off and leaves stock.
 */
internal object LookBattery {
    private const val TAG = "HyperTweaks.Look"
    private const val CLS = "com.android.systemui.statusbar.views.MiuiBatteryMeterIconView"

    @Volatile
    private var off = false
    private var reported = false
    private lateinit var painter: BatteryPainter
    private val glyphs = WeakHashMap<ImageView, BatteryGlyph>()
    private lateinit var level: Field
    private lateinit var charging: Field
    private lateinit var powerSave: Field
    private lateinit var low: Field
    private lateinit var dark: Field
    private lateinit var legacy: Method

    fun install(cl: ClassLoader): Boolean {
        HookRegistrar.require("BATTERY_ICON")
        painter = LookEngine.painters().battery
        val c = Class.forName(CLS, false, cl)
        fun f(n: String) = c.getDeclaredField(n).apply { isAccessible = true }
        level = f("mLevel")
        charging = f("mCharging")
        powerSave = f("mPowerSave")
        low = f("mLow")
        dark = f("mDarkIntensity")
        legacy = c.getDeclaredMethod("setUseLegacyDrawable", Boolean::class.javaPrimitiveType).apply { isAccessible = true }
        c.getDeclaredMethod("onFinishInflate").createHook {
            after { param ->
                if (!off && LookEngine.live()) {
                    try {
                        legacy.invoke(param.thisObject, true)
                    } catch (t: Throwable) {
                        fail(t)
                        return@after
                    }
                    sync(param.thisObject)
                }
            }
        }
        c.getDeclaredMethod("onDarkChangeInternal").createHook { after { param -> sync1(param.thisObject) } }
        c.getDeclaredMethod("onBatteryLevelChanged", Int::class.javaPrimitiveType, Boolean::class.javaPrimitiveType, Boolean::class.javaPrimitiveType)
            .createHook { after { param -> sync1(param.thisObject) } }
        c.getDeclaredMethod("onChargeStateChanged", Boolean::class.javaPrimitiveType, Boolean::class.javaPrimitiveType)
            .createHook { after { param -> sync1(param.thisObject) } }
        c.getDeclaredMethod("onPowerSaveChanged", Boolean::class.javaPrimitiveType).createHook { after { param -> sync1(param.thisObject) } }
        HookStatus.look("battery", "waiting")
        return true
    }

    private fun sync1(view: Any?) {
        if (!off && LookEngine.live()) sync(view)
    }

    private fun fail(t: Throwable) {
        off = true
        XposedLog.e(TAG, "battery icon failed", t)
        HookStatus.look("battery", "failed:" + t.javaClass.simpleName)
    }

    private fun sync(view: Any?) {
        try {
            val v = view as? ImageView ?: return
            val g = glyphs.getOrPut(v) { painter.glyph(v.resources) }
            val d = dark.getFloat(v).coerceIn(0f, 1f)
            val shade = (255 * (1f - d)).toInt()
            g.set(level.getInt(v), charging.getBoolean(v), powerSave.getBoolean(v), low.getBoolean(v), Color.rgb(shade, shade, shade))
            if (v.drawable !== g) v.setImageDrawable(g)
            if (!reported) {
                reported = true
                HookStatus.look("battery", "applied")
            }
        } catch (t: Throwable) {
            fail(t)
        }
    }
}
