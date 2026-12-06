package com.sevtinge.hyperceiler.libhook.look

import android.content.res.ColorStateList
import android.graphics.Typeface
import android.util.TypedValue
import android.view.ViewGroup
import android.widget.TextView
import com.sevtinge.hyperceiler.common.log.XposedLog
import com.sevtinge.hyperceiler.features.look.HookRegistrar
import com.sevtinge.hyperceiler.libhook.base.HookStatus
import com.sevtinge.hyperceiler.libhook.look.painter.LockClockPainter
import io.github.lingqiqi5211.ezhooktool.xposed.dsl.createHook
import java.lang.ref.WeakReference
import java.lang.reflect.Field
import java.lang.reflect.Method
import java.util.Collections
import java.util.WeakHashMap

/**
 * HYPERTWEAKS: LOOK item 12, the lock screen clock in the Pixel style.
 *
 * Xiaomi's tablet lock screen shows its Pad clock A (`PadExclusiveAClock`): a time and a date line in a wide display font, drawn as glass
 * (a blend colour over the blurred wallpaper, or a gradient) through hidden view methods. The sizes come from the style table (T1:
 * `miui_pad_exclusive_a_time_size` and `..._date_size`; Xiaomi rebuilds the layout every minute, so a size set on a view would not stay).
 * The font and the colours cannot be named by a table: Xiaomi sets the typeface in `setClockStyleInfo` and the text colour in
 * `updateColor`, and the clock style's `clockEffect` decides whether it draws glass. This hooks those two places (once per style or
 * palette change, never per second or per frame):
 *  - before `setClockStyleInfo`: the style's effect is set to 0 ("none"), so Xiaomi's own code takes its plain-colour path and clears the
 *    glass it applied before (its next lines call `clearColorEffect`);
 *  - after `setClockStyleInfo`: the pack's typeface goes on the time and date views;
 *  - after `updateColor`: the pack's colours go on both.
 * The AOD clock (another style of the same class) stays Xiaomi's. Each step compares before it sets. Preconditions are checked first (S3);
 * a failure puts the hooks to pass-through and gives the views their typefaces back.
 */
internal object LookLock {
    private const val TAG = "HyperTweaks.Look"
    private const val CLOCK = "com.miui.clock.padexclusive.a.PadExclusiveAClock"
    private const val INFO = "com.miui.clock.module.ClockStyleInfo"

    @Volatile
    private var off = false
    private lateinit var painter: LockClockPainter
    private lateinit var timeView: Field
    private lateinit var dateView: Field
    private lateinit var clockInfo: Field
    private lateinit var effect: Field
    private lateinit var displayType: Field
    private lateinit var isAod: Method

    @Volatile
    private var tableOk: Boolean? = null
    private var reported = false
    private var lastTime = 0
    private var lastDate = 0

    /** The clocks seen, so a font that arrives late can be applied to them. Held weakly. */
    private val clocks: MutableMap<Any, Boolean> = Collections.synchronizedMap(WeakHashMap())

    /** What a text view had before: its typeface, to put back on a rollback. */
    private class Seen(val original: Typeface?, var applied: Typeface?, var axes: String?)

    private val seen: MutableMap<TextView, Seen> = Collections.synchronizedMap(WeakHashMap())

    /** What a text view's colours were before this hook set one: the latest list that was not ours. Kept apart from [seen] (the font may never load). */
    private val colors: MutableMap<TextView, ColorStateList> = Collections.synchronizedMap(WeakHashMap())

    /** The clock styles whose effect was set to 0 and what it was. */
    private val styles = ArrayList<Pair<WeakReference<Any>, Int>>()

    /** The clocks whose time view was replaced by the pack's own view (keyed by the own view): the view Xiaomi made, to put back. */
    private class Swap(val original: TextView, val clock: WeakReference<Any>)

    private val owns: MutableMap<TextView, Swap> = Collections.synchronizedMap(WeakHashMap())

    private var faceBase: Typeface? = null
    private var timeFace: Typeface? = null
    private var dateFace: Typeface? = null

    fun install(host: ClassLoader, colors: Boolean): Boolean {
        // The clock is restyled as a whole (glass off, palette colours): without the colour layer it stays Xiaomi's.
        if (!colors) {
            HookStatus.look("lock", "skipped:colors-layer")
            return true
        }
        painter = LookEngine.painters().lock
        val cls = try {
            Class.forName(CLOCK, false, host)
        } catch (e: ClassNotFoundException) {
            HookStatus.look("lock", "skipped:class")
            return true
        }
        val info = Class.forName(INFO, false, host)
        val style = cls.getDeclaredMethod("setClockStyleInfo", info)
        val color = cls.getDeclaredMethod("updateColor")
        timeView = cls.getField("mTimeView")
        dateView = cls.getField("mDateView")
        clockInfo = field(cls, "mClockInfo")
        effect = field(info, "clockEffect")
        displayType = field(info, "displayType")
        isAod = info.getDeclaredMethod("isAODType", Integer.TYPE)
        if (!TextView::class.java.isAssignableFrom(timeView.type) || !TextView::class.java.isAssignableFrom(dateView.type) ||
            !info.isAssignableFrom(clockInfo.type) || effect.type != Integer.TYPE || displayType.type != Integer.TYPE ||
            isAod.returnType != java.lang.Boolean.TYPE || !java.lang.reflect.Modifier.isStatic(isAod.modifiers)
        ) {
            HookStatus.look("lock", "skipped:field")
            return true
        }
        clockInfo.isAccessible = true
        effect.isAccessible = true
        displayType.isAccessible = true
        isAod.isAccessible = true
        HookRegistrar.require("LOCK_CLOCK")
        HookRegistrar.require("LOCK_CLOCK_OWN")
        style.createHook {
            before { param ->
                if (off || !LookEngine.live()) return@before
                try {
                    plain(param.args[0])
                } catch (t: Throwable) {
                    fail(t)
                }
            }
            after { param ->
                if (off || !LookEngine.live()) return@after
                try {
                    paint(param.thisObject, true)
                } catch (t: Throwable) {
                    fail(t)
                }
            }
        }
        color.createHook {
            after { param ->
                if (off || !LookEngine.live()) return@after
                try {
                    paint(param.thisObject, false)
                } catch (t: Throwable) {
                    fail(t)
                }
            }
        }
        if (!LookEngine.undoOnRollback { clear() }) return true
        HookStatus.look("lock", "waiting")
        return true
    }

    /** The class that declares [name], looked up through the superclasses. */
    private fun field(start: Class<*>, name: String): Field {
        var c: Class<*>? = start
        while (c != null) {
            try {
                return c.getDeclaredField(name)
            } catch (_: NoSuchFieldException) {
                c = c.superclass
            }
        }
        throw NoSuchFieldException(name)
    }

    private fun ready(): Boolean {
        tableOk?.let { return it }
        val ok = LookEngine.tableApplied("systemui")
        tableOk = ok
        if (!ok) HookStatus.look("lock", "skipped:table")
        return ok
    }

    /** True for the always-on display's clock style, which stays Xiaomi's. */
    private fun aod(info: Any): Boolean = isAod.invoke(null, displayType.getInt(info)) as Boolean

    /** Gives the style the effect "none", so the clock's own code draws the plain colour and clears what it drew before. */
    private fun plain(info: Any?) {
        if (info == null || !ready() || aod(info)) return
        val e = effect.getInt(info)
        if (e == 0) return
        synchronized(styles) {
            styles.removeAll { it.first.get() == null }
            styles.add(WeakReference(info) to e)
        }
        effect.setInt(info, 0)
    }

    /** The pack's typeface (when [withFont]) and colours on one clock view. */
    private fun paint(clock: Any?, withFont: Boolean) {
        if (clock == null || !ready()) return
        val info = clockInfo.get(clock) ?: return
        if (aod(info)) return
        clocks[clock] = true
        if (timeView.get(clock) !is TextView) return
        val date = dateView.get(clock) as? TextView ?: return
        if (withFont) own(clock, date)
        val time = timeView.get(clock) as? TextView ?: return
        val res = time.resources
        if (withFont || seen[time] == null) font(time, date)
        val tc = painter.timeColor(res)
        if (time.currentTextColor != tc) {
            colors[time] = time.textColors
            time.setTextColor(tc)
        }
        val dc = painter.dateColor(res)
        if (date.currentTextColor != dc) {
            colors[date] = date.textColors
            date.setTextColor(dc)
        }
        // What the process resolved for the palette roles, for the on-device check (written only when it changes).
        if (tc != lastTime || dc != lastDate) {
            lastTime = tc
            lastDate = dc
            HookStatus.look("lock_time", "#%08x".format(tc))
            HookStatus.look("lock_date", "#%08x".format(dc))
        }
        if (!reported) {
            reported = true
            HookStatus.look("lock", "applied")
        }
    }

    /**
     * LOCK_CLOCK_OWN: the pack's own time view takes the place of Xiaomi's (same id, index and layout params, same field), once per clock
     * view and before Xiaomi's animation classes read it. No pack view (null) or no parent keeps Xiaomi's.
     */
    private fun own(clock: Any, date: TextView) {
        val cur = timeView.get(clock) as? TextView ?: return
        if (owns.containsKey(cur)) return
        val parent = cur.parent as? ViewGroup ?: return
        val view = painter.timeView(cur.context, date) ?: return
        val index = parent.indexOfChild(cur)
        val params = cur.layoutParams
        view.id = cur.id
        view.setTextSize(TypedValue.COMPLEX_UNIT_PX, cur.textSize)
        view.maxLines = 1
        view.typeface = cur.typeface
        view.setTextColor(cur.textColors)
        view.contentDescription = cur.contentDescription
        view.importantForAccessibility = cur.importantForAccessibility
        view.text = cur.text
        parent.removeViewAt(index)
        parent.addView(view, index, params)
        timeView.set(clock, view)
        owns[view] = Swap(cur, WeakReference(clock))
        HookStatus.look("lock_own", "applied")
    }

    /** False while the font is not installed yet (it is applied when it arrives). */
    private fun font(time: TextView, date: TextView): Boolean {
        val base = LookFont.regular ?: return false
        if (base !== faceBase) {
            faceBase = base
            timeFace = Typeface.create(base, painter.timeWeight, false)
            dateFace = Typeface.create(base, painter.dateWeight, false)
        }
        set(time, timeFace!!, painter.timeAxes)
        set(date, dateFace!!, null)
        return true
    }

    private fun set(tv: TextView, face: Typeface, axes: String?) {
        var s = seen[tv]
        if (s == null) {
            s = Seen(tv.typeface, null, null)
            seen[tv] = s
        }
        // Still what this hook set: nothing to do. Xiaomi's own setTypeface puts another face there and this runs again.
        if (tv.typeface === s.applied && tv.fontVariationSettings == axes) return
        tv.typeface = face
        if (axes != null) {
            val ok = tv.setFontVariationSettings(axes)
            HookStatus.look("lock_axes", if (ok) "applied" else "weight-only")
        }
        s.applied = tv.typeface
        s.axes = axes
    }

    /** The font arrived after the clock was set up. */
    fun onFontReady() {
        if (off || !LookEngine.live() || !::painter.isInitialized) return
        val list = synchronized(clocks) { clocks.keys.toList() }
        for (c in list) {
            try {
                paint(c, true)
            } catch (t: Throwable) {
                fail(t)
            }
        }
    }

    private fun fail(t: Throwable) {
        off = true
        XposedLog.e(TAG, "lock screen failed", t)
        HookStatus.look("lock", "failed:" + t.javaClass.simpleName)
        clear()
    }

    /** Rolled back: the styles get their effect back and the views their typefaces and text colours, whether or not the font ever loaded. */
    private fun clear() {
        val swaps = synchronized(owns) { owns.entries.map { it.key to it.value } }
        owns.clear()
        for ((view, swap) in swaps) {
            val tint = synchronized(colors) { colors[view] }
            view.post {
                val parent = view.parent as? ViewGroup ?: return@post
                val clock = swap.clock.get()
                val orig = swap.original
                orig.setTextSize(TypedValue.COMPLEX_UNIT_PX, view.textSize)
                orig.text = view.text
                orig.setTextColor(tint ?: view.textColors)
                val index = parent.indexOfChild(view)
                val params = view.layoutParams
                parent.removeViewAt(index)
                parent.addView(orig, index, params)
                if (clock != null) runCatching { timeView.set(clock, orig) }
            }
        }
        synchronized(styles) {
            for ((ref, e) in styles) {
                val info = ref.get() ?: continue
                runCatching { effect.setInt(info, e) }
            }
            styles.clear()
        }
        val tints = synchronized(colors) { colors.entries.map { it.key to it.value } }
        colors.clear()
        for ((tv, list) in tints) tv.post { tv.setTextColor(list) }
        val views = synchronized(seen) { seen.entries.map { it.key to it.value } }
        seen.clear()
        for ((tv, s) in views) {
            tv.post {
                if (s.axes != null) tv.setFontVariationSettings(null)
                tv.typeface = s.original
            }
        }
    }
}
