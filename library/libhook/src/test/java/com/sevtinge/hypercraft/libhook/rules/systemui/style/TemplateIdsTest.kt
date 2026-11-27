package com.sevtinge.hypercraft.libhook.rules.systemui.style

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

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

    @Test fun rejectsIdsThatCouldEscapeTheTemplateDirectory() {
        assertFalse(TemplateIds.isSafe("user.../../escape"))
        assertFalse(TemplateIds.isSafe("user.a/b"))
        assertFalse(TemplateIds.isSafe("user.a\\b"))
        assertFalse(TemplateIds.isSafe("user.."))
        assertFalse(TemplateIds.isSafe("builtin."))
        assertFalse(TemplateIds.isSafe("material"))
        assertTrue(TemplateIds.isSafe("user.42"))
        assertTrue(TemplateIds.isSafe("builtin.oneui_soft"))
    }

    @Test fun rewritesUnsafeImportedId() {
        assertEquals("user.1000", TemplateIds.forImport("user.../../escape", emptySet(), 1000L))
    }
}
