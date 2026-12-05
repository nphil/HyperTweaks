package com.sevtinge.hyperceiler.libhook.look

import android.content.Context
import android.content.res.Resources
import android.graphics.Path
import android.graphics.drawable.Drawable
import androidx.core.graphics.PathParser
import com.sevtinge.hyperceiler.common.log.XposedLog
import com.sevtinge.hyperceiler.features.look.HookRegistrar
import com.sevtinge.hyperceiler.libhook.base.HookStatus
import io.github.lingqiqi5211.ezhooktool.xposed.dsl.createHook
import java.lang.reflect.Field
import java.lang.reflect.Method

/**
 * HYPERTWEAKS: LOOK item 7, row icons of the Settings pages other than the main list (a T3 object swap, one page at a time).
 *
 * When a page's preferences are inflated from its xml (`PreferenceManager.inflateFromResource`, once per page open, never per frame) every
 * row that shows an icon is looked at. A page we have prepared (`ENABLED`, tables in `LookGlyphsPages`) is changed only when every one
 * of its icon rows has a glyph: then each row's icon becomes the same glyph on a 40 dp palette circle as the main list shows, else the whole
 * page stays stock (reported as `page.<name>: stock:unmapped:...`). Pages that are not enabled are only counted (`page.<name>: seen:...`) so
 * the checks know which pages show icons at all. Any failure switches the swap off for the life of the process and never reaches Settings.
 */
internal object LookPages {
    private const val TAG = "HyperTweaks.Look"
    private const val MANAGER = "androidx.preference.PreferenceManager"
    private const val PREF = "androidx.preference.Preference"
    private const val GROUP = "androidx.preference.PreferenceGroup"
    private const val DP = 40

    /** Pages (xml names) whose icons this build replaces. A page is added only after it was opened on the tablet and every icon on it was a palette glyph. */
    val ENABLED: Set<String> = setOf(
        "accessibility_color_and_motion",
        "accessibility_edit_shortcuts",
        "accessibility_hearing_aids",
        "accessibility_pointer_and_touchpad",
        "accessibility_settings",
        "accessibility_settings_for_setup_wizard",
        "accessibility_text_reading_options",
        "adb_wireless_settings",
        "apps",
        "bluetooth_device_details_fragment",
        "bluetooth_le_audio_sharing",
        "bluetooth_le_audio_streams",
        "bluetooth_screen",
        "bundle_notifications_settings",
        "channel_notification_settings",
        "connected_devices",
        "connected_devices_advanced",
        "contacts_storage_settings",
        "conversation_notification_settings",
        "emergency_gesture_settings",
        "emergency_settings",
        "ethernet_interface_details",
        "gesture_navigation_settings",
        "installed_app_launch_settings",
        "interact_across_profiles_permissions_details",
        "languages",
        "location_settings_personal",
        "location_settings_workprofile",
        "miui_lab_settings",
        "miui_provision_setup_security_settings_picker",
        "miui_setup_security_settings_picker",
        "modes_display_settings",
        "modes_list_settings",
        "modes_people_settings",
        "modes_rule_settings",
        "modifier_keys_settings",
        "network_provider_calls_sms",
        "network_provider_internet",
        "network_provider_settings",
        "network_provider_sims_list",
        "notification_access_permission_details",
        "private_space_hide_locked",
        "satellite_setting",
        "screen_usb_function_settings",
        "security_privacy_settings",
        "security_settings_fingerprint",
        "security_settings_fingerprint_limbo",
        "security_settings_picker",
        "security_settings_unlock_common",
        "setup_security_settings_picker",
        "sound_settings",
        "storage_category_fragment",
        "storage_dashboard_fragment",
        "storage_dashboard_header_fragment",
        "sub_screen_settings",
        "system_dashboard_fragment",
        "user_settings",
        "vpn_app_management",
        "wifi_configure_settings",
        "wifi_network_details_fragment2",
        "zen_mode_automation_settings",
        "zen_mode_bypassing_apps",
        "zen_mode_select_bypassing_apps",
    )

    /** Drawables that are glyph-only controls (seek-bar ends, "see all" chevrons): a circle behind them is wrong, so a page that has one stays stock. */
    private val INLINE = setOf("ic_add_24dp", "ic_remove_24dp", "ic_chevron_right_24dp")

    @Volatile
    private var off = false
    private val paths = HashMap<String, Path>()

    private class Access(val iconRes: Field, val setIcon: Method, val count: Method, val child: Method)

    fun install(cl: ClassLoader): Boolean {
        HookRegistrar.require("PAGE_INFLATED")
        val manager = Class.forName(MANAGER, false, cl)
        val pref = Class.forName(PREF, false, cl)
        val group = Class.forName(GROUP, false, cl)
        val inflate = manager.declaredMethods.filter {
            it.name == "inflateFromResource" && it.parameterTypes.size == 3 && it.parameterTypes[1] == Int::class.javaPrimitiveType
        }
        if (inflate.size != 1) return false
        val access = Access(
            pref.getDeclaredField("mIconResId").apply { isAccessible = true },
            pref.getMethod("setIcon", Drawable::class.java),
            group.getMethod("getPreferenceCount"),
            group.getMethod("getPreference", Int::class.javaPrimitiveType),
        )
        val prefClass = pref
        val groupClass = group
        inflate[0].createHook {
            after { param ->
                if (!off && LookEngine.live()) {
                    try {
                        page(access, prefClass, groupClass, param.args[0] as Context, param.args[1] as Int, param.result)
                    } catch (t: Throwable) {
                        off = true
                        XposedLog.e(TAG, "page icon swap failed", t)
                        HookStatus.look("pages", "failed:" + t.javaClass.simpleName)
                    }
                }
            }
        }
        HookStatus.look("pages", "waiting")
        return true
    }

    private fun page(a: Access, prefClass: Class<*>, groupClass: Class<*>, ctx: Context, xml: Int, screen: Any?) {
        if (screen == null) return
        val res = ctx.resources
        val rows = ArrayList<Any>()
        collect(a, groupClass, screen, rows)
        val named = ArrayList<Pair<Any, String>>()
        for (r in rows) {
            val id = a.iconRes.getInt(r)
            if (id != 0) named += r to drawableName(res, id)
        }
        if (named.isEmpty()) return
        val name = res.getResourceEntryName(xml)
        val missing = named.map { it.second }.filter { it !in LookGlyphsPages.BY_DRAWABLE }.distinct()
        val inline = named.map { it.second }.filter { it in INLINE }.distinct()
        val verdict = when {
            name !in ENABLED -> "seen:${named.size} icons, ${missing.size} unmapped"
            inline.isNotEmpty() -> "stock:inline-control:" + inline.joinToString(",")
            missing.isNotEmpty() -> "stock:unmapped:" + missing.joinToString(",")
            else -> "applied:${named.size}"
        }
        HookStatus.look("page.$name", verdict)
        if (!verdict.startsWith("applied")) return
        val night = (res.configuration.uiMode and 0x30) == 0x20
        val bg = res.getColor(if (night) android.R.color.system_primary_container_dark else android.R.color.system_primary_container_light, null)
        val fg = res.getColor(if (night) android.R.color.system_on_primary_container_dark else android.R.color.system_on_primary_container_light, null)
        val px = Math.round(DP * res.displayMetrics.density)
        for ((row, drawable) in named) {
            val glyph = LookGlyphsPages.BY_DRAWABLE.getValue(drawable)
            val path = paths.getOrPut(glyph) { PathParser.createPathFromPathData(LookGlyphsPages.PATHS.getValue(glyph)) }
            a.setIcon.invoke(row, LookIcons.GlyphDrawable(path, LookGlyphsPages.GRID[glyph] ?: 960f, px, bg, fg))
        }
    }

    private fun collect(a: Access, groupClass: Class<*>, node: Any, out: MutableList<Any>) {
        out += node
        if (!groupClass.isInstance(node)) return
        val n = a.count.invoke(node) as Int
        for (i in 0 until n) collect(a, groupClass, a.child.invoke(node, i)!!, out)
    }

    /** Entry name of a drawable id; framework drawables as `android:<name>`, as the tables spell them. */
    private fun drawableName(res: Resources, id: Int): String = try {
        val n = res.getResourceEntryName(id)
        if (res.getResourcePackageName(id) == "android") "android:$n" else n
    } catch (_: Resources.NotFoundException) {
        ""
    }
}
