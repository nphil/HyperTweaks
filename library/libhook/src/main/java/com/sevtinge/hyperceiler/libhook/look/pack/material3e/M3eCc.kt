package com.sevtinge.hyperceiler.libhook.look.pack.material3e

import android.content.res.Resources
import android.graphics.drawable.LayerDrawable
import android.view.Gravity
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import com.sevtinge.hyperceiler.features.look.PackValues
import com.sevtinge.hyperceiler.libhook.look.painter.BackdropPainter
import com.sevtinge.hyperceiler.libhook.look.painter.SliderPainter
import com.sevtinge.hyperceiler.libhook.look.painter.TilePainter

/** HYPERTWEAKS: the Control Center of the material3e pack (B12b, the Pixel grid): cells 144 x 80 dp, tiles 136 x 72 dp with the label inside. */
internal class M3eTiles(v: PackValues) : TilePainter {
    override val widthDp = v.dp("cc.tile.width")
    override val heightDp = v.dp("cc.tile.height")
    override val cellWidthDp = v.dp("cc.cell.width")
    override val mediaWidthDp = v.dp("cc.media.width")
    override val activeCornerDp = v.dp("cc.tile.corner")
    private val glyphDp = v.dp("cc.glyph.size")
    private val padStartDp = v.dp("cc.glyph.padStart")
    private val gapDp = v.dp("cc.label.gap")
    private val padEndDp = v.dp("cc.label.padEnd")
    private val topFallbackDp = v.dp("cc.label.top.fallback")

    override fun inactiveCornerPx(d: Float): Float = heightDp * d / 2

    override fun labelTopFallbackPx(d: Float): Int = Math.round(topFallbackDp * d)

    override fun layoutLabel(item: FrameLayout, label: TextView, d: Float, topPx: Int) {
        val lp = label.layoutParams as FrameLayout.LayoutParams
        // Pixel: the glyph at the start of the pill, the label beside it, both centred on the pill's height. The label's box is the
        // pill (same top as the icon frame, 72 dp high), left of it the pad and the glyph, right of it the end pad.
        val edge = (cellWidthDp - widthDp) / 2
        lp.gravity = Gravity.LEFT or Gravity.TOP
        lp.width = ViewGroup.LayoutParams.MATCH_PARENT
        lp.height = Math.round(heightDp * d)
        lp.setMargins(Math.round((edge + padStartDp + glyphDp + gapDp) * d), topPx, Math.round((edge + padEndDp) * d), 0)
        label.layoutParams = lp
        label.gravity = Gravity.LEFT or Gravity.CENTER_VERTICAL
        label.maxLines = 2
        label.ellipsize = android.text.TextUtils.TruncateAt.END
        label.hyphenationFrequency = android.text.Layout.HYPHENATION_FREQUENCY_NONE
        if (item.indexOfChild(label) != item.childCount - 1) label.bringToFront()
    }

    /**
     * One glyph size for every tile (Pixel: 24 dp), at the start of the pill, centred on its height. The tile's own glyph layer has a size
     * that depends on the picture type (a vector 34, a bitmap 30, an animated glyph the whole tile, each with its own padding), so the
     * layer is sized from the glyph's measured content: the longest side of what is drawn becomes 24 dp and its centre goes to the slot.
     */
    override fun fitGlyph(layers: LayerDrawable, g: Int, d: Float, box: FloatArray?) {
        val side = glyphDp * d
        var size = side
        var cx = 0.5f
        var cy = 0.5f
        if (box != null) {
            val m = Math.max(box[2] - box[0], box[3] - box[1])
            if (m >= 0.2f) {
                size = side / m
                cx = (box[0] + box[2]) / 2
                cy = (box[1] + box[3]) / 2
            }
        }
        val slotX = (padStartDp + glyphDp / 2) * d
        val slotY = heightDp * d / 2
        val px = Math.round(size)
        layers.setLayerGravity(g, Gravity.LEFT or Gravity.TOP)
        layers.setLayerSize(g, px, px)
        layers.setLayerInset(g, Math.round(slotX - cx * size), Math.round(slotY - cy * size), 0, 0)
        // ImageView gives a new drawable its bounds inside setImageDrawable, before this runs on a tile that already has a frame (every tile
        // updated after its first layout), and a layer drawable lays its layers out only when its bounds change: change them and back
        val b = layers.copyBounds()
        if (!b.isEmpty) {
            layers.setBounds(0, 0, 0, 0)
            layers.setBounds(b)
        }
    }
}

internal class M3eSlider(v: PackValues) : SliderPainter {
    private val cellDp = v.dp("cc.cell.width")

    // the slider keeps the stock shape (the plugin's 1 x 2 rows); only its cell is wider than stock, so it is centred in it
    override fun margin(d: Float, widthPx: Int): Int = Math.max(0, Math.round((cellDp * d - widthPx) / 2f))
}

/**
 * The panel backdrop: the palette's dark surface at 95 % (alpha F2), mode 3 (a plain colour laid over the blur, as the cards use). The
 * panel stays a dark one in light mode too: the clock, date and status icons above it are white in both modes.
 */
internal class M3eBackdrop(v: PackValues) : BackdropPainter {
    private val alpha = v.intValue("panel.backdrop.alpha")
    private val mode = v.intValue("panel.backdrop.blend")
    override val surface: Int = v.colorId("panel.backdrop.surface", false)

    override fun blend(res: Resources): IntArray = intArrayOf((alpha shl 24) or (res.getColor(surface, null) and 0xFFFFFF), mode)
}
