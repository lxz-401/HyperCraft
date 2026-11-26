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
