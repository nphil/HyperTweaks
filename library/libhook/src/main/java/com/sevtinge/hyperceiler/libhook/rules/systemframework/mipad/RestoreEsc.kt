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
package com.sevtinge.hyperceiler.libhook.rules.systemframework.mipad


import com.sevtinge.hyperceiler.libhook.base.BaseHook
import com.sevtinge.hyperceiler.libhook.base.HookStatus
import io.github.lingqiqi5211.ezhooktool.core.findAllMethods
import io.github.lingqiqi5211.ezhooktool.xposed.dsl.createBeforeHook
import io.github.lingqiqi5211.ezhooktool.xposed.java.Deoptimizers

object RestoreEsc : BaseHook() {
    override fun init() {
        val inputManagerServiceStubImpl = findClass("com.android.server.input.InputManagerServiceStubImpl")
          inputManagerServiceStubImpl.findAllMethods { name("switchPadMode") }.single()
            .let(Deoptimizers::deoptimize)
          inputManagerServiceStubImpl.findAllMethods { name("init"); notAbstract() }.single()
            .let(Deoptimizers::deoptimize)
        findClass("com.android.server.input.config.InputCommonConfig").findAllMethods { name("setPadMode") }.single().createBeforeHook {
                it.args[0] = false
            }
        // HYPERTWEAKS: these hooks are made without the observed hook path, so no install event reached the status file and the rule read
        // "no-op". Reaching this line means every lookup above succeeded (a missing class or method throws): report it as attached.
        HookStatus.ruleEvent(javaClass.name, "INSTALLED")
        HookStatus.look("esc_key", "padmode hooks installed; acts when the keyboard is attached")
    }
}
