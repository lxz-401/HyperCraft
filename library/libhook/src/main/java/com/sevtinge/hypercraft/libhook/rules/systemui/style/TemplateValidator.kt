/*
 * This file is part of HyperCraft.
 *
 * HyperCraft is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as
 * published by the Free Software Foundation, either version 3 of the
 * License.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU Affero General Public License for more details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 *
 * Copyright (C) 2023-2026 HyperCraft Contributions
 */
package com.sevtinge.hypercraft.libhook.rules.systemui.style

/** The device a template is validated against. */
data class DeviceProfile(val hyperOSVersion: Float, val androidSdk: Int)

/**
 * Runtime capabilities probed on the device. Features that are not supported
 * are not applied; templates that use them only emit a warning.
 */
data class StyleCapabilities(
    val clockPositionSupported: Boolean = false,
    val notificationBlurSupported: Boolean = false,
)

/** How serious a [TemplateIssue] is: an error blocks apply, a warning does not. */
enum class Severity { ERROR, WARNING }

/** One problem found while validating a template. [key] is null for file-level issues. */
data class TemplateIssue(val key: String?, val message: String, val severity: Severity)

/**
 * Result of validating a template: the template itself, the values that may be
 * applied after type normalization, clamping and conflict removal, plus every
 * issue found.
 */
data class TemplateValidation(
    val template: StyleTemplate,
    val normalizedValues: Map<String, Any>,
    val errors: List<TemplateIssue>,
    val warnings: List<TemplateIssue>,
) {
    val isApplicable: Boolean get() = errors.isEmpty()
}

/**
 * Validates a [StyleTemplate] before it is applied.
 *
 * The validator is pure Kotlin and never touches preferences or Android APIs,
 * so it runs on a plain JVM. Values that fail validation are dropped; values
 * that only need a warning are clamped or dropped according to the conflict
 * rules from the design spec. Errors always win: an erroring template reports
 * [TemplateValidation.isApplicable] as false.
 */
class TemplateValidator(private val capabilities: StyleCapabilities = StyleCapabilities()) {
    /**
     * Validates [template] against [device].
     *
     * When [category] is non-null only catalogued keys owned by that category
     * are normalized, so a section-scoped apply can never change another
     * section's settings (and a broken value elsewhere cannot block it).
     */
    fun validate(
        template: StyleTemplate,
        device: DeviceProfile,
        category: StyleCategory? = null,
    ): TemplateValidation {
        val errors = mutableListOf<TemplateIssue>()
        val warnings = mutableListOf<TemplateIssue>()
        val normalized = LinkedHashMap<String, Any>()

        validateIdentity(template, device, errors)
        normalizeValues(template, normalized, errors, category)
        clampRanges(normalized, warnings)
        applyCapabilityGates(normalized, warnings)
        applyConflictRules(normalized, warnings)

        return TemplateValidation(
            template = template,
            normalizedValues = normalized,
            errors = errors,
            warnings = warnings,
        )
    }

    private fun validateIdentity(
        template: StyleTemplate,
        device: DeviceProfile,
        errors: MutableList<TemplateIssue>,
    ) {
        if (template.schema != TemplateSerializer.SCHEMA_VERSION) {
            errors += TemplateIssue(null, "unsupported schema ${template.schema}", Severity.ERROR)
        }
        if (!TemplateIds.isSafe(template.id)) {
            errors += TemplateIssue(null, "invalid template id", Severity.ERROR)
        }
        if (template.name.isBlank()) {
            errors += TemplateIssue(null, "missing template name", Severity.ERROR)
        }
        val minHyperOS = template.minHyperOS
        if (minHyperOS != null && minHyperOS > device.hyperOSVersion) {
            errors += TemplateIssue(null, "requires HyperOS $minHyperOS", Severity.ERROR)
        }
    }

    private fun normalizeValues(
        template: StyleTemplate,
        normalized: MutableMap<String, Any>,
        errors: MutableList<TemplateIssue>,
        category: StyleCategory?,
    ) {
        template.values.forEach { (key, raw) ->
            val spec = StyleKeyCatalog.find(key)
            if (spec == null) {
                errors += TemplateIssue(key, "unknown key", Severity.ERROR)
                return@forEach
            }
            if (category != null && spec.category != category) return@forEach
            val value = normalize(spec, raw)
            if (value == null) {
                errors += TemplateIssue(key, "expected ${spec.type}", Severity.ERROR)
                return@forEach
            }
            val allowed = spec.allowed
            if (allowed != null && value is String && value !in allowed) {
                errors += TemplateIssue(key, "not allowed", Severity.ERROR)
                return@forEach
            }
            normalized[key] = value
        }
    }

    /** Returns the value stored for [spec], or null when [raw] has the wrong type. */
    private fun normalize(spec: StyleKeySpec, raw: Any): Any? {
        return when (spec.type) {
            StyleValueType.BOOLEAN -> raw as? Boolean
            StyleValueType.INT -> raw as? Int
            StyleValueType.FLOAT -> when (raw) {
                is Int -> raw.toFloat()
                is Long -> raw.toFloat()
                is Float -> raw
                is Double -> raw.toFloat()
                else -> null
            }
            StyleValueType.STRING -> raw as? String
            StyleValueType.STRING_SET -> {
                val set = raw as? Set<*> ?: return null
                if (set.all { it is String }) set.mapTo(LinkedHashSet()) { it as String } else null
            }
        }
    }

    private fun clampRanges(normalized: MutableMap<String, Any>, warnings: MutableList<TemplateIssue>) {
        normalized.keys.toList().forEach { key ->
            val spec = StyleKeyCatalog.find(key) ?: return@forEach
            val min = spec.min ?: return@forEach
            val max = spec.max ?: return@forEach
            val number = normalized[key] as? Number ?: return@forEach
            val value = number.toDouble()
            val clamped = when {
                value < min.toDouble() -> min.toDouble()
                value > max.toDouble() -> max.toDouble()
                else -> return@forEach
            }
            val newValue: Any = if (spec.type == StyleValueType.INT) clamped.toInt() else clamped.toFloat()
            normalized[key] = newValue
            warnings += TemplateIssue(key, "clamped to $newValue", Severity.WARNING)
        }
    }

    private fun applyCapabilityGates(
        normalized: MutableMap<String, Any>,
        warnings: MutableList<TemplateIssue>,
    ) {
        if (!capabilities.clockPositionSupported && normalized.containsKey(StyleKeys.SYSTEM_UI_STATUSBAR_CLOCK_POSITION)) {
            normalized.remove(StyleKeys.SYSTEM_UI_STATUSBAR_CLOCK_POSITION)
            warnings += TemplateIssue(
                StyleKeys.SYSTEM_UI_STATUSBAR_CLOCK_POSITION,
                "clock position is not supported on this device",
                Severity.WARNING,
            )
        }
        if (!capabilities.notificationBlurSupported &&
            normalized[StyleKeys.SYSTEM_UI_NOTIFICATION_CARD_BLUR] == true
        ) {
            normalized.remove(StyleKeys.SYSTEM_UI_NOTIFICATION_CARD_BLUR)
            warnings += TemplateIssue(
                StyleKeys.SYSTEM_UI_NOTIFICATION_CARD_BLUR,
                "notification blur is not supported on this device",
                Severity.WARNING,
            )
        }
    }

    private fun applyConflictRules(
        normalized: MutableMap<String, Any>,
        warnings: MutableList<TemplateIssue>,
    ) {
        dropShowAmPmForTwentyFourHourClock(normalized, warnings)
        warnAboutVolumeGeometry(normalized, warnings)
        dropAlphaForTransparentCard(normalized, warnings)
    }

    private fun dropShowAmPmForTwentyFourHourClock(
        normalized: MutableMap<String, Any>,
        warnings: MutableList<TemplateIssue>,
    ) {
        if (normalized[StyleKeys.SYSTEM_UI_STATUSBAR_CLOCK_SHOW_AM_PM] != true) return
        val format = normalized[StyleKeys.SYSTEM_UI_STATUSBAR_CLOCK_EDITOR_S] as? String
            ?: normalized[StyleKeys.SYSTEM_UI_STATUSBAR_CLOCK_EDITOR_B] as? String
            ?: return
        if (!format.contains('H')) return
        normalized.remove(StyleKeys.SYSTEM_UI_STATUSBAR_CLOCK_SHOW_AM_PM)
        warnings += TemplateIssue(
            StyleKeys.SYSTEM_UI_STATUSBAR_CLOCK_SHOW_AM_PM,
            "24-hour clock format ignores AM/PM",
            Severity.WARNING,
        )
    }

    private fun warnAboutVolumeGeometry(
        normalized: MutableMap<String, Any>,
        warnings: MutableList<TemplateIssue>,
    ) {
        if (normalized[StyleKeys.SYSTEM_UI_VOLUME_USE_CUSTOM_GEOMETRY] != true) return
        val preset = normalized[StyleKeys.SYSTEM_UI_VOLUME_STYLE_PRESET] as? String ?: return
        if (preset == "custom") return
        warnings += TemplateIssue(
            StyleKeys.SYSTEM_UI_VOLUME_USE_CUSTOM_GEOMETRY,
            "custom geometry overrides the volume style preset",
            Severity.WARNING,
        )
    }

    private fun dropAlphaForTransparentCard(
        normalized: MutableMap<String, Any>,
        warnings: MutableList<TemplateIssue>,
    ) {
        if (normalized[StyleKeys.SYSTEM_UI_NOTIFICATION_CARD_BG_COLOR] != 0) return
        val alpha = normalized[StyleKeys.SYSTEM_UI_NOTIFICATION_CARD_BG_ALPHA] as? Int ?: return
        if (alpha == 255) return
        normalized.remove(StyleKeys.SYSTEM_UI_NOTIFICATION_CARD_BG_ALPHA)
        warnings += TemplateIssue(
            StyleKeys.SYSTEM_UI_NOTIFICATION_CARD_BG_ALPHA,
            "transparent card background ignores alpha",
            Severity.WARNING,
        )
    }
}
