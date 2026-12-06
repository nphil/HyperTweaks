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
        rowsOf = { M3eRows(v) },
        rowStateOf = { M3eRowState(v) },
        searchOf = { M3eSearch(v) },
        switchesOf = { M3eSwitch(v) },
        dialogButtonsOf = { M3eDialogButtons(v) },
        headersOf = { M3eHeaders(v) },
        titleOf = { M3eTitle(v) },
        iconsOf = { M3eIcons(v) },
        tilesOf = { M3eTiles(v) },
        sliderOf = { M3eSlider(v) },
        backdropOf = { M3eBackdrop(v) },
        volumeOf = { M3eVolume(v) },
        lockOf = { M3eLock(v) },
        motionOf = { M3eMotion(v) },
        paneOf = { M3ePanes(v) },
        unlockOf = { M3eUnlock(v) },
        recentsOf = { M3eRecents(v) },
        batteryOf = { M3eBattery(v) },
        shareOf = { M3eShare(v) },
        font = FontSpec("hypertweaks/look/packs/material3e/fonts/GoogleSansFlex.ttf", intArrayOf(100, 200, 300, 400, 500, 600, 700, 800, 900)),
    )
}
