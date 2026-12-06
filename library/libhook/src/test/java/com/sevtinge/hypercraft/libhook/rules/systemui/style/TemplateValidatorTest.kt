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

    @Test fun longAndFloatForFloatKeyAreNormalized() {
        val key = StyleKeys.SYSTEM_UI_STATUSBAR_CLOCK_LETTER_SPACING
        val longResult = TemplateValidator().validate(template(key to 0L), device)
        assertTrue(longResult.isApplicable)
        assertEquals(0f, longResult.normalizedValues[key])

        val floatResult = TemplateValidator().validate(template(key to 0.05f), device)
        assertTrue(floatResult.isApplicable)
        assertEquals(0.05f, floatResult.normalizedValues[key])
    }

    @Test fun outOfRangeIntegralForIntKeyIsAnError() {
        val key = StyleKeys.SYSTEM_UI_NOTIFICATION_CARD_RADIUS
        val result = TemplateValidator().validate(template(key to 2147483648L), device)
        assertFalse(result.isApplicable)
        assertEquals(key, result.errors.single().key)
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

    @Test fun unsafeIdIsAnError() {
        val result = TemplateValidator().validate(template().copy(id = "user.../../escape"), device)
        assertFalse(result.isApplicable)
        assertEquals(null, result.errors.single().key)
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

    @Test fun categoryScopeKeepsOnlyThatSection() {
        val result = TemplateValidator().validate(
            template(
                StyleKeys.SYSTEM_UI_STATUSBAR_CLOCK_STYLE to 2,
                StyleKeys.SYSTEM_UI_VOLUME_ONEUI_RADIUS to 40,
            ),
            device,
            StyleCategory.VOLUME,
        )
        assertTrue(result.isApplicable)
        assertEquals(
            setOf(StyleKeys.SYSTEM_UI_VOLUME_ONEUI_RADIUS),
            result.normalizedValues.keys,
        )
    }

    @Test fun categoryScopeIgnoresBrokenValuesElsewhere() {
        val result = TemplateValidator().validate(
            template(
                StyleKeys.SYSTEM_UI_STATUSBAR_CLOCK_STYLE to "two",
                StyleKeys.SYSTEM_UI_VOLUME_ONEUI_RADIUS to 40,
            ),
            device,
            StyleCategory.VOLUME,
        )
        assertTrue(result.isApplicable)
        assertTrue(result.errors.isEmpty())
        assertEquals(40, result.normalizedValues[StyleKeys.SYSTEM_UI_VOLUME_ONEUI_RADIUS])
    }
}
