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
 * Seam between the template engine and the preference backend.
 *
 * The engine never touches Android types directly; the app-process
 * implementation lives in `PrefsStyleValueStore`.
 */
interface StyleValueStore {
    fun read(key: String): Any?
    fun write(key: String, value: Any)
    fun erase(key: String)
}

/**
 * Result of diffing normalized template values against the current store.
 *
 * [changes] only holds keys whose value would actually change; [unchanged]
 * lists the keys that already match.
 */
data class ApplyPlan(
    val changes: Map<String, Any>,
    val unchanged: Set<String>,
)

/**
 * Outcome of [TemplateApplier.apply]. A non-null [failure] means no key was
 * left changed: every attempted write was rolled back.
 */
data class ApplyResult(
    val appliedCount: Int,
    val failure: String? = null,
) {
    val success: Boolean get() = failure == null
}

/**
 * Diffs template values against a [StyleValueStore] and applies them
 * atomically, restoring every touched key when a write throws.
 */
class TemplateApplier(private val store: StyleValueStore) {

    /**
     * Builds a plan without writing anything. Each key is compared against
     * its stored value, falling back to the catalog default when unset.
     */
    fun plan(normalizedValues: Map<String, Any>): ApplyPlan {
        val changes = LinkedHashMap<String, Any>()
        val unchanged = LinkedHashSet<String>()
        normalizedValues.forEach { (key, value) ->
            val current = store.read(key) ?: StyleKeyCatalog.require(key).defaultValue
            if (valuesEqual(current, value)) unchanged.add(key) else changes[key] = value
        }
        return ApplyPlan(changes, unchanged)
    }

    /**
     * Writes every changed key in sorted order. On the first failure all keys
     * written or attempted are restored from the pre-apply snapshot, so no
     * partial application survives.
     */
    fun apply(plan: ApplyPlan): ApplyResult {
        val keys = plan.changes.keys.sorted()
        val snapshot = LinkedHashMap<String, Any?>()
        keys.forEach { snapshot[it] = store.read(it) }

        keys.forEachIndexed { index, key ->
            try {
                store.write(key, plan.changes.getValue(key))
            } catch (failure: Exception) {
                keys.subList(0, index + 1).forEach { attempted ->
                    runCatching {
                        snapshot[attempted]?.let { store.write(attempted, it) }
                            ?: store.erase(attempted)
                    }
                }
                return ApplyResult(0, failure.message ?: failure.toString())
            }
        }
        return ApplyResult(plan.changes.size)
    }

    private fun valuesEqual(current: Any, incoming: Any): Boolean {
        if (!isNumeric(current) || !isNumeric(incoming)) return current == incoming
        return (current as Number).toDouble() == (incoming as Number).toDouble()
    }

    private fun isNumeric(value: Any): Boolean =
        value is Int || value is Long || value is Float || value is Double
}
