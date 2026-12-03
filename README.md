# HyperTweaks

HyperTweaks is an LSPosed / Vector module for Xiaomi HyperOS, trimmed down to a short allowlist of system tweaks that have been checked on one device. It is a fork of [HyperCeiler](https://github.com/ReChronoRain/HyperCeiler); almost all of the hook code is the HyperCeiler authors' work.

- **Target device:** Xiaomi Pad 8 Pro (`25091RP04G`), HyperOS 3.0, Android 16.
- **App name / ID:** HyperTweaks, `net.nateshome.hypertweaks`.
- **Personal project.** It is built for one tablet. You may fork it or try it on your own device, at your own risk. There is no support and no promise it works on any other device or OS version.

## How it differs from HyperCeiler

- **Allowlist.** HyperCeiler exposes about a thousand switches. HyperTweaks shows only the features listed in its feature registry (`app/src/main/assets/hypertweaks/features.json`). Everything else is hidden.
- **Hidden means off.** Hidden features are written off in the stored settings, so a switch you cannot see cannot keep running.
- **Verified vs untested.** Each feature has a status. Only `verified` features show by default; `untested` ones sit behind a "Show untested" switch that is off; `dropped` ones never show.
- **No network.** The upstream notice, update and contributor fetches are removed and the app does not request the `INTERNET` permission.
- **Installs next to HyperCeiler.** Package name, provider, permissions, prefs and system properties are renamed. Kotlin/Java package names are unchanged (`com.sevtinge.hyperceiler.*`) so upstream fixes keep merging.

## Safety

- **Boot-loop guard.** If the tablet fails to finish booting twice in a row, HyperTweaks switches its system-level tweaks off by itself. The app shows that the guard tripped and lets you re-arm it.
- **OS gate.** Outside the verified range (so far Android 16 / HyperOS 3.0) the app opens normally but says the tweaks are unverified, and the tweaks stay off until that OS has been checked.
- **Safe mode.** Upstream's safe mode is kept: repeated crashes of SystemUI, Home, Settings or Security Center skip that app's hooks.
- **Hook status.** Each feature reports per app whether its hooks attached, did nothing (`no-op`), failed, are off or are waiting. The Status page lists failures first.
- **No hook for modified apps.** Hooks are skipped for Home, Camera and Security Center if they are not Xiaomi-signed.

Design details: [docs/hypertweaks/DESIGN.md](docs/hypertweaks/DESIGN.md).

## Features

Verified on the Pad 8 Pro (HyperOS 3.0.304.0):

| Feature | Where |
|---|---|
| HyperTweaks entry in Settings (`settings_entry`) | Settings |
| AI image engine: super resolution (`display_ai_picture_sr`) | Display |
| AI image engine: MEMC (`display_ai_picture_memc`) | Display |
| AI image engine: AI image enhancement (`display_ai_picture_ai`) | Display |
| Camera lab options, extra "Experimental features" tab (`camera_lab_options`) | Camera |
| Network acceleration (`system_linkturbo`) | Wi-Fi |

Everything else is hidden.
- **Hidden means off.** Hidden features are written off in the stored settings, so a switch you cannot see cannot keep running.
- **Verified vs untested.** Each feature has a status. Only `verified` features show by default; `untested` ones sit behind a "Show untested" switch that is off; `dropped` ones never show.
- **No network.** The upstream notice, update and contributor fetches are removed and the app does not request the `INTERNET` permission.
- **Installs next to HyperCeiler.** Package name, provider, permissions, prefs and system properties are renamed. Kotlin/Java package names are unchanged (`com.sevtinge.hyperceiler.*`) so upstream fixes keep merging.

## Safety

- **Boot-loop guard.** If the tablet fails to finish booting twice in a row, HyperTweaks switches its system-level tweaks off by itself. The app shows that the guard tripped and lets you re-arm it.
- **OS gate.** Outside the verified range (so far Android 16 / HyperOS 3.0) the app opens normally but says the tweaks are unverified, and the tweaks stay off until that OS has been checked.
- **Safe mode.** Upstream's safe mode is kept: repeated crashes of SystemUI, Home, Settings or Security Center skip that app's hooks.
- **Hook status.** Each feature reports per app whether its hooks attached, did nothing (`no-op`), failed, are off or are waiting. The Status page lists failures first.
- **No hook for modified apps.** Hooks are skipped for Home, Camera and Security Center if they are not Xiaomi-signed.

Design details: [docs/hypertweaks/DESIGN.md](docs/hypertweaks/DESIGN.md).

## Features

Verified on the Pad 8 Pro (HyperOS 3.0.304.0):

| Feature | Where |
|---|---|
| HyperTweaks entry in Settings | Settings |
| AI image engine: super resolution, MEMC, AI image enhancement | Display |
| Camera lab options (extra "Experimental features" tab) | Camera |
| Network acceleration (LinkTurbo) | Wi-Fi |

Everything else in the registry (recents memory info, status bar battery detail and network speed, Control Center, refresh-rate options, Sound Recorder, Remote Controller, system and permission shortcuts, Theme Manager options and so on) is **untested**: the hook attaches or is a no-op, but the visible effect has not been confirmed. A few entries are `dropped` because the target screen or class does not exist on this tablet (USB mode chooser, camera eye tracking, Guided Access tile). Three entries only apply on HyperOS 4.

## Install

You need a rooted device with LSPosed or Vector.

1. Get the APK from a [GitHub Actions](https://github.com/nphil/HyperTweaks/actions/workflows/hypertweaks_build.yml) run (artifact `HyperTweaks-release`). It is unsigned; zipalign and sign it with your own key, and always use the same key so updates install over each other.
2. Install the APK.
3. In LSPosed / Vector, enable HyperTweaks and tick only the apps you want hooked (the system framework plus the apps the verified features need).
4. Do not enable HyperCeiler and HyperTweaks for the same app: the same hooks would apply twice. Disable HyperCeiler for those apps first.
5. Restart the hooked apps or reboot.

## Rollback

- Disable HyperTweaks in LSPosed / Vector and reboot. Re-enable HyperCeiler if you used it before.
- If the device will not boot: the boot-loop guard should turn the system-level tweaks off after two failed boots. If it does not, boot into Magisk safe mode (modules disabled) or recovery, then disable the module.
- Keep a backup before any HyperOS update. After a major update the OS gate keeps tweaks off until they are re-verified.

## Build

Builds run on GitHub Actions (`.github/workflows/hypertweaks_build.yml`, branch `hypertweaks`, JDK 25): hook-key list check, feature registry tests, then `./gradlew :app:assembleRelease`. A local build will not work: upstream's dependencies (`fan.miuix:*`) are on GitHub Packages and only the workflow's token can read them.

## Credit

HyperTweaks exists because of [HyperCeiler](https://github.com/ReChronoRain/HyperCeiler) by ReChronoRain and its contributors (see the [contributors list](https://github.com/ReChronoRain/HyperCeiler/graphs/contributors)). Please report upstream problems there and support them, not here. The launcher gesture work uses code from HyperLauncher with its author's permission.

## License

GNU AGPL-3.0, as upstream. See [LICENSE](LICENSE), [MIT_License.md](MIT_License.md) and [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md). Source for this fork is in this repository.
