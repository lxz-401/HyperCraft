# Clock Studio (M2) — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Add Good Lock-style status-bar clock typography — font family, weight, letter spacing and AM/PM — on top of the existing `StatusBarClockNew` hook, with a settings screen reachable from the clock indicator settings and from the template gallery.

**Architecture:** A pure `ClockFormat` helper owns the AM/PM pattern transform and is unit-tested on the JVM. `ClockTypography` owns the `Typeface` cache and Android-only lookups. `StatusBarClockNew` reads the studio keys and folds them into its existing `StyleSnapshot`, so repeated `updateTime` calls stay idempotent. `SystemUIB`/`SystemUIV` install the clock hook when either the legacy clock switch or the studio switch is on. A new preference screen writes the keys; letter spacing uses a small `FloatDropDownPreference` so the preference stays a `Float` in storage (templates write the same type through `PrefsStyleValueStore`).

**Tech Stack:** Kotlin (AGP built-in Kotlin), JUnit 4, AndroidX/MiuiX preference XML, `PrefsBridge`.

**Spec:** `docs/superpowers/specs/2026-11-26-goodlock-style-template-engine-design.md` §6.2, §10.1

## Global Constraints

- HyperOS only, `minSdk 35`. No other-ROM paths.
- Preferences are read through `PrefsBridge`; XML keys use `prefs_key_<name>`.
- The hook process must never write preferences.
- Every view mutation is wrapped in `runCatching`; missing classes/fields are a no-op, never a crash.
- Clock views are resolved by resource entry name (`clock`, `big_time`, `date_time`, `pad_clock`); do not add a second `updateTime` hook.
- `system_ui_statusbar_clock_position` stays catalogued but is **not exposed**: the position spike is deferred until the status-bar container is confirmed reorderable on a test device.
- Do not run `detekt` (pre-existing `jvm-target 25` failure). Verify with `:library:libhook:testDebugUnitTest` and `:app:assembleDebug --offline`.

## Files

| File | Change |
|---|---|
| `library/libhook/.../statusbar/clock/ClockFormat.kt` | New: pure AM/PM pattern transform |
| `library/libhook/.../statusbar/clock/ClockTypography.kt` | New: cached `Typeface` lookup |
| `library/libhook/.../statusbar/clock/StatusBarClockNew.kt` | Apply font/weight/spacing in `setMiuiClockStyle`, AM/PM in `setMiuiClockFormat` |
| `library/libhook/.../app/SystemUI/SystemUIB.java`, `SystemUIV.java` | Install hook when studio is on |
| `library/common/.../PrefsBridge.java` | Make `getFloat` tolerant of string/number storage |
| `library/core/src/main/res/xml/system_ui_clock_studio.xml` | New preference screen |
| `library/core/.../hooker/systemui/statusbar/ClockStudioSettings.java` | New fragment |
| `library/core/.../prefs/NumericDropDownPreference.java` | New: dropdown that tolerates numeric storage (templates write numbers) |
| `library/core/src/main/res/xml/system_ui_status_bar_new_clock_indicator.xml` | Entry point |
| `library/core/src/main/res/values/arrays.xml`, `strings_app.xml` | Font/weight/spacing arrays and strings |
| `library/libhook/src/test/.../clock/ClockFormatTest.kt` | Unit tests |

## Tasks

- [ ] 1. `ClockFormat`: `withAmPm(pattern, show)` — per line, converts `HH`/`H` to `hh`/`h` and appends ` a` when showing; removes a trailing `a` and converts back when hiding. Leaves date-only lines untouched. Tests cover both directions, already-having-`a`, multi-line and date-only formats.
- [ ] 2. `ClockTypography`: `typeface(family, weight)` with a `ConcurrentHashMap` cache; `system` maps to `Typeface.DEFAULT`, unknown families fall back to default.
- [ ] 3. `StatusBarClockNew`: read the four studio keys; extend `StyleSnapshot` with `typefaceKey`/`letterSpacing`; apply the studio typeface after the legacy bold rule (studio wins) and set `letterSpacing`; apply `ClockFormat.withAmPm` when building each format line.
- [ ] 4. `SystemUIB`/`SystemUIV`: `initHook(StatusBarClockNew.INSTANCE, clockAllStatus || clockStudio)`.
- [ ] 5. `PrefsBridge.getFloat`: accept cached `Number`/`String`, and fall back to `getString` parsing on `ClassCastException`.
- [ ] 6. Settings UI: preference screen, fragment, `FloatDropDownPreference`, arrays and strings; add the entry to the clock indicator screen.
- [ ] 7. Verify: `./gradlew :library:libhook:testDebugUnitTest --offline` and `./gradlew :app:assembleDebug --offline`.
- [ ] 8. Commit and deliver the APK to Telegram Saved Messages; ask the user to restart SystemUI and test.
