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
package com.sevtinge.hypercraft.hooker.systemui.template

import android.content.Context
import com.sevtinge.hypercraft.common.utils.PrefsBridge
import com.sevtinge.hypercraft.libhook.rules.systemui.style.DeviceProfile
import com.sevtinge.hypercraft.libhook.rules.systemui.style.PrefsStyleValueStore
import com.sevtinge.hypercraft.libhook.rules.systemui.style.StyleCapabilities
import com.sevtinge.hypercraft.libhook.rules.systemui.style.StyleKeyCatalog
import com.sevtinge.hypercraft.libhook.rules.systemui.style.StyleKeys
import com.sevtinge.hypercraft.libhook.rules.systemui.style.StyleTemplate
import com.sevtinge.hypercraft.libhook.rules.systemui.style.StyleValueStore
import com.sevtinge.hypercraft.libhook.rules.systemui.style.TemplateIds
import com.sevtinge.hypercraft.libhook.rules.systemui.style.TemplateIssue
import com.sevtinge.hypercraft.libhook.rules.systemui.style.TemplateParseException
import com.sevtinge.hypercraft.libhook.rules.systemui.style.TemplateSerializer
import com.sevtinge.hypercraft.libhook.rules.systemui.style.TemplateSource
import com.sevtinge.hypercraft.libhook.rules.systemui.style.TemplateValidator
import com.sevtinge.hypercraft.libhook.utils.api.DeviceHelper
import java.io.File
import java.io.IOException

/** Templates loaded from assets and user files, plus per-file read errors. */
data class TemplateLoadResult(
    val templates: List<StyleTemplate>,
    val errors: List<String>,
)

/**
 * Outcome of importing a template file. A non-null [template] means the import
 * was saved; otherwise [errors] explains why nothing was written.
 */
data class ImportResult(
    val template: StyleTemplate?,
    val errors: List<String>,
    val warnings: List<String>,
) {
    val success: Boolean get() = template != null
}

/**
 * Owns built-in template assets and user template files.
 *
 * Built-ins are read from the APK assets, user templates live in
 * `<filesDir>/style_templates/<id>.json`. Every file is read with a per-entry
 * `runCatching` so one broken template never hides the rest. Importing only
 * validates and saves; applying is a separate, explicit step.
 *
 * The primary constructor is Android-free apart from its default device probe
 * and store, so the repository can be driven from JVM tests with a temporary
 * directory, fake assets and an in-memory [StyleValueStore].
 */
class TemplateRepository(
    private val filesDir: File,
    private val assetNames: () -> List<String>,
    private val readAsset: (String) -> String,
    private val device: () -> DeviceProfile = {
        DeviceProfile(
            DeviceHelper.System.getHyperOSVersion(),
            DeviceHelper.System.getAndroidVersion(),
        )
    },
    private val capabilities: StyleCapabilities = StyleCapabilities(),
    private val store: StyleValueStore = PrefsStyleValueStore(),
) {
    constructor(context: Context) : this(
        filesDir = File(context.filesDir, "style_templates"),
        assetNames = { context.assets.list(ASSET_DIR).orEmpty().toList() },
        readAsset = { name ->
            context.assets.open("$ASSET_DIR/$name").bufferedReader().use { it.readText() }
        },
        device = {
            DeviceProfile(
                DeviceHelper.System.getHyperOSVersion(),
                DeviceHelper.System.getAndroidVersion(),
            )
        },
    )

    /** Loads built-ins first (sorted by id), then users (sorted by name). */
    fun loadAll(): TemplateLoadResult {
        val builtIns = mutableListOf<StyleTemplate>()
        val users = mutableListOf<StyleTemplate>()
        val errors = mutableListOf<String>()

        assetNames().filter(::isTemplateFile).forEach { name ->
            runCatching { TemplateSerializer.parse(readAsset(name)) }
                .onSuccess { builtIns += it }
                .onFailure { errors += formatError(name, it) }
        }

        filesDir.listFiles().orEmpty().filter { isTemplateFile(it.name) }.forEach { file ->
            runCatching { TemplateSerializer.parse(file.readText()) }
                .onSuccess { users += it }
                .onFailure { errors += formatError(file.name, it) }
        }

        return TemplateLoadResult(
            templates = builtIns.sortedBy { it.id } + users.sortedBy { it.name.lowercase() },
            errors = errors,
        )
    }

    /**
     * Writes [template] as a user template and returns the stored copy.
     *
     * @throws IOException when the file could not be replaced; the temporary
     * file is removed in that case so a later load never sees a half write.
     */
    fun saveUser(template: StyleTemplate): StyleTemplate {
        val id = TemplateIds.forImport(template.id, allIds(), System.currentTimeMillis())
        val saved = template.copy(id = id, source = TemplateSource.USER)
        filesDir.mkdirs()
        val target = File(filesDir, "$id.json")
        val temp = File(filesDir, "$id.json.tmp")
        temp.writeText(TemplateSerializer.serialize(saved, includeLegacyFields = true))
        if (!temp.renameTo(target)) {
            // renameTo does not always replace an existing file (some external
            // filesystems refuse it), so retry once after removing the target.
            target.delete()
            if (!temp.renameTo(target)) {
                temp.delete()
                throw IOException("could not write ${target.name}")
            }
        }
        return saved
    }

    /** Captures the current values of every catalogued key as a user template. */
    fun snapshotCurrent(name: String): StyleTemplate {
        val values = LinkedHashMap<String, Any>()
        StyleKeyCatalog.ALL.forEach { spec ->
            store.read(spec.key)?.let { values[spec.key] = it }
        }
        return StyleTemplate(
            schema = TemplateSerializer.SCHEMA_VERSION,
            id = "user.${System.currentTimeMillis()}",
            name = name,
            author = "You",
            source = TemplateSource.USER,
            values = values,
        )
    }

    /** Parses and validates [json], then saves it as a user template. Never applies. */
    fun importJson(json: String): ImportResult {
        if (json.length > MAX_IMPORT_CHARS) {
            return ImportResult(null, listOf("template file is too large"), emptyList())
        }
        val template = try {
            TemplateSerializer.parse(json)
        } catch (e: TemplateParseException) {
            return ImportResult(null, listOf(e.message ?: "invalid template"), emptyList())
        }
        val validation = TemplateValidator(capabilities).validate(template, device())
        if (!validation.isApplicable) {
            return ImportResult(null, validation.errors.map(::formatIssue), emptyList())
        }
        val saved = try {
            saveUser(template)
        } catch (e: IOException) {
            return ImportResult(null, listOf(e.message ?: "could not save template"), emptyList())
        }
        return ImportResult(saved, emptyList(), validation.warnings.map { it.message })
    }

    fun exportJson(template: StyleTemplate): String =
        TemplateSerializer.serialize(template, includeLegacyFields = true)

    /** Deletes a user template file. Built-ins and unsafe/unknown ids are ignored. */
    fun deleteUser(id: String): Boolean {
        if (!TemplateIds.isUser(id) || !TemplateIds.isSafe(id)) return false
        return File(filesDir, "$id.json").delete()
    }

    fun markActive(id: String) {
        PrefsBridge.putString(StyleKeys.ACTIVE_TEMPLATE_ID, id)
    }

    fun clearActive() {
        PrefsBridge.removeByApp(StyleKeys.ACTIVE_TEMPLATE_ID)
    }

    fun activeId(): String? =
        PrefsBridge.getString(StyleKeys.ACTIVE_TEMPLATE_ID, "").takeIf { it.isNotEmpty() }

    private fun allIds(): Set<String> =
        loadAll().templates.mapTo(LinkedHashSet()) { it.id }

    private fun formatError(source: String, failure: Throwable): String =
        "$source: ${failure.message ?: failure}"

    private fun formatIssue(issue: TemplateIssue): String =
        issue.key?.let { "$it: ${issue.message}" } ?: issue.message

    private fun isTemplateFile(name: String): Boolean =
        name.endsWith(".json") && !name.endsWith(".tmp")

    companion object {
        /**
         * Upper bound for an imported template file. Real templates are a few
         * KiB; the picker also accepts arbitrary files when no JSON handler is
         * installed, so an unbounded read could exhaust the app's heap.
         */
        const val MAX_IMPORT_CHARS = 512 * 1024

        private const val ASSET_DIR = "style_templates"
    }
}
