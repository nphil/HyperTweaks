package com.sevtinge.hyperceiler.libhook.look

import android.graphics.Typeface
import android.util.TypedValue
import android.widget.TextView
import com.sevtinge.hyperceiler.common.log.XposedLog
import com.sevtinge.hyperceiler.features.look.HookRegistrar
import com.sevtinge.hyperceiler.libhook.base.HookStatus
import io.github.lingqiqi5211.ezhooktool.xposed.dsl.createHook
import java.lang.reflect.Field

/**
 * HYPERTWEAKS: LOOK item 3, the large page title (Display Small, Emphasized: 36 sp, medium weight).
 *
 * The kit's collapsing title keeps its large text in one view that is built once per action bar (`ExpandTitle.init`, never per frame). Right
 * after that, the view gets the reference size and weight. The collapsed title, the bar and the scroll behaviour stay Xiaomi's.
 * Any failure switches the item off for the life of the process and never reaches Settings.
 */
internal object LookTitle {
    private const val TAG = "HyperTweaks.Look"
    private const val EXPAND = "miuix.appcompat.internal.app.widget.actionbar.ExpandTitle"
    private const val COLLAPSE = "miuix.appcompat.internal.app.widget.actionbar.CollapseTitle"
    private const val BAR = "miuix.appcompat.internal.app.widget.ActionBarView"
    private const val SIZE_SP = 36f
    private const val WEIGHT = 500
    private const val COLLAPSED_SP = 22f

    @Volatile
    private var off = false
    private var view: Field? = null
    private var collapsedView: Field? = null
    private var reported = false

    fun install(cl: ClassLoader): Boolean {
        HookRegistrar.require("TITLE_CREATED")
        val expand = Class.forName(EXPAND, false, cl)
        view = expand.getDeclaredField("mExpandTitleView").apply { isAccessible = true }
        val init = expand.getDeclaredMethod("init")
        init.createHook {
            after { param ->
                if (!off && LookEngine.live()) {
                    try {
                        style(view?.get(param.thisObject) as? TextView ?: return@after, SIZE_SP)
                    } catch (t: Throwable) {
                        off = true
                        XposedLog.e(TAG, "title style failed", t)
                        HookStatus.look("title", "failed:" + t.javaClass.simpleName)
                    }
                }
            }
        }
        // The collapsed title (Title Large, Emphasized: 22 sp, medium weight) is built once per action bar the same way.
        val collapse = Class.forName(COLLAPSE, false, cl)
        collapsedView = collapse.getDeclaredField("mCollapseTitleView").apply { isAccessible = true }
        collapse.getDeclaredMethod("init").createHook {
            after { param ->
                if (!off && LookEngine.live()) {
                    try {
                        style(collapsedView?.get(param.thisObject) as? TextView ?: return@after, COLLAPSED_SP)
                    } catch (t: Throwable) {
                        off = true
                        XposedLog.e(TAG, "collapsed title style failed", t)
                        HookStatus.look("title", "failed:collapsed:" + t.javaClass.simpleName)
                    }
                }
            }
        }
        // The reference's top bar title starts at the left; Xiaomi's pages that ask for a centred one (the right pane of the two-pane
        // Settings) get the start-aligned one. Once per title set, before the bar lays the title out.
        HookRegistrar.require("TITLE_ALIGN")
        val bar = Class.forName(BAR, false, cl)
        val centre = bar.getDeclaredField("mTitleCenter").apply { isAccessible = true }
        bar.getDeclaredMethod("setTitleImpl", CharSequence::class.java).createHook {
            before { param ->
                if (!off && LookEngine.live()) {
                    try {
                        if (centre.getBoolean(param.thisObject)) centre.setBoolean(param.thisObject, false)
                    } catch (t: Throwable) {
                        off = true
                        XposedLog.e(TAG, "title align failed", t)
                        HookStatus.look("title", "failed:align:" + t.javaClass.simpleName)
                    }
                }
            }
        }
        HookStatus.look("title", "waiting")
        return true
    }

    private fun style(tv: TextView, sp: Float) {
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
        tv.typeface = Typeface.create(tv.typeface, WEIGHT, false)
        if (!reported) {
            reported = true
            HookStatus.look("title", "applied")
        }
    }
}
