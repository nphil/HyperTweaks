package com.sevtinge.hyperceiler.libhook.look

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.graphics.Rect
import android.view.View
import android.graphics.drawable.Drawable
import android.util.AttributeSet
import android.view.ViewGroup
import android.widget.TextView
import com.sevtinge.hyperceiler.common.log.XposedLog
import com.sevtinge.hyperceiler.features.look.HookRegistrar
import com.sevtinge.hyperceiler.features.look.KeyCentre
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
 *    text's typeface and colours, and, from a layout listener, moves the digit and its letters by a draw-time translation so the digit sits
 *    in the middle of the key. It never reads or sets the key's digit value, its click listener, its touch handling, its own layout
 *    (the listener runs after it), the password text view or any security callback; nothing in it can change which digits are entered
 *    or whether the device unlocks (the digit's text is read only to measure its ink). Xiaomi's press animation still runs; its setters
 *    act only on Xiaomi's own drawable and do nothing on ours.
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
    private var klondikeField: Field? = null
    private var padRows = 0
    private val ink = Rect()
    private val inkBox = Rect()

    private class KeyWas(val background: Drawable?, val face: Typeface?, val colors: ColorStateList?) {
        var centring: View.OnLayoutChangeListener? = null
    }

    private val keys: MutableMap<ViewGroup, KeyWas> = Collections.synchronizedMap(WeakHashMap())
    private val lines: MutableMap<TextView, Typeface?> = Collections.synchronizedMap(WeakHashMap())

    private var faceBase: Typeface? = null
    private var digitFace: Typeface? = null
    private var lineFace: Typeface? = null

    /** [pad] is the PIN pad's own switch: without it only the bottom indication line gets the pack's typeface (the keys stay Xiaomi's). */
    fun install(host: ClassLoader, colors: Boolean, pad: Boolean): Boolean {
        if (!colors) return true
        unlock = LookEngine.painters().unlock
        lock = LookEngine.painters().lock
        if (pad) installKeys(host)
        return installLine(host)
    }

    private fun installKeys(host: ClassLoader) {
        val keyClass = try {
            Class.forName(KEY, false, host)
        } catch (e: ClassNotFoundException) {
            HookStatus.look("unlock", "skipped:class")
            return
        }
        digitField = keyClass.getDeclaredField("mDigitText")
        if (!TextView::class.java.isAssignableFrom(digitField.type) || !ViewGroup::class.java.isAssignableFrom(keyClass)) {
            HookStatus.look("unlock", "skipped:field")
            return
        }
        digitField.isAccessible = true
        klondikeField = try {
            keyClass.getDeclaredField("mKlondikeText").takeIf { TextView::class.java.isAssignableFrom(it.type) }?.also { it.isAccessible = true }
        } catch (e: NoSuchFieldException) {
            null
        }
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
        HookStatus.look("unlock", "waiting")
    }

    private fun installLine(host: ClassLoader): Boolean {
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
        LookEngine.undoOnRollback { clear() }
        return true
    }

    private fun key(k: ViewGroup) {
        if (!LookEngine.tableApplied("systemui")) return
        val digit = digitField.get(k) as? TextView ?: return
        val res = k.resources
        if (keys[k] == null) {
            val was = KeyWas(k.background, digit.typeface, digit.textColors)
            keys[k] = was
            val l = View.OnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
                try {
                    centre(k)
                } catch (t: Throwable) {
                    fail(t)
                }
            }
            was.centring = l
            k.addOnLayoutChangeListener(l)
        }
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

    /**
     * Puts the digit's ink in the middle of the key, both ways. Xiaomi lays out the digit and its letters as one block, so the digit sits
     * high (more so on keys without letters) and its line box has font padding, which moves the glyphs off the line's middle again. Runs
     * after the key's own layout (a layout listener, not a change to its layout) and only moves the digit and its letters by the same
     * amount as a draw-time translation: nothing about hit testing, the digit or the key's size changes.
     *
     * The ink box is measured in the KEY's coordinates through the view tree (the digit need not be a direct child of the key, and its
     * own translation is part of the answer), and the move is the difference to the key's middle on top of the translation it already has.
     * A move that would put the ink outside the key, or a digit that is not drawn visibly (hidden, zero size, text colour equal to the key
     * fill), leaves the digit where Xiaomi put it: the digits must never go missing.
     */
    private fun centre(k: ViewGroup) {
        if (off || !LookEngine.live()) return
        val digit = digitField.get(k) as? TextView ?: return
        val text = digit.text
        val layout = digit.layout
        if (k.width <= 0 || k.height <= 0 || digit.width <= 0 || digit.height <= 0 || text.isNullOrEmpty() || layout == null) return
        val line = ink
        digit.paint.getTextBounds(text.toString(), 0, text.length, line)
        // ink box in the digit's own coordinates (baseline-relative bounds), then into the key's coordinates
        val box = inkBox
        // where the text is drawn: the view translates by its padding minus its scroll (a single-line digit view scrolls to centre its text)
        val left = digit.compoundPaddingLeft - digit.scrollX + layout.getLineLeft(0) + line.left
        val top = digit.baseline - digit.scrollY + line.top.toFloat()
        box.set(Math.round(left), Math.round(top), Math.round(left + line.width()), Math.round(top + line.height()))
        if (box.isEmpty) return
        k.offsetDescendantRectToMyCoords(digit, box)
        // Sideways: Xiaomi's digit view reports a line start of about half a million pixels (its layout is that wide, the text is drawn by
        // the view itself), so the text's position cannot be read sideways. The digit already sits at the key's middle sideways (it is
        // laid out centred in the key); only the up/down position is corrected.
        val dx = 0
        val dy = Math.round(k.height / 2f - box.exactCenterY())
        val plausible = KeyCentre.plausible(dx.toFloat(), dy.toFloat(), k.width, k.height)
        val x = digit.translationX + dx
        val y = digit.translationY + dy
        // the ink after the move must lie inside the key
        val afterT = box.top + dy
        val inside = afterT >= 0 && afterT + box.height() <= k.height
        val seen = digit.visibility == View.VISIBLE && digit.alpha > 0f &&
            digit.currentTextColor != unlock.keyFill(k.resources)
        if (inside && seen && plausible) {
            digit.translationX = x
            digit.translationY = y
            klondikeField?.let { (it.get(k) as? TextView)?.translationY = y }
        }
        if (padRows < 10) {
            padRows++
            // read-back: the key, the digit's box and text colour, the move and whether it was taken
            HookStatus.look("unlock_pad_%d".format(padRows),
                "key %dx%d ink %d,%d-%d,%d move %d,%d scroll %d,%d %s colour #%08x fill #%08x visible %b".format(k.width, k.height,
                    box.left, box.top, box.right, box.bottom, dx, dy, digit.scrollX, digit.scrollY, if (inside && seen && plausible) "taken" else "refused",
                    digit.currentTextColor, unlock.keyFill(k.resources), seen))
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
                was.centring?.let { k.removeOnLayoutChangeListener(it) }
                val digit = digitField.get(k) as? TextView
                if (digit != null) {
                    digit.typeface = was.face
                    was.colors?.let { digit.setTextColor(it) }
                    digit.translationX = 0f
                    digit.translationY = 0f
                }
                (klondikeField?.get(k) as? TextView)?.translationY = 0f
            }
        }
        val ls = synchronized(lines) { lines.entries.map { it.key to it.value } }
        lines.clear()
        for ((tv, face) in ls) tv.post { tv.typeface = face }
    }
}
