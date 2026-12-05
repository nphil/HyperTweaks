package com.sevtinge.hyperceiler.libhook.look

import android.content.res.ColorStateList
import android.content.Context
import android.graphics.drawable.Drawable
import android.view.View
import android.widget.ImageView
import android.widget.SeekBar
import com.sevtinge.hyperceiler.common.log.XposedLog
import com.sevtinge.hyperceiler.features.look.HookRegistrar
import com.sevtinge.hyperceiler.features.look.LookSwitches
import com.sevtinge.hyperceiler.libhook.base.HookStatus
import com.sevtinge.hyperceiler.libhook.look.painter.PackDrawable
import com.sevtinge.hyperceiler.libhook.look.painter.VolumePainter
import io.github.lingqiqi5211.ezhooktool.xposed.dsl.createHook
import java.lang.reflect.Field
import java.lang.reflect.Method
import java.util.Collections
import java.util.WeakHashMap

/**
 * HYPERTWEAKS: LOOK item 4, the volume panel's track, fill and icon in the palette.
 *
 * The size of the panel comes from the plugin's table (T1), but its colours do not: the plugin draws the unfilled column, the filled
 * part and the icon as glass, a blend colour mixed over the blurred backdrop, and the colours are compiled into the plugin, so no table
 * can name them. Xiaomi sets them in `VolumeColumn.setSliderBlendColor` (when a column is created, when the panel expands or collapses
 * and on every stream update) and `VolumeColumn.updateIconColor`. For the panel's own columns (not the Control Center's) this replaces
 * both: the slider and the fill view get a flat drawable of the pack's, the icon a tint, each only when it differs from what is there.
 * Nothing runs per frame. Preconditions are checked first (S3): the plugin table is attached and its canaries passed, the class has the
 * methods and fields used. A failure puts the hooks to pass-through and takes the drawables off the views; Xiaomi's next update then
 * draws the glass again.
 */
internal object LookVolume {
    private const val TAG = "HyperTweaks.Look"
    private const val FACTORY = "com.android.systemui.shared.plugins.PluginInstance\$PluginFactory"
    private const val COLUMN = "com.android.systemui.miui.volume.VolumeColumn"

    @Volatile
    private var off = false
    private val done: MutableSet<ClassLoader> = Collections.synchronizedSet(Collections.newSetFromMap(WeakHashMap()))

    /**
     * The members of one plugin load's `VolumeColumn`. A plugin reload makes a new class (another class loader), so a hook installed by an
     * earlier load must keep reading its own fields: nothing here is shared between loads.
     */
    private class Binding(
        val cls: Class<*>,
        val getSlider: Method,
        val getProgress: Method,
        val getIcon: Method,
        val getSs: Method,
        val needDialog: Field,
        val muted: Field
    ) {
        /** True for a column of this load's class that belongs to the panel (not the Control Center). */
        fun isPanel(col: Any): Boolean = cls.isInstance(col) && needDialog.getBoolean(col)
    }

    /** The drawables of one column and what the views had before. The views are not held: a column is reachable from its root view's tag. */
    private class Parts(
        val b: Binding,
        val track: PackDrawable,
        val fill: PackDrawable,
        val trackStock: Drawable?,
        val fillStock: Drawable?,
        val tintStock: ColorStateList?
    )

    private val columns: MutableMap<Any, Parts> = Collections.synchronizedMap(WeakHashMap())
    private lateinit var painter: VolumePainter
    private var reported = false

    fun install(host: ClassLoader): Boolean {
        painter = LookEngine.painters().volume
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
                        fail(t)
                    }
                }
            }
        }
        HookStatus.look("volume", "waiting")
        return true
    }

    private fun onPlugin(ctx: Context?) {
        if (ctx == null || ctx.packageName != LookSwitches.PLUGIN) return
        val loader = ctx.classLoader ?: return
        if (!done.add(loader)) return
        if (!LookEngine.tableApplied(LookSwitches.PLUGIN_TABLE)) {
            HookStatus.look("volume", "skipped:plugin-table")
            return
        }
        val cls = try {
            Class.forName(COLUMN, false, loader)
        } catch (e: ClassNotFoundException) {
            HookStatus.look("volume", "skipped:class")
            return
        }
        val blend = cls.getDeclaredMethod("setSliderBlendColor", java.lang.Boolean.TYPE)
        val iconColor = cls.getDeclaredMethod("updateIconColor")
        val getSlider = cls.getMethod("getSlider")
        val getProgress = cls.getMethod("getProgressView")
        val getIcon = cls.getMethod("getIcon")
        val getSs = cls.getMethod("getSs")
        val needDialog = cls.getDeclaredField("isNeedShowDialog")
        val muted = getSs.returnType.getField("muted")
        if (!SeekBar::class.java.isAssignableFrom(getSlider.returnType) || !View::class.java.isAssignableFrom(getProgress.returnType) ||
            !ImageView::class.java.isAssignableFrom(getIcon.returnType) || needDialog.type != java.lang.Boolean.TYPE ||
            muted.type != java.lang.Boolean.TYPE
        ) {
            HookStatus.look("volume", "skipped:field")
            return
        }
        needDialog.isAccessible = true
        // Captured by both hooks below: a later plugin load replaces nothing they read.
        val b = Binding(cls, getSlider, getProgress, getIcon, getSs, needDialog, muted)
        HookRegistrar.require("VOLUME_COLUMN")
        blend.createHook {
            before { param ->
                if (off || !LookEngine.live()) return@before
                try {
                    if (paint(b, param.thisObject)) param.result = null
                } catch (t: Throwable) {
                    fail(t)
                }
            }
        }
        iconColor.createHook {
            before { param ->
                if (off || !LookEngine.live()) return@before
                try {
                    if (b.isPanel(param.thisObject)) param.result = null
                } catch (t: Throwable) {
                    fail(t)
                }
            }
        }
        if (!LookEngine.undoOnRollback { clear() }) return
    }

    /** Paints one column of the panel; false for any other (the Control Center's) column, which keeps Xiaomi's glass. */
    private fun paint(b: Binding, col: Any): Boolean {
        if (!b.isPanel(col)) return false
        val slider = b.getSlider.invoke(col) as SeekBar
        val progress = b.getProgress.invoke(col) as View
        val icon = b.getIcon.invoke(col) as ImageView
        val res = slider.resources
        var parts = columns[col]
        if (parts == null) {
            // What the views have now is Xiaomi's: kept for a rollback or a failure, taken before anything is changed.
            parts = Parts(b, painter.track(res), painter.fill(res), slider.background, progress.background, icon.imageTintList)
            columns[col] = parts
            slider.background = parts.track
        } else {
            parts.track.refresh(res)
            parts.fill.refresh(res)
        }
        val ss = b.getSs.invoke(col)
        val isMuted = ss != null && b.muted.getBoolean(ss)
        // A muted stream shows no fill (the reference draws a disabled slider as the track alone).
        val fill: Drawable? = if (isMuted) null else parts.fill
        if (progress.background !== fill) progress.background = fill
        // The icon sits at the bottom: it is on the fill when the fill reaches its middle, on the unfilled column otherwise.
        val max = slider.max
        val covered = !isMuted && max > 0 && slider.progress > 0 &&
            (slider.height == 0 || slider.height * (1f - slider.progress.toFloat() / max) <= icon.top - slider.top + icon.height / 2f)
        val color = painter.iconColor(res, covered)
        val tint = icon.imageTintList
        if (tint == null || tint.defaultColor != color) icon.imageTintList = ColorStateList.valueOf(color)
        if (!reported) {
            reported = true
            HookStatus.look("volume", "applied")
        }
        return true
    }

    /** A step failed: nothing more is applied in this process and the columns get back what Xiaomi had. */
    private fun fail(t: Throwable) {
        off = true
        XposedLog.e(TAG, "volume panel failed", t)
        HookStatus.look("volume", "failed:" + t.javaClass.simpleName)
        clear()
    }

    /** Rolled back or failed: the track, fill and icon tint go back to Xiaomi's on each column's own thread; its next update draws the glass. */
    private fun clear() {
        val all = synchronized(columns) { columns.entries.map { it.key to it.value } }
        columns.clear()
        for ((col, p) in all) {
            try {
                val slider = p.b.getSlider.invoke(col) as View
                val progress = p.b.getProgress.invoke(col) as View
                val icon = p.b.getIcon.invoke(col) as ImageView
                slider.post {
                    slider.background = p.trackStock
                    progress.background = p.fillStock
                    icon.imageTintList = p.tintStock
                }
            } catch (_: Throwable) {
            }
        }
    }
}
