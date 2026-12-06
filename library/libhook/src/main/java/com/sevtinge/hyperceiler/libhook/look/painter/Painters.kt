package com.sevtinge.hyperceiler.libhook.look.painter

import android.content.res.ColorStateList
import android.content.res.Resources
import android.graphics.drawable.Drawable
import android.graphics.drawable.LayerDrawable
import android.view.View
import android.view.ViewOutlineProvider
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView

/*
 * HYPERTWEAKS: the painter interfaces of the engine / pack split (LOOK section 11).
 *
 * The engine owns the hooks, the guards and everything that names a Xiaomi class, field or method. A design pack owns what is drawn and
 * with which numbers: it implements these interfaces from the painter values of the verified bundle. Nothing here names a Xiaomi class, and
 * everything is plain Android: a painter is given a Resources, a View or a TextView the engine has already found, and a pack never reaches
 * into the host app. Painters are built once per process (their constructors read numbers and do no drawing or resource lookup) and called
 * on the main thread from the same places the engine called its own drawing code before the split.
 */

/** True when the configuration is in night mode: the pack's light and dark roles follow it. */
internal fun Resources.isNight(): Boolean = (configuration.uiMode and 0x30) == 0x20

/** A drawable of a pack that follows a palette or density change when the engine tells it the new Resources. */
abstract class PackDrawable : Drawable() {
    /** Re-reads colours and sizes from [res]; a call with an unchanged configuration changes nothing. */
    abstract fun refresh(res: Resources)
}

/** The clip shape of one list row card. The engine caches one per position and density, and recognises its own rows by this type. */
abstract class PackOutline : ViewOutlineProvider()

/** Settings rows as cards. */
interface RowPainter {
    /** The fill of a row card for the configuration of [res]. */
    fun fillColor(res: Resources): Int

    /** The clip of a row; position 1 = alone in its group, 2 = first, 3 = middle, 4 = last. */
    fun outline(position: Int, density: Float): PackOutline
}

/** The selected and pressed state of a row of the main list. */
interface RowStatePainter {
    fun create(res: Resources): PackDrawable
}

/** The search bar of the main list. */
interface SearchPainter {
    /** Dresses [bar]; returns the status text of what was applied. */
    fun apply(bar: View, res: Resources): String
}

/** Switches: the handle and the outline of the off track. */
interface SwitchPainter {
    fun handle(res: Resources, checked: Boolean): Drawable
    fun trackStrokeWidthPx(res: Resources): Int
    fun trackStrokeColor(res: Resources): Int
}

/** Dialog buttons: how the bar lays them out, their text colours and the ripple that replaces the filled background. */
interface DialogButtonPainter {
    /**
     * Lays the buttons of [panel] out: the bar's gravity and the width, weight and gravity of each button's layout params. The engine calls
     * it right after Xiaomi's bar has written its own (every measure), and sets colours and backgrounds itself through the methods below.
     */
    fun layout(panel: LinearLayout)

    fun accent(res: Resources): Int
    fun content(res: Resources): Int
    fun textColors(accent: Int, content: Int): ColorStateList
    fun ripple(density: Float, accent: Int): Drawable
}

/** The header rows of a list. */
interface HeaderPainter {
    val sizeSp: Float
    val weight: Int
    fun color(res: Resources): Int
}

/** The large page title. The collapsed title stays Xiaomi's. */
interface TitlePainter {
    fun style(tv: TextView)
}

/** Icons: the main list's and the pages' glyph circles and the details button's glyph. */
interface IconPainter {
    fun hasGlyph(glyph: String): Boolean
    fun hasPageGlyph(glyph: String): Boolean

    /** The icon of a main-list row for [glyph]; [existing] is what this painter returned for the same view before (or something else, or null). */
    fun listIcon(res: Resources, glyph: String, existing: Drawable?): Drawable
    fun pageIcon(res: Resources, glyph: String): Drawable
    fun detailsIcon(res: Resources): PackDrawable
}

/** Control Center tiles: their geometry and how a glyph and a label sit in them. */
interface TilePainter {
    val widthDp: Float
    val heightDp: Float
    val cellWidthDp: Float
    val mediaWidthDp: Float
    val activeCornerDp: Float

    /** Corner of a tile that is not active (a pill), in pixels at the system density [d]. */
    fun inactiveCornerPx(d: Float): Float
    fun labelTopFallbackPx(d: Float): Int

    /** Puts [label] inside the tile [item]: beside the glyph, centred on the tile's height. [topPx] is the plugin's own icon top margin. */
    fun layoutLabel(item: FrameLayout, label: TextView, d: Float, topPx: Int)

    /** Sizes layer [g] of [layers] (a tile's glyph) to the pack's glyph size and slot; [box] is where the glyph's content lies in its square (fractions), or null. */
    fun fitGlyph(layers: LayerDrawable, g: Int, d: Float, box: FloatArray?)
}

/** The wide slider cell of the Control Center. */
interface SliderPainter {
    /** The side margin that centres a slider of [widthPx] in its cell. */
    fun margin(d: Float, widthPx: Int): Int
}

/** The panel backdrop laid over the blur behind the shade. */
interface BackdropPainter {
    /** The framework colour id the backdrop is made from. */
    val surface: Int

    /** The blend colours of the panel: `[alpha << 24 | rgb, mode]`, the rgb read through [res] (the view's own Resources carry the palette). */
    fun blend(res: Resources): IntArray
}

/** The volume panel's slider: the unfilled column, the filled part and the icon on them. */
interface VolumePainter {
    /** The unfilled column; a new drawable for each view, it follows the palette when [PackDrawable.refresh] is called. */
    fun track(res: Resources): PackDrawable

    /** The filled part of the column, from the bottom; a new drawable for each view. */
    fun fill(res: Resources): PackDrawable

    /** The icon's colour: [onFill] true when the filled part lies under it, false when it lies on the unfilled column. */
    fun iconColor(res: Resources, onFill: Boolean): Int
}

/**
 * The lock screen's clock: the colours of the time and date text and the axes of the clock font. The sizes and margins are table
 * values (T1), not painter values. The colours are read through the view's own Resources, so the palette overlay and the day or night
 * mode apply.
 */
interface LockClockPainter {
    fun timeColor(res: Resources): Int

    fun dateColor(res: Resources): Int

    /** The clock font's variable axes, in the form [android.widget.TextView.setFontVariationSettings] takes. */
    val timeAxes: String

    /** Weight of the date font (a weight of the pack's family). */
    val dateWeight: Int

    /** Weight of the clock font (a weight of the pack's family; the axes refine it). */
    val timeWeight: Int

    /** Weight of the bottom indication line's font. */
    val indicationWeight: Int

    /**
     * The pack's own time view for the lock screen: it draws the hour over the minute from the text Xiaomi sets, measures from the glyph
     * bounds so nothing is cut, leaves [date]'s line (the date text above the clock in the notification state) free above its digits, and
     * draws the date line and the owner's message under the digits (it then also implements [LockTimeView]). Null keeps Xiaomi's view.
     */
    fun timeView(context: android.content.Context, date: android.widget.TextView): android.widget.TextView?
}

/**
 * What the pack's own lock screen clock view offers the engine besides being a text view: it draws a message line (the owner's text from
 * the lock screen editor) under the date line. Empty clears it.
 */
interface LockTimeView {
    fun setMessage(message: String)
}

/**
 * The PIN pad of the unlock screen (visual only): the round digit key's background, and the digit's weight and colours. Sizes are table
 * values. Nothing here knows what a key does.
 */
interface UnlockPainter {
    /** Weight of the digit font. */
    val digitWeight: Int

    /** The digit's colour: [pressed] while its key is held. */
    fun digitColor(res: Resources, pressed: Boolean): Int

    /** The key's resting fill (for the on-device check). */
    fun keyFill(res: Resources): Int

    /** A new background for one key (round, the same circle in the pressed colour while held); it follows the palette when the key is recreated. */
    fun keyBackground(res: Resources): android.graphics.drawable.Drawable
}

/** One spring in the units Xiaomi's animation kit takes (damping ratio, response in seconds) and in the units of the design tokens (damping ratio, stiffness). */
class SpringSpec(val damping: Float, val stiffness: Float) {
    /** The kit's response time: the period of the undamped spring, 2 pi / sqrt(k). */
    val response: Float = (2.0 * Math.PI / Math.sqrt(stiffness.toDouble())).toFloat()
}

/**
 * The pack's motion: the six spring tokens (spatial for size, position and scale; effects for colour and alpha; each fast, default and
 * slow) and the spring a tile's corner morphs with. Values are slots, so a pack with another language gives other springs.
 */
interface MotionPainter {
    val spatialFast: SpringSpec
    val spatialDefault: SpringSpec
    val spatialSlow: SpringSpec
    val effectsFast: SpringSpec
    val effectsDefault: SpringSpec
    val effectsSlow: SpringSpec
    val tile: SpringSpec
}

/** The two-pane layout of the Settings home: the backdrop colour of the left pane (the right pane's page colour is a table value). */
interface PanePainter {
    fun leftBackdrop(res: Resources): Int
}

/** The font of a pack: the asset inside the module APK and the weights of its one variable file that become the family. */
class FontSpec(val asset: String, val weights: IntArray)

/** B12h: the launcher's recents. The engine hands over the views it found; the pack sizes the icon, styles the title and dresses the clear-all pill. */
interface RecentsPainter {
    /** A task card header just inflated: [icon] (may be null) and [title] (may be null). */
    fun header(icon: View?, title: TextView?)

    /** The tablet clear-all pill (a vertical-or-horizontal LinearLayout holding an icon and a text). */
    fun clearAll(pill: LinearLayout)
}

/** B12j: the pack's battery glyph. One drawable per status bar battery view; the engine feeds it the state and the tint. */
abstract class BatteryGlyph : Drawable() {
    /** [tint] is the status bar's current icon colour; a change redraws. */
    abstract fun set(level: Int, charging: Boolean, powerSave: Boolean, low: Boolean, tint: Int)
}

interface BatteryPainter {
    fun glyph(res: Resources): BatteryGlyph
}

/** B12k: the share sheet. [content] is the chooser's content view inside the bottom sheet. */
interface SharePainter {
    fun sheet(content: View)
}

/**
 * Everything the engine asks of a pack. A painter is built the first time an item asks for it, so a process pays only for the painters
 * its layers and items use (Settings never builds the Control Center's, SystemUI never builds the list's) and the start path parses no
 * value. A painter that cannot be built from the bundle's values throws at that first use, inside the item that asked, which switches
 * itself off and leaves stock.
 */
class PainterSet(
    rowsOf: () -> RowPainter,
    rowStateOf: () -> RowStatePainter,
    searchOf: () -> SearchPainter,
    switchesOf: () -> SwitchPainter,
    dialogButtonsOf: () -> DialogButtonPainter,
    headersOf: () -> HeaderPainter,
    titleOf: () -> TitlePainter,
    iconsOf: () -> IconPainter,
    tilesOf: () -> TilePainter,
    sliderOf: () -> SliderPainter,
    backdropOf: () -> BackdropPainter,
    volumeOf: () -> VolumePainter,
    lockOf: () -> LockClockPainter,
    motionOf: () -> MotionPainter,
    paneOf: () -> PanePainter,
    unlockOf: () -> UnlockPainter,
    recentsOf: () -> RecentsPainter,
    batteryOf: () -> BatteryPainter,
    shareOf: () -> SharePainter,
    val font: FontSpec,
) {
    val rows: RowPainter by lazy(rowsOf)
    val rowState: RowStatePainter by lazy(rowStateOf)
    val search: SearchPainter by lazy(searchOf)
    val switches: SwitchPainter by lazy(switchesOf)
    val dialogButtons: DialogButtonPainter by lazy(dialogButtonsOf)
    val headers: HeaderPainter by lazy(headersOf)
    val title: TitlePainter by lazy(titleOf)
    val icons: IconPainter by lazy(iconsOf)
    val tiles: TilePainter by lazy(tilesOf)
    val slider: SliderPainter by lazy(sliderOf)
    val backdrop: BackdropPainter by lazy(backdropOf)
    val volume: VolumePainter by lazy(volumeOf)
    val lock: LockClockPainter by lazy(lockOf)
    val motion: MotionPainter by lazy(motionOf)
    val pane: PanePainter by lazy(paneOf)
    val unlock: UnlockPainter by lazy(unlockOf)
    val recents: RecentsPainter by lazy(recentsOf)
    val battery: BatteryPainter by lazy(batteryOf)
    val share: SharePainter by lazy(shareOf)
}
