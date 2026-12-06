package com.sevtinge.hyperceiler.libhook.look

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.util.AttributeSet
import android.view.ViewGroup
import android.widget.TextView
import com.sevtinge.hyperceiler.common.log.XposedLog
import com.sevtinge.hyperceiler.features.look.HookRegistrar
import com.sevtinge.hyperceiler.libhook.base.HookStatus
import com.sevtinge.hyperceiler.libhook.look.painter.LockClockPainter
import com.sevtinge.hyperceiler.libhook.look.painter.UnlockPainter
import io.github.lingqiqi5211.ezhooktool.xposed.dsl.createHooks
import java.lang.reflect.Field
import java.util.Collections
import java.util.WeakHashMap

/**
 * HYPERTWEAKS: LOOK item 12 (lock screen), the parts of it that are text and keys: the PIN pad's digit keys and the bottom indication
 * line. VISUAL ONLY, and safe by construction:
 *  - UNLOCK_PIN_KEY runs after the constructor of `MiuiNumPadKey` (one digit key). It sets the key's background drawable and its digit
 *    text's typeface and colours. It never reads or sets the key's digit, its click listener, its touch handling, its layout, the
 *    password text view or any security callback; nothing in it can change which digits are entered or whether the device unlocks.
 *    Xiaomi's press animation still runs; its setters act only on Xiaomi's own drawable and do nothing on ours.
 *  - LOCK_INDICATION runs after the constructors of `KeyguardIndicationTextView` and sets the typeface only (text, lines, size stay
 *    Xiaomi's and the charging details').
 * Both hooks run once per view at creation, before its first draw. Any error switches the hooks to pass-through and puts the views'
 * own background, typeface and colours back (S3).
 */
internal object LookUnlock {
    private const val TAG = "HyperTweaks.Look"
    private const val KEY = "com.android.keyguard.widget.MiuiNumPadKey"
    private const val INDICATION = "com.android.systemui.statusbar.phone.KeyguardIndicationTextView"

    @Volatile
    private var off = false
    private lateinit var unlock: UnlockPainter
    private lateinit var lock: LockClockPainter
    private lateinit var digitField: Field
    private var reported = false

    private class KeyWas(val background: Drawable?, val face: Typeface?, val colors: ColorStateList?)

    private val keys: MutableMap<ViewGroup, KeyWas> = Collections.synchronizedMap(WeakHashMap())
    private val lines: MutableMap<TextView, Typeface?> = Collections.synchronizedMap(WeakHashMap())

    private var faceBase: Typeface? = null
    private var digitFace: Typeface? = null
    private var lineFace: Typeface? = null

    fun install(host: ClassLoader, colors: Boolean): Boolean {
        if (!colors) return true
        unlock = LookEngine.painters().unlock
        lock = LookEngine.painters().lock
        val keyClass = try {
            Class.forName(KEY, false, host)
        } catch (e: ClassNotFoundException) {
            HookStatus.look("unlock", "skipped:class")
            return true
        }
        digitField = keyClass.getDeclaredField("mDigitText")
        if (!TextView::class.java.isAssignableFrom(digitField.type) || !ViewGroup::class.java.isAssignableFrom(keyClass)) {
            HookStatus.look("unlock", "skipped:field")
            return true
        }
        digitField.isAccessible = true
        val ctor = keyClass.getDeclaredConstructor(Context::class.java, AttributeSet::class.java, Integer.TYPE, Integer.TYPE)
        HookRegistrar.require("UNLOCK_PIN_KEY")
        listOf(ctor).createHooks {
            after { param ->
                if (off || !LookEngine.live()) return@after
                try {
                    key(param.thisObject as ViewGroup)
                } catch (t: Throwable) {
                    fail(t)
                }
            }
        }
        val lineClass = try {
            Class.forName(INDICATION, false, host)
        } catch (e: ClassNotFoundException) {
            null
        }
        if (lineClass != null && TextView::class.java.isAssignableFrom(lineClass)) {
            HookRegistrar.require("LOCK_INDICATION")
            lineClass.constructors.toList().createHooks {
                after { param ->
                    if (off || !LookEngine.live()) return@after
                    try {
                        line(param.thisObject as TextView)
                    } catch (t: Throwable) {
                        fail(t)
                    }
                }
            }
        }
        if (!LookEngine.undoOnRollback { clear() }) return true
        HookStatus.look("unlock", "waiting")
        return true
    }

    private fun key(k: ViewGroup) {
        if (!LookEngine.tableApplied("systemui")) return
        val digit = digitField.get(k) as? TextView ?: return
        val res = k.resources
        if (keys[k] == null) keys[k] = KeyWas(k.background, digit.typeface, digit.textColors)
        k.background = unlock.keyBackground(res)
        val held = unlock.digitColor(res, true)
        val idle = unlock.digitColor(res, false)
        digit.setTextColor(ColorStateList(arrayOf(intArrayOf(android.R.attr.state_pressed), intArrayOf()), intArrayOf(held, idle)))
        face()?.let { digit.typeface = digitFace }
        if (!reported) {
            reported = true
            HookStatus.look("unlock", "applied")
            HookStatus.look("unlock_key", "#%08x".format(unlock.keyFill(res)))
            HookStatus.look("unlock_digit", "#%08x".format(idle))
            HookStatus.look("unlock_digit_held", "#%08x".format(held))
        }
    }

    private fun line(tv: TextView) {
        if (!LookEngine.tableApplied("systemui")) return
        if (lines[tv] == null && !lines.containsKey(tv)) lines[tv] = tv.typeface
        if (face() != null) tv.typeface = lineFace
    }

    /** The pack's faces, or null while the font is not installed yet (it is applied when it arrives). */
    private fun face(): Typeface? {
        val base = LookFont.regular ?: return null
        if (base !== faceBase) {
            faceBase = base
            digitFace = Typeface.create(base, unlock.digitWeight, false)
            lineFace = Typeface.create(base, lock.indicationWeight, false)
        }
        return digitFace
    }

    /** The font arrived after some of these views were created. */
    fun onFontReady() {
        if (off || !LookEngine.live() || !::unlock.isInitialized) return
        try {
            if (face() == null) return
            for (k in synchronized(keys) { keys.keys.toList() }) (digitField.get(k) as? TextView)?.typeface = digitFace
            for (tv in synchronized(lines) { lines.keys.toList() }) tv.typeface = lineFace
        } catch (t: Throwable) {
            fail(t)
        }
    }

    private fun fail(t: Throwable) {
        off = true
        XposedLog.e(TAG, "unlock screen failed", t)
        HookStatus.look("unlock", "failed:" + t.javaClass.simpleName)
        clear()
    }

    /** Rolled back: every key gets its own background, digit typeface and colours back; every indication line its typeface. */
    private fun clear() {
        val ks = synchronized(keys) { keys.entries.map { it.key to it.value } }
        keys.clear()
        for ((k, was) in ks) {
            k.post {
                k.background = was.background
                val digit = digitField.get(k) as? TextView
                if (digit != null) {
                    digit.typeface = was.face
                    was.colors?.let { digit.setTextColor(it) }
                }
            }
        }
        val ls = synchronized(lines) { lines.entries.map { it.key to it.value } }
        lines.clear()
        for ((tv, face) in ls) tv.post { tv.typeface = face }
    }
}
