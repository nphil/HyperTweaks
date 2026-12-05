/* SPDX-License-Identifier: AGPL-3.0-or-later */
package com.sevtinge.hyperceiler.libhook.gestures

/*
 * B6: one object per gesture group. Each is the id its group reports hook status under (GestureGroups.ruleId) and the
 * class the registry names in `hooks`; it holds no code. The groups' switches and requirements are in GestureGroups.
 */

/** Status id of the group where MiuiHome believes it is the default home, so its gesture windows get built. */
object DefaultHomeFlag

/** Status id of the group where MiuiHome's launcher stays alive in the background when another launcher is home. */
object LauncherStaysAlive

/** Status id of the group where gesture code that must run on the app thread does. */
object AppThreadFix

/** Status id of the group where gesture tracking and recents routing while another launcher is home. */
object GestureTracking

/** Status id of the group where MiuiHome's launcher activity stays resumed but hidden. */
object LauncherLifecycle

/** Status id of the group where every route home is handed to the real launcher. */
object HomeHandoff

/** Status id of the group where leaving recents shows the real launcher. */
object LeavingRecents

/** Status id of the group where gesture navigation survives a change of default launcher. */
object GestureSetting

/** Status id of the group where the icon an open animation grows from is the real launcher's icon. */
object IconTarget

/** Status id of the group where the flying icon during open and close animations. */
object FloatingIcon

/** Status id of the group where the icon slot follows MiuiHome's spring animation. */
object IconSlot

/** Status id of the group where wallpaper zoom matches stock between home and app. */
object WallpaperZoom

/** Status id of the group where touches on the picture of the real launcher. */
object PictureTouches

/** Status id of the group where MiuiHome's own desktop is not built while another launcher is home. */
object LightDesktop

/** Status id of the group where MiuiHome's dock stays hidden while another launcher is home. */
object NoDock

/** Status id of the group where the real launcher reports its icons and when it is back in view. */
object LauncherIcons

/** Status id of the group where the real launcher hands icon taps to MiuiHome. */
object LauncherHandover

/** Status id of the group where the real launcher rests the wallpaper at the stock level. */
object LauncherWallpaper
