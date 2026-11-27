package com.sevtinge.hypercraft.hooker.systemui.template

import com.sevtinge.hypercraft.libhook.rules.systemui.style.DeviceProfile
import com.sevtinge.hypercraft.libhook.rules.systemui.style.StyleKeys
import com.sevtinge.hypercraft.libhook.rules.systemui.style.StyleTemplate
import com.sevtinge.hypercraft.libhook.rules.systemui.style.TemplateIds
import java.io.File
import java.io.IOException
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

    @Test fun deleteUserRefusesPathTraversal() {
        filesDir.mkdirs()
        File(filesDir, "user...").mkdirs()
        val victim = File(filesDir, "escape.json").apply { writeText("keep") }
        assertFalse(repository().deleteUser("user.../../escape"))
        assertTrue(victim.exists())
    }

    @Test fun importRejectsUnsafeId() {
        val result = repository().importJson(
            """{"schema":1,"id":"user.../../escape","name":"Escape","values":{"system_ui_statusbar_clock_style":2}}""",
        )
        assertFalse(result.success)
        assertTrue(result.errors.single().contains("invalid template id"))
        assertFalse(filesDir.listFiles().orEmpty().any { it.name == "escape.json" })
    }

    @Test fun saveUserReidentifiesUnsafeId() {
        val saved = repository().saveUser(
            StyleTemplate(schema = 1, id = "user.../../escape", name = "Safe", values = mapOf(StyleKeys.SYSTEM_UI_STATUSBAR_CLOCK_STYLE to 1)),
        )
        assertTrue(TemplateIds.isSafe(saved.id))
        assertTrue(File(filesDir, "${saved.id}.json").exists())
    }

    @Test fun importRejectsOversizedFile() {
        val result = repository().importJson(" ".repeat(TemplateRepository.MAX_IMPORT_CHARS + 1))
        assertFalse(result.success)
        assertTrue(result.errors.single().contains("too large"))
    }

    @Test(expected = IOException::class)
    fun saveUserCleansUpWhenTheTargetCannotBeReplaced() {
        filesDir.mkdirs()
        // A non-empty directory cannot be replaced by renameTo or removed by delete().
        val blocker = File(filesDir, "user.9.json").apply { mkdirs() }
        File(blocker, "keep").writeText("x")
        try {
            repository().saveUser(
                StyleTemplate(schema = 1, id = "user.9", name = "Saved", values = mapOf(StyleKeys.SYSTEM_UI_STATUSBAR_CLOCK_STYLE to 1)),
            )
        } finally {
            assertFalse(File(filesDir, "user.9.json.tmp").exists())
        }
    }

    @Test fun exportJsonRoundTrips() {
        val repository = repository()
        val template = repository.importJson("""{"schema":1,"id":"user.e","name":"E","values":{"system_ui_statusbar_clock_style":2}}""").template!!
        val reparsed = com.sevtinge.hypercraft.libhook.rules.systemui.style.TemplateSerializer.parse(repository.exportJson(template))
        assertEquals(2, reparsed.values[StyleKeys.SYSTEM_UI_STATUSBAR_CLOCK_STYLE])
    }
}
