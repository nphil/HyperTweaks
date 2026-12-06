package com.sevtinge.hyperceiler.features.look;

import java.util.EnumSet;
import java.util.Set;

/**
 * P1: the only places look code may hook. Every look hook is installed through {@link #require}, which refuses
 * anything that is not on this list. Adding a point means changing LOOK section 4 first, then this enum and its
 * test.
 */
public final class HookRegistrar {
    public enum Point {
        /** The process start callback (not a hook on a framework method). */
        PROCESS_START,
        /** The methods of the resources manager that create a Resources object for an app. */
        RESOURCES_CREATED,
        /** After a layout is inflated, only in a process whose patch table is not empty (T2). */
        LAYOUT_INFLATED,
        /** The typeface lookup, only when the name map alone does not work (section 7). */
        TYPEFACE_LOOKUP,
        /** After the Settings main list binds a row (MiuiSettings$HeaderAdapter.onBindViewHolder), item 7: once per row on scroll, never per frame. */
        HEADER_BIND,
        /** After the miuix dialog button bar is measured (DialogButtonPanel.handleButtonLayout), item 2: when the bar is laid out, never per frame. */
        DIALOG_BUTTONS,
        /** After the SystemUI plugin factory creates a plugin context (PluginInstance$PluginFactory.createPluginContext), item 3: once per plugin load at SystemUI start. */
        PLUGIN_LOADED,
        /** Before the Control Center plugin's super power state setter (ControlCenterUtils.setSuperPowerModeOn), item 3: only when the system's super power state changes. */
        CC_BLUR_STATE,
        /** After the Control Center tile icon view builds an active background (QSTileItemIconView.getActiveBackgroundDrawable), item 3: on a tile state or configuration change, never per frame. */
        CC_TILE_BG,
        /** After the shade blend background reads its blend colours (ShadeBlendBlurController$BlendBackground.updateBlendColors), item 3: at creation and on a configuration change, never per frame. */
        CC_BACKDROP,
        /** After the preference manager inflates a page from its xml (PreferenceManager.inflateFromResource), item 7: once per page open, never per frame. */
        PAGE_INFLATED,
        /** After the kit sets a row's card outline (ViewOutlineHelper.setItemCardOutline), item 1: marks the bind as a card bind, once per row on scroll, never per frame. */
        CARD_ROWS,
        /** After the kit applies a row's card outline (ViewOutlineHelper.setOutline), item 1: once per row on scroll (or after the kit's own delay), never per frame. */
        ROW_OUTLINE,
        /** After a list's decoration is built or its card colour is resolved (PreferenceFragment$FrameDecoration.setCardDrawable, CardItemDecoration.initCardPaddingAndMargin), item 1: once per list. */
        LIST_CARD_FILL,
        /** After a Settings preference row binds (miuix PreferenceGroupAdapter.onBindViewHolder), items 1, 4 and 5: once per row on scroll, never per frame. */
        ROW_BOUND,
        /** After a switch view builds its drawables (SlidingButtonHelper.initResource), item 2: once per switch view, never per frame. */
        SWITCH_CREATED,
        /** After the action bar builds its large title view (ExpandTitle.init), item 3: once per action bar, never per frame. */
        TITLE_CREATED,
        /** Before the action bar sets its title (ActionBarView.setTitleImpl), item 3: once per title set; a title the page asks to centre starts at the left (reference). */
        TITLE_ALIGN,
        /** After a Control Center tile icon view sizes its icon (QSTileItemIconView.updateIconSize), item 3: at creation and on a configuration change, never per frame. */
        CC_TILE_SIZE,
        /** After a Control Center tile icon view updates its icon (QSTileItemIconView.updateIconInternal), item 3: on a tile state change, never per frame. */
        CC_TILE_ICON,
        /** After a Control Center tile view sizes its parts (QSTileItemView.updateSize and changeExpand), item 3: at creation and on a configuration change, never per frame. */
        CC_TILE_LABEL,
        /** After the Control Center media card sizes itself (MediaPlayerController$MediaPlayerViewHolder.updateSize and updateRadius), item 3: at creation and on a configuration change, never per frame. */
        CC_MEDIA_SIZE,
        /** After the Control Center brightness and volume sliders size themselves (ToggleSliderViewHolder.updateSize), item 3: at creation and on a configuration change, never per frame. */
        CC_SLIDER_SIZE,
        /** Replaces the power key menu's chooser (GlobalActionsComponent.handleShowGlobalActionsMenu), item 4: once per power key long press, shows the stock Android menu in place of the plugin's. */
        POWER_ROUTE,
        /** Replaces the volume plugin's column blend and icon colour setters (VolumeColumn.setSliderBlendColor and updateIconColor) for the panel's columns, item 4: at creation, on expand or collapse and on a stream update, never per frame; the track, fill and icon colour come from the pack. */
        VOLUME_COLUMN,
        /** Before and after the lock screen clock applies a style (PadExclusiveAClock.setClockStyleInfo) and after it applies its colour (PadExclusiveAClock.updateColor), item 12: when a clock style is applied or the palette changes, never per second or per frame; the pack's typeface and text colours go on the clock's two text views and Xiaomi's glass effect is switched off for them. */
        LOCK_CLOCK,
        /** The spring objects Xiaomi's code creates once (static ease fields and configs of its animation kit, read when the process or the Control Center plugin loads, and the two press configs after FolmeTouch's constructor), item 5: each is changed in place once to the pack's spring, never per frame. */
        MOTION_SPRING,
        /** Before the Wi-Fi row helper's bind and after it starts its disconnected-to-connected animators (MiuiWifiConnectPreferenceHelper.onBindViewHolder and startDisConnectedToConnectedAnim), item 1: once per Wi-Fi page open; the four animators are ended at once so the connected card has its final colours on its first frame. */
        WIFI_CARD,
        /** After the Settings home activity builds its split-pane content (MiuiSettings.createPhoneMainFragment), item 13: once per activity creation before its first draw, never per frame; the window background becomes the pack's left backdrop and Xiaomi's 1 px divider drawable is taken off. */
        SPLIT_PANE,
        /** After the lock screen clock applies a style (PadExclusiveAClock.setClockStyleInfo, the call LOCK_CLOCK hooks), item 12: once per clock view, before Xiaomi's animation classes read the view; the clock's time text view is replaced by the pack's own text view (hour over minute, measured from the glyph bounds so nothing is cut). */
        LOCK_CLOCK_OWN,
        /** After the lock screen's second clock view applies a style (PadExclusiveADateSignature.setClockStyleInfo), item 12: once per signature view, before its first draw; its long date and signature texts are taken off the screen (the owner's text is drawn by the pack's own clock view under the date line instead). Nothing is moved and no animation code is touched. */
        LOCK_SIGNATURE,
        /** After the constructor of KeyguardIndicationTextView, item 12: once per indication line, before its first draw; only the pack's typeface goes on it (text, line count and size stay Xiaomi's and B5's). */
        LOCK_INDICATION,
        /** After the constructor of MiuiNumPadKey (the PIN pad's digit key), item 12: once per key view, before its first draw; the key's background drawable and the digit's typeface and colours become the pack's. Visual only: no input, layout or credential code is touched. */
        UNLOCK_PIN_KEY,
        /** After TaskViewHeader.onFinishInflate (launcher recents), B12h: once per task card header view; the icon size and the title's colour and size become the pack's. Nothing is moved and no scroll or gesture code is touched. */
        RECENTS_HEADER,
        /** After RecentsDecorations.findAndSetupViews (launcher recents), B12h: once per recents window; the tablet clear-all pill gets the pack's background, height and text colour. Its click listener is not touched. */
        RECENTS_CLEAR,
        /** After MiuiBatteryMeterIconView.onFinishInflate, onDarkChangeInternal, onBatteryLevelChanged and onChargeStateChanged (status bar), B12j: at creation and at a level, charge or tint change only; the image becomes the pack's battery drawable. onDraw is never hooked. */
        BATTERY_ICON,
        /** After ChooserActivityStubImpl.configureBottomSheet (share sheet process), B12k: once per sheet; the sheet's background and top corner radius become the pack's. */
        SHARE_SHEET
    }

    private static final Set<Point> ALLOWED = EnumSet.allOf(Point.class);

    private HookRegistrar() {
    }

    /** Throws for a hook point that is not allowed. */
    public static Point require(String name) {
        for (Point p : ALLOWED) {
            if (p.name().equals(name)) {
                return p;
            }
        }
        throw new IllegalArgumentException("look hook point not allowed: " + name);
    }

    public static Set<Point> allowed() {
        return EnumSet.copyOf(ALLOWED);
    }
}
