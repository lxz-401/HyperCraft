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

import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParseException
import com.google.gson.JsonParser
import java.math.BigDecimal

/** Thrown when a template file cannot be read as a v1 or legacy export. */
class TemplateParseException(message: String) : Exception(message)

/**
 * Reads and writes style templates with the Gson **tree API** only.
 *
 * Reflection is avoided on purpose so no R8/lsparanoid keep rules are needed
 * and the parser runs on a plain JVM. [parse] accepts the v1 format (identified
 * by a `schema` field) and the legacy export format (`version: 1` plus a
 * `values` object). [serialize] writes v1 and, by default, the legacy fields
 * so older builds can still read the values map.
 */
object TemplateSerializer {
    const val SCHEMA_VERSION = 1

    private const val LEGACY_ID = "user.legacy"
    private const val LEGACY_NAME = "Imported style"
    private const val LEGACY_SOURCE = "HyperCraft"

    private val HEX_RGB = Regex("^#[0-9a-fA-F]{6}$")
    private val HEX_ARGB = Regex("^#[0-9a-fA-F]{8}$")

    fun parse(json: String): StyleTemplate {
        // Files saved on Windows or re-encoded by an editor often start with a
        // UTF-8 BOM. JSON does not allow it, but rejecting an otherwise valid
        // template for it would be needlessly strict.
        val text = json.removePrefix("\uFEFF")
        val root = try {
            JsonParser.parseString(text)
        } catch (e: JsonParseException) {
            throw TemplateParseException(e.message ?: "malformed JSON")
        }
        if (!root.isJsonObject) throw TemplateParseException("template must be a JSON object")
        val obj = root.asJsonObject
        return if (obj.has("schema")) parseV1(obj) else parseLegacy(obj)
    }

    fun serialize(template: StyleTemplate, includeLegacyFields: Boolean = true): String {
        val root = JsonObject()
        root.addProperty("schema", template.schema)
        root.addProperty("id", template.id)
        root.addProperty("name", template.name)
        template.nameKey?.let { root.addProperty("nameKey", it) }
        template.minHyperOS?.let { root.addProperty("minHyperOS", it) }
        root.addProperty("author", template.author)
        root.addProperty("templateVersion", template.templateVersion)
        root.add("tags", JsonArray().apply { template.tags.forEach { add(it) } })
        root.add("palette", JsonObject().apply {
            template.palette.toSortedMap().forEach { (key, value) ->
                addProperty(key, formatColor(value))
            }
        })
        root.add("values", JsonObject().apply {
            template.values.toSortedMap().forEach { (key, value) ->
                addValue(this, key, value)
            }
        })
        if (includeLegacyFields) {
            root.addProperty("version", 1)
            root.addProperty("source", LEGACY_SOURCE)
        }
        return root.toString()
    }

    private fun parseV1(obj: JsonObject): StyleTemplate {
        val schema = integralInt(obj.get("schema"), "schema must be an integer")
        val id = obj.stringOr("id", "")
        return StyleTemplate(
            schema = schema,
            id = id,
            name = obj.stringOr("name", ""),
            nameKey = obj.stringOrNull("nameKey"),
            author = obj.stringOr("author", "HyperCraft"),
            templateVersion = obj.stringOr("templateVersion", "1.0.0"),
            minHyperOS = obj.floatOrNull("minHyperOS"),
            tags = obj.stringList("tags"),
            palette = parsePalette(obj.get("palette")),
            values = parseValues(obj.get("values")),
            source = sourceOf(id),
        )
    }

    private fun parseLegacy(obj: JsonObject): StyleTemplate {
        if (!isLegacyExport(obj)) throw TemplateParseException("missing schema")
        return StyleTemplate(
            schema = SCHEMA_VERSION,
            id = LEGACY_ID,
            name = obj.stringOr("name", LEGACY_NAME),
            author = obj.stringOr("author", "HyperCraft"),
            templateVersion = obj.stringOr("templateVersion", "1.0.0"),
            tags = obj.stringList("tags"),
            palette = parsePalette(obj.get("palette")),
            values = parseValues(obj.get("values")),
            source = TemplateSource.USER,
        )
    }

    private fun isLegacyExport(obj: JsonObject): Boolean {
        val version = obj.get("version") ?: return false
        val values = obj.get("values") ?: return false
        return version.isJsonPrimitive &&
            version.asJsonPrimitive.isNumber &&
            isIntegral(version.asJsonPrimitive.asBigDecimal) &&
            version.asBigDecimal.compareTo(BigDecimal.ONE) == 0 &&
            values.isJsonObject
    }

    private fun sourceOf(id: String): TemplateSource =
        if (TemplateIds.isBuiltIn(id)) TemplateSource.BUILT_IN else TemplateSource.USER

    private fun parseValues(element: JsonElement?): Map<String, Any> {
        if (element == null || element.isJsonNull) return emptyMap()
        if (!element.isJsonObject) throw TemplateParseException("values must be a JSON object")
        val values = LinkedHashMap<String, Any>()
        element.asJsonObject.entrySet().forEach { (key, value) ->
            values[key] = parseValue(key, value)
        }
        return values
    }

    private fun parseValue(key: String, element: JsonElement): Any {
        if (element.isJsonPrimitive) {
            val primitive = element.asJsonPrimitive
            if (primitive.isBoolean) return primitive.asBoolean
            if (primitive.isString) return primitive.asString
            if (primitive.isNumber) {
                val decimal = try {
                    primitive.asBigDecimal
                } catch (e: NumberFormatException) {
                    throw unsupportedValue(key)
                }
                if (!isIntegral(decimal)) return decimal.toDouble()
                // Keep an out-of-range integer as Long/Double instead of failing
                // the whole file: loading still succeeds and validation reports
                // only the offending key.
                return try {
                    decimal.intValueExact()
                } catch (e: ArithmeticException) {
                    try {
                        decimal.longValueExact()
                    } catch (e: ArithmeticException) {
                        decimal.toDouble()
                    }
                }
            }
        }
        if (element.isJsonArray) {
            val array = element.asJsonArray
            if (array.all { it.isJsonPrimitive && it.asJsonPrimitive.isString }) {
                return array.mapTo(LinkedHashSet()) { it.asJsonPrimitive.asString }
            }
        }
        throw unsupportedValue(key)
    }

    private fun unsupportedValue(key: String): TemplateParseException =
        TemplateParseException("unsupported value type for $key")

    private fun parsePalette(element: JsonElement?): Map<String, Int> {
        if (element == null || element.isJsonNull) return emptyMap()
        if (!element.isJsonObject) throw TemplateParseException("palette must be a JSON object")
        val palette = LinkedHashMap<String, Int>()
        element.asJsonObject.entrySet().forEach { (key, value) ->
            val raw = if (value.isJsonPrimitive && value.asJsonPrimitive.isString) {
                value.asString
            } else {
                throw invalidPaletteColor(key)
            }
            palette[key] = when {
                HEX_RGB.matches(raw) -> (0xFF000000L or raw.substring(1).toLong(16)).toInt()
                HEX_ARGB.matches(raw) -> raw.substring(1).toLong(16).toInt()
                else -> throw invalidPaletteColor(key)
            }
        }
        return palette
    }

    private fun invalidPaletteColor(key: String): TemplateParseException =
        TemplateParseException("invalid palette color $key")

    private fun integralInt(element: JsonElement?, message: String): Int {
        if (element == null || !element.isJsonPrimitive || !element.asJsonPrimitive.isNumber) {
            throw TemplateParseException(message)
        }
        val decimal = try {
            element.asJsonPrimitive.asBigDecimal
        } catch (e: NumberFormatException) {
            throw TemplateParseException(message)
        }
        if (!isIntegral(decimal)) throw TemplateParseException(message)
        return try {
            decimal.intValueExact()
        } catch (e: ArithmeticException) {
            throw TemplateParseException(message)
        }
    }

    private fun isIntegral(decimal: BigDecimal): Boolean =
        decimal.stripTrailingZeros().scale() <= 0

    private fun formatColor(value: Int): String =
        "#" + value.toUInt().toString(16).uppercase().padStart(8, '0')

    private fun addValue(target: JsonObject, key: String, value: Any) {
        when (value) {
            is Boolean -> target.addProperty(key, value)
            is String -> target.addProperty(key, value)
            is Number -> target.addProperty(key, value)
            is Set<*> -> target.add(key, stringArray(value.filterIsInstance<String>()))
            is Iterable<*> -> target.add(key, stringArray(value.filterIsInstance<String>()))
            is Array<*> -> target.add(key, stringArray(value.filterIsInstance<String>()))
            else -> Unit
        }
    }

    private fun stringArray(values: List<String>): JsonArray =
        JsonArray().apply { values.forEach { add(it) } }

    private fun JsonObject.stringOr(key: String, fallback: String): String {
        val element = get(key) ?: return fallback
        if (!element.isJsonPrimitive || !element.asJsonPrimitive.isString) return fallback
        return element.asString
    }

    private fun JsonObject.stringOrNull(key: String): String? {
        val element = get(key) ?: return null
        if (!element.isJsonPrimitive || !element.asJsonPrimitive.isString) return null
        return element.asString
    }

    private fun JsonObject.floatOrNull(key: String): Float? {
        val element = get(key) ?: return null
        if (!element.isJsonPrimitive || !element.asJsonPrimitive.isNumber) return null
        return element.asFloat
    }

    private fun JsonObject.stringList(key: String): List<String> {
        val element = get(key) ?: return emptyList()
        if (!element.isJsonArray) return emptyList()
        return element.asJsonArray
            .filter { it.isJsonPrimitive && it.asJsonPrimitive.isString }
            .map { it.asString }
    }
}
