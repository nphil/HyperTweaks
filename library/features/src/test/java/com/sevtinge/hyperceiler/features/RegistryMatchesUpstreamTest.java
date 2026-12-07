package com.sevtinge.hyperceiler.features;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.Test;

/** Checks the registry against the real upstream XML, hook sources and generated hook index. */
public class RegistryMatchesUpstreamTest {
    /** Features that are a single plain switch on their section page. Pins {@link FeatureKind} against the XML. */
    private static final Set<String> SWITCH_FEATURES = new HashSet<>(Arrays.asList(
        "home_recent_card_animation",
        "control_center_classic",
        "look_background_blur", "look_third_party_themes", "look_force_dark_all_apps",
        "look_master", "look_settings", "look_dialogs", "look_shade", "look_cc", "look_volume", "look_layer_colors", "look_layer_shapes", "look_layer_type", "look_item_icons", "look_item_dialogbuttons", "look_item_rows", "look_item_controls", "look_item_title", "look_item_chevrons", "look_item_headers", "look_item_cc", "look_item_power", "look_item_lock", "look_item_motion", "look_item_panes", "look_item_recents", "look_item_security", "look_item_battery", "look_item_statusicons", "look_item_share", "look_item_unlock_pad",
        "gestures_default_home", "gestures_stays_alive", "gestures_app_thread", "gestures_tracking", "gestures_launcher_lifecycle", "gestures_home_handoff", "gestures_leaving_recents", "gestures_setting", "gestures_icon_target", "gestures_floating_icon", "gestures_icon_slot", "gestures_wallpaper_zoom", "gestures_picture_touches", "gestures_light_desktop", "gestures_no_dock", "gestures_launcher_icons", "gestures_launcher_handover", "gestures_launcher_wallpaper",
        "theme_manager_download_more", "theme_manager_local_import", "theme_manager_no_ads", "theme_manager_ai_wallpaper",
        "display_max_refresh_rate", "display_frame_rate_list", "display_ai_picture_sr", "display_ai_picture_memc",
        "display_ai_picture_ai", "display_speed_mode", "display_dynamic_144hz",
        "camera_lab_options", "camera_4k60",
        "sound_recorder_no_ai_watermark", "sound_recorder_scenes", "sound_recorder_ai", "remote_controller_no_ads",
        "system_esc_key", "system_unknown_sources", "system_more_vpn_types", "system_overlay_permission_shortcut",
        "system_accessibility_permission_shortcut", "system_more_notification_settings", "system_linkturbo",
        "system_theme_entry_redirect"));

    private final FeatureRegistry registry;
    private final HookKeyIndex hooks;

    public RegistryMatchesUpstreamTest() throws Exception {
        registry = Upstream.registry();
        hooks = Upstream.hookKeys();
    }

    @Test
    public void everyKeyExistsOnItsUpstreamScreen() throws Exception {
        List<String> problems = new ArrayList<>();
        for (Feature f : registry.features()) {
            if (f.isAppSurface()) {
                ScreenIndex settings = Upstream.screen("prefs_settings");
                for (String key : f.keys()) {
                    if (settings.find(key) == null) {
                        problems.add(f.id() + ": " + key + " is not on prefs_settings");
                    }
                }
                continue;
            }
            assertTrue(f.id() + ": screen xml missing", Files.exists(Upstream.screenFile(f.screen().xml())));
            ScreenIndex screen = Upstream.screen(f.screen().xml());
            for (String key : f.keys()) {
                if (screen.find(key) == null) {
                    problems.add(f.id() + ": " + key + " is not on " + f.screen().xml());
                }
            }
        }
        assertEquals(problems.toString(), 0, problems.size());
    }

    @Test
    public void hostingFragmentsExist() {
        for (Feature f : registry.features()) {
            if (!f.isAppSurface() && f.screen().fragment() != null) {
                String path = "library/core/src/main/java/" + f.screen().fragment().replace('.', '/') + ".java";
                assertTrue(f.id() + ": " + path, Files.exists(Upstream.repo(path)));
            }
        }
    }

    /**
     * A visible feature must be able to switch itself on: whatever its keys depend on has to be
     * part of the same feature, otherwise the row would stay disabled behind a hidden parent.
     */
    @Test
    public void dependencyParentsBelongToTheSameFeature() throws Exception {
        List<String> problems = new ArrayList<>();
        for (Feature f : registry.features()) {
            if (f.isAppSurface() || f.status().neverShown()) {
                continue;
            }
            ScreenIndex screen = Upstream.screen(f.screen().xml());
            for (String key : f.keys()) {
                for (String parent : screen.find(key).dependencies()) {
                    if (!f.keys().contains(parent)) {
                        problems.add(f.id() + ": " + key + " depends on " + parent + ", which the feature does not list");
                    }
                }
            }
        }
        assertEquals(problems.toString(), 0, problems.size());
    }

    @Test
    public void everyHookClassExists() throws Exception {
        List<String> missing = new ArrayList<>();
        for (Feature f : registry.features()) {
            assertFalse(f.id() + " lists no hook class", f.hooks().isEmpty());
            for (String hook : f.hooks()) {
                if (!Upstream.hookClassExists(hook)) {
                    missing.add(f.id() + ": " + hook);
                }
            }
        }
        assertEquals(missing.toString(), 0, missing.size());
    }

    /** Keys a feature lists that no hook reads, with the reason. Anything else unread is a bug. */
    private static final Set<String> KNOWN_UNREAD = new HashSet<>(Arrays.asList(
        // Upstream's XML row is system_ui_lock_screen_show_spacing but ChargingCVP reads
        // system_ui_statusbar_lock_screen_show_spacing, so the slider has no effect (to fix).
        "system_ui_lock_screen_show_spacing"));

    @Test
    public void everyKeyIsReadByTheHooks() {
        List<String> unread = new ArrayList<>();
        for (Feature f : registry.features()) {
            for (String key : f.keys()) {
                if (!hooks.isHookKey(key) && !KNOWN_UNREAD.contains(key)) {
                    unread.add(f.id() + ": " + key);
                }
            }
        }
        assertEquals("keys no hook reads (rename drift?): " + unread, 0, unread.size());
    }

    @Test
    public void kindIsDerivedFromTheScreen() throws Exception {
        for (Feature f : registry.features()) {
            ScreenIndex screen = f.isAppSurface() ? null : Upstream.screen(f.screen().xml());
            Feature.Kind expected = SWITCH_FEATURES.contains(f.id()) ? Feature.Kind.SWITCH : Feature.Kind.SCREEN;
            assertEquals(f.id(), expected, FeatureKind.of(f, screen, registry));
        }
    }

    @Test
    public void everyShownScreenRowHasATitleAndSwitchesTakeUpstreamText() throws Exception {
        for (Feature f : registry.features()) {
            if (f.isAppSurface() || f.status().neverShown()) {
                continue;
            }
            Feature.Kind kind = FeatureKind.of(f, Upstream.screen(f.screen().xml()), registry);
            assertEquals(f.id(), kind == Feature.Kind.SCREEN, !f.title().isEmpty());
        }
    }

    @Test
    public void droppedDependantsDoNotTurnASwitchIntoAScreen() throws Exception {
        // camera_settings_lab_options has the dependant camera_settings_track_eyes, which is dropped.
        Feature lab = registry.byId("camera_lab_options");
        ScreenIndex screen = Upstream.screen("camera_new");
        assertFalse(screen.dependantsOf("camera_settings_lab_options").isEmpty());
        assertEquals(Feature.Kind.SWITCH, FeatureKind.of(lab, screen, registry));
    }

    @Test
    public void nothingIsVisibleBeforeAFeatureIsVerified() {
        FeatureVisibility v = new FeatureVisibility(registry, false, 3f, p -> true);
        for (Feature f : registry.features()) {
            if (f.isAppSurface()) {
                continue;
            }
            boolean visible = v.stateOf(f) != FeatureVisibility.State.HIDDEN;
            assertEquals(f.id(), f.status() == FeatureStatus.VERIFIED, visible);
        }
    }

    @Test
    public void everySectionExceptStatusHasFeatures() {
        for (Section s : registry.sections()) {
            if (!s.id().equals("status")) {
                assertFalse(s.id(), registry.inSection(s.id()).isEmpty());
            }
        }
    }

    @Test
    public void defaultOnKeysAreExactlyTheKnownOnes() {
        Set<String> expected = new HashSet<>(Arrays.asList(
            "controls_volumemedia_vibrate",
            "framework_api_allow_hook",
            "system_framework_core_patch_auth_creak",
            "system_framework_core_patch_digest_creak",
            "system_framework_core_patch_downgr",
            "system_framework_disable_verification_agent",
            "system_framework_guided_access_tile",
            "system_luxramp_learn",
            "system_ui_control_center_media_control_progress_color_from_media",
            "system_ui_island_media_control_progress_color_from_media"));
        assertEquals(expected, hooks.defaultOn());
    }

    @Test
    public void reconcilingAFreshStoreLeavesEveryDefaultOnKeyOff() {
        FakeStore store = new FakeStore();
        FeatureReconciler.reconcile(new FeatureVisibility(registry, false, 3f, p -> true), hooks, store, new FakeStore());
        for (String key : hooks.defaultOn()) {
            if (InfraKeys.isInfra(key)) {
                assertNull(key, store.get(key));
            } else {
                assertEquals(key, Boolean.FALSE, store.get(key));
            }
        }
    }

    private static void assertNull(String message, Object value) {
        assertEquals(message, null, value);
    }

    @Test
    public void guidedAccessTileIsWrittenOffEvenWhenAbsent() {
        FakeStore store = new FakeStore();
        FeatureReconciler.reconcile(new FeatureVisibility(registry, true, 3f, p -> true), hooks, store, new FakeStore());
        assertEquals(Boolean.FALSE, store.get("system_framework_guided_access_tile"));
        assertNotNull(registry.byKey("system_framework_guided_access_tile"));
    }
}
