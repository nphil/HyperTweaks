# HyperTweaks design study: registry-driven menus, status, import

Scope: design only, no behaviour change. Baseline: branch `hypertweaks` at `cff1fe373` (upstream HyperCeiler 2.11.170 + rebrand `29492fb8d`). Paths are relative to the repo root. Plan: `mods/HyperTweaks-PLAN.md`; audit: `mods/HyperTweaks-audit.md`.

## 1. What the code does today (facts the design rests on)

- **Module graph:** `app` -> `library/core` (preference UI, 126 `res/xml` screens) -> `library/provision` -> `library/libhook` (hooks, ~1,140 files) -> `library/common` (`PrefsBridge`, logging). Our app id is `net.nateshome.hypertweaks`; Java/Kotlin packages stay `com.sevtinge.hyperceiler.*`.
- **Home UI:** `HomePageActivity` has 3 ViewPager pages. The settings list is `app/src/main/res/xml/settings_header.xml` (70 `<header>` rows, `summary` = target package). `HeaderManager` hides rows whose app is missing or out of scope. Rows open `SubSettings` hosting a `DashboardFragment` for a screen XML. There is **no tablet two-pane layout**; it is one stretched column.
- **Screens:** most are plain XML (`SwitchPreference`, `fan.preference.DropDownPreference`, `SeekBarPreferenceCompat`, `XmlPreference` for nested screens, `app:quick_restart="<pkg>"` for the per-app restart menu). Java `initPrefs()` in `library/core/.../hooker/*Fragment` calls `findPreference(key)` **without null checks**, and `android:dependency` throws if the key is missing. So rows must be hidden, never removed.
- **Search:** `app/.../search/SearchHelper.java` builds a Room index by walking header -> fragment -> XML. It already has one "is this key hidden" predicate (`HomeOS4EntryVisibility.isHidden`).
- **Switch to hook:** the app writes `PrefsBridge.putByApp` -> physical prefs in device-protected storage (`hypertweaks_prefs`) -> mirrored to libxposed remote prefs -> hook processes read-only via `PrefsBridge.getBoolean(key, default)`. Keys carry the `prefs_key_` prefix. **A hidden or absent key just means the hook-side default**; hiding a row never turns a feature off.
- **Hook load:** `XposedInitEntry.installCurrentTargetHooks` -> `ModuleMatcher.shouldLoad` (safe mode, "target app modified" check, package, SDK, OS, device type; rules from `@HookBase` annotations) -> `BaseLoad.onPackageLoaded` -> `initHook(new Rule(), PrefsBridge.getBoolean("key"))`. ~1,030 `initHook` calls; ~90% are that one-line shape, so a script can derive `key -> rule class -> package -> OS range`.
- **Existing diagnostics** are **launcher-only**: `HookDiagnostics` has `enabled = isDesktopProcess(...)`, so other apps emit nothing; the app-side `DiagnosticsRepository` is Home-only, Chinese-language, and rule-heavy. The audit confirms `hook_diagnostics` is empty and log level is errors-only.

## 2. Recommended design

### 2.1 Feature registry
- **Where:** `app/src/main/assets/hypertweaks/features.json` (new, outside upstream paths) plus `app/src/main/res/values/strings_hypertweaks.xml` for section names.
- **Format** (one object per feature):
  `id`, `section`, `target` (package), `keys[]` (without `prefs_key_`), `screen` (upstream screen XML or fragment holding the key), `hooks[]` (rule class FQNs), `status` (`verified | untested | dropped`), `os` (`{min,max}` HyperOS), `note`.
  Row titles/summaries stay in the upstream preference XML, so they are not duplicated.
- **Seeding:** `tools/hypertweaks/scan_hooks.py` walks `libhook/.../app/**` for `@HookBase` + `initHook(..., PrefsBridge.getX("key"))` and emits a draft with everything `untested`. The ~100 irregular call sites are listed for hand-fill. Nitin/agents then flip entries to `verified` after tablet tests.
- **Sections** are a second list in the same file (id, title, order, icon), so reordering is data only.

### 2.2 Rendering: "filter, don't rebuild"
- Keep every upstream fragment and XML. We only change **what is visible**.
- **Root page:** replace the contents of `settings_header.xml` with ~10 section headers (empty `summary` = "always available, not scope-managed", already supported by `HeaderManager`). A section header opens a new `FeatureSectionFragment` (extends `DashboardFragment`, builds its rows from the registry): one row per feature that links to the existing upstream screen via `XmlPreference`/`android:fragment`. Complex sub-screens, `quick_restart` menu and reflection-based fragments all keep working.
- **Filtering in a screen:** one small patch in `DashboardFragment.onCreatePreferencesAfter` (runs after `initPrefs`): walk the preference tree, `setVisible(false)` on keys that the registry marks hidden, then hide empty `PreferenceCategory` and nav rows whose target screen has no visible key (cached recursive XML scan). Registry lookup lives in new `FeatureRegistry`.
- **Search:** extend the existing predicate in `SearchHelper` to ask `FeatureRegistry.isVisible(key)`; rebuild the index when the "show untested" switch flips.
- **Tablet:** add a two-pane wrapper later as its own step (sections left, screen right) using the same section data; out of scope for the first four steps.

### 2.3 Hidden and dropped features without deleting upstream files
- Visibility rule: show if `status == verified`, or `untested` and the "Show untested" switch is on; `dropped` never; and `os` range must match the device (otherwise show disabled with the reason).
- **Invariant: stored config must be a subset of what the user can see.** Because hooks read the store, not the UI, a hidden feature with a stored `true` still runs. `FeatureStore.reconcile()` runs at app start and after import: for every hidden feature it calls `PrefsBridge.removeByApp(key)` (store + remote + notification). A host test flags features whose hook-side default is `true` (`getBoolean(key, true)`), because removing those would turn them on.
- A feature's rule class can also be **blocked in the hook** later through `BaseLoad.initHook`, the single chokepoint; not needed for step 1.

### 2.4 Status reporting
- **Hook side:** new `HookStatus` (libhook, one file) fed from the existing `HookDiagnostics.event/lifecycle/failure/install` funnel and `ModuleMatcher.shouldLoad`. A ~2-line patch makes `HookDiagnostics` record for **all** processes (wire logging stays launcher-only).
- Per rule class per process: `attached` (init finished, at least 1 install, no failure), `no-op` (init finished, 0 installs: this catches the silent no-ops the audit found), `failed`, `off` (condition false), `waiting` (DexKit), plus `executed` once a callback ran. Per package: `loaded` or `skipped(reason: safe-mode | modified-app | os | device | disabled)`.
- **Publish:** debounced, off-thread write of `hypertweaks-status.json` into the hooked process's own `files/` dir (`/data/system/hypertweaks/` for `system_server`). Contains pid, process start time, boot id, module build for stale detection.
- **App side:** `StatusRepository` reads those files through the root shell the app already uses, joins them with the registry (feature -> hook classes) and with libxposed `getRunningTargets()` (works without root: "process not running" vs "module not loaded"). Each feature row shows a badge; a Status page lists failures first. `tools/hypertweaks/status.sh` does the same from adb for tests.
- **Rejected channels:** logcat (buffer rolls), system properties (size limit, apps cannot set), calling the module's provider from `system_server` (startup deadlock risk; provider has no write permission for apps).

### 2.5 Removing or stubbing network, checks and phone-only parts
Principle: a build flag `BuildConfig.UPSTREAM_SERVICES = false` plus a thin override at each call site, so upstream files keep their shape and a merge conflict is one line.

| Item | Where | Action |
|---|---|---|
| Notice/ToS fetch (`https://api-hyperceiler.sevtinge.com/app.json`, sends version, HyperOS, build, git hash in User-Agent; remote-controlled dialogs) | `app/.../utils/NoticeProcessor.java`; callers `ui/HomePageActivity.java:100`, `home/task/AppTaskManager.java:86-95` | `process()` returns null when flag false; drop `setProvider` |
| Signed-build check `SignUtils.isSignCheckPass` (closed `hyperceiler-expansion`) | `home/banner/HomePageBannerManager.java:182`, `NoticeProcessor:230`, `DeviceInfoBuilder:136` | Always false for our build: only effect is a warning banner and gated notices. Skip the banner when flag false |
| GitHub contributors/avatars | `utils/GithubUserContentGetter.java`, `about/AboutContributorsFragment.java` | Remove the About row via `settings_header`/`prefs_about.xml`, no fetch |
| ToS/privacy text fetched from `raw.githubusercontent.com/ReChronoRain/website` | `library/provision/.../TermsTitleSpan.java`, `MarkdownView` | Pre-accept provisioning (own `SplashActivity`) so the page never shows |
| Device token / serial in device info | `DeviceHelper.kt:126`, `DeviceInfoBuilder.java:100` | Omit when flag false |
| OS gate: app **kills itself after 30 s** on unlisted OS | `HomePageActivity` -> `DeviceHelper.System.isVersionListed` (`versionList`) | Replace with our per-OS table (`OsSupport`); needed before HyperOS 4.x |
| Phone-only screens | registry `device` field / `@HookBase deviceType` | Hidden by status `dropped`, no file deleted |

- **Hook-side checks (keep):** `CheckModifyUtils` checks that Home/Camera/Security Center are Xiaomi-signed (not our own signature) and `ModuleMatcher.passSecurityCheck` then skips hooks for modified apps (not for `system_server`). `FuckDetection` hides our package from the Xiaomi Community app (uses `APP_MODULE_ID`, already renamed). No check ties hooks to our signing key.
- **Closed deps:** `hyperceiler-expansion` (sign check, device token) and `fan.miuix:*` (the whole UI toolkit, `fan.*` packages). Expansion strings are obfuscated, so its behaviour cannot be audited from the APK; we only keep it for its UI-safe parts (see open question 1).

### 2.6 Safe mode (kept as is)
- **Trigger:** `CrashMonitor` (loaded in `system_server`, always) hooks `AppErrors` and `PackageWatchdogImpl`; 2 crashes (`TRIGGER_COUNT = 2`) of **SystemUI, Home, Settings or Security Center** set `persist.service.hypertweaks.crash.report` (alias list) and open `home/safemode/CrashActivity`.
- **Effect:** `ModuleMatcher.shouldLoad` returns false for that package, so **all** its hooks are skipped (also via the config keys `home_safe_mode_enable` etc.).
- **`system_server` is not covered** by safe mode: it is not in `CrashScope`. Correction to the first draft: with every user switch off, `CorePatch` and `FlagSecure` do **not** load (`XposedInitEntry.loadSystemEntryHooks` gates them on `system_framework_core_patch_enable` / `system_other_flag_secure`, and every `initHook` in `SystemFrameworkB/V.java` has a switch). Always-on in `system_server` are only: (a) `CrashMonitor`'s hooks, (b) on HyperOS 4+ `WeatherNativeBridgeOS4` and `HomeDockWindow` (gated by OS version only). Details of (a): `AppErrors.handleAppCrashInActivityController` (crash counter for the 4 safe-mode apps), `ActivityStarterStub.isAllowedStartActivity` and `checkBackgroundActivityStart` (let our package start activities from the background), and `PackageWatchdogImpl.setCrashApplicationLevel` (returns `false` for **every** package when `persist.sys.rescuepartyplus.enable` is not `true`, i.e. it switches off Xiaomi's RescueParty+ escalation; tablet check). A trap once `core_patch_enable` is on: `CorePatchHelper.isFeatureEnabled(key, true)` makes the downgrade, authcreak, digest-creak and verification-agent patches default **on** when their own keys are absent, so import/reconcile must write them explicitly. Design: all `system_server` tweaks stay individually opt-in (registry `risk: system`); put `CrashMonitor`'s rescue-party and background-launch hooks behind one safe-mode switch; a boot-loop guard is a separate open item.

### 2.7 Settings entry and own colours
- **Settings row (tablet):** `libhook/.../rules/systemsettings/HyperCeilerSettings.java` hooks `MiuiSettings.updateHeaderList` and adds a `PreferenceActivity$Header` (id 6670) with only an `intent` (`setClassName(<pkg>, "com.sevtinge.hyperceiler.ui.SplashActivity")`, extra `isDisplayHomeAsUpEnabled=true`, no flags, no fragment), placed by pref `settings_icon`. The code shows a plain activity launch, so on the two-pane tablet it most likely opens as a **separate full-screen activity**, not in the right-hand pane. Behaving like a native section would need a fragment header (cannot load from another package) or Xiaomi's split library inside our app. *Tablet check:* tap the row and read the window mode/bounds in `dumpsys activity`; read `SettingsActivity.redirectTabletActivity` in the Settings APK.
- **Palette:** the kit's colours are ordinary `<color>` resources in the merged table (`miuix_default_color_primary_light/dark`, `miuix_default_color_container_list_*`, page background `miuix_design_default_color_surface_variant_light/dark`; 47 `miuix_default_color_*` names). Names in our kit version differ from Settings' (no `surface_low`). Our themes (`app/src/main/res/values/themes_nav.xml`) reference them by name and widgets resolve them with `Context.getColor`/theme attributes. The kit's `HyperMaterialUtils` is a blur switch (system properties), not a colour switch. So name overrides work; colours with alpha need `res/color/` state lists.

### 2.8 Import from HyperCeiler
- **Existing:** Settings -> backup/restore: `BackupUtils` writes all prefs as JSON via file picker and restores with `PrefsBridge.putByApp` (skipping `allow_hook` and framework keys). It guesses string sets from `[` in strings, which can corrupt values.
- **New flow (root):** read HyperCeiler's `shared_prefs/hyperceiler_prefs.xml` from its device-protected dir (`/data/user_de/0/com.sevtinge.hyperceiler/`, path to confirm), parse typed XML (bool/int/long/float/string/set), **keep types**, then filter:
  1. only keys the registry knows; `verified` keys import, `untested`/`dropped` are listed as "skipped" and saved aside so they can be re-imported later;
  2. skip runtime keys (`allow_hook`, `framework_*`, `debug_mode_*`, crash/safe-mode state, app-level UI settings);
  3. show a dry-run (counts + unknown keys) before writing; write through `PrefsBridge.putByApp`; run `reconcile()`.
- **Scope:** compute the needed scope from enabled features' `target` and apply via `ScopeManager.applyScopeDiffAsync`; never leave an app in both modules (the plan's switch-over batch).
- Also accept the existing JSON backup format as an input.

## 3. Implementation steps (each builds and is testable alone)

1. **Registry + filtering.** Add `features.json`, `FeatureRegistry`, `FeatureSectionFragment`, `tools/hypertweaks/scan_hooks.py`, section strings. Touch: `DashboardFragment.onCreatePreferencesAfter` (visibility pass), `SearchHelper` (predicate), `settings_header.xml` (section rows). *Test:* host JUnit (`app/src/test`) parses the JSON and upstream XML: every key exists, dependency closure holds, every hook class exists in libhook sources, no `untested` key visible by default; on-device: hidden key absent from UI and search.
2. **Stub network/checks.** Add `UPSTREAM_SERVICES` flag in `app/build.gradle.kts`; touch `NoticeProcessor`, `HomePageActivity`, `AppTaskManager`, `HomePageBannerManager`, `GithubUserContentGetter` callers, `TermsTitleSpan` entry, `SplashActivity`, `DeviceHelper.isVersionListed` path -> `OsSupport`. *Test:* grep-based host test that no URL string remains reachable in release (allow-list link-outs), plus a tablet run with network off showing no dialogs and no 30 s kill.
3. **Hook status.** Add `HookStatus`, writer, `ModuleMatcher` skip-reason call, 2-line `HookDiagnostics` enable change; add `tools/hypertweaks/status.sh`. *Test:* JVM test for aggregation rules (attached / no-op / failed / off / stale); on-device: flip one switch with `content call ... hc_debug_put` (needs `debug.hyperceiler.prefs_write=1`), restart target, `status.sh` shows `attached`.
4. **Status UI + reconcile.** Add `StatusRepository`, row badges, Status page, `FeatureStore.reconcile`, "Show untested" switch (default off). *Test:* unit test reconcile (hidden key with stored true is removed; default-true features flagged); on-device: untested switch off removes the key from the remote store.
5. **Import.** Add `HyperCeilerImporter` (typed XML parser + filter + dry-run) and the scope computation. *Test:* JVM test with a fixture XML (types preserved, runtime keys skipped, unknown keys reported); on-device import on the rooted tablet, then verify the audit's 47 enabled booleans appear.
6. **Own palette (slice 0).** App-only resources, no hook: `app/src/main/res/values/colors_palette.xml` and `values-night/` override the kit's colour names with `@android:color/system_*` (see 2.7). *Test:* host test that every overridden name exists in the merged resource table; on-device light/dark screenshots with the ColorBlendr palette, then after a palette change.

## 4. Risks and open questions

1. **Closed dependencies** (`hyperceiler-expansion`, `fan.miuix:*`): licence and behaviour unauditable; GitHub Packages token required. *Settle:* decompile `expansion` from CI artifact or replace `SignUtils`/`TokenUtils` with local stubs (only 3 call sites); ask upstream for the miuix licence.
2. **Absent key vs default:** some hooks default to `true`. *Settle:* step-1 test scans `getBoolean(key, true)`.
3. **`SharedPrefsProvider` is exported with no permission** and the debug writer uses the shared `debug.hyperceiler.*` property. *Settle:* decide whether to require a signature permission; make property names unique if both apps stay installed.
4. **Status file coverage** for rules that call the EzHookTool DSL directly (they bypass `HookDiagnostics`). *Settle:* count `createHook` call sites; add the same wrapper to the DSL entry points or mark those rules `status: unknown`.
5. **Hot reload** (`autoHotReload=true`) must not break with the status patch. *Settle:* run `HotReloadManager` flow after step 3.
6. **Prefs path and device-protected storage** of HyperCeiler for import are inferred. *Settle:* `ls` it over root on the tablet.
7. **Upstream merges** in `DashboardFragment`, `SearchHelper`, `HomePageActivity`: 6 touched upstream files. *Settle:* keep each patch under ~10 lines and add a `HYPERTWEAKS:` marker comment to grep during merges.
8. **`system_server` boot loop** has no recovery. *Settle:* design a counter in a file under `/data/system/hypertweaks/` that disables `system_server` hooks after N unfinished boots.

## 5. Rejected alternatives
- **Rebuild screens from the registry in code:** duplicates widget metadata and loses fragment logic.
- **Borrow preferences by key into flat pages:** `android:dependency` and `initPrefs()` throw on missing keys; may return later for simple switches.
- **Delete rows from upstream XML:** NPEs and constant merge conflicts.
- **Extend `DiagnosticsRepository`:** launcher-only, Chinese, provenance-rule heavy.
- **Status via provider/logcat/properties:** see 2.4.
- **Fork the hook library:** breaks the "merge upstream, keys unchanged" rule.
