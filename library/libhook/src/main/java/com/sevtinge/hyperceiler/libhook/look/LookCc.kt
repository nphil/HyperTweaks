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
    private const val ACTIVE_CORNER_DP = 24f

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
        if (shapes) hookTiles(loader)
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
}
