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

/**
 * Preference keys used by the style engine.
 *
 * The constants mirror [StyleKeyCatalog]; new hooks should read keys through
 * these constants instead of repeating string literals so the catalog and the
 * hooks cannot drift apart.
 */
object StyleKeys {
    // Status bar clock
    const val SYSTEM_UI_STATUSBAR_CLOCK_ALL_STATUS_ENABLE = "system_ui_statusbar_clock_all_status_enable"
    const val SYSTEM_UI_STATUSBAR_CLOCK_STYLE = "system_ui_statusbar_clock_style"
    const val SYSTEM_UI_STATUSBAR_CLOCK_COLOR_MODE = "system_ui_statusbar_clock_color_mode"
    const val SYSTEM_UI_STATUSBAR_CLOCK_EDITOR_S = "system_ui_statusbar_clock_editor_s"
    const val SYSTEM_UI_STATUSBAR_CLOCK_EDITOR_B = "system_ui_statusbar_clock_editor_b"

    // Status bar battery
    const val SYSTEM_UI_STATUSBAR_BATTERY_PERCENT_ENABLE = "system_ui_statusbar_battery_percent_enable"
    const val SYSTEM_UI_STATUSBAR_BATTERY_PERCENT_AT_RIGHT = "system_ui_statusbar_battery_percent_at_right"
    const val SYSTEM_UI_STATUSBAR_BATTERY_PERCENT_SHOW_SIGN = "system_ui_statusbar_battery_percent_show_sign"
    const val SYSTEM_UI_STATUSBAR_BATTERY_DETAIL_ENABLE = "system_ui_statusbar_battery_detail_enable"

    // Volume panel
    const val SYSTEM_UI_VOLUME_ONEUI_STYLE = "system_ui_volume_oneui_style"
    const val SYSTEM_UI_VOLUME_STYLE_PRESET = "system_ui_volume_style_preset"
    const val SYSTEM_UI_VOLUME_USE_CUSTOM_GEOMETRY = "system_ui_volume_use_custom_geometry"
    const val SYSTEM_UI_VOLUME_ONEUI_RADIUS = "system_ui_volume_oneui_radius"
    const val SYSTEM_UI_VOLUME_SLIDER_WIDTH = "system_ui_volume_slider_width"
    const val SYSTEM_UI_VOLUME_ONEUI_CUSTOM_COLOR = "system_ui_volume_oneui_custom_color"
    const val SYSTEM_UI_VOLUME_ONEUI_COLOR = "system_ui_volume_oneui_color"
    const val SYSTEM_UI_VOLUME_CUSTOM_BG = "system_ui_volume_custom_bg"
    const val SYSTEM_UI_VOLUME_BG_COLOR = "system_ui_volume_bg_color"
    const val SYSTEM_UI_VOLUME_HAPTIC = "system_ui_volume_haptic"

    // Control center
    const val SYSTEM_CONTROL_CENTER_OLD_ENABLE = "system_control_center_old_enable"

    // Clock Studio
    const val SYSTEM_UI_STATUSBAR_CLOCK_STUDIO_ENABLE = "system_ui_statusbar_clock_studio_enable"
    const val SYSTEM_UI_STATUSBAR_CLOCK_FONT = "system_ui_statusbar_clock_font"
    const val SYSTEM_UI_STATUSBAR_CLOCK_WEIGHT = "system_ui_statusbar_clock_weight"
    const val SYSTEM_UI_STATUSBAR_CLOCK_LETTER_SPACING = "system_ui_statusbar_clock_letter_spacing"
    const val SYSTEM_UI_STATUSBAR_CLOCK_SHOW_AM_PM = "system_ui_statusbar_clock_show_am_pm"
    const val SYSTEM_UI_STATUSBAR_CLOCK_POSITION = "system_ui_statusbar_clock_position"

    // QS Tile Studio
    const val SYSTEM_UI_QS_TILE_STYLE_ENABLE = "system_ui_qs_tile_style_enable"
    const val SYSTEM_UI_QS_TILE_SHAPE = "system_ui_qs_tile_shape"
    const val SYSTEM_UI_QS_TILE_SIZE = "system_ui_qs_tile_size"
    const val SYSTEM_UI_QS_TILE_LABEL = "system_ui_qs_tile_label"
    const val SYSTEM_UI_QS_TILE_ACTIVE_COLOR = "system_ui_qs_tile_active_color"

    // Notification Card Studio
    const val SYSTEM_UI_NOTIFICATION_CARD_STYLE_ENABLE = "system_ui_notification_card_style_enable"
    const val SYSTEM_UI_NOTIFICATION_CARD_RADIUS = "system_ui_notification_card_radius"
    const val SYSTEM_UI_NOTIFICATION_CARD_BG_COLOR = "system_ui_notification_card_bg_color"
    const val SYSTEM_UI_NOTIFICATION_CARD_BG_ALPHA = "system_ui_notification_card_bg_alpha"
    const val SYSTEM_UI_NOTIFICATION_CARD_DIVIDER = "system_ui_notification_card_divider"
    const val SYSTEM_UI_NOTIFICATION_CARD_BLUR = "system_ui_notification_card_blur"

    /** Id of the last applied template, used by the gallery's "Active" badge. */
    const val ACTIVE_TEMPLATE_ID = "style_template_active_id"
}
