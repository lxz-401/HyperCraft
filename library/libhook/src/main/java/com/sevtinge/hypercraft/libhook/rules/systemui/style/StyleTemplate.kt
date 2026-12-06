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

/** Where a template came from, derived from its id prefix. */
enum class TemplateSource { BUILT_IN, USER }

/**
 * A complete style bundle: preview metadata plus the preference values it
 * applies.
 *
 * [values] is the only field that mutates the system; every key must exist in
 * [StyleKeyCatalog] and is checked by the validator, not here. [palette] is
 * preview-only and stores opaque ARGB colors.
 */
data class StyleTemplate(
    val schema: Int,
    val id: String,
    val name: String,
    val nameKey: String? = null,
    val author: String = "HyperCraft",
    val templateVersion: String = "1.0.0",
    val minHyperOS: Float? = null,
    val tags: List<String> = emptyList(),
    val palette: Map<String, Int> = emptyMap(),
    val values: Map<String, Any> = emptyMap(),
    val source: TemplateSource = TemplateSource.USER,
)

/** Categories touched by this template, based on the catalog. */
fun StyleTemplate.categories(): Set<StyleCategory> =
    values.keys.mapNotNull { StyleKeyCatalog.find(it)?.category }.toSet()

/** True when [category] has at least one catalogued value in this template. */
fun StyleTemplate.hasCategory(category: StyleCategory): Boolean =
    values.keys.any { StyleKeyCatalog.find(it)?.category == category }

/**
 * The catalogued values of this template that belong to [category]. Unknown
 * keys are dropped, so the result is safe to hand to the value store.
 */
fun StyleTemplate.valuesFor(category: StyleCategory): Map<String, Any> =
    values.filterKeys { StyleKeyCatalog.find(it)?.category == category }
