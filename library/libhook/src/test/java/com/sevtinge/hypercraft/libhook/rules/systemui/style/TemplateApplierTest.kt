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

    @Test fun numericTypesCompareAcrossIntAndLong() {
        val key = StyleKeys.SYSTEM_UI_STATUSBAR_CLOCK_STYLE
        val store = InMemoryStore(mutableMapOf(key to 2))
        val plan = TemplateApplier(store).plan(mapOf(key to 2L))
        assertTrue(plan.changes.isEmpty())
    }

    @Test fun matchesRequiresEveryValue() {
        val key = StyleKeys.SYSTEM_UI_STATUSBAR_CLOCK_STYLE
        val font = StyleKeys.SYSTEM_UI_STATUSBAR_CLOCK_FONT
        val store = InMemoryStore(mutableMapOf(key to 2, font to "serif"))
        assertTrue(store.matches(mapOf(key to 2L, font to "serif")))
        assertFalse(store.matches(mapOf(key to 2, font to "system")))
    }

    @Test fun emptyValuesNeverMatch() {
        assertFalse(InMemoryStore().matches(emptyMap()))
    }
}
