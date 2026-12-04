# Third-party notices

## Google Sans Flex (HyperTweaks' own screens)

`app/src/main/assets/fonts/GoogleSansFlex.ttf`, from <https://github.com/googlefonts/googlesans-flex> (release v5.000, Android build).

- Copyright 2022 The Google Sans Flex Project Authors
- License: SIL Open Font License 1.1, text in `app/src/main/assets/fonts/GoogleSansFlex-OFL.txt`
- Changes: none (the file is used unmodified).

## Material Symbols (the icons of the Settings list, Google look item 7)

`library/libhook/src/main/java/com/sevtinge/hyperceiler/libhook/look/LookGlyphs.kt` and `LookGlyphsPages.kt` (same directory) hold glyph outlines from <https://github.com/google/material-design-icons> (Material Symbols, Rounded, filled).

- Copyright Google LLC
- License: Apache License 2.0, <https://www.apache.org/licenses/LICENSE-2.0>
- Changes: none to the outlines (drawn on a circle at run time). The Google "G" glyph in that file is our own drawing.

## MiuiBackGestureHook status-bar follow

The status-bar-follow implementation under:

- `library/libhook/src/main/java/com/sevtinge/hyperceiler/libhook/rules/systemui/barfollow/`
- `library/libhook/src/main/java/com/sevtinge/hyperceiler/libhook/rules/systemui/statusbarfollow/RecentsOpenSession.java`
- `library/libhook/src/main/java/com/sevtinge/hyperceiler/libhook/rules/systemframework/statusbarfollow/`

is derived from the MiuiBackGestureHook project and modified for HyperCeiler.

- Source project: <https://github.com/wxxsfxyzm/MiuiBackGestureHook>
- Reference commit: `004bc059e5821775917b771d89aa1d8c18a1e669`
- Baseline feature commit: `b6e582fc32f83bda3d153b12e3ded2d411acf7f3`
- Later fixes included in the reference logic: `6870c01`, `c256ec2`, `acd2048`, `004bc05`
- Copyright: Copyright (C) 2026 MiuiBackGestureHook contributors
- License: Apache License 2.0
- License text: <https://www.apache.org/licenses/LICENSE-2.0>
- Changes: package/import adaptation, HyperCeiler hook/log/preference/gate integration, default-off behavior, and compile-only hidden API accommodation.

The copied files retain the source/license header. No reference-project logging or diagnostic tools are copied.
