package com.sevtinge.hyperceiler.libhook.look

import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.LayerDrawable
import android.view.View

/**
 * HYPERTWEAKS: the one background object a list row of the look owns (LOOK items 1 and 7).
 *
 * Three layers, drawn in this order: what Xiaomi put there (`under`, with its padding), the card fill of the look (transparent until a
 * card item sets it) and the selected / pressed state of the main list (empty until [LookRowState] sets it). Both look items go through
 * [of], so a row never carries two wrappers. The stock code may replace the row's background on a bind (the Wi-Fi rows do); [of] then wraps
 * the new one, and the item that owns a layer sets it again in the same bind. Stack mode keeps the view's bounds for every layer, and the
 * stock padding comes through [LayerDrawable.getPadding] unchanged.
 */
internal class RowBg private constructor(under: Drawable?) :
    LayerDrawable(arrayOf(under ?: ColorDrawable(0), ColorDrawable(0), ColorDrawable(0))) {

    init {
        paddingMode = PADDING_MODE_STACK
    }

    val fill: Int get() = (getDrawable(1) as ColorDrawable).color

    fun setFill(color: Int) {
        val d = getDrawable(1) as ColorDrawable
        if (d.color != color) d.color = color
    }

    /** Puts the state layer in place once; the same drawable on every later bind changes nothing. */
    fun setState(state: Drawable) {
        if (getDrawable(2) !== state) setDrawable(2, state)
    }

    /** Takes the state layer out again (the look was revoked): the row is Xiaomi's background and card fill alone. */
    fun clearState() {
        if (getDrawable(2) !is ColorDrawable) setDrawable(2, ColorDrawable(0))
    }

    companion object {
        /** The row's look background, wrapping what is there now. The padding the stock code set is kept (setting a background resets it). */
        fun of(view: View): RowBg {
            val now = view.background
            if (now is RowBg) return now
            val l = view.paddingLeft
            val t = view.paddingTop
            val r = view.paddingRight
            val b = view.paddingBottom
            val made = RowBg(now)
            view.background = made
            view.setPadding(l, t, r, b)
            return made
        }
    }
}
