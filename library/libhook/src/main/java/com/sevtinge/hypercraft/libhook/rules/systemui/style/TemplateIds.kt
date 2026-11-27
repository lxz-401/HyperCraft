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
 * Pure rules for template ids.
 *
 * Built-in templates are read-only and always start with `builtin.`; user
 * templates (including imported ones) start with `user.`. Imported templates
 * are re-identified so importing the same file twice never overwrites the
 * first copy.
 *
 * Ids are also used as file names, so only a conservative character set is
 * accepted. In particular, a path separator or `..` segment must never reach a
 * [`java.io.File`] child: a crafted template id would otherwise write or
 * delete outside the template directory.
 */
object TemplateIds {
    private const val BUILT_IN_PREFIX = "builtin."
    private const val USER_PREFIX = "user."

    private val SAFE_ID = Regex("^(?:builtin|user)\\.[A-Za-z0-9._-]+$")

    fun isBuiltIn(id: String): Boolean = id.startsWith(BUILT_IN_PREFIX)

    fun isUser(id: String): Boolean = id.startsWith(USER_PREFIX)

    /** True when [id] has a known prefix and cannot escape the template directory. */
    fun isSafe(id: String): Boolean = SAFE_ID.matches(id) && !id.contains("..")

    /**
     * Returns an id that is free in [existingIds]. A requested `user.*` id is
     * kept when it is safe and unused; otherwise a fresh `user.<nowMillis>` id
     * is generated, with `-2`, `-3`, ... suffixes while it collides.
     */
    fun forImport(requestedId: String, existingIds: Set<String>, nowMillis: Long): String {
        if (isUser(requestedId) && isSafe(requestedId) && requestedId !in existingIds) return requestedId
        var candidate = "$USER_PREFIX$nowMillis"
        var suffix = 2
        while (candidate in existingIds) {
            candidate = "$USER_PREFIX$nowMillis-${suffix++}"
        }
        return candidate
    }
}
