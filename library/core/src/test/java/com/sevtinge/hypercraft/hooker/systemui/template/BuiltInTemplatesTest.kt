package com.sevtinge.hypercraft.hooker.systemui.template

import com.sevtinge.hypercraft.libhook.rules.systemui.style.DeviceProfile
import com.sevtinge.hypercraft.libhook.rules.systemui.style.StyleCategory
import com.sevtinge.hypercraft.libhook.rules.systemui.style.TemplateSerializer
import com.sevtinge.hypercraft.libhook.rules.systemui.style.TemplateValidator
import com.sevtinge.hypercraft.libhook.rules.systemui.style.hasCategory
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
            assertTrue(
                "${file.name} has no status bar values",
                template.hasCategory(StyleCategory.STATUS_BAR),
            )
            assertTrue(
                "${file.name} has no volume values",
                template.hasCategory(StyleCategory.VOLUME),
            )
        }
    }
}
