package com.sevtinge.hyperceiler.libhook.look.pack.material3e

import android.content.Context
import android.content.res.Resources
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.text.TextPaint
import android.text.TextUtils
import android.text.format.DateFormat
import android.view.ViewGroup
import android.widget.TextView
import com.sevtinge.hyperceiler.features.look.LockClockText
import com.sevtinge.hyperceiler.libhook.look.painter.LockTimeView
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.ceil
import kotlin.math.max

/**
 * The lock screen clock of the reference: the hour over the minute (Pixel's large clock), drawn by this view in place of Xiaomi's
 * one-line time view, and under the digits the date line and the owner's message (Pixel's date line and lock message). Xiaomi keeps
 * calling the TextView methods it always did (text, size, typeface, colour, scale); the text "05:35" is split into its two numbers
 * and drawn as two lines. The size comes from the digits' real ink bounds at the current size and typeface, never from the font's
 * line metrics, and the view is made big enough for them plus a margin, so no glyph can be cut by the view's own box. When the text
 * is not two numbers (a 12-hour suffix, an empty text) the view is an ordinary TextView.
 *
 * Space above the digits is reserved for [date] (Xiaomi lays the date line over the top of the time view's box in the notification
 * state). In the lock state Xiaomi's date is gone and the date line under the digits is this view's own: the text is formatted here
 * once a minute (when Xiaomi sets the time), with [date]'s typeface, colour and size, so it follows the pack's font and table. The
 * owner's message (the signature the user typed in the lock screen editor) is set by [setMessage]. Both lines fade out as Xiaomi
 * shrinks the clock for the notification cards, while Xiaomi's own date fades in.
 */
internal class M3eStackedTime(
    context: Context,
    private val date: TextView,
    private val gapPercent: Int,
    private val messageColor: (Resources) -> Int,
) : TextView(context), LockTimeView {
    // Assigned by setText from the TextView constructor, before these initialisers run: the first text is set again by the owner.
    private var hour = ""
    private var minute = ""
    private var stacked = false
    private var ready = false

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

    private val linePaint = TextPaint(Paint.ANTI_ALIAS_FLAG)
    private var dateText = ""
    private var message = ""
    private var shownMessage: CharSequence = ""
    private var dateSize = 0f
    private var messageSize = 0f
    private var dateAscent = 0f
    private var dateDescent = 0f
    private var messageAscent = 0f
    private var messageDescent = 0f
    private var dateGap = 0f
    private var messageGap = 0f
    private var format: SimpleDateFormat? = null
    private var formatLocale: Locale? = null

    init {
        ready = true
    }

    override fun setText(text: CharSequence?, type: BufferType?) {
        super.setText(text, type)
        split(text)
        if (ready) refreshDate()
    }

    private fun split(t: CharSequence?) {
        val two = LockClockText.twoNumbers(t)
        stacked = two != null
        if (two != null) {
            hour = two[0]
            minute = two[1]
        }
    }

    /** The date line, formatted for the current locale and time zone; Xiaomi sets the time once a minute, which is often enough. */
    private fun refreshDate() {
        val locale = resources.configuration.locales[0]
        var f = format
        if (f == null || formatLocale != locale) {
            f = SimpleDateFormat(DateFormat.getBestDateTimePattern(locale, "EEEMMMd"), locale)
            format = f
            formatLocale = locale
        }
        f.timeZone = TimeZone.getDefault()
        val now = f.format(Date())
        if (now != dateText) {
            dateText = now
            if (stacked) {
                requestLayout()
                invalidate()
            }
        }
    }

    override fun setMessage(message: String) {
        if (message == this.message) return
        this.message = message
        if (stacked) {
            requestLayout()
            invalidate()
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

        // The date line and the message under the digits, in this view's own (unscaled) units.
        linePaint.typeface = date.typeface
        dateSize = date.textSize * DATE_SCALE
        messageSize = date.textSize * MESSAGE_SCALE
        linePaint.textSize = dateSize
        var fm = linePaint.fontMetrics
        dateAscent = -fm.ascent
        dateDescent = fm.descent
        val dateW = linePaint.measureText(dateText)
        dateGap = dateSize * DATE_GAP_EM
        linePaint.textSize = messageSize
        fm = linePaint.fontMetrics
        messageAscent = -fm.ascent
        messageDescent = fm.descent
        messageGap = messageSize * MESSAGE_GAP_EM
        shownMessage = if (message.isEmpty()) "" else TextUtils.ellipsize(message, linePaint, resources.displayMetrics.widthPixels * MESSAGE_MAX, TextUtils.TruncateAt.END)
        val messageW = if (shownMessage.isEmpty()) 0f else linePaint.measureText(shownMessage, 0, shownMessage.length)
        var lines = dateGap + dateAscent + dateDescent
        if (shownMessage.isNotEmpty()) lines += messageGap + messageAscent + messageDescent

        val w = ceil(max(max(hourInk, minuteInk), max(dateW, messageW)) + 2 * pad).toInt()
        val h = ceil(reserve + pad + pitch + digitH + lines + pad).toInt()
        setMeasuredDimension(resolveSize(w, widthSpec), resolveSize(h, heightSpec))
    }

    /**
     * Xiaomi shrinks this view by [scaleY] (about 0.3 with the pack's notification size) about its top and lowers it by [translationY]
     * when notification cards are shown. The digits are drawn where they clear the date line in both states: from the date's bottom
     * edge plus a gap, in this view's own (unscaled) units, at least [pad] from the top and at most the room measured for it.
     * Drawing only; the view's box, and so what it can clip, is the same. Scale and shift change per animation frame, so a change
     * invalidates the view (a few drawText calls).
     */
    override fun setScaleY(scaleY: Float) {
        val was = getScaleY()
        super.setScaleY(scaleY)
        if (stacked && was != scaleY) invalidate()
    }

    override fun setTranslationY(translationY: Float) {
        val was = getTranslationY()
        super.setTranslationY(translationY)
        if (stacked && was != translationY) invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        if (!stacked) {
            super.onDraw(canvas)
            return
        }
        val p = paint
        p.color = currentTextColor
        val s = if (scaleY > 0.05f) scaleY else 1f
        val clear = date.run { bottom + translationY } + date.lineHeight * 0.25f
        val offset = ((clear - (top + translationY)) / s).coerceIn(pad, reserve + pad)
        val first = offset + digitAbove
        canvas.drawText(hour, (width - hourInk) / 2f - hourLeft, first, p)
        canvas.drawText(minute, (width - minuteInk) / 2f - minuteLeft, first + pitch, p)

        // The date line and the message, only while the clock is full size (they fade as it shrinks for the notification cards).
        val fade = ((s - FADE_FROM) / (1f - FADE_FROM)).coerceIn(0f, 1f)
        if (fade <= 0f) return
        linePaint.typeface = date.typeface
        var base = offset + pitch + digitH + dateGap + dateAscent
        linePaint.textSize = dateSize
        linePaint.color = date.currentTextColor
        linePaint.alpha = (linePaint.alpha * fade).toInt()
        canvas.drawText(dateText, (width - linePaint.measureText(dateText)) / 2f, base, linePaint)
        if (shownMessage.isEmpty()) return
        base += dateDescent + messageGap + messageAscent
        linePaint.textSize = messageSize
        linePaint.color = messageColor(resources)
        linePaint.alpha = (linePaint.alpha * fade).toInt()
        canvas.drawText(shownMessage, 0, shownMessage.length, (width - linePaint.measureText(shownMessage, 0, shownMessage.length)) / 2f, base, linePaint)
    }

    override fun hasOverlappingRendering(): Boolean = false

    private companion object {
        const val DIGITS = "0123456789"
        const val PAD_EM = 0.06f

        /** Pixel's date line is a little larger than the small date Xiaomi's table gives the notification state; the message is a body line. */
        const val DATE_SCALE = 1.2f
        const val MESSAGE_SCALE = 1.05f
        const val DATE_GAP_EM = 0.5f
        const val MESSAGE_GAP_EM = 0.45f
        const val MESSAGE_MAX = 0.5f

        /** The lines fade out between a full-size clock and this fraction of it. */
        const val FADE_FROM = 0.7f
    }
}
