package com.sevtinge.hyperceiler.libhook.look

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.LayerDrawable
import android.view.View
import com.sevtinge.hyperceiler.common.log.XposedLog
import com.sevtinge.hyperceiler.features.look.HookRegistrar
import com.sevtinge.hyperceiler.libhook.base.HookStatus
import io.github.lingqiqi5211.ezhooktool.xposed.dsl.createHook
import java.lang.reflect.Field

/**
 * HYPERTWEAKS: LOOK item 8, rows as separate cards (Settings).
 *
 * Xiaomi draws one rounded rectangle per group behind the rows and clips the first and last row to its corners. Android 17 draws each row
 * as its own card: 20 dp corners at the ends of a group, 4 dp at the joints, a 2 dp gap, no divider. The group rectangle cannot be
 * swapped for another decoration (it is a private class of the kit), so the rows paint the difference themselves: when a row binds
 * (`ViewOutlineHelper.setItemCardOutline`, once per row on scroll, never per frame) its background gets one more layer on top of what
 * Xiaomi put there. That layer paints the colour of the page behind the list in the 2 dp strips and in the corner notches, so the group
 * rectangle shows through only as separate cards. Nothing is removed: the stock background, padding, outline and press effects stay.
 *
 * All or nothing on every list: the same rule runs for every row of every list that binds through the kit's card helper. If the page colour
 * behind a list cannot be found (no opaque colour among the parents), that list stays stock. A failure switches the item off for the life of
 * the process and never reaches Settings.
 */
internal object LookRows {
    private const val TAG = "HyperTweaks.Look"
    private const val HELPER = "miuix.recyclerview.card.base.ViewOutlineHelper"
    private const val HOLDER = "androidx.recyclerview.widget.RecyclerView\$ViewHolder"
    const val OUTER_DP = 20f
    const val JOINT_DP = 4f
    const val GAP_DP = 2f

    @Volatile
    private var off = false
    private var itemView: Field? = null
    private val pad = Rect()
    private var lastBackdrop = 0

    fun install(cl: ClassLoader): Boolean {
        HookRegistrar.require("CARD_ROWS")
        val helper = Class.forName(HELPER, false, cl)
        val holder = Class.forName(HOLDER, false, cl)
        itemView = holder.getField("itemView")
        val bind = helper.getDeclaredMethod(
            "setItemCardOutline", holder, Int::class.javaPrimitiveType, Float::class.javaPrimitiveType, Boolean::class.javaPrimitiveType, Long::class.javaPrimitiveType,
        )
        bind.createHook {
            after { param ->
                if (!off && LookEngine.live()) {
                    try {
                        val view = itemView?.get(param.args[0]) as? View ?: return@after
                        apply(view, param.args[1] as Int, param.args[2] as Float)
                    } catch (t: Throwable) {
                        off = true
                        XposedLog.e(TAG, "rows failed", t)
                        HookStatus.look("rows", "failed:" + t.javaClass.simpleName)
                    }
                }
            }
        }
        HookStatus.look("rows", "waiting")
        return true
    }

    /** The first opaque colour among the row's parents: the page the cards sit on. */
    private fun backdrop(view: View): Int {
        var p = view.parent
        var depth = 0
        while (p is View && depth < 16) {
            val d = p.background
            val c = colorOf(d)
            if (c != null && (c ushr 24) == 255) return c
            p = p.parent
            depth++
        }
        return 0
    }

    private fun colorOf(d: Drawable?): Int? {
        if (d == null) return null
        if (d is ColorDrawable) return d.color
        val cur = d.current
        if (cur is ColorDrawable) return cur.color
        return null
    }

    private fun apply(view: View, type: Int, radius: Float) {
        val own = (view.background as? Rows)
        if (type !in 1..4 || radius <= 0f) {
            own?.mask?.set(0, 0, 0, 0)
            return
        }
        val color = backdrop(view)
        if (color == 0) {
            own?.mask?.set(0, 0, 0, 0)
            if (own == null) HookStatus.look("rows_backdrop", "none")
            return
        }
        if (color != lastBackdrop) {
            lastBackdrop = color
            HookStatus.look("rows_backdrop", "#%06x".format(color and 0xffffff))
        }
        val density = view.resources.displayMetrics.density
        val rows = own ?: Rows(view.background).also {
            view.background = it
            HookStatus.look("rows", "applied")
        }
        rows.under?.getPadding(pad)
        rows.mask.set(type, color, Math.round(pad.left.toFloat()), Math.round(pad.right.toFloat()), density)
    }

    /** The stock background with the mask on top. Padding, states and callbacks stay the stock ones (a layer drawable forwards them). */
    private class Rows(val under: Drawable?) : LayerDrawable(arrayOf(under ?: ColorDrawable(0), Mask())) {
        val mask: Mask = getDrawable(1) as Mask

        init {
            // Stack mode: every layer keeps the full bounds (the default nests, insetting the mask by the stock padding a second time).
            paddingMode = PADDING_MODE_STACK
        }
    }

    private class Mask : Drawable() {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val path = Path()
        private var type = 0
        private var color = 0
        private var padL = 0
        private var padR = 0
        private var density = 1f
        private var dirty = true

        fun set(type: Int, color: Int, padL: Int, padR: Int, density: Float) {
            if (type == this.type && color == this.color && padL == this.padL && padR == this.padR && density == this.density) return
            this.type = type
            this.color = color
            this.padL = padL
            this.padR = padR
            this.density = density
            dirty = true
            invalidateSelf()
        }

        fun set(type: Int, color: Int, padL: Int, padR: Int) = set(type, color, padL, padR, density)

        override fun onBoundsChange(bounds: Rect) {
            dirty = true
        }

        private fun rebuild() {
            dirty = false
            path.reset()
            val b = bounds
            val outer = OUTER_DP * density
            val joint = JOINT_DP * density
            val half = GAP_DP * density / 2f
            val hasPrev = type == 3 || type == 4
            val hasNext = type == 2 || type == 3
            val top = if (type == 1 || type == 2) outer else joint
            val bottom = if (type == 1 || type == 4) outer else joint
            val card = RectF(b.left + padL.toFloat(), b.top + if (hasPrev) half else 0f, b.right - padR.toFloat(), b.bottom - if (hasNext) half else 0f)
            path.fillType = Path.FillType.EVEN_ODD
            path.addRect(RectF(b.left + padL.toFloat(), b.top.toFloat(), b.right - padR.toFloat(), b.bottom.toFloat()), Path.Direction.CW)
            path.addRoundRect(card, floatArrayOf(top, top, top, top, bottom, bottom, bottom, bottom), Path.Direction.CW)
        }

        override fun draw(canvas: Canvas) {
            if (type == 0 || color == 0) return
            if (dirty) rebuild()
            paint.color = color
            canvas.drawPath(path, paint)
        }

        override fun setAlpha(alpha: Int) {}
        override fun setColorFilter(cf: ColorFilter?) {}

        @Deprecated("Deprecated in Java")
        override fun getOpacity() = PixelFormat.TRANSLUCENT
    }
}
