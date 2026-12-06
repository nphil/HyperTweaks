package com.sevtinge.hyperceiler.libhook.look.pack.material3e

import android.content.Context
import android.content.res.Resources
import android.widget.TextView
import com.sevtinge.hyperceiler.features.look.PackValues
import com.sevtinge.hyperceiler.libhook.look.painter.LockClockPainter
import com.sevtinge.hyperceiler.libhook.look.painter.isNight

/**
 * The lock screen clock in the reference: the clock font is Google Sans Flex with the axes of Pixel's default clock (weight, width and
 * roundness; the date line is the same family at a plain weight), and the time and date take their colours from the palette roles the
 * pack names. Under the digits the view draws the date line (the clock's colour role) and the owner's message (on surface variant).
 * Sizes are table values.
 */
internal class M3eLock(v: PackValues) : LockClockPainter {
    private val timeId = IntArray(2) { v.colorId("lock.clock.color", it == 1) }
    private val dateId = IntArray(2) { v.colorId("lock.date.color", it == 1) }
    private val messageId = IntArray(2) { v.colorId("lock.message.color", it == 1) }

    override val timeWeight: Int = v.intValue("lock.clock.weight")
    override val dateWeight: Int = v.intValue("lock.date.weight")
    override val timeAxes: String =
        "'wght' ${v.intValue("lock.clock.weight")}, 'wdth' ${v.intValue("lock.clock.width")}, 'ROND' ${v.intValue("lock.clock.round")}"

    private val gap = v.intValue("lock.clock.gap")
    override val indicationWeight: Int = v.intValue("lock.date.weight")

    override fun timeView(context: Context, date: TextView): TextView = M3eStackedTime(context, date, gap, ::messageColor)

    private fun messageColor(res: Resources): Int = res.getColor(messageId[if (res.isNight()) 1 else 0], null)

    override fun timeColor(res: Resources): Int = res.getColor(timeId[if (res.isNight()) 1 else 0], null)

    override fun dateColor(res: Resources): Int = res.getColor(dateId[if (res.isNight()) 1 else 0], null)
}
