# Style Template Engine and Template Gallery — Implementation Plan (M1)

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Ship a data-driven style template engine plus a Good Lock-style template gallery so a user can apply, save, import and export complete style bundles in one step.

**Architecture:** A pure-Kotlin engine in `library/libhook` (catalog, model, serializer, validator, applier) with no Android types behind a `StyleValueStore` seam; a `TemplateRepository` in `library/core` that owns assets/user files and the import/export flow; and a plain RecyclerView gallery fragment in `app` hosted from the existing style hub. Preferences are written through `PrefsBridge` so the app process stays the only writer.

**Tech Stack:** Kotlin (AGP 9 built-in Kotlin, JDK 25), Gson tree API, JUnit 4, AndroidX Fragment/RecyclerView (MiuiX `fan.*` widgets), `PrefsBridge`.

**Spec:** `docs/superpowers/specs/2026-11-26-goodlock-style-template-engine-design.md`

## Global Constraints

- HyperOS only, Android 15+ (`minSdk 35`); do not port to other ROMs.
- Preference keys are stored through `PrefsBridge`; XML keys use `prefs_key_<name>`, code keys omit the prefix.
- The app process writes preferences; hook processes must treat them as read-only.
- Existing `StylePreset` and the legacy export format (`version: 1`, `source`, `values`) must keep working.
- No new runtime dependencies: Gson is already `api` in `libhook`; JUnit is test-only.
- Use the Gson **tree API** only (`JsonParser`/`JsonObject`), never reflection serialization (R8/lsparanoid).
- `library/core` must never reference `app` classes at compile time; the hub XML references the gallery fragment by FQCN string only.
- Every engine type stays Android-free except `PrefsStyleValueStore` and `TemplateRepository`'s `Context` secondary constructor.
- Template ids: built-ins start with `builtin.`, user templates with `user.`; imported templates are always re-identified.
- This plan is M1 only. Clock/QS/Notification studios (M2–M4) are separate plans; their keys are catalogued now, their hooks are not written here.
- Do not try to fix pre-existing lint debt (52 `MissingTranslation` errors) or the local detekt failure caused by `jvmToolchain = 25`.

## Review Focus

- **Nested/unknown value shapes in an imported JSON** — a `values` entry holding an object or an array of non-strings must be rejected with a readable message and write nothing (Task 2 test).
- **Numeric type mismatch** — `24.5` for an int key is a type error, while `0` for a float key is accepted and normalized to `0f` (Tasks 2 and 3 tests).
- **Partial apply** — a store that throws on the second key must leave the first key restored, with no key changed (Task 4 test).
- **Duplicate import** — importing the same template twice must give the second copy a fresh `user.*` id and leave the first untouched (Task 6 test).
- **Broken user file or missing asset** — one unreadable template must not hide the others; the gallery lists the rest and surfaces an error (Task 6 test).

## File Structure

Engine — `library/libhook/src/main/java/com/sevtinge/hypercraft/libhook/rules/systemui/style/`:

| File | Responsibility |
|---|---|
| `StyleKeys.kt` | `const val` for every catalogued key, plus `style_template_active_id`. |
| `StyleKeyCatalog.kt` | `StyleValueType`, `StyleCategory`, `StyleKeySpec`, `StyleKeyCatalog.ALL`/`find`/`require`. |
| `StyleTemplate.kt` | `StyleTemplate`, `TemplateSource`, `StyleTemplate.categories()`. |
| `TemplateIds.kt` | `isBuiltIn`, `isUser`, `forImport` (pure id rules). |
| `TemplateSerializer.kt` | `TemplateParseException`, `parse`, `serialize` (incl. legacy format). |
| `TemplateValidator.kt` | `DeviceProfile`, `StyleCapabilities`, `Severity`, `TemplateIssue`, `TemplateValidation`, `TemplateValidator`. |
| `StyleValueStore.kt` | `StyleValueStore` interface, `ApplyPlan`, `ApplyResult`, `TemplateApplier`. |
| `PrefsStyleValueStore.kt` | Android adapter over `PrefsBridge`. |

`PrefsStyleValueStore` is split out of `StyleValueStore.kt` (a small deviation from the spec's file map) so engine tests never load a class that touches `PrefsBridge`.

Repository — `library/core/src/main/java/com/sevtinge/hypercraft/hooker/systemui/template/`:

- `TemplateRepository.kt` — primary constructor takes `filesDir: File`, asset list/read lambdas, a `device: () -> DeviceProfile` and a `store: StyleValueStore`; a `Context` secondary constructor wires `context.assets` and `DeviceHelper.System`.

UI — app module:

- `app/src/main/java/com/sevtinge/hypercraft/style/TemplateGalleryFragment.kt`
- `app/src/main/java/com/sevtinge/hypercraft/style/TemplateCardAdapter.kt`
- `app/src/main/java/com/sevtinge/hypercraft/style/TemplatePreviewView.kt`
- `app/src/main/res/layout/fragment_template_gallery.xml`, `item_template_card.xml`
- `app/src/main/res/drawable/bg_template_tag.xml`, `bg_template_filter.xml`
- `app/src/main/res/color/template_filter_text.xml`
- `app/src/main/res/values/colors_template.xml`, `values-night/colors_template.xml`
- `app/src/main/res/values/styles_template.xml` (`TemplateCard` style)
- `app/src/main/res/menu/menu_template_gallery.xml`

Assets and strings:

- `library/core/src/main/assets/style_templates/{material,oneui_soft,minimal,pixel,ios}.json`
- Hub entry strings in `library/core/src/main/res/values/strings.xml`; gallery strings in `app/src/main/res/values/strings.xml` (so `scripts/sync_strings.py` default base covers them).
- Strings are synced with `python3 scripts/sync_strings.py` (app) and `python3 scripts/sync_strings.py --base library/core/src/main/res/values --locales library/core/src/main/res` (core).

Tests:

- `library/libhook/src/test/java/com/sevtinge/hypercraft/libhook/rules/systemui/style/` — catalog, serializer, validator, applier, ids.
- `library/core/src/test/java/com/sevtinge/hypercraft/hooker/systemui/template/TemplateRepositoryTest.kt` — repository with temp dir + fake assets.

---

### Task 1: Key catalog and constants

**Files:**
- Create: `library/libhook/src/main/java/com/sevtinge/hypercraft/libhook/rules/systemui/style/StyleKeys.kt`
- Create: `library/libhook/src/main/java/com/sevtinge/hypercraft/libhook/rules/systemui/style/StyleKeyCatalog.kt`
- Modify: `library/libhook/build.gradle.kts` (add `testImplementation("junit:junit:4.13.2")` to `dependencies`)
- Modify: `library/libhook/.../style/StyleConfig.kt` (add the studio fields)
- Test: `library/libhook/src/test/java/com/sevtinge/hypercraft/libhook/rules/systemui/style/StyleKeyCatalogTest.kt`

**Interfaces:**
- Produces:
  - `object StyleKeys` — one `const val` per key in spec §6, named `<KEY.uppercase()>` (e.g. `SYSTEM_UI_STATUSBAR_CLOCK_FONT = "system_ui_statusbar_clock_font"`), plus `const val ACTIVE_TEMPLATE_ID = "style_template_active_id"`.
  - `enum class StyleValueType { BOOLEAN, INT, FLOAT, STRING, STRING_SET }`
  - `enum class StyleCategory { STATUS_BAR, QUICK_SETTINGS, VOLUME, NOTIFICATIONS, SYSTEM }`
  - `data class StyleKeySpec(val key: String, val type: StyleValueType, val category: StyleCategory, val defaultValue: Any, val min: Number? = null, val max: Number? = null, val allowed: Set<String>? = null, val minHyperOS: Float? = null, val requiresRestart: Boolean = true)`
  - `object StyleKeyCatalog { val ALL: List<StyleKeySpec>; val keys: Set<String>; fun find(key: String): StyleKeySpec?; fun require(key: String): StyleKeySpec }`

- [ ] **Step 1: Add the JUnit test dependency**

Add `testImplementation("junit:junit:4.13.2")` to `library/libhook/build.gradle.kts` (same version as `library/common`).

- [ ] **Step 2: Write the failing catalog test**

```kotlin
package com.sevtinge.hypercraft.libhook.rules.systemui.style

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StyleKeyCatalogTest {
    @Test fun keysAreUnique() {
        assertEquals(StyleKeyCatalog.ALL.size, StyleKeyCatalog.ALL.map { it.key }.toSet().size)
    }

    @Test fun defaultsSatisfyRangesAndAllowedValues() {
        StyleKeyCatalog.ALL.forEach { spec ->
            spec.allowed?.let { assertTrue(it.contains(spec.defaultValue as String)) }
            val min = spec.min
            val max = spec.max
            if (min != null && max != null && spec.defaultValue is Int) {
                val value = spec.defaultValue as Int
                assertTrue("$value < $min for ${spec.key}", value >= min.toInt())
                assertTrue("$value > $max for ${spec.key}", value <= max.toInt())
            }
        }
    }

    @Test fun catalogCoversLegacyExportKeys() {
        StylePreset.EXPORT_KEYS.forEach { assertNotNull("missing legacy key $it", StyleKeyCatalog.find(it)) }
    }

    @Test fun catalogContainsEveryStudioKey() {
        val newKeys = listOf(
            StyleKeys.SYSTEM_UI_STATUSBAR_CLOCK_STUDIO_ENABLE,
            StyleKeys.SYSTEM_UI_STATUSBAR_CLOCK_FONT,
            StyleKeys.SYSTEM_UI_STATUSBAR_CLOCK_WEIGHT,
            StyleKeys.SYSTEM_UI_STATUSBAR_CLOCK_LETTER_SPACING,
            StyleKeys.SYSTEM_UI_STATUSBAR_CLOCK_SHOW_AM_PM,
            StyleKeys.SYSTEM_UI_STATUSBAR_CLOCK_POSITION,
            StyleKeys.SYSTEM_UI_QS_TILE_STYLE_ENABLE,
            StyleKeys.SYSTEM_UI_QS_TILE_SHAPE,
            StyleKeys.SYSTEM_UI_QS_TILE_SIZE,
            StyleKeys.SYSTEM_UI_QS_TILE_LABEL,
            StyleKeys.SYSTEM_UI_QS_TILE_ACTIVE_COLOR,
            StyleKeys.SYSTEM_UI_NOTIFICATION_CARD_STYLE_ENABLE,
            StyleKeys.SYSTEM_UI_NOTIFICATION_CARD_RADIUS,
            StyleKeys.SYSTEM_UI_NOTIFICATION_CARD_BG_COLOR,
            StyleKeys.SYSTEM_UI_NOTIFICATION_CARD_BG_ALPHA,
            StyleKeys.SYSTEM_UI_NOTIFICATION_CARD_DIVIDER,
            StyleKeys.SYSTEM_UI_NOTIFICATION_CARD_BLUR,
        )
        newKeys.forEach { assertNotNull("missing studio key $it", StyleKeyCatalog.find(it)) }
        assertEquals(StyleValueType.STRING, StyleKeyCatalog.require(StyleKeys.SYSTEM_UI_STATUSBAR_CLOCK_POSITION).type)
        assertEquals(StyleValueType.FLOAT, StyleKeyCatalog.require(StyleKeys.SYSTEM_UI_STATUSBAR_CLOCK_LETTER_SPACING).type)
    }

    @Test fun specDefaultsAreExact() {
        assertEquals(28, StyleKeyCatalog.require(StyleKeys.SYSTEM_UI_VOLUME_ONEUI_RADIUS).defaultValue)
        assertEquals("oneui", StyleKeyCatalog.require(StyleKeys.SYSTEM_UI_VOLUME_STYLE_PRESET).defaultValue)
        assertEquals(500, StyleKeyCatalog.require(StyleKeys.SYSTEM_UI_STATUSBAR_CLOCK_WEIGHT).defaultValue)
        assertEquals(0.0f, StyleKeyCatalog.require(StyleKeys.SYSTEM_UI_STATUSBAR_CLOCK_LETTER_SPACING).defaultValue)
        assertEquals(255, StyleKeyCatalog.require(StyleKeys.SYSTEM_UI_NOTIFICATION_CARD_BG_ALPHA).defaultValue)
        assertEquals(true, StyleKeyCatalog.require(StyleKeys.SYSTEM_UI_NOTIFICATION_CARD_DIVIDER).defaultValue)
    }

    @Test fun volumePresetAllowedMatchesEnum() {
        assertEquals(
            setOf("oneui", "ios", "pixel", "hyperos", "custom"),
            StyleKeyCatalog.require(StyleKeys.SYSTEM_UI_VOLUME_STYLE_PRESET).allowed,
        )
    }
}
```

- [ ] **Step 3: Run the test to verify it fails**

Run: `./gradlew :library:libhook:testDebugUnitTest --tests '*StyleKeyCatalogTest*' --offline`
Expected: compilation failure — `StyleKeyCatalog` / `StyleKeys` unresolved.

- [ ] **Step 4: Write `StyleKeys.kt` and `StyleKeyCatalog.kt`**

`StyleKeys.kt`: implement the naming rule from the Interfaces block for all 37 spec §6 keys (20 existing + 6 clock + 5 QS + 6 notification) plus `ACTIVE_TEMPLATE_ID`. File header is the standard AGPL header used by `StylePreset.kt`.

`StyleKeyCatalog.kt`: one `ALL` entry per spec §6 row with the exact type, category, default, range and `allowed` set from the spec tables. Ranges: volume radius `8..50`, slider width `36..85`, clock weight `300..700`, letter spacing `-0.05f..0.20f`, QS size `80..120`, notification radius `0..40`, bg alpha `0..255`. `allowed` sets: volume preset, clock font, clock position, QS shape. `requiresRestart = true` for every key. ARGB int keys (`*_color`, `*_bg_color`, `*_active_color`) get no min/max. `find` returns `byKey[key]`; `require` throws `IllegalArgumentException("unknown style key: $key")`.

- [ ] **Step 5: Run the catalog test to verify it passes**

Run: `./gradlew :library:libhook:testDebugUnitTest --tests '*StyleKeyCatalogTest*' --offline`
Expected: PASS (6 tests).

- [ ] **Step 6: Extend `StyleConfig`**

Add these fields (types in parentheses) and read them in `fromPrefs()`:

- Clock studio: `clockStudioEnabled` (Boolean), `clockFont` (String), `clockWeight` (Int), `clockLetterSpacing` (Float), `clockShowAmPm` (Boolean), `clockPosition` (String).
- QS studio: `qsTileStyleEnabled` (Boolean), `qsTileShape` (String), `qsTileSize` (Int), `qsTileLabel` (Boolean), `qsTileActiveColor` (Int).
- Notification studio: `notificationCardStyleEnabled` (Boolean), `notificationCardRadius` (Int), `notificationCardBgColor` (Int), `notificationCardBgAlpha` (Int), `notificationCardDivider` (Boolean), `notificationCardBlur` (Boolean).

Use `PrefsBridge.getBoolean/getInt/getFloat/getString` with the catalog defaults, and `StyleKeys` constants instead of new literals. Existing keys keep their current reads (`getStringAsInt` for `clockStyle`/`clockColorMode`) so old preference files still parse.

- [ ] **Step 7: Verify compilation**

Run: `./gradlew :library:libhook:compileDebugKotlin --offline`
Expected: BUILD SUCCESSFUL.

- [ ] **Step 8: Commit**

```bash
git add library/libhook/build.gradle.kts library/libhook/src/main/java/com/sevtinge/hypercraft/libhook/rules/systemui/style/StyleKeys.kt \
  library/libhook/src/main/java/com/sevtinge/hypercraft/libhook/rules/systemui/style/StyleKeyCatalog.kt \
  library/libhook/src/main/java/com/sevtinge/hypercraft/libhook/rules/systemui/style/StyleConfig.kt \
  library/libhook/src/test/java/com/sevtinge/hypercraft/libhook/rules/systemui/style/StyleKeyCatalogTest.kt
git commit -m "feat(style): add style key catalog for templates"
```

### Task 2: Template model, ids and serializer

**Files:**
- Create: `library/libhook/.../style/StyleTemplate.kt`
- Create: `library/libhook/.../style/TemplateIds.kt`
- Create: `library/libhook/.../style/TemplateSerializer.kt`
- Test: `library/libhook/src/test/java/com/sevtinge/hypercraft/libhook/rules/systemui/style/TemplateSerializerTest.kt`
- Test: `library/libhook/src/test/java/com/sevtinge/hypercraft/libhook/rules/systemui/style/TemplateIdsTest.kt`

**Interfaces:**
- Consumes: `StyleKeyCatalog`, `StyleCategory`.
- Produces:
  - `enum class TemplateSource { BUILT_IN, USER }`
  - `data class StyleTemplate(val schema: Int, val id: String, val name: String, val nameKey: String? = null, val author: String = "HyperCraft", val templateVersion: String = "1.0.0", val minHyperOS: Float? = null, val tags: List<String> = emptyList(), val palette: Map<String, Int> = emptyMap(), val values: Map<String, Any> = emptyMap(), val source: TemplateSource = TemplateSource.USER)`
  - `fun StyleTemplate.categories(): Set<StyleCategory>`
  - `object TemplateIds { fun isBuiltIn(id: String): Boolean; fun isUser(id: String): Boolean; fun forImport(requestedId: String, existingIds: Set<String>, nowMillis: Long): String }`
  - `class TemplateParseException(message: String) : Exception(message)`
  - `object TemplateSerializer { const val SCHEMA_VERSION = 1; fun parse(json: String): StyleTemplate; fun serialize(template: StyleTemplate, includeLegacyFields: Boolean = true): String }`

- [ ] **Step 1: Write the failing serializer test**

```kotlin
package com.sevtinge.hypercraft.libhook.rules.systemui.style

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TemplateSerializerTest {
    private val builtIn = """
        {"schema":1,"id":"builtin.sample","name":"Sample","author":"HyperCraft",
         "templateVersion":"1.2.0","minHyperOS":3.0,"tags":["soft","blue"],
         "palette":{"accent":"#3478F6","surface":"#801B1B1F"},
         "values":{"system_ui_volume_oneui_style":true,
                   "system_ui_statusbar_clock_style":2,
                   "system_ui_statusbar_clock_letter_spacing":0.05,
                   "system_ui_statusbar_clock_font":"serif"}}
    """.trimIndent()

    @Test fun parsesV1Template() {
        val template = TemplateSerializer.parse(builtIn)
        assertEquals(1, template.schema)
        assertEquals("builtin.sample", template.id)
        assertEquals(3.0f, template.minHyperOS)
        assertEquals(listOf("soft", "blue"), template.tags)
        assertEquals(0xFF3478F6.toInt(), template.palette["accent"])
        assertEquals(0x801B1B1F.toInt(), template.palette["surface"])
        assertEquals(true, template.values["system_ui_volume_oneui_style"])
        assertEquals(2, template.values["system_ui_statusbar_clock_style"])
        assertEquals(0.05, template.values["system_ui_statusbar_clock_letter_spacing"])
        assertEquals("serif", template.values["system_ui_statusbar_clock_font"])
    }

    @Test fun parsesLegacyExport() {
        val template = TemplateSerializer.parse(
            """{"version":1,"source":"HyperCraft","values":{"system_ui_statusbar_clock_style":1}}"""
        )
        assertEquals(1, template.schema)
        assertEquals("user.legacy", template.id)
        assertEquals(TemplateSource.USER, template.source)
        assertEquals(1, template.values["system_ui_statusbar_clock_style"])
    }

    @Test(expected = TemplateParseException::class)
    fun rejectsMissingSchema() {
        TemplateSerializer.parse("""{"name":"No schema","values":{}}""")
    }

    @Test fun keepsUnknownSchemaForValidator() {
        assertEquals(2, TemplateSerializer.parse("""{"schema":2,"id":"user.x","values":{}}""").schema)
    }

    @Test fun rejectsNestedValueObjects() {
        TemplateSerializer.parse("""{"schema":1,"id":"user.x","values":{"system_ui_statusbar_clock_style":{"a":1}}}""")
    }

    @Test(expected = TemplateParseException::class)
    fun rejectsArraysOfNonStrings() {
        TemplateSerializer.parse("""{"schema":1,"id":"user.x","values":{"system_ui_statusbar_clock_style":[1,2]}}""")
    }

    @Test fun parsesStringArraysAsSets() {
        val template = TemplateSerializer.parse("""{"schema":1,"id":"user.x","values":{"k":["a","b"]}}""")
        assertEquals(setOf("a", "b"), template.values["k"])
    }

    @Test(expected = TemplateParseException::class)
    fun rejectsInvalidPaletteColor() {
        TemplateSerializer.parse("""{"schema":1,"id":"user.x","palette":{"accent":"blue"},"values":{}}""")
    }

    @Test fun roundTripsThroughSerialize() {
        val template = TemplateSerializer.parse(builtIn)
        assertEquals(template, TemplateSerializer.parse(TemplateSerializer.serialize(template)))
    }

    @Test fun serializesLegacyFieldsAndSortedValues() {
        val json = TemplateSerializer.serialize(TemplateSerializer.parse(builtIn))
        assertTrue(json.contains("\"version\":1"))
        assertTrue(json.contains("\"source\":\"HyperCraft\""))
        assertTrue(json.contains("\"schema\":1"))
        assertTrue(json.contains("\"templateVersion\":\"1.2.0\""))
    }
}
```

- [ ] **Step 2: Write the failing ids test**

```kotlin
class TemplateIdsTest {
    @Test fun keepsFreeImportedUserId() {
        assertEquals("user.42", TemplateIds.forImport("user.42", setOf("user.7"), 1000L))
    }

    @Test fun rewritesBuiltInId() {
        assertEquals("user.1000", TemplateIds.forImport("builtin.material", emptySet(), 1000L))
    }

    @Test fun avoidsCollisions() {
        assertEquals("user.1000-2", TemplateIds.forImport("user.1000", setOf("user.1000"), 1000L))
        assertEquals("user.1000-3", TemplateIds.forImport("user.1000", setOf("user.1000", "user.1000-2"), 1000L))
    }
}
```

- [ ] **Step 3: Run both tests to verify they fail**

Run: `./gradlew :library:libhook:testDebugUnitTest --tests '*TemplateSerializerTest*' --tests '*TemplateIdsTest*' --offline`
Expected: compilation failure — serializer/ids unresolved.

- [ ] **Step 4: Implement `StyleTemplate.kt`, `TemplateIds.kt`, `TemplateSerializer.kt`**

Model: as in Interfaces; `categories()` maps each value key through `StyleKeyCatalog.find` and drops unknown keys.

Ids: `isBuiltIn` = starts with `builtin.`; `isUser` = starts with `user.`; `forImport` keeps a `user.` id that is not in `existingIds`, otherwise builds `user.<nowMillis>` and appends `-2`, `-3`, … until free.

Serializer parse rules (exact):
- Root must be a `JsonObject`, else `TemplateParseException("template must be a JSON object")`.
- No `schema`: accept only if `version` is `1` and `values` is an object, else throw `TemplateParseException("missing schema")`. Legacy result: `schema = 1`, `id = "user.legacy"`, `name = optString("name", "Imported style")`, `source = USER`.
- `schema` present but not an integral JSON number → `TemplateParseException("schema must be an integer")`; store the value as `Int` (unknown values like `2` are kept for the validator).
- `values` absent → empty map. Each entry: boolean→`Boolean`, string→`String`, integral number→`Int`, decimal number→`Double`, array where every element is a string→`Set<String>`, anything else → `TemplateParseException("unsupported value type for <key>")`.
- `palette`: object of string→string; `#RRGGBB` gets `0xFF000000` OR'd in; anything else → `TemplateParseException("invalid palette color <key>")`.
- `tags`: array of strings; absent/invalid → empty list.
- `source` is derived from the id: `builtin.*` → `BUILT_IN`, otherwise `USER` (legacy files are always `USER`).
- Any Gson syntax error (malformed JSON) is wrapped in `TemplateParseException` with the parser's message; callers only ever catch `TemplateParseException`.
- Field reads use `JsonObject.get(...)`/`asJsonPrimitive` with `has()` guards; never `Gson.fromJson` into the model.

Serialize: build `JsonObject` with `schema`, `id`, `name`, optional `nameKey`/`minHyperOS`, `author`, `templateVersion`, `tags`, `palette` (always `#AARRGGBB`, keys sorted), `values` (keys sorted; numbers written as `Int`/`Float`/`Double` according to the Kotlin value, `Set<String>` as a JSON array); when `includeLegacyFields`, also write `version: 1` and `source: "HyperCraft"`.

- [ ] **Step 5: Run the tests to verify they pass**

Run: `./gradlew :library:libhook:testDebugUnitTest --tests '*TemplateSerializerTest*' --tests '*TemplateIdsTest*' --offline`
Expected: PASS (10 + 3 tests).

- [ ] **Step 6: Commit**

```bash
git add library/libhook/src/main/java/com/sevtinge/hypercraft/libhook/rules/systemui/style/StyleTemplate.kt \
  library/libhook/src/main/java/com/sevtinge/hypercraft/libhook/rules/systemui/style/TemplateIds.kt \
  library/libhook/src/main/java/com/sevtinge/hypercraft/libhook/rules/systemui/style/TemplateSerializer.kt \
  library/libhook/src/test/java/com/sevtinge/hypercraft/libhook/rules/systemui/style/TemplateSerializerTest.kt \
  library/libhook/src/test/java/com/sevtinge/hypercraft/libhook/rules/systemui/style/TemplateIdsTest.kt
git commit -m "feat(style): add template model and serializer"
```

### Task 3: Template validator

**Files:**
- Create: `library/libhook/.../style/TemplateValidator.kt`
- Test: `library/libhook/src/test/java/com/sevtinge/hypercraft/libhook/rules/systemui/style/TemplateValidatorTest.kt`

**Interfaces:**
- Consumes: `StyleKeyCatalog`, `StyleTemplate`, `StyleKeys`.
- Produces:
  - `data class DeviceProfile(val hyperOSVersion: Float, val androidSdk: Int)`
  - `data class StyleCapabilities(val clockPositionSupported: Boolean = false, val notificationBlurSupported: Boolean = false)`
  - `enum class Severity { ERROR, WARNING }`
  - `data class TemplateIssue(val key: String?, val message: String, val severity: Severity)`
  - `data class TemplateValidation(val template: StyleTemplate, val normalizedValues: Map<String, Any>, val errors: List<TemplateIssue>, val warnings: List<TemplateIssue>) { val isApplicable: Boolean get() = errors.isEmpty() }`
  - `class TemplateValidator(private val capabilities: StyleCapabilities = StyleCapabilities()) { fun validate(template: StyleTemplate, device: DeviceProfile): TemplateValidation }`

- [ ] **Step 1: Write the failing validator test**

```kotlin
package com.sevtinge.hypercraft.libhook.rules.systemui.style

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TemplateValidatorTest {
    private val device = DeviceProfile(hyperOSVersion = 4.0f, androidSdk = 35)

    private fun template(vararg values: Pair<String, Any>, minHyperOS: Float? = null) = StyleTemplate(
        schema = 1,
        id = "user.test",
        name = "Test",
        minHyperOS = minHyperOS,
        values = mapOf(*values),
    )

    @Test fun validTemplateHasNoIssues() {
        val result = TemplateValidator().validate(
            template(StyleKeys.SYSTEM_UI_STATUSBAR_CLOCK_STYLE to 2), device,
        )
        assertTrue(result.isApplicable)
        assertTrue(result.warnings.isEmpty())
        assertEquals(2, result.normalizedValues[StyleKeys.SYSTEM_UI_STATUSBAR_CLOCK_STYLE])
    }

    @Test fun unknownKeyIsAnError() {
        val result = TemplateValidator().validate(template("system_ui_bogus" to true), device)
        assertFalse(result.isApplicable)
        assertEquals("system_ui_bogus", result.errors.single().key)
    }

    @Test fun wrongTypeIsAnError() {
        val result = TemplateValidator().validate(
            template(StyleKeys.SYSTEM_UI_STATUSBAR_CLOCK_STYLE to "two"), device,
        )
        assertEquals(StyleKeys.SYSTEM_UI_STATUSBAR_CLOCK_STYLE, result.errors.single().key)
    }

    @Test fun decimalForIntKeyIsAnError() {
        val result = TemplateValidator().validate(
            template(StyleKeys.SYSTEM_UI_NOTIFICATION_CARD_RADIUS to 24.5), device,
        )
        assertEquals(StyleKeys.SYSTEM_UI_NOTIFICATION_CARD_RADIUS, result.errors.single().key)
    }

    @Test fun intForFloatKeyIsNormalized() {
        val result = TemplateValidator().validate(
            template(StyleKeys.SYSTEM_UI_STATUSBAR_CLOCK_LETTER_SPACING to 0), device,
        )
        assertTrue(result.isApplicable)
        assertEquals(0f, result.normalizedValues[StyleKeys.SYSTEM_UI_STATUSBAR_CLOCK_LETTER_SPACING])
    }

    @Test fun outOfRangeValueIsClampedWithWarning() {
        val result = TemplateValidator().validate(
            template(StyleKeys.SYSTEM_UI_VOLUME_ONEUI_RADIUS to 99), device,
        )
        assertTrue(result.isApplicable)
        assertEquals(50, result.normalizedValues[StyleKeys.SYSTEM_UI_VOLUME_ONEUI_RADIUS])
        assertEquals(Severity.WARNING, result.warnings.single().severity)
    }

    @Test fun newerMinHyperOSIsAnError() {
        val result = TemplateValidator().validate(template(minHyperOS = 5.0f), device)
        assertFalse(result.isApplicable)
        assertEquals(null, result.errors.single().key)
    }

    @Test fun unknownSchemaIsAnError() {
        val result = TemplateValidator().validate(template().copy(schema = 2), device)
        assertEquals(null, result.errors.single().key)
    }

    @Test fun invalidIdAndBlankNameAreErrors() {
        val result = TemplateValidator().validate(template().copy(id = "material", name = " "), device)
        assertEquals(2, result.errors.size)
    }

    @Test fun unsupportedClockPositionIsDroppedWithWarning() {
        val result = TemplateValidator().validate(
            template(StyleKeys.SYSTEM_UI_STATUSBAR_CLOCK_POSITION to "center"), device,
        )
        assertTrue(result.isApplicable)
        assertFalse(result.normalizedValues.containsKey(StyleKeys.SYSTEM_UI_STATUSBAR_CLOCK_POSITION))
        assertEquals(Severity.WARNING, result.warnings.single().severity)
    }

    @Test fun supportedClockPositionIsKept() {
        val result = TemplateValidator(StyleCapabilities(clockPositionSupported = true)).validate(
            template(StyleKeys.SYSTEM_UI_STATUSBAR_CLOCK_POSITION to "center"), device,
        )
        assertEquals("center", result.normalizedValues[StyleKeys.SYSTEM_UI_STATUSBAR_CLOCK_POSITION])
        assertTrue(result.warnings.isEmpty())
    }

    @Test fun unsupportedBlurIsDroppedWithWarning() {
        val result = TemplateValidator().validate(
            template(StyleKeys.SYSTEM_UI_NOTIFICATION_CARD_BLUR to true), device,
        )
        assertFalse(result.normalizedValues.containsKey(StyleKeys.SYSTEM_UI_NOTIFICATION_CARD_BLUR))
        assertEquals(1, result.warnings.size)
    }

    @Test fun amPmConflictDropsShowAmPm() {
        val result = TemplateValidator().validate(
            template(
                StyleKeys.SYSTEM_UI_STATUSBAR_CLOCK_EDITOR_S to "HH:mm",
                StyleKeys.SYSTEM_UI_STATUSBAR_CLOCK_SHOW_AM_PM to true,
            ),
            device,
        )
        assertFalse(result.normalizedValues.containsKey(StyleKeys.SYSTEM_UI_STATUSBAR_CLOCK_SHOW_AM_PM))
        assertEquals(1, result.warnings.size)
    }

    @Test fun amPmWithTwelveHourFormatIsKept() {
        val result = TemplateValidator().validate(
            template(
                StyleKeys.SYSTEM_UI_STATUSBAR_CLOCK_EDITOR_S to "h:mm",
                StyleKeys.SYSTEM_UI_STATUSBAR_CLOCK_SHOW_AM_PM to true,
            ),
            device,
        )
        assertEquals(true, result.normalizedValues[StyleKeys.SYSTEM_UI_STATUSBAR_CLOCK_SHOW_AM_PM])
        assertTrue(result.warnings.isEmpty())
    }

    @Test fun volumeGeometryConflictKeepsBothWithWarning() {
        val result = TemplateValidator().validate(
            template(
                StyleKeys.SYSTEM_UI_VOLUME_USE_CUSTOM_GEOMETRY to true,
                StyleKeys.SYSTEM_UI_VOLUME_STYLE_PRESET to "oneui",
            ),
            device,
        )
        assertEquals(2, result.normalizedValues.size)
        assertEquals(1, result.warnings.size)
    }

    @Test fun transparentCardWithAlphaDropsAlpha() {
        val result = TemplateValidator().validate(
            template(
                StyleKeys.SYSTEM_UI_NOTIFICATION_CARD_BG_COLOR to 0,
                StyleKeys.SYSTEM_UI_NOTIFICATION_CARD_BG_ALPHA to 200,
            ),
            device,
        )
        assertFalse(result.normalizedValues.containsKey(StyleKeys.SYSTEM_UI_NOTIFICATION_CARD_BG_ALPHA))
        assertEquals(1, result.warnings.size)
    }
}
```

- [ ] **Step 2: Run the test to verify it fails**

Run: `./gradlew :library:libhook:testDebugUnitTest --tests '*TemplateValidatorTest*' --offline`
Expected: compilation failure — `TemplateValidator` unresolved.

- [ ] **Step 3: Implement `TemplateValidator.kt`**

Validation order (each step appends to `errors`/`warnings` and removes offending keys from the normalized map):

1. `schema != 1` → error `key = null`, message `"unsupported schema <n>"`.
2. `!TemplateIds.isBuiltIn(id) && !TemplateIds.isUser(id)` → error `key = null`, `"invalid template id"`.
3. `name.isBlank()` → error `key = null`, `"missing template name"`.
4. `minHyperOS != null && minHyperOS > device.hyperOSVersion` → error `key = null`, `"requires HyperOS <minHyperOS>"`.
5. Per key: unknown → error; wrong type → error (INT accepts only `Int`, FLOAT accepts `Int`/`Double` and stores `Float`, STRING only `String`, BOOLEAN only `Boolean`, STRING_SET only `Set<*>`); STRING not in `allowed` → error `"not allowed"`.
6. Clamp numeric ranges: out-of-range → nearest bound + warning `"clamped to <value>"`.
7. Capability gates: `SYSTEM_UI_STATUSBAR_CLOCK_POSITION` when `!capabilities.clockPositionSupported` → warning + drop; `SYSTEM_UI_NOTIFICATION_CARD_BLUR == true` when `!notificationBlurSupported` → warning + drop.
8. Conflict rules from spec §7.1, in order: AM/PM drop when `show_am_pm` is true and `clock_editor_s` (or `clock_editor_b` when present) contains `H`; volume geometry warning (keep both); card color/alpha drop (bg color `0` and alpha not `255` → drop alpha).

Messages are short English strings; tests only assert keys, counts and severities.

- [ ] **Step 4: Run the test to verify it passes**

Run: `./gradlew :library:libhook:testDebugUnitTest --tests '*TemplateValidatorTest*' --offline`
Expected: PASS (16 tests).

- [ ] **Step 5: Commit**

```bash
git add library/libhook/src/main/java/com/sevtinge/hypercraft/libhook/rules/systemui/style/TemplateValidator.kt \
  library/libhook/src/test/java/com/sevtinge/hypercraft/libhook/rules/systemui/style/TemplateValidatorTest.kt
git commit -m "feat(style): validate style templates before apply"
```

### Task 4: Value store, diff and atomic applier

**Files:**
- Create: `library/libhook/.../style/StyleValueStore.kt`
- Create: `library/libhook/.../style/PrefsStyleValueStore.kt`
- Test: `library/libhook/src/test/java/com/sevtinge/hypercraft/libhook/rules/systemui/style/TemplateApplierTest.kt`

**Interfaces:**
- Consumes: `StyleKeyCatalog`, `StyleValueType`.
- Produces:
  - `interface StyleValueStore { fun read(key: String): Any?; fun write(key: String, value: Any); fun erase(key: String) }`
  - `data class ApplyPlan(val changes: Map<String, Any>, val unchanged: Set<String>)`
  - `data class ApplyResult(val appliedCount: Int, val failure: String? = null) { val success: Boolean get() = failure == null }`
  - `class TemplateApplier(private val store: StyleValueStore) { fun plan(normalizedValues: Map<String, Any>): ApplyPlan; fun apply(plan: ApplyPlan): ApplyResult }`
  - `class PrefsStyleValueStore : StyleValueStore` (Android adapter)

- [ ] **Step 1: Write the failing applier test**

```kotlin
package com.sevtinge.hypercraft.libhook.rules.systemui.style

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TemplateApplierTest {
    private class InMemoryStore(
        private val values: MutableMap<String, Any> = mutableMapOf(),
        private val failOnWrite: Pair<String, RuntimeException>? = null,
    ) : StyleValueStore {
        override fun read(key: String): Any? = values[key]
        override fun write(key: String, value: Any) {
            if (key == failOnWrite?.first) throw failOnWrite.second
            values[key] = value
        }
        override fun erase(key: String) { values.remove(key) }
        fun snapshot(): Map<String, Any> = values.toMap()
    }

    @Test fun planContainsOnlyChangedKeys() {
        val store = InMemoryStore(mutableMapOf(StyleKeys.SYSTEM_UI_STATUSBAR_CLOCK_STYLE to 0))
        val plan = TemplateApplier(store).plan(
            mapOf(StyleKeys.SYSTEM_UI_STATUSBAR_CLOCK_STYLE to 0, StyleKeys.SYSTEM_UI_STATUSBAR_CLOCK_FONT to "serif"),
        )
        assertEquals(setOf(StyleKeys.SYSTEM_UI_STATUSBAR_CLOCK_STYLE), plan.unchanged)
        assertEquals(setOf(StyleKeys.SYSTEM_UI_STATUSBAR_CLOCK_FONT), plan.changes.keys)
    }

    @Test fun appliesEveryChangedKey() {
        val store = InMemoryStore()
        val applier = TemplateApplier(store)
        val result = applier.apply(applier.plan(mapOf(StyleKeys.SYSTEM_UI_STATUSBAR_CLOCK_FONT to "serif")))
        assertTrue(result.success)
        assertEquals(1, result.appliedCount)
        assertEquals("serif", store.snapshot()[StyleKeys.SYSTEM_UI_STATUSBAR_CLOCK_FONT])
    }

    @Test fun failureRestoresPreviousKeys() {
        val first = StyleKeys.SYSTEM_UI_STATUSBAR_CLOCK_FONT
        val second = StyleKeys.SYSTEM_UI_STATUSBAR_CLOCK_STYLE
        val store = InMemoryStore(mutableMapOf(first to "system", second to 1))
        // fail on the second write
        val failing = object : StyleValueStore {
            private val backing = store
            override fun read(key: String): Any? = backing.read(key)
            override fun write(key: String, value: Any) {
                if (key == second) throw IllegalStateException("boom")
                backing.write(key, value)
            }
            override fun erase(key: String) = backing.erase(key)
        }
        val result = TemplateApplier(failing).apply(
            ApplyPlan(changes = linkedMapOf(first to "serif", second to 2), unchanged = emptySet()),
        )
        assertFalse(result.success)
        assertEquals(0, result.appliedCount)
        assertEquals("system", store.snapshot()[first])
        assertEquals(1, store.snapshot()[second])
    }

    @Test fun rollbackErasesKeyThatWasAbsent() {
        val key = StyleKeys.SYSTEM_UI_STATUSBAR_CLOCK_FONT
        val written = mutableListOf<String>()
        val store = object : StyleValueStore {
            private var fail = false
            override fun read(key: String): Any? = null
            override fun write(key: String, value: Any) {
                if (fail) throw IllegalStateException("boom")
                fail = true
                written.add(key)
            }
            override fun erase(key: String) { written.remove(key) }
        }
        val plan = ApplyPlan(changes = linkedMapOf(key to "serif", StyleKeys.SYSTEM_UI_STATUSBAR_CLOCK_STYLE to 2), unchanged = emptySet())
        assertFalse(TemplateApplier(store).apply(plan).success)
        assertTrue(written.isEmpty())
    }

    @Test fun numericTypesCompareAcrossIntAndFloat() {
        val store = InMemoryStore(mutableMapOf(StyleKeys.SYSTEM_UI_STATUSBAR_CLOCK_LETTER_SPACING to 0f))
        val plan = TemplateApplier(store).plan(mapOf(StyleKeys.SYSTEM_UI_STATUSBAR_CLOCK_LETTER_SPACING to 0))
        assertTrue(plan.changes.isEmpty())
        assertNull(plan.changes[StyleKeys.SYSTEM_UI_STATUSBAR_CLOCK_LETTER_SPACING])
    }
}
```

- [ ] **Step 2: Run the test to verify it fails**

Run: `./gradlew :library:libhook:testDebugUnitTest --tests '*TemplateApplierTest*' --offline`
Expected: compilation failure — `TemplateApplier` unresolved.

- [ ] **Step 3: Implement `StyleValueStore.kt` and `PrefsStyleValueStore.kt`**

`plan` compares each key against `store.read(key) ?: StyleKeyCatalog.require(key).defaultValue` using a numeric-aware equality (`Int`/`Float`/`Double` compare by `toDouble()`, everything else by `==`), and returns keys in a `LinkedHashMap`.

`apply` sorts the changed keys, snapshots `read(key)` for every changed key, then writes in order. On the first exception it restores every key it has written (or attempted): `snapshot[key]?.let { write(it) } ?: erase(key)`, each wrapped in `runCatching`, and returns `ApplyResult(0, "<exception message>")`. On success returns `ApplyResult(changes.size)`.

`PrefsStyleValueStore` maps each `StyleValueType` to the matching `PrefsBridge` getter and writes with `PrefsBridge.putByApp`; `read` always returns the catalog default when the preference is missing, so it never returns `null`; `erase` calls `PrefsBridge.removeByApp`.

- [ ] **Step 4: Run the applier test to verify it passes**

Run: `./gradlew :library:libhook:testDebugUnitTest --tests '*TemplateApplierTest*' --offline`
Expected: PASS (5 tests).

- [ ] **Step 5: Run the whole libhook suite**

Run: `./gradlew :library:libhook:testDebugUnitTest --offline`
Expected: PASS (all catalog/serializer/ids/validator/applier tests).

- [ ] **Step 6: Commit**

```bash
git add library/libhook/src/main/java/com/sevtinge/hypercraft/libhook/rules/systemui/style/StyleValueStore.kt \
  library/libhook/src/main/java/com/sevtinge/hypercraft/libhook/rules/systemui/style/PrefsStyleValueStore.kt \
  library/libhook/src/test/java/com/sevtinge/hypercraft/libhook/rules/systemui/style/TemplateApplierTest.kt
git commit -m "feat(style): apply templates atomically with rollback"
```

### Task 5: Five built-in templates

**Files:**
- Create: `library/core/src/main/assets/style_templates/material.json`
- Create: `library/core/src/main/assets/style_templates/oneui_soft.json`
- Create: `library/core/src/main/assets/style_templates/minimal.json`
- Create: `library/core/src/main/assets/style_templates/pixel.json`
- Create: `library/core/src/main/assets/style_templates/ios.json`
- Modify: `library/core/build.gradle.kts` (add `testImplementation("junit:junit:4.13.2")`)
- Modify: `library/core/src/main/res/values/strings.xml` (`style_preset_pixel`, `style_preset_ios`)
- Test: `library/core/src/test/java/com/sevtinge/hypercraft/hooker/systemui/template/BuiltInTemplatesTest.kt`

**Interfaces:**
- Consumes: `TemplateSerializer.parse`, `TemplateValidator`, `DeviceProfile`.
- Produces: five assets read at runtime as `style_templates/<file>.json`, ids `builtin.<file name without extension>`.

- [ ] **Step 1: Write the failing built-in assets test**

```kotlin
package com.sevtinge.hypercraft.hooker.systemui.template

import com.sevtinge.hypercraft.libhook.rules.systemui.style.DeviceProfile
import com.sevtinge.hypercraft.libhook.rules.systemui.style.TemplateSerializer
import com.sevtinge.hypercraft.libhook.rules.systemui.style.TemplateValidator
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BuiltInTemplatesTest {
    private val dir = File("src/main/assets/style_templates")

    @Test fun shipsExactlyFiveTemplates() {
        assertTrue("missing $dir", dir.isDirectory)
        assertEquals(
            setOf("material.json", "oneui_soft.json", "minimal.json", "pixel.json", "ios.json"),
            dir.list()!!.filter { it.endsWith(".json") }.toSet(),
        )
    }

    @Test fun everyBuiltInParsesValidatesAndCarriesAPalette() {
        val device = DeviceProfile(hyperOSVersion = 4.0f, androidSdk = 35)
        dir.listFiles()!!.filter { it.extension == "json" }.forEach { file ->
            val template = TemplateSerializer.parse(file.readText())
            assertEquals("builtin." + file.nameWithoutExtension, template.id)
            assertTrue("${file.name} has no values", template.values.isNotEmpty())
            assertTrue("${file.name} has no accent", template.palette.containsKey("accent"))
            val validation = TemplateValidator().validate(template, device)
            assertTrue("${file.name}: ${validation.errors}", validation.isApplicable)
            assertTrue("${file.name}: ${validation.warnings}", validation.warnings.isEmpty())
        }
    }
}
```

- [ ] **Step 2: Run the test to verify it fails**

Run: `./gradlew :library:core:testDebugUnitTest --tests '*BuiltInTemplatesTest*' --offline`
Expected: FAIL — directory missing.

- [ ] **Step 3: Write the five JSON files**

Common base `values` used by all five (a superset of `StylePreset.MATERIAL`'s map; `material.json` additionally sets `system_ui_statusbar_clock_editor_b`):

```json
{"system_ui_statusbar_clock_all_status_enable": true,
 "system_ui_statusbar_clock_style": 0,
 "system_ui_statusbar_clock_color_mode": 0,
 "system_ui_statusbar_clock_editor_s": "HH:mm",
 "system_ui_statusbar_clock_editor_b": "HH:mm",
 "system_ui_statusbar_battery_percent_enable": true,
 "system_ui_statusbar_battery_percent_at_right": true,
 "system_ui_statusbar_battery_percent_show_sign": true,
 "system_ui_statusbar_battery_detail_enable": false,
 "system_ui_volume_oneui_style": false,
 "system_control_center_old_enable": false}
```

Per-file differences (everything else comes from the base):

| File | `name` | `nameKey` | Palette `accent` / `surface` | Tags | Value overrides |
|---|---|---|---|---|---|
| `material.json` | Material | `style_preset_material` | `#6750A4` / `#FFFBFE` | `material`, `clean` | none |
| `oneui_soft.json` | One UI Soft | `style_preset_oneui` | `#3478F6` / `#1B1B1F` | `oneui`, `soft` | `system_ui_volume_oneui_style: true`, `system_ui_volume_style_preset: "oneui"` |
| `minimal.json` | Bold Minimal | `style_preset_minimal` | `#111111` / `#FAFAFA` | `minimal`, `mono` | `system_ui_statusbar_clock_style: 2` |
| `pixel.json` | Pixel | `style_preset_pixel` | `#1A73E8` / `#FFFFFF` | `pixel`, `clean` | `system_ui_volume_oneui_style: true`, `system_ui_volume_style_preset: "pixel"` |
| `ios.json` | iOS | `style_preset_ios` | `#0A84FF` / `#F2F2F7` | `ios`, `soft` | `system_ui_volume_oneui_style: true`, `system_ui_volume_style_preset: "ios"` |

Every file also has `"schema": 1`, `"author": "HyperCraft"`, `"templateVersion": "1.0.0"` and NO `minHyperOS` (a missing/unknown `ro.mi.os.version.code` must not block built-ins). Do not set clock/QS/notification studio keys in M1 — their hooks do not exist yet.

- [ ] **Step 4: Add the two new core strings**

In `library/core/src/main/res/values/strings.xml`: `<string name="style_preset_pixel">Pixel</string>` and `<string name="style_preset_ios">iOS</string>`.

- [ ] **Step 5: Run the test to verify it passes**

Run: `./gradlew :library:core:testDebugUnitTest --tests '*BuiltInTemplatesTest*' --offline`
Expected: PASS (2 tests).

- [ ] **Step 6: Commit**

```bash
git add library/core/src/main/assets/style_templates library/core/build.gradle.kts \
  library/core/src/main/res/values/strings.xml \
  library/core/src/test/java/com/sevtinge/hypercraft/hooker/systemui/template/BuiltInTemplatesTest.kt
git commit -m "feat(style): ship five built-in style templates"
```

### Task 6: Template repository

**Files:**
- Create: `library/core/src/main/java/com/sevtinge/hypercraft/hooker/systemui/template/TemplateRepository.kt`
- Test: `library/core/src/test/java/com/sevtinge/hypercraft/hooker/systemui/template/TemplateRepositoryTest.kt`

**Interfaces:**
- Consumes: `TemplateSerializer`, `TemplateValidator`, `TemplateIds`, `StyleKeyCatalog`, `PrefsStyleValueStore`, `StyleKeys.ACTIVE_TEMPLATE_ID`.
- Produces:
  - `data class TemplateLoadResult(val templates: List<StyleTemplate>, val errors: List<String>)`
  - `data class ImportResult(val template: StyleTemplate?, val errors: List<String>, val warnings: List<String>) { val success: Boolean get() = template != null }`
  - `class TemplateRepository(filesDir: File, assetNames: () -> List<String>, readAsset: (String) -> String, device: () -> DeviceProfile = ..., capabilities: StyleCapabilities = StyleCapabilities(), store: StyleValueStore = PrefsStyleValueStore())` with:
    - `constructor(context: Context)`
    - `fun loadAll(): TemplateLoadResult`
    - `fun saveUser(template: StyleTemplate): StyleTemplate`
    - `fun snapshotCurrent(name: String): StyleTemplate`
    - `fun importJson(json: String): ImportResult`
    - `fun exportJson(template: StyleTemplate): String`
    - `fun deleteUser(id: String): Boolean`
    - `fun markActive(id: String)`, `fun clearActive()`, `fun activeId(): String?`

- [ ] **Step 1: Write the failing repository test**

```kotlin
package com.sevtinge.hypercraft.hooker.systemui.template

import com.sevtinge.hypercraft.libhook.rules.systemui.style.DeviceProfile
import com.sevtinge.hypercraft.libhook.rules.systemui.style.StyleKeys
import com.sevtinge.hypercraft.libhook.rules.systemui.style.StyleTemplate
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class TemplateRepositoryTest {
    @get:Rule val tmp = TemporaryFolder()

    private lateinit var filesDir: File
    private lateinit var assets: MutableMap<String, String>

    private val builtInJson = """
        {"schema":1,"id":"builtin.sample","name":"Sample","palette":{"accent":"#123456"},
         "values":{"system_ui_statusbar_clock_style":2}}
    """.trimIndent()

    private fun repository() = TemplateRepository(
        filesDir = filesDir,
        assetNames = { assets.keys.toList() },
        readAsset = { assets.getValue(it) },
        device = { DeviceProfile(4.0f, 35) },
    )

    @Before fun setUp() {
        filesDir = File(tmp.root, "style_templates")
        assets = mutableMapOf("sample.json" to builtInJson)
    }

    @Test fun loadsBuiltInsAndUsers() {
        repository().saveUser(StyleTemplate(schema = 1, id = "user.1", name = "Mine", values = mapOf(StyleKeys.SYSTEM_UI_STATUSBAR_CLOCK_STYLE to 1)))
        val result = repository().loadAll()
        assertEquals(listOf("builtin.sample", "user.1"), result.templates.map { it.id })
        assertTrue(result.errors.isEmpty())
    }

    @Test fun brokenUserFileDoesNotHideTheRest() {
        repository().saveUser(StyleTemplate(schema = 1, id = "user.1", name = "Mine", values = mapOf(StyleKeys.SYSTEM_UI_STATUSBAR_CLOCK_STYLE to 1)))
        File(filesDir, "user.broken.json").writeText("{ not json")
        val result = repository().loadAll()
        assertEquals(listOf("builtin.sample", "user.1"), result.templates.map { it.id })
        assertEquals(1, result.errors.size)
        assertTrue(result.errors.single().contains("user.broken.json"))
    }

    @Test fun unreadableAssetDoesNotHideTheRest() {
        assets["bad.json"] = "{ not json"
        val result = repository().loadAll()
        assertEquals(listOf("builtin.sample"), result.templates.map { it.id })
        assertEquals(1, result.errors.size)
        assertTrue(result.errors.single().contains("bad.json"))
    }

    @Test fun saveUserWritesAFileThatLoadsBack() {
        val saved = repository().saveUser(StyleTemplate(schema = 1, id = "user.9", name = "Saved", values = mapOf(StyleKeys.SYSTEM_UI_STATUSBAR_CLOCK_FONT to "serif")))
        assertTrue(File(filesDir, "${saved.id}.json").exists())
        assertEquals("serif", repository().loadAll().templates.last().values[StyleKeys.SYSTEM_UI_STATUSBAR_CLOCK_FONT])
    }

    @Test fun importRejectsUnknownKeys() {
        val result = repository().importJson("""{"schema":1,"id":"user.x","name":"X","values":{"system_ui_bogus":true}}""")
        assertFalse(result.success)
        assertTrue(result.errors.single().contains("system_ui_bogus"))
        assertFalse(filesDir.listFiles().orEmpty().any { it.name.startsWith("user.") })
    }

    @Test fun importingTheSameTemplateTwiceGetsFreshIds() {
        val json = """{"schema":1,"id":"user.fixed","name":"Dup","values":{"system_ui_statusbar_clock_style":1}}"""
        val first = repository().importJson(json).template!!
        val second = repository().importJson(json).template!!
        assertEquals("user.fixed", first.id)
        assertNotEquals(first.id, second.id)
        assertEquals(2, repository().loadAll().templates.count { it.name == "Dup" })
    }

    @Test fun deleteUserRemovesTheFile() {
        val saved = repository().saveUser(StyleTemplate(schema = 1, id = "user.2", name = "Temp", values = mapOf(StyleKeys.SYSTEM_UI_STATUSBAR_CLOCK_STYLE to 1)))
        assertTrue(repository().deleteUser(saved.id))
        assertNull(repository().loadAll().templates.firstOrNull { it.id == saved.id })
    }

    @Test fun exportJsonRoundTrips() {
        val repository = repository()
        val template = repository.importJson("""{"schema":1,"id":"user.e","name":"E","values":{"system_ui_statusbar_clock_style":2}}""").template!!
        val reparsed = com.sevtinge.hypercraft.libhook.rules.systemui.style.TemplateSerializer.parse(repository.exportJson(template))
        assertEquals(2, reparsed.values[StyleKeys.SYSTEM_UI_STATUSBAR_CLOCK_STYLE])
    }
}
```

- [ ] **Step 2: Run the test to verify it fails**

Run: `./gradlew :library:core:testDebugUnitTest --tests '*TemplateRepositoryTest*' --offline`
Expected: compilation failure — `TemplateRepository` unresolved.

- [ ] **Step 3: Implement `TemplateRepository.kt`**

Rules the implementation must follow:
- `loadAll`: list assets from `assetNames()`, filter `.json`, and `runCatching` each read+parse; failures become `"<name>: <message>"` entries in `errors` and never throw. Then scan `filesDir` for `*.json` (skip `*.tmp`), same per-file error policy. Sort built-ins by id, users by `name.lowercase()`.
- `saveUser`: force `source = USER`; id via `TemplateIds.forImport(template.id, allIds(), System.currentTimeMillis())`; create `filesDir`; write `TemplateSerializer.serialize(saved, includeLegacyFields = true)` to `<id>.json.tmp`, then rename onto `<id>.json` (delete the target first if rename fails); return the saved template.
- `snapshotCurrent(name)`: read every `StyleKeyCatalog.ALL` key from `store`, build `StyleTemplate(id = "user.<now>", name = name, author = "You", source = USER)`. `store` defaults to `PrefsStyleValueStore()`; `PrefsStyleValueStore` must do no Android work in its constructor (only call `PrefsBridge` inside methods), so unit tests can construct the repository on the JVM.
- `importJson`: parse (catch `TemplateParseException` → `ImportResult(null, listOf(message), emptyList())`), validate with `device()`/`capabilities`; errors → return them; otherwise reidentify through `saveUser`, return `ImportResult(saved, emptyList(), validation.warnings.map { it.message })`. Import never applies and never writes preferences.
- `deleteUser`: only when `TemplateIds.isUser(id)`; delete `<id>.json`; return whether a file was removed.
- `markActive`/`clearActive`/`activeId` use `PrefsBridge.putString/removeByApp/getString` with `StyleKeys.ACTIVE_TEMPLATE_ID` (empty string → `null`).
- The `Context` secondary constructor wires `File(context.filesDir, "style_templates")`, `context.assets.list("style_templates")` (null-safe → empty list), `context.assets.open("style_templates/$name").bufferedReader().use { it.readText() }`, and `DeviceProfile(getHyperOSVersion(), getAndroidVersion())` imported from `com.sevtinge.hypercraft.libhook.utils.api.DeviceHelper.System`.

- [ ] **Step 4: Run the repository test to verify it passes**

Run: `./gradlew :library:core:testDebugUnitTest --tests '*TemplateRepositoryTest*' --offline`
Expected: PASS (8 tests).

- [ ] **Step 5: Commit**

```bash
git add library/core/src/main/java/com/sevtinge/hypercraft/hooker/systemui/template/TemplateRepository.kt \
  library/core/src/test/java/com/sevtinge/hypercraft/hooker/systemui/template/TemplateRepositoryTest.kt
git commit -m "feat(style): add template repository with import/export"
```

### Task 7: Gallery screen renders templates

**Files:**
- Modify: `library/core/src/main/res/values/strings.xml` (`style_template_gallery`, `style_template_gallery_desc`)
- Modify: `app/src/main/res/values/strings.xml` (gallery strings below)
- Create: `app/src/main/res/layout/fragment_template_gallery.xml`
- Create: `app/src/main/res/layout/item_template_card.xml`
- Create: `app/src/main/res/values/styles_template.xml`
- Create: `app/src/main/res/values/colors_template.xml`
- Create: `app/src/main/res/values-night/colors_template.xml`
- Create: `app/src/main/res/drawable/bg_template_tag.xml`
- Create: `app/src/main/res/drawable/bg_template_filter.xml`
- Create: `app/src/main/res/color/template_filter_text.xml`
- Create: `app/src/main/java/com/sevtinge/hypercraft/style/TemplatePreviewView.kt`
- Create: `app/src/main/java/com/sevtinge/hypercraft/style/TemplateCardAdapter.kt`
- Create: `app/src/main/java/com/sevtinge/hypercraft/style/TemplateGalleryFragment.kt`

**Interfaces:**
- Consumes: `TemplateRepository.loadAll()`, `TemplateLoadResult`, `StyleTemplate`, `StyleTemplate.categories()`, `StyleCategory`.
- Produces:
  - `TemplateCardItem(val template: StyleTemplate, val active: Boolean, val supported: Boolean)`
  - `TemplateCardAdapter(onApply: (StyleTemplate) -> Unit, onMore: (View, StyleTemplate) -> Unit)` with `fun submit(items: List<TemplateCardItem>)`
  - `TemplatePreviewView(context, attrs)` with `fun setPalette(accent: Int, surface: Int)`
  - `TemplateGalleryFragment` — public no-arg fragment, hosted by FQCN from the hub.

- [ ] **Step 1: Add strings**

Core (`library/core/src/main/res/values/strings.xml`):
```xml
<string name="style_template_gallery">Template gallery</string>
<string name="style_template_gallery_desc">Apply a complete style in one step</string>
```

App (`app/src/main/res/values/strings.xml`):
```xml
<string name="template_filter_all">All</string>
<string name="template_filter_status_bar">Status bar</string>
<string name="template_filter_quick_settings">Quick settings</string>
<string name="template_filter_volume">Volume</string>
<string name="template_filter_notifications">Notifications</string>
<string name="template_empty">No templates yet. Save your current style or import a template file.</string>
<string name="template_active">Active</string>
<string name="template_apply">Apply</string>
<string name="template_unsupported">Requires a newer HyperOS</string>
<string name="template_load_errors">%1$d template files could not be read</string>
<string name="template_author_by">by %1$s</string>
<string name="template_more">More actions</string>
```

Then run `python3 scripts/sync_strings.py` and `python3 scripts/sync_strings.py --base library/core/src/main/res/values --locales library/core/src/main/res`.

- [ ] **Step 2: Create the layout resources**

`fragment_template_gallery.xml`: vertical `LinearLayout` (match/match, `android:orientation="vertical"`), containing:
1. `HorizontalScrollView` (`scrollbars="none"`, height `wrap_content`) with a horizontal `LinearLayout` `@+id/template_filter_container` (padding 12dp horizontal, 8dp vertical).
2. `FrameLayout` (weight 1) with `androidx.recyclerview.widget.RecyclerView` `@+id/template_list` (`clipToPadding="false"`, padding 12dp) and a centered `TextView` `@+id/template_empty` (text `@string/template_empty`, color `?itemViewSummaryTextColor`, padding 32dp, `visibility="gone"`).

`item_template_card.xml`: root `fan.cardview.HyperCardView` `style="@style/TemplateCard"`, margins 6dp vertical. Inside a vertical `LinearLayout` (padding 16dp) with:
- `TextView` `@+id/template_name` (`?itemViewTitleTextColor`, textSize 17sp, textStyle bold)
- `TextView` `@+id/template_author` (`?itemViewSummaryTextColor`, textSize 13sp)
- `<com.sevtinge.hypercraft.style.TemplatePreviewView>` `@+id/template_preview` (height 72dp, top margin 12dp)
- `TextView` `@+id/template_tags` (single line, ellipsize end, `?itemViewSummaryTextColor`, textSize 12sp, `@drawable/bg_template_tag` background, padding 8dp/3dp — wrap in a horizontal `LinearLayout` with `wrap_content` width so the background hugs the text)
- horizontal `LinearLayout` (gravity end): `TextView` `@+id/template_active_badge` (text `@string/template_active`, `visibility="gone"`), plain `Button` `@+id/template_apply` (text `@string/template_apply`), `ImageButton` `@+id/template_more` (`@android:drawable/ic_menu_more`, 40dp, contentDescription `@string/template_more`).

There is no `Widget.Miui.Button` in this repo, so use a plain `<Button>`; the MiuiX theme styles it. `styles_template.xml` defines `TemplateCard` with parent `HyperCardView.DayNight.NoShadow`, `cardBackgroundColor` `@color/my_card_bg_color`, `cardCornerRadius` 24dp, `cardElevation` 0dp.

`colors_template.xml` (both `values` and `values-night`) defines two colors: `template_chip_bg` (`#99FFFFFF` light, `#1FFFFFFF` night) and `template_chip_bg_selected` (`#3478F6`, same in both). Do not use `preferenceCategoryBackground` (not declared in this repo) or `?colorPrimary` (resolves to an Android material primary, not the MiuiX accent).

`bg_template_tag.xml`: `<shape>` with `<solid android:color="@color/template_chip_bg"/>` and `<corners android:radius="99dp"/>`.
`bg_template_filter.xml`: `<selector>` — a `state_selected` item with `<solid android:color="@color/template_chip_bg_selected"/>` and a default item with `<solid android:color="@color/template_chip_bg"/>`; both items need `<corners android:radius="99dp"/>`. Chip padding is set in code (`setPadding`) in dp, not in the drawable.
`app/src/main/res/color/template_filter_text.xml`: `<selector>` — white (`#FFFFFFFF`) when `state_selected`, `?itemViewTitleTextColor` otherwise; chips use `android:textColor="@color/template_filter_text"`.

- [ ] **Step 3: Implement `TemplatePreviewView`**

`class TemplatePreviewView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : View(context, attrs)`, field `setPalette(accent: Int, surface: Int)` (invalidates). `onDraw` scales by `resources.displayMetrics.density` and paints, in order: a rounded surface rect (`surface`, corner 12dp); the text `"9:41"` (accent, 14sp, top-left 12dp); three rounded squares (accent at 90% alpha, 16dp, 6dp gap, centred vertically); a capsule (accent at 40% alpha, width 60% height 8dp, near the bottom) with a filled portion (accent, 55% width). No text layout caches needed; the strings are fixed.

- [ ] **Step 4: Implement `TemplateCardAdapter`**

`RecyclerView.Adapter<TemplateCardAdapter.Holder>` with `submit(items)` calling `notifyDataSetChanged()` (list sizes are small). `onCreateViewHolder` inflates `R.layout.item_template_card`. `onBindViewHolder`:
- name: resolve `template.nameKey` with `itemView.resources.getIdentifier(nameKey, "string", itemView.context.packageName)`, fall back to `template.name` when the id is 0.
- author: `itemView.context.getString(R.string.template_author_by, template.author)`.
- tags: `template.tags.joinToString(" · ")`, hide the row when empty.
- preview: `setPalette(template.palette["accent"] ?: 0xFF3478F6.toInt(), template.palette["surface"] ?: 0xFF1B1B1F.toInt())`.
- active badge: visible when `active`.
- apply button: when `supported` → text `@string/template_apply`, enabled, alpha 1.0, click calls `onApply(template)`; when not supported → text `@string/template_unsupported`, disabled, alpha 0.5. Set both text and enabled state on every bind.
- overflow: click calls `onMore(view, template)`.

- [ ] **Step 5: Implement `TemplateGalleryFragment`**

Extends `fan.appcompat.app.Fragment`; public no-arg constructor. Fields: `repository by lazy { TemplateRepository(requireContext()) }`, `executor = Executors.newSingleThreadExecutor()`, `loaded = TemplateLoadResult(emptyList(), emptyList())`, `selectedCategory: StyleCategory?`, `adapter`.

- `onCreate`: `setHasOptionsMenu(true)`.
- `onInflateView`: inflate `R.layout.fragment_template_gallery`.
- `onViewInflated`: `getActionBar()?.setTitle(com.sevtinge.hypercraft.core.R.string.style_template_gallery)`; set up `RecyclerView` (androidx) with `LinearLayoutManager` and the adapter (both callbacks are no-op stubs in this task: `onApply = { }`, `onMore = { _, _ -> }`); build filter chips into `template_filter_container`: one `TextView` per entry of `listOf(null to R.string.template_filter_all, STATUS_BAR to ..., QUICK_SETTINGS to ..., VOLUME to ..., NOTIFICATIONS to ...)`, background `@drawable/bg_template_filter`, textColor `@color/template_filter_text`, `setPadding(dp(12), dp(6), dp(12), dp(6))`, click sets `selectedCategory` and calls `render()`; call `reload()`.
- `reload()`: `executor.execute { val result = repository.loadAll(); view?.post { loaded = result; render() } }`.
- `render()`: visible list = `loaded.templates.filter { selectedCategory == null || it.categories().contains(selectedCategory) }`; map to `TemplateCardItem(template, active = template.id == repository.activeId(), supported = template.minHyperOS == null || template.minHyperOS <= getHyperOSVersion())` where `getHyperOSVersion()` is imported from `com.sevtinge.hypercraft.libhook.utils.api.DeviceHelper.System`; `adapter.submit(items)`; `template_empty.visibility = if (items.isEmpty()) View.VISIBLE else View.GONE`; update chip `isSelected` states; if `loaded.errors.isNotEmpty()` show a toast `getString(R.string.template_load_errors, loaded.errors.size)` once per load and log each error with `AndroidLog.w`.
- `onDestroyView`: `executor.shutdownNow()`.

- [ ] **Step 6: Build and smoke-check**

Run: `./gradlew :app:assembleDebug --offline`
Expected: BUILD SUCCESSFUL.

- [ ] **Step 7: Commit**

```bash
git add app/src/main/res/values/strings.xml app/src/main/res/layout/fragment_template_gallery.xml \
  app/src/main/res/layout/item_template_card.xml app/src/main/res/values/styles_template.xml \
  app/src/main/res/values/colors_template.xml app/src/main/res/values-night/colors_template.xml \
  app/src/main/res/drawable/bg_template_tag.xml app/src/main/res/drawable/bg_template_filter.xml \
  app/src/main/res/color/template_filter_text.xml \
  app/src/main/java/com/sevtinge/hypercraft/style/TemplatePreviewView.kt \
  app/src/main/java/com/sevtinge/hypercraft/style/TemplateCardAdapter.kt \
  app/src/main/java/com/sevtinge/hypercraft/style/TemplateGalleryFragment.kt \
  library/core/src/main/res/values/strings.xml app/src/main/res/values-*
git commit -m "feat(style): add template gallery screen"
```

### Task 8: Apply a template with confirmation and rollback

**Files:**
- Modify: `app/src/main/java/com/sevtinge/hypercraft/style/TemplateGalleryFragment.kt`
- Modify: `app/src/main/res/values/strings.xml`

**Interfaces:**
- Consumes: `TemplateValidator.validate`, `TemplateApplier.plan/apply`, `PrefsStyleValueStore`, `DialogHelper.showRestartDialog`, `TemplateRepository.markActive`.
- Produces: working Apply action on every card plus the Active badge refresh.

- [ ] **Step 1: Add strings**

```xml
<string name="template_error_title">Cannot apply template</string>
<string name="template_apply_confirm_title">Apply %1$s?</string>
<string name="template_apply_confirm_message">%1$d settings will change.</string>
<string name="template_apply_warnings">Warnings:\n%1$s</string>
<string name="template_no_changes">This template is already applied.</string>
<string name="template_apply_done">%1$d settings applied. Restart SystemUI to see the result.</string>
<string name="template_apply_failed">Apply failed: %1$s</string>
<string name="template_apply_blocked">This template needs a newer HyperOS.</string>
<string name="template_ok">OK</string>
```

Run `python3 scripts/sync_strings.py`.

- [ ] **Step 2: Implement the apply flow**

`requestApply(template)`:
1. If not supported (`minHyperOS` newer than the device), toast `template_apply_blocked` and return.
2. `executor.execute`: `val validation = TemplateValidator(capabilities).validate(template, deviceProfile())`; if `!validation.isApplicable` → post `showIssues(validation.errors)`; else `val plan = TemplateApplier(PrefsStyleValueStore()).plan(validation.normalizedValues)`; post `confirmApply(template, validation, plan)`.
3. `confirmApply`: if `plan.changes.isEmpty()` → toast `template_no_changes`; else build the message with `template_apply_confirm_message` + optional `template_apply_warnings` (warnings joined with `"\n• "`), `AlertDialog` title `template_apply_confirm_title` with the template name, positive button `template_apply` → `executor.execute { val result = TemplateApplier(PrefsStyleValueStore()).apply(plan); view?.post { onApplied(template, result) } }`.
4. `onApplied`: on `success` → `repository.markActive(template.id)`, `reload()`, toast `getString(R.string.template_apply_done, result.appliedCount)`, then `DialogHelper.showRestartDialog(requireActivity(), "com.android.systemui")`; on failure → `showIssues(listOf(result.failure))`.
5. `showIssues(messages: List<String>)`: single `AlertDialog` titled `template_error_title`, message `messages.joinToString("\n• ")`, positive `template_ok`.

`capabilities` is `StyleCapabilities()` in M1 (both experimental features off) and `deviceProfile()` is `DeviceProfile(getHyperOSVersion(), getAndroidVersion())` using the same `com.sevtinge.hypercraft.libhook.utils.api.DeviceHelper.System` import. Both are private helpers in the fragment.

Every UI callback must re-check `isAdded`/`view != null` before touching views (the executor may finish after the fragment is detached).

- [ ] **Step 3: Build**

Run: `./gradlew :app:assembleDebug --offline`
Expected: BUILD SUCCESSFUL.

- [ ] **Step 4: Manual device check (documented in the commit message)**

On a HyperOS 4 device: open Style → Template gallery → Apply Material → confirm the dialog count, restart SystemUI, verify clock/battery/volume in the Style hub. Then apply a template with `minHyperOS: 9.0` (temporary local file) and confirm the blocked toast and that no preference changed.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/com/sevtinge/hypercraft/style/TemplateGalleryFragment.kt app/src/main/res/values/strings.xml app/src/main/res/values-*
git commit -m "feat(style): apply templates with confirmation and rollback"
```

### Task 9: Save, import, export and delete

**Files:**
- Create: `app/src/main/res/menu/menu_template_gallery.xml`
- Modify: `app/src/main/java/com/sevtinge/hypercraft/style/TemplateGalleryFragment.kt`
- Modify: `app/src/main/res/values/strings.xml`

**Interfaces:**
- Consumes: `TemplateRepository.snapshotCurrent/saveUser/importJson/exportJson/deleteUser/clearActive`.
- Produces: toolbar overflow actions (Save current, Import) and per-card Export/Delete.

- [ ] **Step 1: Add strings**

```xml
<string name="template_save_current">Save current as template</string>
<string name="template_import">Import template</string>
<string name="template_export">Export</string>
<string name="template_delete">Delete</string>
<string name="template_delete_confirm_title">Delete template</string>
<string name="template_delete_confirm_message">Delete “%1$s”? This cannot be undone.</string>
<string name="template_deleted">Template deleted</string>
<string name="template_saved">Template saved. Choose where to export it.</string>
<string name="template_imported">Template imported</string>
<string name="template_import_warnings">Imported with warnings</string>
<string name="template_name_hint">Template name</string>
<string name="template_default_name">My style</string>
<string name="template_name_required">Enter a template name</string>
<string name="template_export_failed">Could not write the export file</string>
```

Run `python3 scripts/sync_strings.py`.

- [ ] **Step 2: Add the menu**

`menu_template_gallery.xml`: two items, both `android:showAsAction="never"` — `@+id/template_save_current` (title `@string/template_save_current`) and `@+id/template_import` (title `@string/template_import`).

In the fragment: `onCreateOptionsMenu` inflates this menu; `onOptionsItemSelected` dispatches the two ids, else `super`.

- [ ] **Step 3: Implement save current**

1. Show an `AlertDialog` with a single-line `EditText` (hint `template_name_hint`, text `template_default_name`) and positive button `template_save_current`.
2. On positive: `val name = editText.text.toString().trim()`; blank → toast `template_name_required` and stop.
3. `executor.execute { val saved = repository.saveUser(repository.snapshotCurrent(name)); repository.clearActive(); view?.post { pendingExport = saved; reload(); toast(R.string.template_saved); launchExportDocument(saved) } }`. Saving a snapshot clears the Active marker: the stored style is new, so the previously applied template no longer describes the device.
4. `launchExportDocument(template)` starts `ACTION_CREATE_DOCUMENT` (`application/json`, `EXTRA_TITLE = "hypercraft_<sanitized name>.json"`, sanitize with `Regex("[^A-Za-z0-9_-]")` → `_`), request code `REQ_EXPORT_CURRENT = 3002`, and stores `pendingExport`.
5. `onActivityResult` for `REQ_EXPORT_CURRENT`: on `RESULT_OK` with a uri, `executor.execute { runCatching { contentResolver.openOutputStream(uri)!!.bufferedWriter().use { it.write(repository.exportJson(pendingExport!!)) } }.onFailure { view?.post { toast(R.string.template_export_failed) } } }`; always clear `pendingExport`.

- [ ] **Step 4: Implement import**

1. Toolbar `template_import` → intent `ACTION_OPEN_DOCUMENT`, `CATEGORY_OPENABLE`, type `application/json`; when `intent.resolveActivity(packageManager) == null`, switch to `*/*`; request `REQ_IMPORT = 3001`.
2. `onActivityResult` for `REQ_IMPORT`: read the uri on the executor (`contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }`, null → treat as empty), call `repository.importJson`, then post:
   - `!success` → `showIssues(result.errors)`.
   - success and warnings empty → toast `template_imported`, `reload()`.
   - success with warnings → `AlertDialog` titled `template_import_warnings` with the warnings joined by `"\n• "`, positive `template_ok`, and `reload()` on dismiss.
3. Import never applies the template.

- [ ] **Step 5: Implement card overflow (export/delete)**

The adapter's `onMore(view, template)` shows an `AlertDialog` with `setItems`:
- built-in (`TemplateIds.isBuiltIn(template.id)`): only `Export`.
- user template: `Export` and `Delete`.

`Export` → `pendingExport = template` + `launchExportDocument(template)` (same request code `REQ_EXPORT_CURRENT`).
`Delete` → confirmation dialog (`template_delete_confirm_title`, message `template_delete_confirm_message` with the name); positive → `executor.execute { repository.deleteUser(template.id); if (repository.activeId() == template.id) repository.clearActive(); view?.post { toast(R.string.template_deleted); reload() } }`.

- [ ] **Step 6: Build**

Run: `./gradlew :app:assembleDebug --offline`
Expected: BUILD SUCCESSFUL.

- [ ] **Step 7: Commit**

```bash
git add app/src/main/res/menu/menu_template_gallery.xml \
  app/src/main/java/com/sevtinge/hypercraft/style/TemplateGalleryFragment.kt \
  app/src/main/res/values/strings.xml app/src/main/res/values-*
git commit -m "feat(style): save, import, export and delete templates"
```

### Task 10: Hub integration, legacy export removal and docs

**Files:**
- Modify: `library/core/src/main/res/xml/system_ui_style_presets.xml`
- Modify: `library/core/src/main/java/com/sevtinge/hypercraft/hooker/systemui/StylePresetSettings.java`
- Modify: `CHANGELOG.md`
- Modify: `docs/style-features-roadmap.md`

**Interfaces:**
- Consumes: `com.sevtinge.hypercraft.style.TemplateGalleryFragment` (by FQCN string only).
- Produces: a reachable gallery from the Style tab and a single import/export implementation.

- [ ] **Step 1: Add the hub entry**

In `system_ui_style_presets.xml`, make this the first `PreferenceCategory`, before the preset dropdown:

```xml
<PreferenceCategory android:title="@string/style_template_gallery">
    <Preference
        android:fragment="com.sevtinge.hypercraft.style.TemplateGalleryFragment"
        android:summary="@string/style_template_gallery_desc"
        android:title="@string/style_template_gallery" />
</PreferenceCategory>
```

`library/core` keeps compiling without an app class reference; the FQCN is resolved at runtime by `Fragment.instantiate`. Do not add an `app/src/main/res/xml/settings_header.xml` entry (the Style tab is the single entry point; a second header would duplicate it).

- [ ] **Step 2: Remove the old JSON export/import**

In `StylePresetSettings.java`: delete the `Backup` preference wiring in `initPrefs()` (the `prefs_key_style_preset_export` and `prefs_key_style_preset_import` blocks), `startExport`, `startImport`, `onActivityResult`, `writePreset`, `readPreset`, the `REQ_IMPORT`/`REQ_EXPORT`/`MIME_JSON`/`DEFAULT_FILE_NAME` constants, and the now-unused imports (`Intent`, `Uri`, `Activity`, `JSONObject`, `JSONArray`, `BufferedReader`, `InputStreamReader`, `StandardCharsets`, `LinkedHashSet`, `Set`, `Nullable` if unused). Update the class javadoc so it no longer mentions export/import. Keep the preset dropdown listener and `onPreferenceChange`. In the XML, delete the `<PreferenceCategory android:title="@string/backup">` block.

Legacy files still import because `TemplateSerializer` accepts `version: 1` + `values`.

- [ ] **Step 3: Verify the legacy flow is gone but the preset dropdown still works**

Run: `grep -n 'JSONObject\|ACTION_CREATE_DOCUMENT\|ACTION_OPEN_DOCUMENT' library/core/src/main/java/com/sevtinge/hypercraft/hooker/systemui/StylePresetSettings.java`
Expected: no matches.

- [ ] **Step 4: Run the full verification**

```bash
./gradlew :library:libhook:testDebugUnitTest :library:core:testDebugUnitTest :app:assembleDebug --offline
```
Expected: BUILD SUCCESSFUL, all unit tests pass.

- [ ] **Step 5: Run detekt and record the toolchain caveat**

Run: `./gradlew detektCheck --offline`
Expected on this workstation: FAILS with `Invalid value (25) passed to --jvm-target` — a pre-existing `jvmToolchain = 25` vs detekt-plugin incompatibility, unrelated to this change. Do not change the toolchain or detekt config in this plan; note the failure in the PR description. If the task runs on a machine where detekt works, fix any new-code findings instead.

- [ ] **Step 6: Update docs**

- `CHANGELOG.md` under the unreleased section: "Added a style template engine and template gallery (apply, save, import, export, delete)".
- `docs/style-features-roadmap.md`: under Phase 4 mark "Style presets (save/load/share)" as done for M1; leave live preview and per-app overrides open.

- [ ] **Step 7: Manual device matrix**

On HyperOS 3 and HyperOS 4: open Style → Template gallery; apply each built-in and restart SystemUI; save the current style, export it, delete the user template, re-import the exported file, and verify the values return; disable LSPosed scope and confirm no crash; reopen and confirm no duplicate cards.

- [ ] **Step 8: Commit**

```bash
git add library/core/src/main/res/xml/system_ui_style_presets.xml \
  library/core/src/main/java/com/sevtinge/hypercraft/hooker/systemui/StylePresetSettings.java \
  CHANGELOG.md docs/style-features-roadmap.md library/core/src/main/res/values-*
git commit -m "feat(style): expose template gallery from style hub"
```

---

## M1 Acceptance Checklist

- [ ] Five built-ins load from assets and validate cleanly.
- [ ] Applying a template writes only changed keys, atomically, with rollback on failure.
- [ ] Invalid or unknown values are rejected with a readable message; nothing is written.
- [ ] Save current, import (including the legacy `version: 1` format), export and delete all work.
- [ ] Importing twice yields distinct `user.*` ids.
- [ ] The gallery is reachable from Style and shows the Active badge.
- [ ] `:library:libhook:testDebugUnitTest`, `:library:core:testDebugUnitTest` and `:app:assembleDebug` pass.
- [ ] Clock/QS/Notification hooks are untouched (M2–M4).




