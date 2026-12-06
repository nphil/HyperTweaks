package com.sevtinge.hyperceiler.libhook.look.pack.material3e

import android.content.res.Resources
import com.sevtinge.hyperceiler.features.look.PackValues
import com.sevtinge.hyperceiler.libhook.look.painter.PanePainter
import com.sevtinge.hyperceiler.libhook.look.painter.isNight

/** HYPERTWEAKS: the left pane of the reference's two-pane Settings sits on the dim surface role; the right page is the page colour. */
internal class M3ePanes(v: PackValues) : PanePainter {
    private val backdrop = IntArray(2) { v.colorId("pane.left.bg", it == 1) }

    override fun leftBackdrop(res: Resources): Int = res.getColor(backdrop[if (res.isNight()) 1 else 0], null)
}
