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

/** Kotlin type a catalogued style value is stored as. */
enum class StyleValueType { BOOLEAN, INT, FLOAT, STRING, STRING_SET }

/** UI area a catalogued style key belongs to. */
enum class StyleCategory { STATUS_BAR, QUICK_SETTINGS, VOLUME, NOTIFICATIONS, SYSTEM }

/**
 * Metadata for one style key: its type, owning category, default value and the
 * constraints used by validation, clamping and export allow-lists.
 *
 * Every catalogued key requires a SystemUI restart to take effect.
 */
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

/**
 * Single source of truth for the style keys a template may carry.
 *
 * The catalog covers the legacy export keys plus the Clock, QS Tile and
 * Notification Card studio keys. Unknown keys are rejected by the validator.
 */
object StyleKeyCatalog {
    val ALL: List<StyleKeySpec> = listOf(
        // Existing status bar keys (spec 6.1)
        StyleKeySpec(
            StyleKeys.SYSTEM_UI_STATUSBAR_CLOCK_ALL_STATUS_ENABLE,
            StyleValueType.BOOLEAN,
            StyleCategory.STATUS_BAR,
            false,
        ),
        StyleKeySpec(
            StyleKeys.SYSTEM_UI_STATUSBAR_CLOCK_STYLE,
            StyleValueType.INT,
            StyleCategory.STATUS_BAR,
            0,
        ),
        StyleKeySpec(
            StyleKeys.SYSTEM_UI_STATUSBAR_CLOCK_COLOR_MODE,
            StyleValueType.INT,
            StyleCategory.STATUS_BAR,
            0,
        ),
        StyleKeySpec(
            StyleKeys.SYSTEM_UI_STATUSBAR_CLOCK_EDITOR_S,
            StyleValueType.STRING,
            StyleCategory.STATUS_BAR,
            "HH:mm",
        ),
        StyleKeySpec(
            StyleKeys.SYSTEM_UI_STATUSBAR_CLOCK_EDITOR_B,
            StyleValueType.STRING,
            StyleCategory.STATUS_BAR,
            "HH:mm",
        ),
        StyleKeySpec(
            StyleKeys.SYSTEM_UI_STATUSBAR_BATTERY_PERCENT_ENABLE,
            StyleValueType.BOOLEAN,
            StyleCategory.STATUS_BAR,
            false,
        ),
        StyleKeySpec(
            StyleKeys.SYSTEM_UI_STATUSBAR_BATTERY_PERCENT_AT_RIGHT,
            StyleValueType.BOOLEAN,
            StyleCategory.STATUS_BAR,
            false,
        ),
        StyleKeySpec(
            StyleKeys.SYSTEM_UI_STATUSBAR_BATTERY_PERCENT_SHOW_SIGN,
            StyleValueType.BOOLEAN,
            StyleCategory.STATUS_BAR,
            true,
        ),
        StyleKeySpec(
            StyleKeys.SYSTEM_UI_STATUSBAR_BATTERY_DETAIL_ENABLE,
            StyleValueType.BOOLEAN,
            StyleCategory.STATUS_BAR,
            false,
        ),
        // Existing volume panel keys (spec 6.1)
        StyleKeySpec(
            StyleKeys.SYSTEM_UI_VOLUME_ONEUI_STYLE,
            StyleValueType.BOOLEAN,
            StyleCategory.VOLUME,
            false,
        ),
        StyleKeySpec(
            StyleKeys.SYSTEM_UI_VOLUME_STYLE_PRESET,
            StyleValueType.STRING,
            StyleCategory.VOLUME,
            "oneui",
            allowed = setOf("oneui", "ios", "pixel", "hyperos", "custom"),
        ),
        StyleKeySpec(
            StyleKeys.SYSTEM_UI_VOLUME_USE_CUSTOM_GEOMETRY,
            StyleValueType.BOOLEAN,
            StyleCategory.VOLUME,
            false,
        ),
        StyleKeySpec(
            StyleKeys.SYSTEM_UI_VOLUME_ONEUI_RADIUS,
            StyleValueType.INT,
            StyleCategory.VOLUME,
            28,
            min = 8,
            max = 50,
        ),
        StyleKeySpec(
            StyleKeys.SYSTEM_UI_VOLUME_SLIDER_WIDTH,
            StyleValueType.INT,
            StyleCategory.VOLUME,
            52,
            min = 36,
            max = 85,
        ),
        StyleKeySpec(
            StyleKeys.SYSTEM_UI_VOLUME_ONEUI_CUSTOM_COLOR,
            StyleValueType.BOOLEAN,
            StyleCategory.VOLUME,
            false,
        ),
        StyleKeySpec(
            StyleKeys.SYSTEM_UI_VOLUME_ONEUI_COLOR,
            StyleValueType.INT,
            StyleCategory.VOLUME,
            -13338378,
        ),
        StyleKeySpec(
            StyleKeys.SYSTEM_UI_VOLUME_CUSTOM_BG,
            StyleValueType.BOOLEAN,
            StyleCategory.VOLUME,
            false,
        ),
        StyleKeySpec(
            StyleKeys.SYSTEM_UI_VOLUME_BG_COLOR,
            StyleValueType.INT,
            StyleCategory.VOLUME,
            855638016,
        ),
        StyleKeySpec(
            StyleKeys.SYSTEM_UI_VOLUME_HAPTIC,
            StyleValueType.BOOLEAN,
            StyleCategory.VOLUME,
            false,
        ),
        // Existing control center key (spec 6.1)
        StyleKeySpec(
            StyleKeys.SYSTEM_CONTROL_CENTER_OLD_ENABLE,
            StyleValueType.BOOLEAN,
            StyleCategory.QUICK_SETTINGS,
            false,
        ),
        // Clock Studio (spec 6.2)
        StyleKeySpec(
            StyleKeys.SYSTEM_UI_STATUSBAR_CLOCK_STUDIO_ENABLE,
            StyleValueType.BOOLEAN,
            StyleCategory.STATUS_BAR,
            false,
        ),
        StyleKeySpec(
            StyleKeys.SYSTEM_UI_STATUSBAR_CLOCK_FONT,
            StyleValueType.STRING,
            StyleCategory.STATUS_BAR,
            "system",
            allowed = setOf("system", "sans-serif-light", "sans-serif-medium", "serif", "monospace"),
        ),
        StyleKeySpec(
            StyleKeys.SYSTEM_UI_STATUSBAR_CLOCK_WEIGHT,
            StyleValueType.INT,
            StyleCategory.STATUS_BAR,
            500,
            min = 300,
            max = 700,
        ),
        StyleKeySpec(
            StyleKeys.SYSTEM_UI_STATUSBAR_CLOCK_LETTER_SPACING,
            StyleValueType.FLOAT,
            StyleCategory.STATUS_BAR,
            0.0f,
            min = -0.05f,
            max = 0.20f,
        ),
        StyleKeySpec(
            StyleKeys.SYSTEM_UI_STATUSBAR_CLOCK_SHOW_AM_PM,
            StyleValueType.BOOLEAN,
            StyleCategory.STATUS_BAR,
            false,
        ),
        StyleKeySpec(
            StyleKeys.SYSTEM_UI_STATUSBAR_CLOCK_POSITION,
            StyleValueType.STRING,
            StyleCategory.STATUS_BAR,
            "left",
            allowed = setOf("left", "center", "right"),
        ),
        // QS Tile Studio (spec 6.3)
        StyleKeySpec(
            StyleKeys.SYSTEM_UI_QS_TILE_STYLE_ENABLE,
            StyleValueType.BOOLEAN,
            StyleCategory.QUICK_SETTINGS,
            false,
        ),
        StyleKeySpec(
            StyleKeys.SYSTEM_UI_QS_TILE_SHAPE,
            StyleValueType.STRING,
            StyleCategory.QUICK_SETTINGS,
            "system",
            allowed = setOf("system", "circle", "squircle", "rounded", "square"),
        ),
        StyleKeySpec(
            StyleKeys.SYSTEM_UI_QS_TILE_SIZE,
            StyleValueType.INT,
            StyleCategory.QUICK_SETTINGS,
            100,
            min = 80,
            max = 120,
        ),
        StyleKeySpec(
            StyleKeys.SYSTEM_UI_QS_TILE_LABEL,
            StyleValueType.BOOLEAN,
            StyleCategory.QUICK_SETTINGS,
            true,
        ),
        StyleKeySpec(
            StyleKeys.SYSTEM_UI_QS_TILE_ACTIVE_COLOR,
            StyleValueType.INT,
            StyleCategory.QUICK_SETTINGS,
            0,
        ),
        // Notification Card Studio (spec 6.4)
        StyleKeySpec(
            StyleKeys.SYSTEM_UI_NOTIFICATION_CARD_STYLE_ENABLE,
            StyleValueType.BOOLEAN,
            StyleCategory.NOTIFICATIONS,
            false,
        ),
        StyleKeySpec(
            StyleKeys.SYSTEM_UI_NOTIFICATION_CARD_RADIUS,
            StyleValueType.INT,
            StyleCategory.NOTIFICATIONS,
            0,
            min = 0,
            max = 40,
        ),
        StyleKeySpec(
            StyleKeys.SYSTEM_UI_NOTIFICATION_CARD_BG_COLOR,
            StyleValueType.INT,
            StyleCategory.NOTIFICATIONS,
            0,
        ),
        StyleKeySpec(
            StyleKeys.SYSTEM_UI_NOTIFICATION_CARD_BG_ALPHA,
            StyleValueType.INT,
            StyleCategory.NOTIFICATIONS,
            255,
            min = 0,
            max = 255,
        ),
        StyleKeySpec(
            StyleKeys.SYSTEM_UI_NOTIFICATION_CARD_DIVIDER,
            StyleValueType.BOOLEAN,
            StyleCategory.NOTIFICATIONS,
            true,
        ),
        StyleKeySpec(
            StyleKeys.SYSTEM_UI_NOTIFICATION_CARD_BLUR,
            StyleValueType.BOOLEAN,
            StyleCategory.NOTIFICATIONS,
            false,
        ),
    )

    private val byKey: Map<String, StyleKeySpec> = ALL.associateBy { it.key }

    /** Every catalogued key, for allow-list checks. */
    val keys: Set<String> = byKey.keys

    fun find(key: String): StyleKeySpec? = byKey[key]

    fun require(key: String): StyleKeySpec =
        find(key) ?: throw IllegalArgumentException("unknown style key: $key")
}
