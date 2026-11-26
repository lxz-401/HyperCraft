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
import com.sevtinge.hypercraft.libhook.rules.systemui.style.StyleCategory
import com.sevtinge.hypercraft.libhook.rules.systemui.style.categories
import com.sevtinge.hypercraft.libhook.utils.api.DeviceHelper.System.getHyperOSVersion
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
            onApply = { },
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
