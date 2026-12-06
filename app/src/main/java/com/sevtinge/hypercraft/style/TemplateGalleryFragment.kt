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
package com.sevtinge.hypercraft.style

import android.app.Activity
import android.content.ContentResolver
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.LayoutInflater
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.sevtinge.hypercraft.R
import com.sevtinge.hypercraft.common.log.AndroidLog
import com.sevtinge.hypercraft.hooker.systemui.template.ImportResult
import com.sevtinge.hypercraft.hooker.systemui.template.TemplateLoadResult
import com.sevtinge.hypercraft.hooker.systemui.template.TemplateRepository
import com.sevtinge.hypercraft.libhook.rules.systemui.style.ApplyPlan
import com.sevtinge.hypercraft.libhook.rules.systemui.style.ApplyResult
import com.sevtinge.hypercraft.libhook.rules.systemui.style.DeviceProfile
import com.sevtinge.hypercraft.libhook.rules.systemui.style.PrefsStyleValueStore
import com.sevtinge.hypercraft.libhook.rules.systemui.style.StyleCapabilities
import com.sevtinge.hypercraft.libhook.rules.systemui.style.StyleCategory
import com.sevtinge.hypercraft.libhook.rules.systemui.style.StyleKeyCatalog
import com.sevtinge.hypercraft.libhook.rules.systemui.style.StyleTemplate
import com.sevtinge.hypercraft.libhook.rules.systemui.style.TemplateApplier
import com.sevtinge.hypercraft.libhook.rules.systemui.style.TemplateIds
import com.sevtinge.hypercraft.libhook.rules.systemui.style.TemplateIssue
import com.sevtinge.hypercraft.libhook.rules.systemui.style.TemplateValidation
import com.sevtinge.hypercraft.libhook.rules.systemui.style.TemplateValidator
import com.sevtinge.hypercraft.libhook.rules.systemui.style.hasCategory
import com.sevtinge.hypercraft.libhook.rules.systemui.style.matches
import com.sevtinge.hypercraft.libhook.rules.systemui.style.valuesFor
import com.sevtinge.hypercraft.libhook.utils.api.DeviceHelper.System.getAndroidVersion
import com.sevtinge.hypercraft.libhook.utils.api.DeviceHelper.System.getHyperOSVersion
import com.sevtinge.hypercraft.utils.DialogHelper
import fan.appcompat.app.AlertDialog
import fan.appcompat.app.Fragment
import java.io.IOException
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import kotlin.math.roundToInt

/**
 * Gallery of built-in and user style templates.
 *
 * Hosted by fully qualified class name from the style hub, so it must keep a
 * public no-arg constructor. The repository loads off the main thread; the
 * executor lives exactly as long as the fragment view.
 */
class TemplateGalleryFragment : Fragment() {

    private val repository by lazy { TemplateRepository(requireContext()) }

    /**
     * Non-null when the gallery was opened from a section screen: the list is
     * locked to that section and applying only touches that section's keys.
     */
    private val scopeCategory: StyleCategory? by lazy {
        arguments?.getString(ARG_STYLE_CATEGORY)?.let { raw ->
            StyleCategory.entries.firstOrNull { it.name.equals(raw, ignoreCase = true) }
        }
    }

    private var executor: ExecutorService? = null
    private var loaded = TemplateLoadResult(emptyList(), emptyList())
    private var selectedCategory: StyleCategory? = null
    private var adapter: TemplateCardAdapter? = null
    private var templateEmpty: TextView? = null
    private var errorsReported = false
    private var pendingExport: StyleTemplate? = null
    private val chips = mutableListOf<Pair<TextView, StyleCategory?>>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setThemeRes(R.style.NavigatorContentTheme)
        selectedCategory = scopeCategory
        setHasOptionsMenu(scopeCategory == null)
    }

    override fun onInflateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View = inflater.inflate(R.layout.fragment_template_gallery, container, false)

    override fun onViewInflated(view: View, savedInstanceState: Bundle?) {
        super.onViewInflated(view, savedInstanceState)
        getActionBar()?.setTitle(title())

        templateEmpty = view.findViewById(R.id.template_empty)
        templateEmpty?.setText(
            if (scopeCategory == null) R.string.template_empty else R.string.template_empty_section,
        )

        val list = view.findViewById<RecyclerView>(R.id.template_list)
        val cardAdapter = TemplateCardAdapter(
            onApply = ::requestApply,
            onMore = ::showCardActions,
            showActions = scopeCategory == null,
        )
        adapter = cardAdapter
        list.layoutManager = LinearLayoutManager(requireContext())
        list.adapter = cardAdapter

        if (scopeCategory == null) {
            buildFilterChips(view.findViewById(R.id.template_filter_container))
        } else {
            view.findViewById<View>(R.id.template_filter_scroll).visibility = View.GONE
        }

        executor = Executors.newSingleThreadExecutor()
        reload()
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        if (scopeCategory == null) {
            getMenuInflater().inflate(R.menu.menu_template_gallery, menu)
        }
        return super.onCreateOptionsMenu(menu)
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean = when (item.itemId) {
        R.id.template_save_current -> {
            showSaveDialog()
            true
        }
        R.id.template_import -> {
            launchImportDocument()
            true
        }
        else -> super.onOptionsItemSelected(item)
    }

    private fun buildFilterChips(container: LinearLayout) {
        val context = requireContext()
        val textColors = ContextCompat.getColorStateList(context, R.color.template_filter_text)
        val filters = listOf(
            null,
            StyleCategory.STATUS_BAR,
            StyleCategory.QUICK_SETTINGS,
            StyleCategory.VOLUME,
            StyleCategory.NOTIFICATIONS,
        )
        filters.forEach { category ->
            val chip = TextView(context).apply {
                text = context.getString(filterLabel(category))
                setTextColor(textColors)
                setBackgroundResource(R.drawable.bg_template_filter)
                setPadding(dp(12), dp(6), dp(12), dp(6))
                gravity = Gravity.CENTER
                isClickable = true
                isFocusable = true
                isSelected = category == null
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                ).apply { marginEnd = dp(6) }
                setOnClickListener {
                    if (selectedCategory == category) return@setOnClickListener
                    selectedCategory = category
                    render()
                }
            }
            container.addView(chip)
            chips += chip to category
        }
    }

    private fun filterLabel(category: StyleCategory?): Int = when (category) {
        null, StyleCategory.SYSTEM -> R.string.template_filter_all
        StyleCategory.STATUS_BAR -> R.string.template_filter_status_bar
        StyleCategory.QUICK_SETTINGS -> R.string.template_filter_quick_settings
        StyleCategory.VOLUME -> R.string.template_filter_volume
        StyleCategory.NOTIFICATIONS -> R.string.template_filter_notifications
    }

    private fun title(): CharSequence {
        val scope = scopeCategory ?: return getString(R.string.template_title_all)
        return getString(R.string.template_title_scoped, getString(filterLabel(scope)))
    }

    private fun reload() {
        val exec = executor ?: return
        errorsReported = false
        exec.execute {
            val result = repository.loadAll()
            val target = view ?: return@execute
            target.post {
                if (view != null) {
                    loaded = result
                    render()
                }
            }
        }
    }

    private fun render() {
        val cardAdapter = adapter ?: return
        val empty = templateEmpty ?: return

        val filter = scopeCategory ?: selectedCategory
        val visible = loaded.templates.filter { template ->
            filter == null || template.hasCategory(filter)
        }
        val store = PrefsStyleValueStore()
        val hyperOSVersion = getHyperOSVersion()
        val items = visible.map { template ->
            val minHyperOS = template.minHyperOS
            TemplateCardItem(
                template = template,
                active = store.matches(activeValues(template)),
                supported = minHyperOS == null || minHyperOS <= hyperOSVersion,
            )
        }
        cardAdapter.submit(items)
        empty.visibility = if (items.isEmpty()) View.VISIBLE else View.GONE
        chips.forEach { (chip, category) -> chip.isSelected = category == selectedCategory }

        if (loaded.errors.isNotEmpty() && !errorsReported) {
            errorsReported = true
            loaded.errors.forEach { AndroidLog.w(TAG, it) }
            Toast.makeText(
                requireContext(),
                getString(R.string.template_load_errors, loaded.errors.size),
                Toast.LENGTH_LONG,
            ).show()
        }
    }

    /**
     * The values compared against the store for the "Active" badge. A scoped
     * gallery compares only that section, so a manual tweak in another section
     * never clears the marker.
     */
    private fun activeValues(template: StyleTemplate): Map<String, Any> {
        val scope = scopeCategory
        if (scope != null) return template.valuesFor(scope)
        return template.values.filterKeys { StyleKeyCatalog.find(it) != null }
    }

    /**
     * Validates and plans [template] off the main thread, then asks the user to
     * confirm before anything is written. The dialog can outlive the fragment
     * view, so every callback re-checks the view.
     */
    private fun requestApply(template: StyleTemplate) {
        val minHyperOS = template.minHyperOS
        if (minHyperOS != null && minHyperOS > getHyperOSVersion()) {
            toast(R.string.template_apply_blocked)
            return
        }

        val exec = executor ?: return
        exec.execute {
            val validation = TemplateValidator(capabilities())
                .validate(template, deviceProfile(), scopeCategory)
            val plan = if (validation.isApplicable) {
                TemplateApplier(PrefsStyleValueStore()).plan(validation.normalizedValues)
            } else {
                null
            }
            val target = view ?: return@execute
            target.post {
                if (view == null || !isAdded) return@post
                if (plan == null) {
                    showIssues(validation.errors.map(::describe))
                } else {
                    confirmApply(template, validation, plan)
                }
            }
        }
    }

    private fun confirmApply(
        template: StyleTemplate,
        validation: TemplateValidation,
        plan: ApplyPlan,
    ) {
        if (view == null || !isAdded) return
        if (plan.changes.isEmpty()) {
            toast(R.string.template_no_changes)
            return
        }

        var message = getString(R.string.template_apply_confirm_message, plan.changes.size)
        if (validation.warnings.isNotEmpty()) {
            val warnings = validation.warnings.joinToString("\n• ", transform = ::describe)
            message += "\n\n" + getString(R.string.template_apply_warnings, warnings)
        }

        AlertDialog.Builder(requireContext())
            .setTitle(getString(R.string.template_apply_confirm_title, displayName(template)))
            .setMessage(message)
            .setPositiveButton(R.string.template_apply) { _, _ ->
                val exec = executor ?: return@setPositiveButton
                exec.execute {
                    val result = TemplateApplier(PrefsStyleValueStore()).apply(plan)
                    view?.post {
                        if (view != null && isAdded) onApplied(template, result)
                    }
                }
            }
            .show()
    }

    private fun onApplied(template: StyleTemplate, result: ApplyResult) {
        if (view == null || !isAdded) return
        if (!result.success) {
            showIssues(listOf(result.failure ?: getString(R.string.template_error_title)))
            return
        }

        reload()
        Toast.makeText(
            requireContext(),
            getString(R.string.template_apply_done, result.appliedCount),
            Toast.LENGTH_LONG,
        ).show()
        DialogHelper.showRestartDialog(requireActivity(), "com.android.systemui")
    }

    private fun showIssues(messages: List<String>) {
        if (view == null || !isAdded) return
        if (messages.isEmpty()) return
        AlertDialog.Builder(requireContext())
            .setTitle(R.string.template_error_title)
            .setMessage(messages.joinToString("\n• "))
            .setPositiveButton(R.string.template_ok, null)
            .show()
    }

    /** Snapshot dialog: names the current style, then saves and exports it. */
    private fun showSaveDialog() {
        val context = view?.context ?: return
        if (!isAdded) return

        val padding = (20 * context.resources.displayMetrics.density).roundToInt()
        val input = EditText(context).apply {
            setSingleLine(true)
            hint = getString(R.string.template_name_hint)
            setText(R.string.template_default_name)
            setSelection(text.length)
        }
        val container = FrameLayout(context).apply {
            setPadding(padding, padding / 2, padding, 0)
            addView(
                input,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                ),
            )
        }

        AlertDialog.Builder(context)
            .setView(container)
            .setPositiveButton(R.string.template_save_current) { _, _ ->
                val name = input.text.toString().trim()
                if (name.isEmpty()) {
                    toast(R.string.template_name_required)
                    return@setPositiveButton
                }
                saveCurrent(name)
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun saveCurrent(name: String) {
        val exec = executor ?: return
        exec.execute {
            val saved = try {
                repository.saveUser(repository.snapshotCurrent(name, scopeCategory))
            } catch (e: IOException) {
                null
            }
            view?.post {
                if (view == null || !isAdded) return@post
                if (saved == null) {
                    toast(R.string.template_save_failed)
                    return@post
                }
                reload()
                toast(R.string.template_saved)
                launchExportDocument(saved)
            }
        }
    }

    private fun launchExportDocument(template: StyleTemplate) {
        val context = view?.context ?: return
        if (!isAdded) return

        pendingExport = template
        val fileName = "hypercraft_${template.name.replace(ILLEGAL_FILE_CHARS, "_")}.json"
        val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = MIME_JSON
            putExtra(Intent.EXTRA_TITLE, fileName)
        }
        if (intent.resolveActivity(context.packageManager) == null) {
            pendingExport = null
            toast(R.string.template_export_failed)
            return
        }
        startActivityForResult(intent, REQ_EXPORT_CURRENT)
    }

    private fun launchImportDocument() {
        val context = view?.context ?: return
        if (!isAdded) return

        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = MIME_JSON
        }
        if (intent.resolveActivity(context.packageManager) == null) {
            intent.type = "*/*"
        }
        startActivityForResult(intent, REQ_IMPORT)
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        when (requestCode) {
            REQ_EXPORT_CURRENT -> onExportResult(resultCode, data)
            REQ_IMPORT -> onImportResult(resultCode, data)
        }
    }

    private fun onExportResult(resultCode: Int, data: Intent?) {
        val template = pendingExport
        pendingExport = null
        if (resultCode != Activity.RESULT_OK || template == null) return
        val uri = data?.data ?: return
        val resolver = view?.context?.contentResolver ?: return
        val exec = executor ?: return

        exec.execute {
            runCatching {
                val stream = resolver.openOutputStream(uri) ?: error("no output stream")
                stream.bufferedWriter().use { it.write(repository.exportJson(template)) }
            }.onFailure {
                view?.post {
                    if (view != null && isAdded) toast(R.string.template_export_failed)
                }
            }
        }
    }

    private fun onImportResult(resultCode: Int, data: Intent?) {
        if (resultCode != Activity.RESULT_OK || !isAdded) return
        val uri = data?.data ?: return
        val resolver = view?.context?.contentResolver ?: return
        val exec = executor ?: return
        val readError = getString(R.string.template_import_failed)

        exec.execute {
            val json = readImportJson(resolver, uri)
            val result = if (json == null) {
                ImportResult(null, listOf(readError), emptyList())
            } else {
                repository.importJson(json)
            }
            view?.post {
                if (view == null || !isAdded) return@post
                when {
                    !result.success -> showIssues(result.errors)
                    result.warnings.isEmpty() -> {
                        toast(R.string.template_imported)
                        reload()
                    }
                    else -> showImportWarnings(result.warnings)
                }
            }
        }
    }

    /**
     * Reads at most one chunk beyond [TemplateRepository.MAX_IMPORT_CHARS];
     * the repository then reports the file as too large. Returns null only when
     * the stream cannot be opened or read.
     */
    private fun readImportJson(resolver: ContentResolver, uri: Uri): String? = runCatching {
        resolver.openInputStream(uri)?.bufferedReader()?.use { reader ->
            val builder = StringBuilder()
            val buffer = CharArray(IMPORT_CHUNK_CHARS)
            var read = reader.read(buffer)
            while (read >= 0) {
                builder.append(buffer, 0, read)
                if (builder.length > TemplateRepository.MAX_IMPORT_CHARS) break
                read = reader.read(buffer)
            }
            builder.toString()
        }
    }.getOrNull()

    private fun showImportWarnings(warnings: List<String>) {
        if (view == null || !isAdded) return
        AlertDialog.Builder(requireContext())
            .setTitle(R.string.template_import_warnings)
            .setMessage(warnings.joinToString("\n• "))
            .setPositiveButton(R.string.template_ok, null)
            .setOnDismissListener {
                if (view != null && isAdded) reload()
            }
            .show()
    }

    private fun showCardActions(@Suppress("UNUSED_PARAMETER") anchor: View, template: StyleTemplate) {
        if (view == null || !isAdded) return
        val actions = if (TemplateIds.isBuiltIn(template.id)) {
            arrayOf(getString(R.string.template_export))
        } else {
            arrayOf(getString(R.string.template_export), getString(R.string.template_delete))
        }
        AlertDialog.Builder(requireContext())
            .setItems(actions) { _, which ->
                when (which) {
                    0 -> {
                        pendingExport = template
                        launchExportDocument(template)
                    }
                    1 -> confirmDelete(template)
                }
            }
            .show()
    }

    private fun confirmDelete(template: StyleTemplate) {
        if (view == null || !isAdded) return
        AlertDialog.Builder(requireContext())
            .setTitle(R.string.template_delete_confirm_title)
            .setMessage(getString(R.string.template_delete_confirm_message, displayName(template)))
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(R.string.template_delete) { _, _ ->
                val exec = executor ?: return@setPositiveButton
                exec.execute {
                    repository.deleteUser(template.id)
                    view?.post {
                        if (view == null || !isAdded) return@post
                        toast(R.string.template_deleted)
                        reload()
                    }
                }
            }
            .show()
    }

    private fun displayName(template: StyleTemplate): String {
        val context = view?.context ?: return template.name
        val nameRes = template.nameKey?.let {
            context.resources.getIdentifier(it, "string", context.packageName)
        } ?: 0
        return if (nameRes != 0) context.getString(nameRes) else template.name
    }

    private fun describe(issue: TemplateIssue): String =
        issue.key?.let { "$it: ${issue.message}" } ?: issue.message

    private fun toast(resId: Int) {
        val context = view?.context ?: return
        Toast.makeText(context, resId, Toast.LENGTH_SHORT).show()
    }

    private fun capabilities(): StyleCapabilities = StyleCapabilities()

    private fun deviceProfile(): DeviceProfile =
        DeviceProfile(getHyperOSVersion(), getAndroidVersion())

    override fun onDestroyView() {
        executor?.shutdownNow()
        executor = null
        adapter = null
        templateEmpty = null
        pendingExport = null
        chips.clear()
        super.onDestroyView()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).roundToInt()

    private companion object {
        const val TAG = "TemplateGallery"

        /** Preference extra that locks the gallery to one section. */
        const val ARG_STYLE_CATEGORY = "style_category"
        const val MIME_JSON = "application/json"
        const val REQ_IMPORT = 3001
        const val REQ_EXPORT_CURRENT = 3002
        const val IMPORT_CHUNK_CHARS = 8 * 1024
        val ILLEGAL_FILE_CHARS = Regex("[^A-Za-z0-9_-]")
    }
}
