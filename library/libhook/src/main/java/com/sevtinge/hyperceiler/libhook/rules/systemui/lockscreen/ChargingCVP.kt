/*
  * This file is part of HyperCeiler.

  * HyperCeiler is free software: you can redistribute it and/or modify
  * it under the terms of the GNU Affero General Public License as
  * published by the Free Software Foundation, either version 3 of the
  * License.

  * This program is distributed in the hope that it will be useful,
  * but WITHOUT ANY WARRANTY; without even the implied warranty of
  * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
  * GNU Affero General Public License for more details.

  * You should have received a copy of the GNU Affero General Public License
  * along with this program.  If not, see <https://www.gnu.org/licenses/>.

  * Copyright (C) 2023-2026 HyperCeiler Contributions
*/
package com.sevtinge.hyperceiler.libhook.rules.systemui.lockscreen

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Handler
import android.os.PowerManager
import android.util.ArrayMap
import android.widget.TextView
import com.sevtinge.hyperceiler.common.utils.PrefsBridge
import com.sevtinge.hyperceiler.libhook.base.BaseHook
import io.github.lingqiqi5211.ezhooktool.core.callMethod
import io.github.lingqiqi5211.ezhooktool.core.callStaticMethod
import io.github.lingqiqi5211.ezhooktool.core.findMethod
import io.github.lingqiqi5211.ezhooktool.xposed.common.HookParam
import io.github.lingqiqi5211.ezhooktool.xposed.dsl.createHook
import io.github.lingqiqi5211.ezhooktool.xposed.dsl.createHooks
import io.github.lingqiqi5211.ezhooktool.xposed.dsl.getObjectFieldOrNull
import io.github.lingqiqi5211.ezhooktool.xposed.dsl.getStaticObjectFieldOrNull
import io.github.lingqiqi5211.ezhooktool.xposed.dsl.setObjectField
import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.math.abs

object ChargingCVP : BaseHook() {
    private const val STATE_TEXT_VIEW = "ChargingCVP.textView"
    private const val INDICATION_TYPE_BATTERY = 3
    private val showSpacingValue by lazy {
        PrefsBridge.getBoolean("system_ui_lock_screen_show_spacing_value")
    }
    private val isShowTemp by lazy {
        PrefsBridge.getBoolean("system_ui_show_battery_temperature")
    }
    private val isShowMoreC by lazy {
        PrefsBridge.getBoolean("system_ui_show_charging_c_more")
    }

    @SuppressLint("SetTextI18n")
    override fun init() {
        // 去除单行限制
        val clazzDependency = findClass("com.android.systemui.Dependency")
        val clazzKeyguardIndicationController =
            findClass("com.android.systemui.statusbar.KeyguardIndicationController")

        // HYPERTWEAKS: Android 16 builds have no ChargeUtils.getChargingHintText (the text is built
        // inside KeyguardIndicationController), so there the battery indication is edited on its way
        // to the lock screen instead.
        val hintTextMethod = (findClassIfExists("com.miui.charge.ChargeUtils")
            ?: findClassIfExists("com.android.keyguard.charge.ChargeUtils"))
            ?.declaredMethods?.firstOrNull { it.name == "getChargingHintText" && it.parameterCount == 3 }
        if (hintTextMethod == null) {
            hookBatteryIndication(clazzKeyguardIndicationController)
            return
        }

        if (showSpacingValue) {
            BaseHook.getHotReloadRuntimeState(STATE_TEXT_VIEW, TextView::class.java)
                ?.let { setShowSpacing(clazzDependency, clazzKeyguardIndicationController, it) }
        }

        findClassIfExists("com.android.systemui.statusbar.phone.KeyguardIndicationTextView")?.constructors?.toList()?.createHooks {
            after { param ->
                (param.thisObject as TextView).apply {
                    isSingleLine = false
                    textSize = 8.2f
                }
                if (showSpacingValue) {
                    // 是否更改刷新频率
                    setShowSpacing(
                        clazzDependency,
                        clazzKeyguardIndicationController,
                        param.thisObject as TextView
                    )
                }
            }
        }


        // 修改底部文本信息
        hintTextMethod.createHook {
            after { param ->
                param.result = param.result?.let {
                    "${getTemp()}$it\n${getCVP()}"
                }
            }
        }

    }

    /** The battery line of the lock screen (indication type 3), with temperature and current. */
    private fun hookBatteryIndication(controllerClass: Class<*>) {
        findClass("com.android.systemui.keyguard.KeyguardIndicationRotateTextViewController")
            .findMethod { name("updateIndication"); paramCount(3) }
            .createHook {
                before { param ->
                    if (param.args[0] != INDICATION_TYPE_BATTERY) return@before
                    val indication = param.args[1] ?: return@before
                    val message = indication.getObjectFieldOrNull("mMessage") as? CharSequence
                    if (message.isNullOrEmpty()) return@before
                    val cvp = getCVP()
                    indication.setObjectField(
                        "mMessage", "${getTemp()}$message" + if (cvp.isEmpty()) "" else "\n$cvp"
                    )
                }
            }

        findClassIfExists("com.android.systemui.statusbar.phone.KeyguardIndicationTextView")?.constructors?.toList()?.createHooks {
            after { param ->
                (param.thisObject as TextView).apply {
                    isSingleLine = false
                    textSize = 8.2f
                }
            }
        }

        if (showSpacingValue) {
            controllerClass.findMethod { name("init"); paramCount(0) }
                .createHook { after { param -> refreshWhileVisible(param.thisObject) } }
        }
    }

    /** Re-runs the indication update every few seconds while the lock screen shows it. */
    private fun refreshWhileVisible(controller: Any) {
        val context = controller.getObjectFieldOrNull("mContext") as? Context ?: return
        val handler = Handler(context.mainLooper)
        val interval = maxOf(
            1000L, PrefsBridge.getInt("system_ui_statusbar_lock_screen_show_spacing", 6) / 2 * 1000L
        )
        val tick = object : Runnable {
            override fun run() {
                if (controller.getObjectFieldOrNull("mVisible") == true) {
                    runCatching { controller.callMethod("updateDeviceEntryIndication", false) }
                }
                handler.postDelayed(this, interval)
            }
        }
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                handler.removeCallbacks(tick)
                if (intent.action == Intent.ACTION_SCREEN_ON) handler.postDelayed(tick, interval)
            }
        }
        context.registerReceiver(
            receiver,
            IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_ON)
                addAction(Intent.ACTION_SCREEN_OFF)
            },
            Context.RECEIVER_EXPORTED
        )
        BaseHook.registerReceiverHotReloadCleanup(context, receiver)
        BaseHook.registerHotReloadCleanup { handler.removeCallbacks(tick) }
        if ((context.getSystemService(Context.POWER_SERVICE) as PowerManager).isInteractive) {
            handler.postDelayed(tick, interval)
        }
    }

    private fun setShowSpacing(
        clazzDependency: Class<*>,
        clazzKeyguardIndicationController: Class<*>,
        textView: TextView
    ) {
        val screenOnOffReceiver = object : BroadcastReceiver() {
            val keyguardIndicationController = runCatching {
                clazzDependency.callStaticMethod("get", clazzKeyguardIndicationController)!!
            }.getOrElse {
                val clazzMiuiStub = findClass("miui.stub.MiuiStub")
                val instanceMiuiStub =
                    clazzMiuiStub.getStaticObjectFieldOrNull("INSTANCE")!!
                val mSysUIProvider =
                    instanceMiuiStub.getObjectFieldOrNull("mSysUIProvider")!!
                val mKeyguardIndicationController =
                    mSysUIProvider.getObjectFieldOrNull("mKeyguardIndicationController")!!
                mKeyguardIndicationController.callMethod("get")!!
            }
            val handler = Handler(textView.context.mainLooper)
            val runnable = object : Runnable {
                val clazzMiuiDependency =
                    findClass("com.miui.systemui.MiuiDependency")
                val clazzMiuiChargeController =
                    findClass("com.miui.charge.MiuiChargeController")
                val sDependency =
                    clazzMiuiDependency.getStaticObjectFieldOrNull("sDependency")!!
                val mProviders =
                    sDependency.getObjectFieldOrNull("mProviders") as ArrayMap<*, *>
                val mMiuiChargeControllerProvider = mProviders[clazzMiuiChargeController]!!
                val instanceMiuiChargeController = mMiuiChargeControllerProvider
                        .getObjectFieldOrNull("f$0")!!
                        .callMethod("get")!!

                override fun run() {
                    doUpdateForHyperOS()
                    handler.postDelayed(
                        this,
                        PrefsBridge.getInt("system_ui_statusbar_lock_screen_show_spacing", 6) / 2 * 1000L
                    )
                }

                fun doUpdateForHyperOS() {
                    val mBatteryStatus =
                        instanceMiuiChargeController.getObjectFieldOrNull("mBatteryStatus")!!
                    val level = mBatteryStatus.getObjectFieldOrNull("level")
                    val plugged = mBatteryStatus.getObjectFieldOrNull("plugged") as Int
                    val isPluggedIn =
                        mBatteryStatus.callMethod("isPluggedIn", plugged)
                    val mContext =
                        instanceMiuiChargeController.getObjectFieldOrNull("mContext")
                    val clazzChargeUtils =
                        findClass("com.miui.charge.ChargeUtils", lpparam.classLoader)
                    val chargingHintText =
                        callStaticMethod(
                            clazzChargeUtils,
                            "getChargingHintText",
                            level,
                            isPluggedIn,
                            mContext
                        )
                    keyguardIndicationController.setObjectField("mComputePowerIndication", chargingHintText)
                    keyguardIndicationController.callMethod(
                        "updateDeviceEntryIndication",
                        null,
                        false
                    )
                }
            }

            init {
                if ((textView.context.getSystemService(Context.POWER_SERVICE) as PowerManager).isInteractive) {
                    handler.post(runnable)
                }
            }

            override fun onReceive(context: Context, intent: Intent) {
                when (intent.action) {
                    Intent.ACTION_SCREEN_ON -> {
                        handler.post(runnable)
                    }

                    Intent.ACTION_SCREEN_OFF -> {
                        handler.removeCallbacks(runnable)
                    }
                }
            }
        }

        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
        }
        val context = textView.context
        context.registerReceiver(
            screenOnOffReceiver, filter, Context.RECEIVER_EXPORTED
        )
        BaseHook.registerReceiverHotReloadCleanup(context, screenOnOffReceiver)
        BaseHook.registerHotReloadCleanup {
            screenOnOffReceiver.handler.removeCallbacks(screenOnOffReceiver.runnable)
        }
        BaseHook.putHotReloadRuntimeState(STATE_TEXT_VIEW, textView)
    }

    // HYPERTWEAKS: SystemUI may not read /sys/class/power_supply on Android 16 (SELinux), so the
    // numbers come from BatteryManager and the sticky battery broadcast instead.
    private fun batteryContext(): Context? = runCatching {
        Class.forName("android.app.ActivityThread").getMethod("currentApplication").invoke(null) as? Context
    }.getOrNull()

    private fun batteryIntent(context: Context): Intent? =
        context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))

    private fun getTemp(): String {
        if (!isShowTemp) return ""
        val tenths = runCatching {
            batteryIntent(batteryContext()!!)!!.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0)
        }.getOrDefault(0)
        val temp = BigDecimal(tenths / 10.0).setScale(1, RoundingMode.HALF_UP).toDouble()
        return "$temp ℃ · "
    }

    @SuppressLint("DefaultLocale")
    private fun getCVP(): String {
        runCatching {
            val context = batteryContext() ?: return ""
            val manager = context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
            // HYPERTWEAKS: this pad reports a positive current while charging (the upstream sysfs value was negative).
            val current = abs(manager.getLongProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)) / 1000000.0
            val voltage = (batteryIntent(context)?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0) ?: 0) / 1000.0
            val power = String.format("%.2f", current * voltage)

            val mCurrent = if (isShowMoreC) {
                "${(current * 1000).toInt()} mA"
            } else {
                "${String.format("%.1f", abs(current))} A"
            }
            val mVoltage = "${String.format("%.1f", voltage)} V"

            // 判断充满信息是否归零
            return if (current == 0.0) "" else "$mCurrent · $mVoltage · $power W"
        }
        return ""
    }
}
