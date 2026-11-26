package com.sevtinge.hypercraft.libhook.rules.systemui.style

import org.junit.Assert.assertEquals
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
}
