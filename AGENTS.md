# AGENTS.md

HyperCraft is an LSPosed/Xposed module that adds features to HyperOS 3
(Android 15–16). The app itself is the configuration UI; the hooks run inside
scoped system processes. Package: `com.sevtinge.hypercraft`.

## Build and verify

- JDK **25** toolchain, Gradle wrapper **9.7.1**, AGP **9.5.1**, compileSdk 37,
  minSdk 35. `CONTRIBUTING.md` still says JDK 21 — trust
  `gradle/libs.versions.toml` and CI.
- `com.sevtinge.hypercraft` and `fan.miuix` artifacts come from GitHub
  Packages. Cached builds work without credentials; a clean/uncached build
  needs `GIT_ACTOR` + `GIT_TOKEN` or `signing.properties` with `gpr.user` /
  `gpr.key` (see `signing.properties.example`). Never commit that file.
- Debug APK: `./gradlew :app:assembleDebug` (add `--offline` when the cache is
  warm or the network is unavailable). Output:
  `app/build/outputs/apk/debug/HyperCraft-<version>-debug-<shortSHA>-r<N>-debug.apk`.
  The filename embeds the HEAD hash and commit count, so **rebuild after every
  commit** and do not look for a stable name.
- Focused unit tests:
  `./gradlew :library:libhook:testDebugUnitTest :library:common:testDebugUnitTest`.
  One test: `./gradlew :library:libhook:testDebugUnitTest --tests "com.sevtinge.hypercraft...ClassName"`.
- Native host tests: `./gradlew :app:hostNativeTests` (no device or Android SDK
  needed; runs `tests/run_host_native_tests.sh`).
- `CONTRIBUTING.md`, the PR template and CI name `detektCheck` and
  `ktlintCheck`, but this checkout has no such tasks (detekt's task is
  `detekt`, and no ktlint plugin is applied). Do not treat those documented
  commands as runnable.
- Device testing is manual: install with `adb install -r -d <apk>`, enable the
  module in LSPosed, then restart the scoped process. Instrumented tests are
  not part of routine verification.

## Module map

- `app/` — main UI (`ui/HomePageActivity`, home tabs, search, style gallery)
  and native hooks (`app/src/main/cpp/nativehook`).
- `library/libhook/` — Xposed rules. One `BaseLoad` subclass per target app in
  `libhook/app/<App>/`, rule implementations in `libhook/rules/<area>/`.
- `library/core/` — reusable dashboard/settings UI (`dashboard/`,
  `SubSettings`, preference XML in `library/core/src/main/res/xml/`).
- `library/common/` — `PrefsBridge`, logging, shared utilities.
- `library/processor/` — annotation processor that generates
  `libhook/base/DataBase.java` from `@HookBase`. Never hand-edit generated
  `DataBase` or build output.
- `library/provision`, `library/hidden-api` — support libraries.
  `library/hook` is commented out in `settings.gradle.kts`; do not "fix" that.

## Adding a feature

1. Add the preference XML (usually `library/core/src/main/res/xml/<target>.xml`)
   with an `android:key`. Keys are stored with the `prefs_key_` prefix;
   `PrefsBridge` adds it automatically, so pass the unprefixed key from hooks.
2. Add the constant to
   `app/src/main/java/com/sevtinge/hypercraft/settings/PreferencesKeys.kt`
   when UI code reads the key directly.
3. Implement a rule extending `BaseHook` with `init()`, gated by
   `PrefsBridge.getBoolean/getInt/...`. Initialization failures are recorded
   and block safe hot reload, so keep rule setup defensive.
4. Register the rule in the correct `BaseLoad` subclass via
   `initHook(rule, enabledCondition)`, e.g. `app/SystemUI/SystemUIB` (SDK 36+)
   vs `SystemUIV` (SDK ≤35), `app/SystemFramework/SystemFrameworkB/V`, or the
   launcher variants under `app/Home/os*`.
5. Target-specific class and method names belong behind `DexKit`/
   `ReflectionUtils` lookups rather than hard-coded when they vary by ROM.

`@HookBase(targetPackage = ..., minSdk/maxSdk/minOSVersion/maxOSVersion)`
selects which process loads a `BaseLoad`; keep SDK/OS variants split rather
than adding runtime `Build.VERSION` checks.

## UI gotchas

- Internal settings pages must open through `SubSettings` (see
  `HomePageActivity.onPreferenceStartFragment` and `SettingsActivity`).
  Replacing a preference screen inline inside a tab loses the back arrow and
  overflow menu.
- `HomePageActivity` is not exported; launch the app through the launcher
  activity/icon rather than `am start`.
- Preference screens are shared between tab and `SubSettings` hosts; keep
  action-bar/menu setup in the fragment (`onCreateOptionsMenu`,
  `onViewInflated`) so both work.

## Resources, docs, commits

- Base strings: `app/src/main/res/values/strings.xml`. Locale files can be
  synced with `scripts/sync_strings.py`, but it rewrites whole XML files with
  ElementTree (dropping comments/formatting); use it for bulk sync only and
  review the diff.
- Design specs and implementation plans live in `docs/superpowers/specs/` and
  `docs/superpowers/plans/`; check them before large style-system work. Hook
  diagnostics semantics are documented in `docs/hook-diagnostics.md`.
- Follow Conventional Commits (`fix(ui): ...`, `feat(clock): ...`). Build
  outputs, `local.properties`, `signing.properties` and runtime logs are not
  committed.
- Do not trust prose over config: `CONTRIBUTING.md` and CI contain stale
  commands; verify a task exists with `./gradlew :app:tasks --all` before
  relying on it.
