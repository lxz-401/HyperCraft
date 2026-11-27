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

    @Test(expected = TemplateParseException::class)
    fun rejectsNestedValueObjects() {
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

    @Test fun toleratesUtf8Bom() {
        val template = TemplateSerializer.parse("\uFEFF" + builtIn)
        assertEquals("builtin.sample", template.id)
        assertEquals(2, template.values["system_ui_statusbar_clock_style"])
    }

    @Test fun keepsIntegralNumbersOutsideIntRange() {
        val template = TemplateSerializer.parse(
            """{"schema":1,"id":"user.x","values":{"system_ui_notification_card_radius":2147483648}}""",
        )
        assertEquals(2147483648L, template.values["system_ui_notification_card_radius"])
    }

    @Test fun keepsIntegralNumbersOutsideLongRange() {
        val template = TemplateSerializer.parse(
            """{"schema":1,"id":"user.x","values":{"k":100000000000000000000}}""",
        )
        assertTrue(template.values["k"] is Double)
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
