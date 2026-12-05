package com.sevtinge.hyperceiler.libhook.look.pack.material3e

import com.sevtinge.hyperceiler.features.look.PackValues
import com.sevtinge.hyperceiler.libhook.look.painter.MotionPainter
import com.sevtinge.hyperceiler.libhook.look.painter.SpringSpec

/**
 * Material 3 Expressive motion (`ExpressiveMotionTokens`): spatial springs for size, position and scale, effects springs for colour
 * and alpha. The pack stores damping in thousandths and stiffness as the token's number.
 */
internal class M3eMotion(private val v: PackValues) : MotionPainter {
    private fun spring(name: String) = SpringSpec(v.intValue("$name.damping") / 1000f, v.intValue("$name.stiffness").toFloat())

    override val spatialFast = spring("motion.spatial.fast")
    override val spatialDefault = spring("motion.spatial.default")
    override val spatialSlow = spring("motion.spatial.slow")
    override val effectsFast = spring("motion.effects.fast")
    override val effectsDefault = spring("motion.effects.default")
    override val effectsSlow = spring("motion.effects.slow")
    override val tile = spring("motion.tile")
}
