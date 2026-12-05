package com.sevtinge.hyperceiler.libhook.look

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.TimeInterpolator
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.view.View
import com.sevtinge.hyperceiler.common.log.XposedLog
import com.sevtinge.hyperceiler.features.look.HookRegistrar
import com.sevtinge.hyperceiler.features.look.LookSwitches
import com.sevtinge.hyperceiler.libhook.base.HookStatus
import com.sevtinge.hyperceiler.libhook.look.painter.MotionPainter
import com.sevtinge.hyperceiler.libhook.look.painter.SpringSpec
import io.github.lingqiqi5211.ezhooktool.xposed.dsl.createHook
import io.github.lingqiqi5211.ezhooktool.xposed.dsl.createHooks
import java.lang.reflect.Field
import java.util.Collections
import java.util.IdentityHashMap
import java.util.WeakHashMap

/**
 * HYPERTWEAKS: LOOK item 5 (springier motion) and item 6 (tile shape change), the pack's motion.
 *
 * Xiaomi's animation kit (miuix, Folme) describes a spring as an `EaseStyle` (damping ratio and response time) and keeps the ones its
 * screens use as static fields, created once when the class loads. Each of those objects is changed IN PLACE once, to the spring the
 * pack names for its kind (size, position and scale are spatial; colour and alpha are effects). Nothing runs per frame: Xiaomi's own
 * integrator keeps running with new constants. A spring that is rebuilt on every animation or blended per frame is not reachable
 * this way and stays as Xiaomi made it (a creation point we do not have is never hooked: LOOK section 9, item 5).
 *
 * Preconditions are checked per object (S3): the object is an EaseStyle in spring mode with two factors; anything else is left
 * alone and counted. Every changed object remembers its original factors, so a rollback puts them back.
 *
 * The tile's corner morph (item 6) is our own animation: when a Control Center tile changes between off and on its background's
 * corner goes from the old radius to the new one with the pack's tile spring, evaluated in closed form by a ValueAnimator. It runs only
 * on a state change.
 */
internal object LookMotion {
    private const val TAG = "HyperTweaks.Look"
    private const val FACTORY = "com.android.systemui.shared.plugins.PluginInstance\$PluginFactory"
    private const val EASE = "miuix.animation.utils.EaseManager\$EaseStyle"
    private const val STEP = "miuix.animation.utils.EaseManager\$StepPhysicsEaseStyle"
    private const val SPRING_PHY = -2
    private const val ANIM_CONFIG = "miuix.animation.base.AnimConfig"

    private enum class Kind { SF, SD, SS, EF, ED, ES }

    @Volatile
    private var off = false
    private lateinit var motion: MotionPainter

    /** The tile spring, set when the item is on; the Control Center's tile hook reads it. */
    @Volatile
    internal var tileSpring: SpringSpec? = null
        private set

    private class Saved(val obj: Any, val setter: java.lang.reflect.Method, val original: Any, val ip: Boolean)

    private val changed = IdentityHashMap<Any, Kind>()
    private val saved = ArrayList<Saved>()
    private var conflicts = 0
    private var skippedObjects = 0
    private val doneLoaders: MutableSet<ClassLoader> = Collections.synchronizedSet(Collections.newSetFromMap(WeakHashMap()))

    private fun spec(k: Kind): SpringSpec = when (k) {
        Kind.SF -> motion.spatialFast
        Kind.SD -> motion.spatialDefault
        Kind.SS -> motion.spatialSlow
        Kind.EF -> motion.effectsFast
        Kind.ED -> motion.effectsDefault
        Kind.ES -> motion.effectsSlow
    }

    /** Control Center plugin: (class, static field, kind). The row stagger and the per-frame lerps of the item holders are not here on purpose. */
    private val CC_FIELDS = listOf(
        Triple("miui.systemui.animation.FolmeUtilsExtKt", "EASE_EXPAND_SIZE", Kind.SD),
        Triple("miui.systemui.animation.FolmeUtilsExtKt", "EASE_EXPAND_POSITION", Kind.SD),
        Triple("miui.systemui.animation.FolmeUtilsExtKt", "EASE_COLLAPSE_SIZE", Kind.SD),
        Triple("miui.systemui.animation.FolmeUtilsExtKt", "EASE_COLLAPSE_POSITION", Kind.SD),
        Triple("miui.systemui.animation.FolmeUtilsExtKt", "EASE_EXPAND_COLOR", Kind.ED),
        Triple("miui.systemui.animation.FolmeUtilsExtKt", "EASE_COLLAPSE_COLOR", Kind.ED),
        Triple("miui.systemui.animation.FolmeUtilsExtKt", "EASE_COLLAPSE_FROM_CONTENT_COLOR", Kind.ED),
        Triple("miui.systemui.animation.FolmeUtilsExtKt", "EASE_EXPAND_TO_CONTENT_COLOR", Kind.ED),
        Triple("miui.systemui.animation.FolmeUtilsExtKt", "EASE_EXPAND_FROM_CONTENT_COLOR", Kind.EF),
        Triple("miui.systemui.animation.FolmeUtilsExtKt", "EASE_COLLAPSE_TO_CONTENT_COLOR", Kind.EF),
        Triple("miui.systemui.animation.FolmeUtilsExtKt", "EASE_BRIGHTNESS_SLIDER_PROGRESS", Kind.SD),
        Triple("miui.systemui.controlcenter.panel.main.MainPanelAnimController", "EASE_SHOW_SIZE", Kind.SD),
        Triple("miui.systemui.controlcenter.panel.main.MainPanelAnimController", "EASE_HIDE_SIZE", Kind.SD),
        Triple("miui.systemui.controlcenter.panel.main.MainPanelAnimController", "EASE_SHOW_COLOR", Kind.ED),
        Triple(ANIM_CONFIG, "sDefEase", Kind.SD),
        Triple("miui.systemui.controlcenter.panel.main.recyclerview.ScaleItemViewHolder", "EASE_TOUCH_DOWN_SIZE", Kind.EF),
        Triple("miui.systemui.controlcenter.panel.main.recyclerview.ScaleItemViewHolder", "EASE_TOUCH_UP_SIZE", Kind.SF),
        Triple("miui.systemui.controlcenter.panel.main.recyclerview.ScaleItemViewHolder", "EASE_TOUCH_SCALE", Kind.SF),
        Triple("miui.systemui.controlcenter.widget.ViewTouchAnim", "EASE_TOUCH_DOWN_SIZE", Kind.EF),
        Triple("miui.systemui.controlcenter.widget.ViewTouchAnim", "EASE_TOUCH_UP_SIZE", Kind.SF),
        Triple("miui.systemui.controlcenter.panel.main.recyclerview.AnimatorConfigHelper", "EASE_EDIT_SHOW_POSITION", Kind.SD),
        Triple("miui.systemui.controlcenter.panel.main.recyclerview.AnimatorConfigHelper", "EASE_EDIT_HIDE_POSITION", Kind.SD),
        Triple("miui.systemui.controlcenter.panel.main.recyclerview.AnimatorConfigHelper", "EASE_EDIT_CARD_SHOW_SIZE", Kind.SD),
        Triple("miui.systemui.controlcenter.panel.main.recyclerview.AnimatorConfigHelper", "EASE_TRANS_X", Kind.SD),
        Triple("miui.systemui.controlcenter.panel.main.recyclerview.AnimatorConfigHelper", "EASE_EDIT_CARD_HIDE_SIZE", Kind.SF),
        Triple("miui.systemui.controlcenter.panel.main.recyclerview.AnimatorConfigHelper", "EASE_EDIT_CARD_SHOW_COLOR", Kind.ED),
        Triple("miui.systemui.controlcenter.panel.main.recyclerview.AnimatorConfigHelper", "EASE_EDIT_ADD_ICON_SHOW_COLOR", Kind.ED),
        Triple("miui.systemui.controlcenter.panel.main.recyclerview.AnimatorConfigHelper", "EASE_EDIT_HEADER_SHOW_COLOR", Kind.ED),
        Triple("miui.systemui.controlcenter.panel.main.recyclerview.AnimatorConfigHelper", "EASE_EDIT_CARD_HIDE_COLOR", Kind.EF),
        Triple("miui.systemui.controlcenter.panel.main.recyclerview.AnimatorConfigHelper", "EASE_EDIT_ADD_ICON_HIDE_COLOR", Kind.EF),
        Triple("miui.systemui.controlcenter.panel.main.recyclerview.AnimatorConfigHelper", "EASE_EDIT_HEADER_HIDE_COLOR", Kind.EF),
        Triple("miui.systemui.controlcenter.panel.main.recyclerview.MainPanelItemViewHolder", "expandTransYEase", Kind.SD),
        Triple("miui.systemui.controlcenter.panel.main.recyclerview.MainPanelItemViewHolder", "EASE_SLIDE_SHOW_COLOR_ALPHA", Kind.ED),
        Triple("miui.systemui.controlcenter.panel.main.recyclerview.MainPanelItemViewHolder", "EASE_SLIDE_HIDE_COLOR_ALPHA", Kind.ES),
    )

    /** The shade (SystemUI's own copy of the kit). The release springs of the stretch animator stay. */
    private val SHADE_FIELDS = listOf(
        Triple(ANIM_CONFIG, "sDefEase", Kind.SD),
        Triple("com.android.systemui.shade.MiuiPanelAnimValueObjectImpl", "EXPAND_TRANS_Y_EASE", Kind.SD),
        Triple("com.android.systemui.shade.NotificationPanelStretchAnimator", "STRETCH_EASE", Kind.SD),
    )

    /** Settings (its own copy of the kit): the default ease and the page slide. The press and row-colour springs follow below. */
    private val SETTINGS_FIELDS = listOf(
        Triple(ANIM_CONFIG, "sDefEase", Kind.SD),
        Triple("miuix.appcompat.internal.app.FragmentAnimator", "INTERPOLATOR", Kind.SD),
    )

    /** Static configs of the row colour effects; only the ones that are springs change (the duration curves are left). */
    private val SETTINGS_EFFECT_CLASSES = listOf(
        "miuix.animation.styles.ColorStateEffect",
        "miuix.animation.styles.AlphaBlendingStateEffect",
    )

    /** One entry point per host. Returns false when the preconditions are not there (nothing is changed). */
    fun install(host: ClassLoader, pkg: String, surfaces: Set<String>): Boolean {
        motion = LookEngine.painters().motion
        HookRegistrar.require("MOTION_SPRING")
        if (!LookEngine.undoOnRollback { restore() }) return true
        tileSpring = motion.tile
        if (pkg == "com.android.settings") {
            if ("settings" !in surfaces) {
                HookStatus.look("motion", "skipped:no-surface")
                return true
            }
            guard("settings") {
                applyFields(host, SETTINGS_FIELDS)
                for (c in SETTINGS_EFFECT_CLASSES) applyConfigs(host, c)
                hookTouch(host)
            }
            report("settings")
            return true
        }
        if ("shade" in surfaces) {
            guard("shade") { applyFields(host, SHADE_FIELDS) }
            report("shade")
        }
        if ("cc" in surfaces) {
            guard("cc") { hookPlugin(host) }
        }
        if ("shade" !in surfaces && "cc" !in surfaces) HookStatus.look("motion", "skipped:no-surface")
        return true
    }

    private fun report(part: String) {
        if (!off) HookStatus.look("motion_$part", "applied:${changed.size}:conflicts=$conflicts:left=$skippedObjects")
        if (skips.isNotEmpty()) HookStatus.look("motion_${part}_left", skips.joinToString(" "))
    }

    private fun hookPlugin(host: ClassLoader) {
        val factory = Class.forName(FACTORY, false, host)
        val create = factory.declaredMethods.filter { it.name == "createPluginContext" && it.parameterCount == 0 }
        if (create.size != 1) {
            HookStatus.look("motion_cc", "skipped:hooks")
            return
        }
        HookRegistrar.require("MOTION_SPRING")
        create[0].createHook {
            after { param ->
                if (!off && LookEngine.live()) {
                    val ctx = param.result as? Context ?: return@after
                    if (ctx.packageName != LookSwitches.PLUGIN) return@after
                    val loader = ctx.classLoader ?: return@after
                    if (!doneLoaders.add(loader)) return@after
                    if (!LookEngine.tableApplied(LookSwitches.PLUGIN_TABLE)) {
                        HookStatus.look("motion_cc", "skipped:plugin-table")
                        return@after
                    }
                    guard("cc") {
                        applyFields(loader, CC_FIELDS)
                        report("cc")
                    }
                }
            }
        }
        HookStatus.look("motion_cc", "waiting")
    }

    // ---- applying one spring ---------------------------------------------------------------------------------------------------------

    private fun applyFields(loader: ClassLoader, list: List<Triple<String, String, Kind>>) {
        for ((cls, field, kind) in list) {
            val c = try {
                Class.forName(cls, true, loader)
            } catch (e: ClassNotFoundException) {
                skip(cls.substringAfterLast('.'), "no-class")
                continue
            }
            val f = try {
                c.getDeclaredField(field)
            } catch (e: NoSuchFieldException) {
                skip(cls.substringAfterLast('.') + "." + field, "no-field")
                continue
            }
            if (!java.lang.reflect.Modifier.isStatic(f.modifiers)) {
                skip(cls.substringAfterLast('.') + "." + field, "not-static")
                continue
            }
            f.isAccessible = true
            tune(f.get(null), kind, "${cls.substringAfterLast('.')}.$field")
        }
    }

    /** Every static config field of a class named `*_CONFIG` whose ease is a spring: the colour effects, which are all effects springs. */
    private fun applyConfigs(loader: ClassLoader, cls: String) {
        val c = try {
            Class.forName(cls, true, loader)
        } catch (e: ClassNotFoundException) {
            skippedObjects++
            return
        }
        for (f in c.declaredFields) {
            if (!java.lang.reflect.Modifier.isStatic(f.modifiers) || !f.name.endsWith("_CONFIG")) continue
            f.isAccessible = true
            tune(f.get(null), Kind.ED, "${c.simpleName}.${f.name}")
        }
    }

    private var downField: Field? = null
    private var upField: Field? = null

    /** The row press: one FolmeTouch per touch-enabled view, its two configs changed right after it is built (EF down, SF release). */
    private fun hookTouch(loader: ClassLoader) {
        val c = Class.forName("miuix.animation.controller.FolmeTouch", false, loader)
        downField = c.getDeclaredField("mDownConfig").apply { isAccessible = true }
        upField = c.getDeclaredField("mUpConfig").apply { isAccessible = true }
        val ctors = c.declaredConstructors
        if (ctors.isEmpty()) {
            HookStatus.look("motion_press", "skipped:hooks")
            return
        }
        ctors.toList().createHooks {
            after { param ->
                if (!off && LookEngine.live()) guard("press") {
                    tune(downField!!.get(param.thisObject), Kind.EF, "FolmeTouch.down")
                    tune(upField!!.get(param.thisObject), Kind.SF, "FolmeTouch.up")
                }
            }
        }
        HookStatus.look("motion_press", "applied")
    }

    /** Changes one spring object in place. Accepts an EaseStyle in spring mode, an AnimConfig (its ease), or the kit's SpringInterpolator. */
    private fun tune(obj: Any?, kind: Kind, what: String) {
        if (obj == null) {
            skip(what, "null")
            return
        }
        val target = if (isA(obj, ANIM_CONFIG)) {
            val f = obj.javaClass.getField("ease")
            f.get(obj)
        } else {
            obj
        }
        if (target == null) {
            skip(what, "no-ease")
            return
        }
        val s = spec(kind)
        synchronized(changed) {
            val prior = changed[target]
            if (prior != null) {
                if (prior != kind) conflicts++
                return
            }
            if (isA(target, EASE)) {
                val cls = target.javaClass
                val factors = factorsOf(target)
                if (!isA(target, STEP) || styleOf(target) != SPRING_PHY || factors == null || factors.size < 2) {
                    skip(what, "not-spring:" + cls.simpleName + ":" + factors?.size)
                    return
                }
                val setter = findSetFactors(target.javaClass) ?: run {
                    skip(what, "no-setter")
                    return
                }
                val next = factors.copyOf()
                next[0] = s.damping.toDouble()
                next[1] = s.response.toDouble()
                saved.add(Saved(target, setter, factors.copyOf(), false))
                setter.invoke(target, next)
                val back = factorsOf(target)
                if (back == null || Math.abs(back[0] - next[0]) > 1e-6 || Math.abs(back[1] - next[1]) > 1e-6) {
                    throw IllegalStateException("spring did not take: ${back?.joinToString("/")}")
                }
                changed[target] = kind
            } else if (target.javaClass.name.endsWith(".SpringInterpolator")) {
                // the page-slide interpolator: damping ratio and response in one call (it recomputes its solution)
                val cls = target.javaClass
                val getD = cls.getMethod("getDamping")
                val getR = cls.getMethod("getResponse")
                val set = cls.getMethod("setDampingAndResponse", java.lang.Float.TYPE, java.lang.Float.TYPE)
                saved.add(Saved(target, set, floatArrayOf((getD.invoke(target) as Number).toFloat(), (getR.invoke(target) as Number).toFloat()), true))
                set.invoke(target, s.damping, s.response)
                if ((getD.invoke(target) as Number).toFloat() != s.damping) throw IllegalStateException("interpolator did not take")
                changed[target] = kind
            } else {
                skip(what, "other:" + target.javaClass.name)
            }
        }
    }

    private val skips = ArrayList<String>()

    private fun skip(what: String, why: String) {
        skippedObjects++
        if (skips.size < 8) skips.add("$what=$why")
        XposedLog.w(TAG, "motion left $what: $why")
    }

    private fun isA(o: Any, name: String): Boolean {
        var c: Class<*>? = o.javaClass
        while (c != null) {
            if (c.name == name) return true
            c = c.superclass
        }
        return false
    }

    private fun easeField(cls: Class<*>, name: String): Field? {
        var c: Class<*>? = cls
        while (c != null) {
            try {
                return c.getDeclaredField(name).apply { isAccessible = true }
            } catch (e: NoSuchFieldException) {
                c = c.superclass
            }
        }
        return null
    }

    private fun factorsOf(o: Any): DoubleArray? = easeField(o.javaClass, "factors")?.get(o) as? DoubleArray

    private fun styleOf(o: Any): Int? = easeField(o.javaClass, "style")?.getInt(o)

    private fun findSetFactors(cls: Class<*>): java.lang.reflect.Method? {
        var c: Class<*>? = cls
        while (c != null) {
            for (m in c.declaredMethods) {
                if (m.name == "setFactors" && m.parameterCount == 1 && m.parameterTypes[0] == DoubleArray::class.java) {
                    m.isAccessible = true
                    return m
                }
            }
            c = c.superclass
        }
        return null
    }

    /** Rollback: Xiaomi's own values go back; the tile morph stops being used. */
    private fun restore() {
        off = true
        tileSpring = null
        restoreTiles()
        synchronized(changed) {
            for (s in saved) {
                try {
                    if (s.ip) {
                        val o = s.original as FloatArray
                        s.setter.invoke(s.obj, o[0], o[1])
                    } else {
                        s.setter.invoke(s.obj, s.original)
                    }
                } catch (t: Throwable) {
                    XposedLog.e(TAG, "motion rollback failed", t)
                }
            }
            saved.clear()
            changed.clear()
        }
    }

    /**
     * Rollback: a running tile animation is cancelled on the thread that started it (the tile's UI thread) and the tile's background gets
     * Xiaomi's radius back. The cancel runs the end listener first (it sets the target), so the stock radius is set after it.
     */
    private fun restoreTiles() {
        val all = synchronized(morphs) { morphs.entries.map { it.key to it.value } }
        morphs.clear()
        stockRadius.clear()
        for ((view, m) in all) {
            view.post {
                m.anim?.cancel()
                m.anim = null
                m.current = m.stock
                m.bg.cornerRadius = m.stock
                view.invalidateOutline()
            }
        }
    }

    private inline fun guard(what: String, block: () -> Unit) {
        try {
            block()
        } catch (t: Throwable) {
            off = true
            XposedLog.e(TAG, "motion failed: $what", t)
            HookStatus.look("motion_$what", "failed:" + t.javaClass.simpleName)
            restore()
        }
    }

    // ---- the tile's corner morph (item 6) -------------------------------------------------------------------------------------------

    /** [stock] is the radius the drawable had when the look first touched this tile (Xiaomi's), for a rollback. */
    private class Morph(var current: Float, val stock: Float) {
        var anim: ValueAnimator? = null
        var target = current
        lateinit var bg: GradientDrawable
    }

    private val morphs: MutableMap<View, Morph> = Collections.synchronizedMap(WeakHashMap())

    /** The radius Xiaomi gave a tile's active background, noted before the look sets its own on it (first sight only). */
    private val stockRadius: MutableMap<GradientDrawable, Float> = Collections.synchronizedMap(WeakHashMap())

    /** Called with a tile background just as Xiaomi built it, before the look changes its corner. */
    fun noteStock(bg: GradientDrawable) {
        if (!stockRadius.containsKey(bg)) stockRadius[bg] = bg.cornerRadius
    }

    /**
     * A Control Center tile's background changes corner: from where it is now to [target] along the tile spring. The first call for a view,
     * a view that is not on screen and a call that changes nothing set the radius at once. Main thread only (the tile hook runs there).
     */
    fun morph(view: View, bg: GradientDrawable, target: Float) {
        val spec = tileSpring
        val m = morphs.getOrPut(view) { Morph(target, stockRadius[bg] ?: bg.cornerRadius) }
        m.bg = bg
        // The same target while its animation runs (the tile asked again): the new drawable joins it where it is.
        if (m.anim != null && m.target == target) {
            bg.cornerRadius = m.current
            return
        }
        m.anim?.cancel()
        m.anim = null
        val from = m.current
        m.target = target
        if (spec == null || from == target || !view.isAttachedToWindow || view.visibility != View.VISIBLE) {
            m.current = target
            bg.cornerRadius = target
            view.invalidateOutline()
            return
        }
        val curve = SpringCurve(spec.damping, spec.stiffness)
        bg.cornerRadius = from
        val a = ValueAnimator.ofFloat(0f, 1f)
        a.duration = curve.settleMs
        a.interpolator = curve
        a.addUpdateListener {
            val r = from + (target - from) * it.animatedFraction
            m.current = r
            m.bg.cornerRadius = r
            view.invalidateOutline()
        }
        a.addListener(object : AnimatorListenerAdapter() {
            override fun onAnimationEnd(animation: Animator) {
                m.current = target
                m.bg.cornerRadius = target
                view.invalidateOutline()
                if (m.anim === animation) m.anim = null
            }
        })
        m.anim = a
        a.start()
    }
}

/**
 * A spring's step response, in closed form, for a ValueAnimator: x(t) = 1 - e^(-z w t) (cos wd t + z w / wd sin wd t) for a damping ratio z
 * below one, 1 - (1 + w t) e^(-w t) at one. w = sqrt(stiffness) (unit mass). The animation runs for the time the spring needs to settle
 * to 0.2 % and ends exactly on 1.
 */
internal class SpringCurve(private val z: Float, stiffness: Float) : TimeInterpolator {
    private val w = Math.sqrt(stiffness.toDouble())
    private val seconds = Math.log(500.0) / (z * w)

    val settleMs: Long = Math.max(1L, Math.round(seconds * 1000.0))

    override fun getInterpolation(t: Float): Float {
        if (t >= 1f) return 1f
        if (t <= 0f) return 0f
        val x = t * seconds
        val v = if (z < 1f) {
            val wd = w * Math.sqrt(1.0 - z * z)
            1.0 - Math.exp(-z * w * x) * (Math.cos(wd * x) + (z * w / wd) * Math.sin(wd * x))
        } else {
            1.0 - (1.0 + w * x) * Math.exp(-w * x)
        }
        return v.toFloat()
    }
}
