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

import android.os.Bundle
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.sevtinge.hypercraft.R
import com.sevtinge.hypercraft.common.log.AndroidLog
import com.sevtinge.hypercraft.hooker.systemui.template.TemplateLoadResult
import com.sevtinge.hypercraft.hooker.systemui.template.TemplateRepository
import com.sevtinge.hypercraft.libhook.rules.systemui.style.ApplyPlan
import com.sevtinge.hypercraft.libhook.rules.systemui.style.ApplyResult
import com.sevtinge.hypercraft.libhook.rules.systemui.style.DeviceProfile
import com.sevtinge.hypercraft.libhook.rules.systemui.style.PrefsStyleValueStore
import com.sevtinge.hypercraft.libhook.rules.systemui.style.StyleCapabilities
import com.sevtinge.hypercraft.libhook.rules.systemui.style.StyleCategory
import com.sevtinge.hypercraft.libhook.rules.systemui.style.StyleTemplate
import com.sevtinge.hypercraft.libhook.rules.systemui.style.TemplateApplier
import com.sevtinge.hypercraft.libhook.rules.systemui.style.TemplateIssue
import com.sevtinge.hypercraft.libhook.rules.systemui.style.TemplateValidation
import com.sevtinge.hypercraft.libhook.rules.systemui.style.TemplateValidator
import com.sevtinge.hypercraft.libhook.rules.systemui.style.categories
import com.sevtinge.hypercraft.libhook.utils.api.DeviceHelper.System.getAndroidVersion
import com.sevtinge.hypercraft.libhook.utils.api.DeviceHelper.System.getHyperOSVersion
import com.sevtinge.hypercraft.utils.DialogHelper
import fan.appcompat.app.AlertDialog
import fan.appcompat.app.Fragment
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

    private var executor: ExecutorService? = null
    private var loaded = TemplateLoadResult(emptyList(), emptyList())
    private var selectedCategory: StyleCategory? = null
    private var adapter: TemplateCardAdapter? = null
    private var templateEmpty: TextView? = null
    private var errorsReported = false
    private val chips = mutableListOf<Pair<TextView, StyleCategory?>>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setThemeRes(R.style.NavigatorContentTheme)
        setHasOptionsMenu(true)
    }

    override fun onInflateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View = inflater.inflate(R.layout.fragment_template_gallery, container, false)

    override fun onViewInflated(view: View, savedInstanceState: Bundle?) {
        super.onViewInflated(view, savedInstanceState)
        getActionBar()?.setTitle(com.sevtinge.hypercraft.core.R.string.style_template_gallery)

        templateEmpty = view.findViewById(R.id.template_empty)

        val list = view.findViewById<RecyclerView>(R.id.template_list)
        val cardAdapter = TemplateCardAdapter(
            onApply = ::requestApply,
            onMore = { _, _ -> },
        )
        adapter = cardAdapter
        list.layoutManager = LinearLayoutManager(requireContext())
        list.adapter = cardAdapter

        buildFilterChips(view.findViewById(R.id.template_filter_container))

        executor = Executors.newSingleThreadExecutor()
        reload()
    }

    private fun buildFilterChips(container: LinearLayout) {
        val context = requireContext()
        val textColors = ContextCompat.getColorStateList(context, R.color.template_filter_text)
        val filters = listOf<Pair<StyleCategory?, Int>>(
            null to R.string.template_filter_all,
            StyleCategory.STATUS_BAR to R.string.template_filter_status_bar,
            StyleCategory.QUICK_SETTINGS to R.string.template_filter_quick_settings,
            StyleCategory.VOLUME to R.string.template_filter_volume,
            StyleCategory.NOTIFICATIONS to R.string.template_filter_notifications,
        )
        filters.forEach { (category, labelRes) ->
            val chip = TextView(context).apply {
                text = context.getString(labelRes)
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

        val visible = loaded.templates.filter { template ->
            selectedCategory == null || template.categories().contains(selectedCategory)
        }
        val activeId = repository.activeId()
        val hyperOSVersion = getHyperOSVersion()
        val items = visible.map { template ->
            val minHyperOS = template.minHyperOS
            TemplateCardItem(
                template = template,
                active = template.id == activeId,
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
            val validation = TemplateValidator(capabilities()).validate(template, deviceProfile())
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

        repository.markActive(template.id)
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
        chips.clear()
        super.onDestroyView()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).roundToInt()

    private companion object {
        const val TAG = "TemplateGallery"
    }
}
