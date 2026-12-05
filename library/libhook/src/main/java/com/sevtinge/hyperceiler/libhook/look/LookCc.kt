package com.sevtinge.hyperceiler.libhook.look

import android.content.Context
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.view.View
import com.sevtinge.hyperceiler.common.log.XposedLog
import com.sevtinge.hyperceiler.features.look.HookRegistrar
import com.sevtinge.hyperceiler.features.look.LookSwitches
import com.sevtinge.hyperceiler.libhook.base.HookStatus
import io.github.lingqiqi5211.ezhooktool.xposed.dsl.createHook
import java.lang.reflect.Field
import java.util.Collections
import java.util.WeakHashMap

/**
 * HYPERTWEAKS: LOOK item 3, the Control Center in the palette (object swap at plugin load).
 *
 * Xiaomi's Control Center plugin builds every tile, slider and card either as glass (a blend colour mixed over the blurred backdrop, the
 * colours compiled into the plugin) or, when its own switch `ControlCenterUtils.superPowerModeOn` is set (the path it takes in super power
 * mode and on devices without blur), as plain shapes whose colours are named colour resources. The plugin's table (T1, surface `cc`) gives
 * those names palette values. This object sets the switch once when the plugin loads and keeps it set; it does not touch a view, and
 * nothing runs per frame. Preconditions are checked first (S3): the plugin table is attached and its canaries passed, the class has the
 * boolean static field and the setter. Any failure leaves the Control Center as Xiaomi built it.
 */
internal object LookCc {
    private const val TAG = "HyperTweaks.Look"
    private const val FACTORY = "com.android.systemui.shared.plugins.PluginInstance\$PluginFactory"
    private const val UTILS = "miui.systemui.controlcenter.utils.ControlCenterUtils"

    @Volatile
    private var off = false
    private val done: MutableSet<ClassLoader> = Collections.synchronizedSet(Collections.newSetFromMap(WeakHashMap()))

    private const val TILE_ICON = "miui.systemui.controlcenter.qs.tileview.QSTileItemIconView"
    private const val ACTIVE_CORNER_DP = 25.7f

    /** The shapes layer is on: active tiles get the 24 dp corner. */
    private var shapes = false

    /** The plugin's own 24 dp card corner: its dp is not the system's (Xiaomi lays the Control Center out at 0.93 of it), so the tile corner is read from it. */
    private var cornerId = 0
    private var pluginRes: android.content.res.Resources? = null

    fun install(host: ClassLoader, shapesOn: Boolean): Boolean {
        shapes = shapesOn
        HookRegistrar.require("PLUGIN_LOADED")
        val factory = Class.forName(FACTORY, false, host)
        val create = factory.declaredMethods.filter { it.name == "createPluginContext" && it.parameterCount == 0 }
        if (create.size != 1) return false
        create[0].createHook {
            after { param ->
                if (!off && LookEngine.live()) {
                    try {
                        onPlugin(param.result as? Context)
                    } catch (t: Throwable) {
                        off = true
                        XposedLog.e(TAG, "control center failed", t)
                        HookStatus.look("cc", "failed:" + t.javaClass.simpleName)
                    }
                }
            }
        }
        HookStatus.look("cc", "waiting")
        hookBackdrop(host)
        return true
    }

    private const val BLEND = "com.miui.systemui.shade.blur.ShadeBlendBlurController\$BlendBackground"

    /** Our backdrop: the palette's dark surface at 95 % (alpha F2), mode 3 (a plain colour laid over the blur, as the cards use). */
    private const val BACKDROP_ALPHA = 0xF2
    private const val BLEND_PLAIN = 3

    /**
     * HYPERTWEAKS: the panel backdrop. Xiaomi blends a 32 % grey into the blurred windows behind the shade, so a pale window behind
     * the panel dropped the white tile labels and the date to 1.8 to 3:1. After the blend colours are read (once at creation and on a
     * configuration change, never per frame) they are replaced with the palette's dark surface, nearly opaque, so the palette's
     * on-surface label colour reads at 7:1 or better whatever lies behind. The panel stays a dark one in light mode too: the
     * clock, date and status icons above it are white in both modes.
     */
    private fun hookBackdrop(host: ClassLoader) {
        try {
            val cls = Class.forName(BLEND, false, host)
            val update = cls.getDeclaredMethod("updateBlendColors")
            val apply = cls.getDeclaredMethod("applyBlendColors")
            val colors = cls.getDeclaredField("blendColors")
            val view = cls.getDeclaredField("view")
            if (colors.type != IntArray::class.java || !View::class.java.isAssignableFrom(view.type)) {
                HookStatus.look("cc_backdrop", "skipped:field")
                return
            }
            colors.isAccessible = true
            view.isAccessible = true
            apply.isAccessible = true
            val surface = android.content.res.Resources.getSystem().getIdentifier("system_surface_dark", "color", "android")
            if (surface == 0) {
                HookStatus.look("cc_backdrop", "skipped:colour")
                return
            }
            HookRegistrar.require("CC_BACKDROP")
            update.createHook {
                after { param ->
                    if (!off && LookEngine.live()) {
                        try {
                            // The view's own Resources carry the palette overlay; Resources.getSystem() does not.
                            val c = (view.get(param.thisObject) as View).resources.getColor(surface, null)
                            colors.set(param.thisObject, intArrayOf((BACKDROP_ALPHA shl 24) or (c and 0xFFFFFF), BLEND_PLAIN))
                            apply.invoke(param.thisObject)
                            HookStatus.look("cc_backdrop", "applied")
                        } catch (t: Throwable) {
                            off = true
                            XposedLog.e(TAG, "control center backdrop failed", t)
                            HookStatus.look("cc_backdrop", "failed:" + t.javaClass.simpleName)
                        }
                    }
                }
            }
            HookStatus.look("cc_backdrop", "waiting")
        } catch (e: ReflectiveOperationException) {
            HookStatus.look("cc_backdrop", "skipped:class")
        }
    }

    private fun onPlugin(ctx: Context?) {
        if (ctx == null || ctx.packageName != LookSwitches.PLUGIN) return
        val loader = ctx.classLoader ?: return
        if (!done.add(loader)) return
        if (!LookEngine.tableApplied(LookSwitches.PLUGIN_TABLE)) {
            HookStatus.look("cc", "skipped:plugin-table")
            return
        }
        pluginRes = ctx.resources
        cornerId = ctx.resources.getIdentifier("control_center_universal_corner_radius", "dimen", ctx.packageName)
        if (cornerId != 0) HookStatus.look("cc_density", (ctx.resources.getDimensionPixelSize(cornerId) / ACTIVE_CORNER_DP).toString())
        val utils = try {
            Class.forName(UTILS, false, loader)
        } catch (e: ClassNotFoundException) {
            HookStatus.look("cc", "skipped:class")
            return
        }
        val flag: Field = utils.getDeclaredField("superPowerModeOn")
        val setter = utils.getDeclaredMethod("setSuperPowerModeOn", java.lang.Boolean.TYPE)
        if (flag.type != java.lang.Boolean.TYPE || !java.lang.reflect.Modifier.isStatic(flag.modifiers)) {
            HookStatus.look("cc", "skipped:field")
            return
        }
        HookRegistrar.require("CC_BLUR_STATE")
        // The plugin's own listener writes the real state here when it changes; the look keeps the glass path off whatever it says.
        flag.isAccessible = true
        // The plugin's own state, as it last wrote it: what the switch gets back when the look is rolled back.
        var real = flag.getBoolean(null)
        setter.createHook {
            before { param ->
                real = param.args[0] as Boolean
                if (!off && LookEngine.live()) param.args[0] = true
            }
        }
        flag.setBoolean(null, true)
        if (!LookEngine.undoOnRollback { flag.setBoolean(null, real) }) return
        HookStatus.look("cc", "applied")
        if (shapes) {
            hookTiles(loader)
            hookGeometry(loader)
        }
    }

    /** Active tiles take a 24 dp corner when the tile builds its background; the inactive tile stays Xiaomi's circle. */
    private fun hookTiles(loader: ClassLoader) {
        val tile = Class.forName(TILE_ICON, false, loader)
        val build = tile.declaredMethods.filter {
            it.name == "getActiveBackgroundDrawable" && it.parameterCount == 1 && Drawable::class.java.isAssignableFrom(it.returnType)
        }
        val card = tile.getDeclaredField("card")
        if (build.size != 1 || card.type != java.lang.Boolean.TYPE || cornerId == 0) {
            HookStatus.look("cc_tiles", "skipped:shape")
            return
        }
        card.isAccessible = true
        HookRegistrar.require("CC_TILE_BG")
        build[0].createHook {
            after { param ->
                if (!off && LookEngine.live()) {
                    try {
                        val view = param.thisObject as? View
                        val bg = param.result as? GradientDrawable
                        if (view != null && bg != null && pluginRes != null && !card.getBoolean(view)) {
                            (bg.mutate() as GradientDrawable).cornerRadius = pluginRes!!.getDimensionPixelSize(cornerId).toFloat()
                        }
                    } catch (t: Throwable) {
                        off = true
                        XposedLog.e(TAG, "control center tiles failed", t)
                        HookStatus.look("cc_tiles", "failed:" + t.javaClass.simpleName)
                    }
                }
            }
        }
        HookStatus.look("cc_tiles", "applied")
    }

    private const val TILE_VIEW = "miui.systemui.controlcenter.qs.tileview.QSTileItemView"
    private const val MEDIA_HOLDER = "miui.systemui.controlcenter.panel.main.media.MediaPlayerController\$MediaPlayerViewHolder"
    private const val TILE_W_DP = 136f
    private const val TILE_H_DP = 72f
    private const val GLYPH_DP = 24f
    private const val PAD_START_DP = 16f
    private const val GAP_DP = 8f
    private const val PAD_END_DP = 8f
    private const val CELL_W_DP = 144f
    private const val PROBE_PX = 64
    private const val MEDIA_W_DP = 280f
    private const val SLIDER_HOLDER = "miui.systemui.controlcenter.panel.main.recyclerview.ToggleSliderViewHolder"

    private var stateInt: Field? = null
    private val labelColorIds = IntArray(3)

    /** The tile's label colour: the glyph's own colour for the state (on primary, on surface, on surface variant), read from the plugin's table. */
    private fun labelColor(state: Int): Int {
        val res = pluginRes ?: return 0
        val slot = if (state == 2) 0 else if (state == 1) 1 else 2
        if (labelColorIds[slot] == 0) {
            labelColorIds[slot] = res.getIdentifier(
                if (slot == 0) "qs_icon_enabled_color" else if (slot == 1) "qs_icon_disabled_color" else "qs_icon_unavailable_color",
                "color", LookSwitches.PLUGIN
            )
        }
        return if (labelColorIds[slot] == 0) 0 else res.getColor(labelColorIds[slot], null)
    }

    private fun labelOf(item: android.view.ViewGroup): android.widget.TextView? {
        for (i in 0 until item.childCount) {
            val c = item.getChildAt(i)
            if (c is android.widget.TextView) return c
        }
        return null
    }

    /**
     * B12b, the Pixel grid: cells 144 x 80 dp, tiles 136 x 72 dp with the label inside. The plugin table gives the cell sizes (T1); here the
     * tile's icon view gets its 136 x 72 size and its glyph moves up (a layer inset, 24 dp glyph), the label moves to the bottom of the
     * tile and takes the glyph's colour for the tile's state, and the media card takes the width of its two cells. Each runs at creation, on a
     * configuration change or a tile state change, never per frame.
     */
    private fun hookGeometry(loader: ClassLoader) {
        val tile = Class.forName(TILE_ICON, false, loader)
        val card = tile.getDeclaredField("card").apply { isAccessible = true }
        val iconF = tile.getDeclaredField("icon").apply { isAccessible = true }
        val stateF = tile.getDeclaredField("state").apply { isAccessible = true }
        val sizeM = tile.getDeclaredMethod("updateIconSize").apply { isAccessible = true }
        val updM = tile.declaredMethods.filter { it.name == "updateIconInternal" && it.parameterCount == 5 }
        val itemSize = Class.forName(TILE_VIEW, false, loader).getDeclaredMethod("updateSize")
        val changeExpand = Class.forName(TILE_VIEW, false, loader).getDeclaredMethod("changeExpand").apply { isAccessible = true }
        val mediaSize = Class.forName(MEDIA_HOLDER, false, loader).getDeclaredMethod("updateSize").apply { isAccessible = true }
        val mediaRadius = Class.forName(MEDIA_HOLDER, false, loader).getDeclaredMethod("updateRadius").apply { isAccessible = true }
        if (updM.size != 1 || card.type != java.lang.Boolean.TYPE) {
            HookStatus.look("cc_geometry", "skipped:shape")
            return
        }
        HookRegistrar.require("CC_TILE_SIZE")
        HookRegistrar.require("CC_TILE_ICON")
        HookRegistrar.require("CC_TILE_LABEL")
        HookRegistrar.require("CC_MEDIA_SIZE")
        HookRegistrar.require("CC_SLIDER_SIZE")
        sizeM.createHook {
            after { param ->
                if (!off && LookEngine.live()) guard("size") {
                    val v = param.thisObject as android.widget.LinearLayout
                    if (card.getBoolean(v)) return@guard
                    val iv = iconF.get(v) as android.widget.ImageView
                    val d = sd()
                    val lp = iv.layoutParams ?: return@guard
                    lp.width = Math.round(TILE_W_DP * d)
                    lp.height = Math.round(TILE_H_DP * d)
                    iv.layoutParams = lp
                    v.gravity = android.view.Gravity.CENTER_HORIZONTAL
                }
            }
        }
        updM[0].createHook {
            after { param ->
                if (!off && LookEngine.live()) guard("icon") {
                    val v = param.thisObject as android.widget.LinearLayout
                    if (card.getBoolean(v)) return@guard
                    val iv = iconF.get(v) as android.widget.ImageView
                    val d = sd()
                    val st = stateF.get(v) ?: return@guard
                    val f = stateInt ?: st.javaClass.getField("state").also { stateInt = it }
                    val active = f.getInt(st) == 2
                    val layers = iv.drawable as? android.graphics.drawable.LayerDrawable
                    if (layers != null && layers.numberOfLayers >= 2) {
                        val g = layers.numberOfLayers - 1
                        fitGlyph(layers, g, d)
                        (layers.getDrawable(0) as? android.graphics.drawable.GradientDrawable)?.let {
                            it.cornerRadius = if (active) pluginRes!!.getDimensionPixelSize(cornerId).toFloat() else TILE_H_DP * d / 2
                            iv.invalidateOutline()
                        }
                    }
                    val item = v.parent?.parent as? android.view.ViewGroup ?: return@guard
                    val c = labelColor(f.getInt(st))
                    if (c != 0) labelOf(item)?.setTextColor(c)
                }
            }
        }
        itemSize.createHook { after { param -> layoutLabel(param.thisObject) } }
        changeExpand.createHook { after { param -> layoutLabel(param.thisObject) } }
        val sliderSize = Class.forName(SLIDER_HOLDER, false, loader).getDeclaredMethod("updateSize")
        mediaSize.createHook { after { param -> widenMedia(param.thisObject) } }
        mediaRadius.createHook { after { param -> widenMedia(param.thisObject) } }
        sliderSize.createHook {
            after { param ->
                if (!off && LookEngine.live()) guard("slider") {
                    // the slider keeps the stock shape (the plugin's 1 x 2 rows); only its cell is wider than stock, so it is centred in it
                    val root = param.thisObject.javaClass.getField("itemView").get(param.thisObject) as View
                    val lp = root.layoutParams as? android.view.ViewGroup.MarginLayoutParams ?: return@guard
                    val rid = pluginRes?.getIdentifier("control_center_universal_1_row_size", "dimen", LookSwitches.PLUGIN) ?: 0
                    if (rid == 0) return@guard
                    val w = pluginRes!!.getDimensionPixelSize(rid)
                    val m = Math.max(0, Math.round((CELL_W_DP * sd() - w) / 2f))
                    if (lp.width != w || lp.leftMargin != m || lp.rightMargin != m) {
                        lp.width = w
                        lp.leftMargin = m
                        lp.rightMargin = m
                        root.layoutParams = lp
                    }
                }
            }
        }
        HookStatus.look("cc_geometry", "applied")
    }

    /** The system's density: the plugin's own contexts carry a scaled one, and the grid is specified in system dp. */
    private fun sd(): Float = android.content.res.Resources.getSystem().displayMetrics.density

    private fun layoutLabel(view: Any) {
        if (off || !LookEngine.live()) return
        guard("label") {
            val item = view as android.widget.FrameLayout
            val label = labelOf(item) ?: return@guard
            val d = sd()
            val lp = label.layoutParams as android.widget.FrameLayout.LayoutParams
            // Pixel: the glyph at the start of the pill, the label beside it, both centred on the pill's height. The label's box is the
            // pill (same top as the icon frame, 72 dp high), left of it the pad and the glyph, right of it the end pad.
            val res = pluginRes
            val topId = res?.getIdentifier("qs_tile_item_icon_margin_top", "dimen", LookSwitches.PLUGIN) ?: 0
            val top = if (res != null && topId != 0) res.getDimensionPixelSize(topId) else Math.round(4f * d)
            val edge = (CELL_W_DP - TILE_W_DP) / 2
            lp.gravity = android.view.Gravity.LEFT or android.view.Gravity.TOP
            lp.width = android.view.ViewGroup.LayoutParams.MATCH_PARENT
            lp.height = Math.round(TILE_H_DP * d)
            lp.setMargins(Math.round((edge + PAD_START_DP + GLYPH_DP + GAP_DP) * d), top, Math.round((edge + PAD_END_DP) * d), 0)
            label.layoutParams = lp
            label.gravity = android.view.Gravity.LEFT or android.view.Gravity.CENTER_VERTICAL
            label.maxLines = 2
            label.ellipsize = android.text.TextUtils.TruncateAt.END
            label.hyphenationFrequency = android.text.Layout.HYPHENATION_FREQUENCY_NONE
            if (item.indexOfChild(label) != item.childCount - 1) label.bringToFront()
        }
    }

    private val fitted: MutableMap<android.graphics.drawable.LayerDrawable, Drawable> = WeakHashMap()
    private var probe: android.graphics.Bitmap? = null
    private val probePixels = IntArray(PROBE_PX * PROBE_PX)

    /**
     * Where a glyph's drawn content lies inside its own square, as fractions [left, top, right, bottom], or null when it cannot be measured.
     * The glyph is drawn once, from a copy of its constant state (so nothing of the tile's own animation is touched), into a 64 px bitmap;
     * the opaque pixels give the box. An animated glyph is drawn at its end state (the tile shows that one at rest; its first frame is a
     * different picture, e.g. a sun without rays): the copy is started and stopped, and its first software draw replays both on the UI
     * thread. Runs when a tile builds or changes its glyph; a glyph that cannot be measured returns null.
     */
    @Synchronized
    private fun contentBox(glyph: Drawable): FloatArray? {
        try {
            val copy = glyph.constantState?.newDrawable()?.mutate() ?: return null
            if (copy is android.graphics.drawable.AnimatedVectorDrawable) {
                copy.start()
                copy.stop()
            }
            val bmp = probe ?: android.graphics.Bitmap.createBitmap(PROBE_PX, PROBE_PX, android.graphics.Bitmap.Config.ARGB_8888).also { probe = it }
            bmp.eraseColor(0)
            copy.setBounds(0, 0, PROBE_PX, PROBE_PX)
            copy.draw(android.graphics.Canvas(bmp))
        } catch (t: Throwable) {
            XposedLog.e(TAG, "glyph probe failed", t)
            return null
        }
        val bmp = probe ?: return null
        bmp.getPixels(probePixels, 0, PROBE_PX, 0, 0, PROBE_PX, PROBE_PX)
        var l = PROBE_PX
        var t = PROBE_PX
        var r = -1
        var b = -1
        for (y in 0 until PROBE_PX) {
            for (x in 0 until PROBE_PX) {
                if ((probePixels[y * PROBE_PX + x] ushr 24) > 100) {
                    if (x < l) l = x
                    if (x > r) r = x
                    if (y < t) t = y
                    if (y > b) b = y
                }
            }
        }
        if (r < 0) return null
        return floatArrayOf(l.toFloat() / PROBE_PX, t.toFloat() / PROBE_PX, (r + 1).toFloat() / PROBE_PX, (b + 1).toFloat() / PROBE_PX)
    }

    /**
     * One glyph size for every tile (Pixel: 24 dp), at the start of the pill, centred on its height. The tile's own glyph layer has a size
     * that depends on the picture type (a vector 34, a bitmap 30, an animated glyph the whole tile, each with its own padding), so the
     * layer is sized from the glyph's measured content: the longest side of what is drawn becomes 24 dp and its centre goes to the slot.
     */
    private fun fitGlyph(layers: android.graphics.drawable.LayerDrawable, g: Int, d: Float) {
        val glyph = layers.getDrawable(g)
        if (fitted[layers] === glyph) return
        val box = contentBox(glyph)
        val side = GLYPH_DP * d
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
        val slotX = (PAD_START_DP + GLYPH_DP / 2) * d
        val slotY = TILE_H_DP * d / 2
        val px = Math.round(size)
        layers.setLayerGravity(g, android.view.Gravity.LEFT or android.view.Gravity.TOP)
        layers.setLayerSize(g, px, px)
        layers.setLayerInset(g, Math.round(slotX - cx * size), Math.round(slotY - cy * size), 0, 0)
        // ImageView gives a new drawable its bounds inside setImageDrawable, before this runs on a tile that already has a frame (every tile
        // updated after its first layout), and a layer drawable lays its layers out only when its bounds change: change them and back
        val b = layers.copyBounds()
        if (!b.isEmpty) {
            layers.setBounds(0, 0, 0, 0)
            layers.setBounds(b)
        }
        fitted[layers] = glyph
    }

    private fun widenMedia(holder: Any) {
        if (off || !LookEngine.live()) return
        guard("media") {
            val root = holder.javaClass.getField("itemView").get(holder) as View
            val lp = root.layoutParams ?: return@guard
            lp.width = Math.round(MEDIA_W_DP * sd())
            root.layoutParams = lp
        }
    }

    private inline fun guard(what: String, block: () -> Unit) {
        try {
            block()
        } catch (t: Throwable) {
            off = true
            XposedLog.e(TAG, "control center geometry failed: $what", t)
            HookStatus.look("cc_geometry", "failed:" + what + ":" + t.javaClass.simpleName)
        }
    }
}
