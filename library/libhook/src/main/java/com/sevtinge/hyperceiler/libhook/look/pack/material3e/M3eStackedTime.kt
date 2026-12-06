package com.sevtinge.hyperceiler.libhook.look.pack.material3e

import android.content.Context
import android.graphics.Canvas
import android.graphics.Rect
import android.view.ViewGroup
import com.sevtinge.hyperceiler.features.look.LockClockText
import android.widget.TextView
import kotlin.math.ceil
import kotlin.math.max

/**
 * The lock screen clock of the reference: the hour over the minute (Pixel's large clock), drawn by this view in place of Xiaomi's
 * one-line time view. Xiaomi keeps calling the TextView methods it always did (text, size, typeface, colour, scale); the text
 * "05:35" is split into its two numbers and drawn as two lines. The size comes from the digits' real ink bounds at the current size
 * and typeface, never from the font's line metrics, and the view is made big enough for them plus a margin, so no glyph can be cut
 * by the view's own box. When the text is not two numbers (a 12-hour suffix, an empty text) the view is an ordinary TextView.
 *
 * Space above the digits is reserved for [date] (Xiaomi lays the date line over the top of the time view's box).
 */
internal class M3eStackedTime(context: Context, private val date: TextView, private val gapPercent: Int) : TextView(context) {
    // Assigned by setText from the TextView constructor, before these initialisers run: the first text is set again by the owner.
    private var hour = ""
    private var minute = ""
    private var stacked = false

    private val ink = Rect()
    private var digitAbove = 0f
    private var digitH = 0f
    private var pitch = 0f
    private var reserve = 0f
    private var pad = 0f
    private var hourLeft = 0f
    private var hourInk = 0f
    private var minuteLeft = 0f
    private var minuteInk = 0f

    override fun setText(text: CharSequence?, type: BufferType?) {
        super.setText(text, type)
        split(text)
    }

    private fun split(t: CharSequence?) {
        val two = LockClockText.twoNumbers(t)
        stacked = two != null
        if (two != null) {
            hour = two[0]
            minute = two[1]
        }
    }

    override fun onMeasure(widthSpec: Int, heightSpec: Int) {
        if (!stacked) {
            super.onMeasure(widthSpec, heightSpec)
            return
        }
        val p = paint
        p.getTextBounds(DIGITS, 0, DIGITS.length, ink)
        digitAbove = (-ink.top).toFloat()
        digitH = digitAbove + max(0, ink.bottom)
        pitch = digitH + digitH * gapPercent / 100f
        pad = ceil(p.textSize * PAD_EM)
        p.getTextBounds(hour, 0, hour.length, ink)
        hourLeft = ink.left.toFloat()
        hourInk = max(ink.width().toFloat(), p.measureText(hour))
        p.getTextBounds(minute, 0, minute.length, ink)
        minuteLeft = ink.left.toFloat()
        minuteInk = max(ink.width().toFloat(), p.measureText(minute))
        val above = (date.layoutParams as? ViewGroup.MarginLayoutParams)?.topMargin ?: 0
        val own = (layoutParams as? ViewGroup.MarginLayoutParams)?.topMargin ?: 0
        reserve = max(0f, above + date.lineHeight * 1.5f - own)
        val w = ceil(max(hourInk, minuteInk) + 2 * pad).toInt()
        val h = ceil(reserve + pad + pitch + digitH + pad).toInt()
        setMeasuredDimension(resolveSize(w, widthSpec), resolveSize(h, heightSpec))
    }

    /**
     * Xiaomi shrinks this view by [scaleY] (about 0.44) about its top and lowers it when notification cards are shown: the space kept
     * above the digits for the date line then becomes a blank band the cards need. The space is therefore drawn in proportion to how far
     * the view is from its full size (all of it at 1.0, none from [SHRUNK] down), so the digits sit under the date in both states and move
     * with the animation. Drawing only: the view's box (and what it can clip) is the same.
     */
    override fun setScaleY(scaleY: Float) {
        val was = getScaleY()
        super.setScaleY(scaleY)
        if (stacked && was != scaleY) invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        if (!stacked) {
            super.onDraw(canvas)
            return
        }
        val p = paint
        p.color = currentTextColor
        val full = ((scaleY - SHRUNK) / (1f - SHRUNK)).coerceIn(0f, 1f)
        val first = reserve * full + pad + digitAbove
        canvas.drawText(hour, (width - hourInk) / 2f - hourLeft, first, p)
        canvas.drawText(minute, (width - minuteInk) / 2f - minuteLeft, first + pitch, p)
    }

    override fun hasOverlappingRendering(): Boolean = false

    private companion object {
        const val DIGITS = "0123456789"
        const val PAD_EM = 0.06f
        const val SHRUNK = 0.5f
    }
}
