# Good Lock-Style Template Engine and Style Studios — Design

- **Status:** Draft for review
- **Date:** 2026-11-26
- **Scope:** HyperOS 3/4 only (Android 15+), LSPosed module, root accepted
- **Related:** `docs/style-features-roadmap.md`, `library/libhook/.../rules/systemui/style/`

## 1. Context and Goal

HyperCraft already ships a working One UI volume panel, status-bar clock/battery
customization, and a hardcoded `StylePreset` model with JSON export/import. The
next step is a Good Lock-style customization experience for HyperOS:

1. A data-driven **template (preset) engine**: built-in and user templates as
   validated JSON, applied atomically, shareable and versioned.
2. A **Template Gallery** in the Style tab with previews and one-tap apply.
3. Three new **Style Studios** that plug into the same template system:
   - Clock Studio (status-bar clock typography and position)
   - QS Tile Studio (Quick Settings tile shape, size, label, active color)
   - Notification Card Studio (corner radius, background, divider, blur)

Success means a user can browse templates, apply one, fine-tune it in a studio,
save the result back as a personal template, and share it — without breaking the
existing volume/clock/battery behavior.

## 2. Non-Goals (YAGNI)

- Cross-ROM or cross-platform support (AOSP, Samsung, iOS, desktop).
- A Compose rewrite of the settings UI.
- Screenshot-based or live SystemUI preview.
- Icon packs, AOD customization, animation engine, per-app overrides.
- Custom TTF font import (v1 uses system font families only).
- Replacing the existing preference screens; they remain for fine-tuning.

## 3. Constraints

- HyperOS 3/4 (`Android 15+`, `minSdk 35`); internals are OEM-specific and vary
  between OS versions.
- LSPosed/libxposed API 101+; scopes `com.android.systemui`,
  `miui.systemui.plugin`, and `system` where needed.
- Preference keys are stored through `PrefsBridge`; XML keys must be written as
  `prefs_key_<name>`, while Kotlin/Java calls may omit the prefix.
- The app side writes preferences; hooked processes must treat them as read-only.
- Existing `StylePreset` and the current export format must keep working.
- Build: Gradle 9.7.1, AGP 9.5.1, JDK 25, `arm64-v8a`, no new runtime
  dependencies if possible (Gson is already an `api` dependency of `libhook`).

## 4. Architecture Overview

```
┌──────────────────────────── app process ────────────────────────────┐
│ TemplateGalleryFragment / TemplateCardAdapter / TemplatePreviewView │
│ TemplateRepository (assets + filesDir)  TemplateDetailDialog         │
│ Feature screens: ClockStudioSettings, QsTileStyleSettings,           │
│                  NotificationCardStyleSettings                       │
└───────────────▲───────────────────────────────┬─────────────────────┘
                │ PrefsBridge                    │ PrefsBridge
┌───────────────┴───────────────────────────────▼─────────────────────┐
│ library/libhook                                                     │
│ style/StyleKeys.kt        style/StyleKeyCatalog.kt                  │
│ style/StyleTemplate.kt    style/TemplateSerializer.kt               │
│ style/TemplateValidator.kt style/TemplateApplier.kt                 │
│ rules/systemui/statusbar/clock/ClockStudio.kt                       │
│ rules/systemui/controlcenter/QsTileStyle.kt                         │
│ rules/systemui/controlcenter/NotificationCardStyle.kt               │
└─────────────────────────────────────────────────────────────────────┘
```

The template model, catalog, validator, serializer and applier are plain Kotlin
with no Android types except `PrefsBridge` behind the `StyleValueStore`
interface. This keeps them unit-testable on the JVM. The repository and UI live
in `library/core` / `app` because they need `Context`, assets and views.

## 5. Template Data Model

### 5.1 JSON schema (v1)

```json
{
  "schema": 1,
  "id": "builtin.oneui_soft",
  "name": "One UI Soft",
  "author": "HyperCraft",
  "templateVersion": "1.0.0",
  "minHyperOS": 3.0,
  "tags": ["oneui", "soft"],
  "palette": {
    "accent": "#3478F6",
    "surface": "#1B1B1F"
  },
  "values": {
    "system_ui_volume_oneui_style": true,
    "system_ui_volume_style_preset": "oneui",
    "system_ui_statusbar_clock_studio_enable": true,
    "system_ui_statusbar_clock_font": "sans-serif-medium",
    "system_ui_qs_tile_style_enable": true,
    "system_ui_qs_tile_shape": "squircle",
    "system_ui_notification_card_style_enable": true,
    "system_ui_notification_card_radius": 24
  }
}
```

Rules:

- `schema` is required and must be `1`. Unknown major schemas are rejected with
  a clear error; the reader still accepts the legacy `{ "version": 1,
  "source": "HyperCraft", "values": { ... } }` export format.
- Format detection: a file with `schema` is a v1 template and `schema` must be
  `1`. A file without `schema` is treated as a legacy export only when it also
  has `version: 1` and a `values` object; any other file is rejected with
  "missing schema".
- `id` is unique. Built-in ids start with `builtin.`; user ids start with
  `user.`. An imported template is re-identified as `user.<timestamp>` to avoid
  collisions.
- `name` is a literal display string, not a resource key, because user templates
  are free-form. Built-ins carry English names and may also set
  `nameKey` (optional) so the gallery can localize them.
- `templateVersion` is the template author's semantic version. It is unrelated
  to the file format version, which is always `schema`, and to the legacy
  export marker `version: 1` described in Section 8.
- `minHyperOS` is optional; when the device runs an older HyperOS, the template
  is shown but marked "unsupported" and cannot be applied.
- `palette` is preview-only metadata. Keys are free-form (`accent`, `surface`,
  `text`); values are `#RRGGBB` or `#AARRGGBB` (6-digit values are treated as
  opaque). Palette values never change preferences.
- `values` is the only field that mutates the system. Every key must exist in
  `StyleKeyCatalog`; unknown keys are rejected.

### 5.2 Kotlin model

```kotlin
data class StyleTemplate(
    val schema: Int,
    val id: String,
    val name: String,
    val nameKey: String?,
    val author: String,
    val templateVersion: String,
    val minHyperOS: Float?,
    val tags: List<String>,
    val palette: Map<String, Int>,
    val values: Map<String, Any>,
    val source: Source, // BUILT_IN or USER
)

enum class StyleValueType { BOOLEAN, INT, FLOAT, STRING, STRING_SET }

enum class StyleCategory { STATUS_BAR, QUICK_SETTINGS, VOLUME, NOTIFICATIONS, SYSTEM }

data class StyleKeySpec(
    val key: String,
    val type: StyleValueType,
    val category: StyleCategory,
    val defaultValue: Any,
    val min: Number? = null,
    val max: Number? = null,
    val allowed: Set<String>? = null,
    val minHyperOS: Float? = null,
    val requiresRestart: Boolean = true,
)
```

Serialization uses the Gson **tree API** (`JsonParser` / `JsonObject`), not
reflection. This avoids R8/lsparanoid keep rules and keeps the parser testable
on a plain JVM.

## 6. Style Key Catalog

`StyleKeyCatalog` is the single source of truth for template validation, export
allow-lists, UI defaults and conflict checks. Hooks keep reading keys through
`PrefsBridge`; new hooks use the constants from `StyleKeys.kt` to avoid string
drift.

### 6.1 Existing keys included in v1

| Key | Type | Category | Default |
|---|---|---|---|
| `system_ui_statusbar_clock_all_status_enable` | bool | status bar | `false` |
| `system_ui_statusbar_clock_style` | int | status bar | `0` |
| `system_ui_statusbar_clock_color_mode` | int | status bar | `0` |
| `system_ui_statusbar_clock_editor_s` | string | status bar | `"HH:mm"` |
| `system_ui_statusbar_clock_editor_b` | string | status bar | `"HH:mm"` |
| `system_ui_statusbar_battery_percent_enable` | bool | status bar | `false` |
| `system_ui_statusbar_battery_percent_at_right` | bool | status bar | `false` |
| `system_ui_statusbar_battery_percent_show_sign` | bool | status bar | `true` |
| `system_ui_statusbar_battery_detail_enable` | bool | status bar | `false` |
| `system_ui_volume_oneui_style` | bool | volume | `false` |
| `system_ui_volume_style_preset` | string | volume | `"oneui"` |
| `system_ui_volume_use_custom_geometry` | bool | volume | `false` |
| `system_ui_volume_oneui_radius` | int (8..50 dp) | volume | `28` |
| `system_ui_volume_slider_width` | int (36..85 dp) | volume | `52` |
| `system_ui_volume_oneui_custom_color` | bool | volume | `false` |
| `system_ui_volume_oneui_color` | int (ARGB) | volume | `-13338378` |
| `system_ui_volume_custom_bg` | bool | volume | `false` |
| `system_ui_volume_bg_color` | int (ARGB) | volume | `855638016` |
| `system_ui_volume_haptic` | bool | volume | `false` |
| `system_control_center_old_enable` | bool | quick settings | `false` |

`system_ui_volume_style_preset` accepts `oneui`, `ios`, `pixel`, `hyperos`,
`custom` (the `VolumeStylePreset` enum in `OneUiVolumeStyle.kt`). The 12 keys in
the legacy `StylePreset.EXPORT_KEYS` list remain a required subset of this
catalog so old export files keep round-tripping; new exports may include the
additional volume geometry/color keys.

### 6.2 New Clock Studio keys

| Key | Type | Range / allowed | Default |
|---|---|---|---|
| `system_ui_statusbar_clock_studio_enable` | bool | — | `false` |
| `system_ui_statusbar_clock_font` | string | `system`, `sans-serif-light`, `sans-serif-medium`, `serif`, `monospace` | `system` |
| `system_ui_statusbar_clock_weight` | int | 300..700, step 100 | `500` |
| `system_ui_statusbar_clock_letter_spacing` | float | -0.05..0.20 | `0.0` |
| `system_ui_statusbar_clock_show_am_pm` | bool | — | `false` |
| `system_ui_statusbar_clock_position` | string | `left`, `center`, `right` | `left` |

`system_ui_statusbar_clock_position` is marked **experimental** in v1: it is
shown only when the device probe confirms the status-bar container can be
reordered. If not, the key is hidden and templates that set it emit a warning
instead of failing.

### 6.3 New QS Tile Studio keys

| Key | Type | Range / allowed | Default |
|---|---|---|---|
| `system_ui_qs_tile_style_enable` | bool | — | `false` |
| `system_ui_qs_tile_shape` | string | `system`, `circle`, `squircle`, `rounded`, `square` | `system` |
| `system_ui_qs_tile_size` | int | 80..120 (percent) | `100` |
| `system_ui_qs_tile_label` | bool | — | `true` |
| `system_ui_qs_tile_active_color` | int | ARGB, `0` = system | `0` |

### 6.4 New Notification Card Studio keys

| Key | Type | Range / allowed | Default |
|---|---|---|---|
| `system_ui_notification_card_style_enable` | bool | — | `false` |
| `system_ui_notification_card_radius` | int | 0..40 dp, `0` = system | `0` |
| `system_ui_notification_card_bg_color` | int | ARGB, `0` = system | `0` |
| `system_ui_notification_card_bg_alpha` | int | 0..255 | `255` |
| `system_ui_notification_card_divider` | bool | — | `true` |
| `system_ui_notification_card_blur` | bool | — | `false` |

`system_ui_notification_card_blur` is **experimental**: hidden on HyperOS
builds where the notification background has no blur primitive.

## 7. Engine Pipeline

1. **Load** — `TemplateRepository` reads built-in assets and user files, then
   `TemplateSerializer` parses them into `StyleTemplate`.
2. **Validate** — `TemplateValidator` checks schema, id, key existence, value
   types, ranges, OS support and conflicts. It returns:

   ```kotlin
   data class TemplateValidation(
       val template: StyleTemplate,
       val normalizedValues: Map<String, Any>,
       val errors: List<TemplateIssue>,
       val warnings: List<TemplateIssue>,
   ) {
       val isApplicable: Boolean get() = errors.isEmpty()
   }

   data class TemplateIssue(
       val key: String?,
       val message: String,
       val severity: Severity,
   )

   enum class Severity { ERROR, WARNING }
   ```

   `TemplateIssue.key` is `null` for file-level problems (missing `schema`,
   malformed JSON). `Severity.ERROR` blocks apply; `WARNING` is reported and the
   affected key is handled by the conflict rules below.

3. **Diff** — compare normalized values with current `StyleValueStore` values
   and build an `ApplyPlan` (changed keys only):

   ```kotlin
   data class ApplyPlan(
       val changes: Map<String, Any>,
       val unchanged: Set<String>,
   )
   ```
4. **Apply** — `TemplateApplier` snapshots the affected keys, writes each value
   through `StyleValueStore`, and restores the snapshot if any write throws.
   Partial application is not allowed.
5. **Report** — the UI shows "N settings applied", warnings, and a "Restart
   SystemUI" action. The last applied template id is stored in
   `style_template_active_id` for the gallery's "Active" badge.

### 7.1 Conflict rules (v1)

| Rule | Severity | Behaviour |
|---|---|---|
| `system_ui_statusbar_clock_show_am_pm` is true but `system_ui_statusbar_clock_editor_s`/`_b` contains `H` (24-hour) | warning | Skip the AM/PM key |
| `system_ui_volume_use_custom_geometry` is true and `system_ui_volume_style_preset` is not `custom` | warning | Keep both; custom geometry wins |
| `system_ui_notification_card_bg_color` is `0` but `system_ui_notification_card_bg_alpha` is not `255` | warning | Skip alpha |
| Numeric value outside its range | warning | Clamp to the nearest bound |
| `minHyperOS` is newer than the device | error | Template is not applicable |

## 8. Storage

- **Built-ins:** `library/core/src/main/assets/style_templates/*.json`
  (read-only, shipped in the APK). Initial set: `material.json`,
  `oneui_soft.json`, `minimal.json`, `pixel.json`, `ios.json`, with ids
  `builtin.material`, `builtin.oneui_soft`, `builtin.minimal`,
  `builtin.pixel`, `builtin.ios`. `oneui_soft` also sets
  `system_ui_volume_style_preset` to `oneui`; the `pixel` and `ios` templates
  set the matching volume preset while leaving status-bar values neutral.
- **User templates:** `<filesDir>/style_templates/<id>.json`. Written atomically
  via a temp file + rename.
- **Import:** SAF `ACTION_OPEN_DOCUMENT` (`application/json`, `*/*` fallback) →
  parse → validate → save as a user template. Import never auto-applies.
- **Export:** SAF `ACTION_CREATE_DOCUMENT` → serialize the selected template, or
  the current style snapshot when "Export current" is chosen. The file always
  carries `schema: 1` and `templateVersion`. For backward compatibility it also
  writes the legacy `version: 1`, `source: "HyperCraft"` and the `values` map, so
  older builds can still read `values` and newer builds can distinguish the
  format.
- **Active marker:** `style_template_active_id` (string) is written on apply and
  cleared when the user saves a modified template or deletes the active one.

## 9. UI Design

### 9.1 Template Gallery

`StylesPageFragment` keeps hosting `StylePresetSettings`. The hub gets a
**My templates** entry, which opens `TemplateGalleryFragment` in the app module
and acts as the one place to save, import, export and delete templates.
`Status bar` and `Volume` each gain a **Templates** entry that opens the same
fragment scoped to that section by a `style_category` `<extra>` on the
preference. The hub XML references it by fully qualified class name at runtime;
`library/core` never links against app classes, so the dependency direction stays
`app → library/core`.

- Unscoped: header category chips (`All`, `Status bar`, `Quick settings`,
  `Volume`, `Notifications`).
- Scoped: no chips, no import/save toolbar and no card overflow; only templates
  that carry values for that section are listed, and applying one validates and
  writes only that section's catalogued keys.
- Grid/list of cards. Each card shows: name, author, tags, and a
  `TemplatePreviewView` with three mini previews (status bar clock, three QS
  tiles, a volume capsule) drawn from `palette`.
- Card actions: **Apply**, overflow menu with **Export** and **Delete** (user
  templates only).
- Toolbar actions (unscoped): **Save current as template**, **Import**.
- Empty state explains how to import or save a template.
- Applying a template opens a confirmation sheet listing the number of changed
  settings and warnings, then applies and offers **Restart SystemUI**.
- **Active** is a value match against the current preferences for the visible
  scope, not a stored template id, so a manual tweak in another section does not
  clear the badge.

### 9.2 Studio screens

Each studio is a `DashboardFragment` with an XML preference screen, reachable
from the Template Gallery and from the existing SystemUI settings:

- `ClockStudioSettings` → `system_ui_clock_studio.xml`
- `QsTileStyleSettings` → `system_ui_qs_tile_style.xml`
- `NotificationCardStyleSettings` → `system_ui_notification_card_style.xml`

Common layout: master switch, then feature controls; master off greys out the
rest. Every screen has `app:quick_restart="com.android.systemui"`.

## 10. New Style Studios

### 10.1 Clock Studio

**Goal:** Good Lock-style clock typography and position without replacing the
existing clock hook.

**Implementation:**
- `StatusBarClockNew.kt` already resolves each `MiuiClock` `TextView` by resource
  entry name (`clock`, `big_time`, `date_time`, `pad_clock`) and caches a style
  snapshot. Add a `ClockTypography` helper called from the existing
  `setMiuiClockStyle` path:
  - `Typeface.create(fontFamily, weight, italic = false)` cached per family;
    the `system` choice maps to `Typeface.DEFAULT`.
  - `TextView.letterSpacing = value` (API 21+).
  - `TextView.typeface` and `TextView.setTextSize` updates guarded by the same
    snapshot comparison so repeated `updateTime` calls do not thrash.
  - AM/PM: when enabled and the format uses 12-hour `h`/`K`, append `a` to the
    format string at render time; when disabled, strip a trailing `a`.
- Position (`ClockPosition.kt`): after the status bar inflates, find the clock's
  parent (`mStatusBarContents` / `MiuiPhoneStatusBarView`) and adjust its
  `LinearLayout.LayoutParams.weight` or gravity to move the clock left/center/
  right. This is a **device spike**: if the container is not a simple layout,
  the preference is hidden and the hook no-ops.
- Hook registration: `SystemUIB` instantiates `ClockStudio` when the master
  switch is on; `ClockStudio` delegates to the existing `StatusBarClockNew`
  snapshot logic rather than adding a second `updateTime` hook.

**Acceptance:** font/weight/spacing/AM-PM apply after a SystemUI restart on both
HyperOS 3 and 4; position works on at least one test device and is hidden on
builds where it does not.

### 10.2 QS Tile Studio

**Goal:** change tile shape, size, label visibility and active tint.

**Implementation:**
- New `QsTileStyle.kt` (`BaseHook`). Discover the tile view class at runtime:
  start with `com.android.systemui.qs.MiuiTileLayout`, then inspect its children
  and, if needed, use DexKit to find the tile view class (likely
  `MiuiQSTileViewImpl` / `QSTileViewImpl`).
- Hook `MiuiTileLayout.updateResources` (already used by `QSGrid`) and
  `onLayout`/`onViewAdded` to iterate child tile views.
- For each tile view:
  - **Shape:** replace the background with a `GradientDrawable` matching the
    original color, with corner radius derived from the shape (`circle` = 50%,
    `squircle` = 35%, `rounded` = 20%, `square` = 8%). Cache the original
    background and restore it when the feature is disabled or hot-reloaded
    (same `OriginalStyle` pattern as `OneUiVolumeStyle`).
  - **Size:** scale the tile view with `scaleX`/`scaleY` or adjust the layout
    params; `100` means untouched.
  - **Label:** find the label `TextView` by id (`android:id/title`, fallback
    `label`) and set visibility.
  - **Active color:** tint the background when the tile is active; `0` leaves
    the OEM tint.
- All mutations run on the main thread and are wrapped in `runCatching`. If the
  tile class cannot be resolved, log via `XposedLog` and no-op.

**Acceptance:** shape/size/label/color apply on HyperOS 3 and 4; disabling the
master switch restores the original tiles; no crash on unsupported builds.

### 10.3 Notification Card Studio

**Goal:** adjust notification card corners, background tint/alpha and divider.

**Implementation:**
- New `NotificationCardStyle.kt` (`BaseHook`). Target
  `com.android.systemui.statusbar.notification.row.MiuiExpandableNotificationRow`
  (HyperOS) with a fallback to `ExpandableNotificationRow`; hook
  `onFinishInflate` and the background update path (`updateBackground` if
  present).
- Resolve the background views through fields (`mBackgroundNormal`,
  `mBackgroundDimmed`) and apply:
  - **Radius:** a `ViewOutlineProvider` with `clipToOutline = true`, cached and
    restored on disable/hot-reload.
  - **Background tint:** `backgroundTintList` with the chosen ARGB color.
  - **Alpha:** multiply the tint alpha.
  - **Divider:** toggle the divider view/field when present.
  - **Blur:** only when the background is a known blur-capable view; otherwise
    hide the preference.
- Fallback for builds where the row class is unavailable: resource replacement
  of the notification background colors (same approach as `NotificationColor`).

**Acceptance:** radius/tint/divider apply and restore; no crash when the row
class or fields are missing; the feature is version-gated.

## 11. Safety and Error Handling

- **Validate before write.** A template with any error is never applied.
- **Atomic apply with rollback.** `TemplateApplier` snapshots affected keys and
  restores them if a write fails.
- **Clamp, don't crash.** Out-of-range numbers are clamped with a warning.
- **Unknown keys are rejected.** Import files cannot write arbitrary keys.
- **Hook isolation.** Every hook uses `runCatching`, logs through
  `XposedLog`/`HookDiagnostics`, and restores original view state on disable and
  hot reload. Missing classes are a no-op, not a crash.
- **Version gates.** `isMoreHyperOSVersion` / `isMoreAndroidVersion` guard
  HyperOS 4-only paths; the experimental position/blur features are hidden when
  unsupported.
- **Restart guidance.** Applying a template or changing a studio setting offers
  the existing SystemUI restart dialog; no silent restarts.

## 12. Testing Strategy

Unit tests (JVM, no device):

- `StyleKeyCatalogTest`: keys are unique; defaults are inside ranges; enums
  contain the default; categories are non-null.
- `TemplateSerializerTest`: parses a built-in JSON string; parses the legacy
  `version: 1` format; rejects a missing `schema`; rejects unknown value types.
- `TemplateValidatorTest`: unknown key → error; wrong type → error; out-of-range
  → clamp + warning; unsupported OS → error; AM/PM conflict → warning.
- `TemplateApplierTest`: applies all keys through an `InMemoryStyleValueStore`;
  a store that throws on the second key restores the first; diff returns only
  changed keys.
- `ClockTypographyTest` (pure helpers): font family mapping, weight clamping,
  AM/PM format manipulation.

Test setup:

- Add `testImplementation("junit:junit:4.13.2")` to `library/libhook`.
- Keep the engine free of Android types so no Robolectric is required.
- Build checks: `./gradlew :library:libhook:testDebugUnitTest`,
  `./gradlew :app:assembleDebug`, `./gradlew detekt`.
- Lint is currently not green (52 `MissingTranslation` errors). New strings are
  added to the default locale and synced with
  `scripts/sync_strings.py --base library/core/src/main/res/values --locales
  library/core/src/main/res`; this spec does not attempt to fix pre-existing
  lint debt.

Manual device matrix:

- HyperOS 3 phone and HyperOS 4 phone: apply each template; toggle each studio;
  disable and confirm the original look returns; import/export round-trip;
  hot-reload LSPosed and confirm no duplicate hooks.

## 13. Migration and Backward Compatibility

- Existing `StylePreset` stays in place. Its built-ins map to the new template
  ids (`material` → `builtin.material`, `oneui` → `builtin.oneui_soft`,
  `minimal` → `builtin.minimal`).
- The legacy export object (`version`, `source`, `values`) remains importable.
  New exports add `schema`, `name`, `author`, `templateVersion`, `palette` while
  keeping `version: 1` and `values`.
- Existing preference keys are not renamed. New keys are additive and default to
  "no change".
- `StyleConfig` is updated with the new fields so future validation can take a
  snapshot without reading keys individually.

## 14. Milestones

| Milestone | Deliverable | Exit criteria |
|---|---|---|
| **M1** | Template engine + repository + gallery + 5 built-in templates + save/import/export + unit tests | Templates apply/round-trip; tests green |
| **M2** | Clock Studio (font, weight, spacing, AM/PM; position spike) | Changes apply on HyperOS 3/4; position hidden if unsupported |
| **M3** | QS Tile Studio (shape, size, label, active color) | Tiles restyle and restore; no crash when class is missing |
| **M4** | Notification Card Studio (radius, tint, alpha, divider, blur) | Cards restyle and restore; version-gated |
| **M5** | Docs, CHANGELOG, string sync, device matrix | `assembleDebug` green; release notes updated |

## 15. Risks and Mitigations

| Risk | Mitigation |
|---|---|
| HyperOS internals differ between OS 3 and 4 | Runtime class discovery + DexKit fallback + version gates + no-op on failure |
| QS tile / notification row class names unknown | Start each studio with a discovery spike; fall back to resource replacement |
| Clock position breaks the status-bar layout | Mark experimental; hide when the container probe fails |
| Template apply requires a SystemUI restart | Explicit confirmation + restart dialog; never auto-restart |
| R8/lsparanoid strips model fields | Gson tree API only; no reflection-based serialization |
| New strings increase localization debt | Add default-locale strings, run `sync_strings.py`, avoid touching existing lint debt |
| Template files from untrusted sources | Schema validation, key allow-list, type/range checks, atomic apply |

## 16. File Map

New engine files:

- `library/libhook/src/main/java/com/sevtinge/hypercraft/libhook/rules/systemui/style/StyleKeys.kt`
- `.../style/StyleKeyCatalog.kt`
- `.../style/StyleTemplate.kt`
- `.../style/TemplateSerializer.kt`
- `.../style/TemplateValidator.kt`
- `.../style/TemplateApplier.kt`
- `.../style/StyleValueStore.kt` (interface + `PrefsStyleValueStore`)

New hooks:

- `.../rules/systemui/statusbar/clock/ClockStudio.kt`
- `.../rules/systemui/statusbar/clock/ClockTypography.kt`
- `.../rules/systemui/statusbar/clock/ClockPosition.kt`
- `.../rules/systemui/controlcenter/QsTileStyle.kt`
- `.../rules/systemui/controlcenter/NotificationCardStyle.kt`

App/UI:

- `app/src/main/java/com/sevtinge/hypercraft/style/TemplateGalleryFragment.kt`
- `app/src/main/java/com/sevtinge/hypercraft/style/TemplateCardAdapter.kt`
- `app/src/main/java/com/sevtinge/hypercraft/style/TemplatePreviewView.kt`
- `app/src/main/res/layout/fragment_template_gallery.xml`
- `app/src/main/res/layout/item_template_card.xml`
- `library/core/src/main/java/com/sevtinge/hypercraft/hooker/systemui/template/TemplateRepository.kt`
- `library/core/.../hooker/systemui/ClockStudioSettings.java`
- `library/core/.../hooker/systemui/QsTileStyleSettings.java`
- `library/core/.../hooker/systemui/NotificationCardStyleSettings.java`
- `library/core/src/main/res/xml/system_ui_clock_studio.xml`
- `library/core/src/main/res/xml/system_ui_qs_tile_style.xml`
- `library/core/src/main/res/xml/system_ui_notification_card_style.xml`
- `library/core/src/main/res/xml/system_ui_style_presets.xml` (template manager entry)
- `app/src/main/res/xml/settings_header.xml` (optional top-level entry)

Assets and docs:

- `library/core/src/main/assets/style_templates/{material,oneui_soft,minimal,pixel,ios}.json`
- `docs/style-features-roadmap.md` (mark M1–M4 done as they land)
- `CHANGELOG.md`

Registration:

- `library/libhook/.../app/SystemUI/SystemUIB.java` (new hooks)
- `library/libhook/build.gradle.kts` (test dependency)

## 17. Acceptance Criteria

- The Style tab opens a template manager with the 5 built-ins and any user
  templates; the Status bar and Volume screens open it scoped to that section.
- Applying a scoped template touches only that section's keys; applying from the
  hub changes preferences atomically and shows a restart action.
- "Save current as template" produces a valid JSON file; importing it on another
  device reproduces the style.
- Invalid templates are rejected with a readable error; no partial writes.
- Clock Studio, QS Tile Studio and Notification Card Studio each apply and fully
  restore when disabled.
- Existing volume panel, clock, battery and legacy preset flows still work.
- `:library:libhook:testDebugUnitTest` and `:app:assembleDebug` pass; detekt
  passes for the new code.

## 18. Open Questions / Assumptions

- QS tile and notification row internals are assumed to be reachable via
  reflection/DexKit; each studio starts with a discovery spike and falls back to
  resource replacement if not.
- Clock position is assumed feasible through the status-bar container; if not,
  v1 ships typography only.
- Blur and custom TTF fonts are deferred; the keys exist in the catalog but the
  UI hides them when unsupported.
- The Template Gallery uses classic Views + RecyclerView (already an `api`
  dependency of `libhook`), not Compose.


