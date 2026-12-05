package com.sevtinge.hyperceiler.libhook.look.pack.material3e

import com.sevtinge.hyperceiler.features.look.PackValues
import com.sevtinge.hyperceiler.libhook.look.painter.FontSpec
import com.sevtinge.hyperceiler.libhook.look.painter.PainterSet

/**
 * HYPERTWEAKS: the material3e design pack (the Google look of the reference, Android 17 / Material 3 Expressive): its painters, glyphs and font.
 * The values come from the pack file in the app's assets (`hypertweaks/look/packs/material3e/pack.json`) through the verified bundle.
 */
object Material3ePack {
    const val ID = "material3e"

    @JvmStatic
    fun create(v: PackValues): PainterSet = PainterSet(
        rows = M3eRows(v),
        rowState = M3eRowState(v),
        search = M3eSearch(v),
        switches = M3eSwitch(v),
        dialogButtons = M3eDialogButtons(v),
        headers = M3eHeaders(v),
        title = M3eTitle(v),
        icons = M3eIcons(v),
        tiles = M3eTiles(v),
        slider = M3eSlider(v),
        backdrop = M3eBackdrop(v),
        font = FontSpec("hypertweaks/look/packs/material3e/fonts/GoogleSansFlex.ttf", intArrayOf(100, 200, 300, 400, 500, 600, 700, 800, 900)),
    )
}
