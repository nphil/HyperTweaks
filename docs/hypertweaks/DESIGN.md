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

### 2.1 Feature registry (an allowlist)
- **A key that is not in the registry is hidden** (treated as dropped). The registry is an allowlist, not a catalogue of upstream's ~1,000 features. `tools/hypertweaks/scan_hooks.py lookup KEY` is only a lookup aid (key -> hook classes, loader file, target package); its output is copied by hand into a feature entry once Nitin wants that feature.
- **Seed:** only what Nitin has switched on today (the 47 switches and their value keys; source `mods/HyperTweaks-audit.md`), placed in the approved sections (`mods/HyperTweaks-PLAN.md`, "Menus"). Status: `untested` for everything the audit calls works/likely/partial/unknown/no-op; `dropped` for features whose hook class does not exist on the device (USB mode chooser, camera eye tracking) and for the Guided-Access tile (default-on, needs the separate Guided Access switch Nitin does not use). `os.min = 4` for the three HyperOS-4-only entries. Nothing is `verified` yet; flipping a status is a one-line data change after a tablet test.
- **Where:** `app/src/main/assets/hypertweaks/features.json` (outside upstream paths); section titles are string resources (`app/src/main/res/values/strings_hypertweaks.xml`), referenced by name from the JSON.
- **Format:** sections (`id`, `title` = string resource name, `order`) and features: `id`, `section`, `target` (package), `keys[]` (without `prefs_key_`; the first is the primary key; dependants and companions are listed explicitly), `screen` (`fragment` = upstream hosting fragment FQN, or absent for the generic `DashboardFragment`, plus `xml` = upstream screen name), `hooks[]` (rule class FQNs), `status`, `os` (`{min,max}`, HyperOS major version), `note`, `title` (the name on the row that opens a feature's screen; required for screen features, absent for switch features), optional `kind` override and optional `surface: "app"`.
- **`surface: "app"`** marks a key whose row lives on an app-owned page that is not filtered (the Settings page `settings_icon` row). Such a feature is listed for status and docs but is never hidden or reconciled.
- **Switch rows' titles and summaries stay in the upstream preference XML** and are read by key at run time; nothing is duplicated. Only a screen feature needs a `title`, because no single upstream row names it.
- **Hook index:** `app/src/main/assets/hypertweaks/hook_keys.json` is generated by `scan_hooks.py generate` (every key the hook code reads, split into boolean/other, plus the boolean keys whose hook-side default is ON when absent). CI runs `scan_hooks.py check` so the file cannot go stale.

### 2.2 Rendering: "filter, don't rebuild"
- Keep every upstream fragment and XML. We only change **what is visible**.
- **Root page:** `settings_header.xml` is replaced by section headers (`FeatureSectionFragment` with the section id as a header `<extra>`; no `summary`, because `HeaderManager` treats it as a package name). Sections: Home, Status bar and Control Center and lock screen, Look, Display, Apps, System, Status.
- **Section page (`FeatureSectionFragment`, extends `SettingsPreferenceFragment`):** one row per visible feature.
  - **Simple switch:** a feature that is exactly one boolean key (a `SwitchPreference` with no `android:dependency` and no XML dependants, ignoring dependants that belong to `dropped` features) renders as our own `SwitchPreference` row on the section page. It is bound to the same key through the same `PrefsDataStore` as upstream rows; title, summary and default come from the upstream screen XML by key. Derived automatically (`FeatureKind`), overridable per feature with `kind`.
  - **Everything else** (options, seekbars, dropdowns, dependencies, fragment logic) opens the upstream screen through `SubSettingLauncher`, filtered.
  - A feature outside its `os` range stays listed but disabled, with the reason.
- **Filtering in a screen:** one call in `DashboardFragment.onCreatePreferencesAfter` (runs after `initPrefs`): walk the preference tree and `setVisible(false)` on every keyed preference that no visible feature owns (allowlist), on keyless leaves whose group has no visible content, and on groups left empty. Rows are hidden and never removed, because upstream fragments call `findPreference` without null checks. Rows of a feature outside its `os` range get `setEnabled(false)`.
- **Search:** `SearchHelper` indexes the registry's visible features' screens (section pages have no XML to walk); rows whose key is not visible are marked hidden; the index is rebuilt when "Show untested" flips.
- **Tablet:** two-pane wrapper is a later step.

### 2.3 Hidden means off
- Visibility: a feature is shown if `status == verified`, or `untested` with "Show untested" on; `dropped` and unlisted keys never; outside its `os` range it is shown disabled.
- **Invariant: stored config is a subset of what the user can see, and every hidden feature is off.** Hooks read the store, not the UI, so a hidden feature with a stored `true` still runs. `FeatureReconciler.reconcile()` runs in the app process at app start and when "Show untested" flips:
  - hidden boolean key stored `true` -> write explicit `false`;
  - hidden boolean key whose hook-side default is ON (`getBoolean(key, true)`, `ReturnConstant` keys; list in `hook_keys.json` `defaultOn`) and which is absent or `true` -> write explicit `false` (removing it would turn it on);
  - hidden non-boolean key (string/int) -> remove (hooks then use their defaults);
  - keys that are not in the registry but are read by hooks are treated as hidden too; infrastructure keys (`allow_hook`, `framework_*`, safe-mode, logging, `settings_*`, `debug*`, `development*`) are never touched.
  - **Displaced-value stash:** before writing, the previous value is saved in a private preferences file; when the feature becomes visible again and the key still holds the off value, the stash is restored. Toggling "Show untested" or changing OS therefore never loses Nitin's settings.
  - Import has the same rule: sub-keys that default to ON under a master switch (the core-patch trap) are written explicitly.
- Limits: keys built by string concatenation and raw `prefs.*` reads are invisible to the scanner.
- Blocking a rule class **inside the hook** (`BaseLoad.initHook`) is a later step.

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
| Notice/ToS fetch (`https://api-hyperceiler.sevtinge.com/app.json`, sends version, HyperOS, build, git hash in User-Agent; remote-controlled dialogs) | `app/.../utils/NoticeProcessor.java`; callers `ui/HomePageActivity.java:100`, `home/task/AppTaskManager.java:86-95` | Removed: no call is made (**no network request at all in the release build except links the user taps**) |
| Signed-build check `SignUtils.isSignCheckPass` (closed `hyperceiler-expansion`) | `home/banner/HomePageBannerManager.java:182`, `NoticeProcessor:230`, `DeviceInfoBuilder:136` | `hyperceiler-expansion` is **removed** (step 2). Its only uses are these call sites and `DeviceHelper.kt`; they are replaced by a local stub |
| GitHub contributors/avatars | `utils/GithubUserContentGetter.java`, `about/AboutContributorsFragment.java` | Remove the About row via `settings_header`/`prefs_about.xml`, no fetch |
| ToS/privacy text fetched from `raw.githubusercontent.com/ReChronoRain/website` | `library/provision/.../TermsTitleSpan.java`, `MarkdownView` | Pre-accept provisioning (own `SplashActivity`) so the page never shows |
| Device token / serial in device info | `DeviceHelper.kt:126`, `DeviceInfoBuilder.java:100` | **Not collected**: token and serial are removed from the device info |
| OS gate: app **kills itself after 30 s** on unlisted OS | `HomePageActivity` -> `DeviceHelper.System.isVersionListed` (`versionList`) | Replaced by our own `OsSupport` table (app side only). Outside the verified range the app stays open and shows that tweaks are unverified on this OS |
| `debug.hyperceiler.*` system properties read by the app | `SharedPrefsProvider`, debug writer | Renamed to `debug.hypertweaks.*` so both apps can coexist |
| Phone-only screens | registry `device` field / `@HookBase deviceType` | Hidden by status `dropped`, no file deleted |

- **Hook-side checks (keep):** `CheckModifyUtils` checks that Home/Camera/Security Center are Xiaomi-signed (not our own signature) and `ModuleMatcher.passSecurityCheck` then skips hooks for modified apps (not for `system_server`). `FuckDetection` hides our package from the Xiaomi Community app (uses `APP_MODULE_ID`, already renamed). No check ties hooks to our signing key.
- **Closed deps:** `fan.miuix:*` (the whole UI toolkit, `fan.*` packages) is kept. `hyperceiler-expansion` is removed (see above); if anything else had needed it we would have stopped, but its only uses are the sign check and the device token.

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

1. **Registry + filtering (implemented).** New pure-Java module `library/features` (`Feature`, `FeatureRegistry`, `FeatureVisibility`, `FeatureReconciler`, `HookKeyIndex`, `FeatureKind`, `OsRange`; JSON via Gson; `release 17` so D8 can read it) with host JUnit tests; Android glue in `library/core` package `com.sevtinge.hyperceiler.hypertweaks` and the `DashboardFragment.onCreatePreferencesAfter` call; `FeatureSectionFragment`, section headers, `SearchHelper` patch and the reconcile call in `app`. Rows are hidden, never removed, and keyless shortcuts to other screens (`RecommendPreference`, rows with a fragment or `XmlPreference`) are hidden because they would bypass the registry. Features whose upstream fragment adds logic of its own (tablet-only or OS-gated rows) are forced to `kind: screen` so that logic still runs. The tests (CI runs `./gradlew :library:features:test` and `scan_hooks.py check`): registry parses; every key exists in the upstream XML; XML dependency closure holds; every hook class exists in libhook sources; no `untested` key visible by default; `kind` derivation; reconcile rules including default-on keys and the stash; `hook_keys.json` matches the scanner.
2. **Network, checks and OS table (implemented).** No network call in release; `hyperceiler-expansion` removed with local stubs; no device token or serial; `OsSupport` table replaces the 30-second kill (app side only); `debug.hyperceiler.*` -> `debug.hypertweaks.*`; `CrashMonitor` unchanged. Tests: host test that the removed call sites and dependency are gone, `OsSupport` table, and property names.
3. **Hook status.** Add `HookStatus`, writer, `ModuleMatcher` skip-reason call, 2-line `HookDiagnostics` enable change; add `tools/hypertweaks/status.sh`. *Test:* JVM test for aggregation rules (attached / no-op / failed / off / stale); on-device: flip one switch with `content call ... hc_debug_put` (needs `debug.hyperceiler.prefs_write=1`), restart target, `status.sh` shows `attached`.
4. **Status UI + reconcile.** Add `StatusRepository`, row badges, Status page, `FeatureStore.reconcile`, "Show untested" switch (default off). *Test:* unit test reconcile (hidden key with stored true is removed; default-true features flagged); on-device: untested switch off removes the key from the remote store.
5. **Import.** Add `HyperCeilerImporter` (typed XML parser + filter + dry-run) and the scope computation. *Test:* JVM test with a fixture XML (types preserved, runtime keys skipped, unknown keys reported); on-device import on the rooted tablet, then verify the audit's 47 enabled booleans appear.
6. **Own palette (slice 0).** App-only resources, no hook: `app/src/main/res/values/colors_palette.xml` and `values-night/` override the kit's colour names with `@android:color/system_*` (see 2.7). *Test:* host test that every overridden name exists in the merged resource table; on-device light/dark screenshots with the ColorBlendr palette, then after a palette change.

## 4. Risks and open questions

1. **Closed dependencies** (`fan.miuix:*`): licence and behaviour unauditable; GitHub Packages token required. `hyperceiler-expansion` is gone. *Settle:* ask upstream for the miuix licence.
2. **Absent key vs default:** some hooks default to `true`. Handled by "hidden means off" (2.3) and `hook_keys.json` `defaultOn`; a host test pins the list.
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

## 6. Not in the first two steps
Anything that runs new code inside hooked processes (hook status, boot-loop guard, hook-side OS gate and rule blocking), the tablet two-pane layout, own-palette colours, and import. Steps 3 to 6 above stay as designed; step 4's `reconcile` already exists after step 1.
