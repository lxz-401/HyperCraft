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

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.ImageButton
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.sevtinge.hypercraft.R
import com.sevtinge.hypercraft.libhook.rules.systemui.style.StyleTemplate

/** One card in the template gallery. */
data class TemplateCardItem(
    val template: StyleTemplate,
    val active: Boolean,
    val supported: Boolean,
)

/**
 * Binds [StyleTemplate] cards. Both callbacks are supplied by the fragment;
 * this task leaves them as no-ops while the apply/overflow flows are still
 * pending.
 */
class TemplateCardAdapter(
    private val onApply: (StyleTemplate) -> Unit,
    private val onMore: (View, StyleTemplate) -> Unit,
    private val showActions: Boolean = true,
) : RecyclerView.Adapter<TemplateCardAdapter.Holder>() {

    private var items: List<TemplateCardItem> = emptyList()

    /** Replaces the visible list. Gallery lists are small, so a full rebind is fine. */
    fun submit(items: List<TemplateCardItem>) {
        this.items = items
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_template_card, parent, false)
        return Holder(view)
    }

    override fun onBindViewHolder(holder: Holder, position: Int) {
        holder.bind(items[position], onApply, onMore, showActions)
    }

    override fun getItemCount(): Int = items.size

    class Holder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val name: TextView = itemView.findViewById(R.id.template_name)
        private val author: TextView = itemView.findViewById(R.id.template_author)
        private val preview: TemplatePreviewView = itemView.findViewById(R.id.template_preview)
        private val tagsRow: View = itemView.findViewById(R.id.template_tags_row)
        private val tags: TextView = itemView.findViewById(R.id.template_tags)
        private val activeBadge: TextView = itemView.findViewById(R.id.template_active_badge)
        private val apply: Button = itemView.findViewById(R.id.template_apply)
        private val more: ImageButton = itemView.findViewById(R.id.template_more)

        fun bind(
            item: TemplateCardItem,
            onApply: (StyleTemplate) -> Unit,
            onMore: (View, StyleTemplate) -> Unit,
            showActions: Boolean,
        ) {
            val template = item.template
            val context = itemView.context

            val nameRes = template.nameKey?.let {
                context.resources.getIdentifier(it, "string", context.packageName)
            } ?: 0
            name.text = if (nameRes != 0) context.getString(nameRes) else template.name

            author.text = context.getString(R.string.template_author_by, template.author)

            val tagText = template.tags.joinToString(" · ")
            tags.text = tagText
            tagsRow.visibility = if (tagText.isEmpty()) View.GONE else View.VISIBLE

            preview.setPalette(
                template.palette["accent"] ?: DEFAULT_ACCENT,
                template.palette["surface"] ?: DEFAULT_SURFACE,
            )

            activeBadge.visibility = if (item.active) View.VISIBLE else View.GONE

            if (item.supported) {
                apply.text = context.getString(R.string.template_apply)
                apply.isEnabled = true
                apply.alpha = 1f
                apply.setOnClickListener { onApply(template) }
            } else {
                apply.text = context.getString(R.string.template_unsupported)
                apply.isEnabled = false
                apply.alpha = 0.5f
                apply.setOnClickListener(null)
            }

            more.visibility = if (showActions) View.VISIBLE else View.GONE
            more.setOnClickListener(if (showActions) { { onMore(it, template) } } else null)
        }
    }

    private companion object {
        val DEFAULT_ACCENT = 0xFF3478F6.toInt()
        val DEFAULT_SURFACE = 0xFF1B1B1F.toInt()
    }
}
