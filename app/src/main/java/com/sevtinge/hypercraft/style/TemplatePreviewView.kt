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

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View

/**
 * Draws a small, palette-driven mock-up of a style: status bar clock, three
 * quick-settings tiles and a volume capsule.
 *
 * Colours come from the template's `palette`, so a preview never needs its own
 * artwork. All geometry is scaled from density; [onDraw] reuses its paint and
 * rect and allocates nothing.
 */
class TemplatePreviewView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    private var accent = DEFAULT_ACCENT
    private var surface = DEFAULT_SURFACE

    private val density = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()

    /** Updates the preview colours and redraws. */
    fun setPalette(accent: Int, surface: Int) {
        this.accent = accent
        this.surface = surface
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val d = density
        val w = width.toFloat()
        val h = height.toFloat()

        // Card-like surface.
        rect.set(0f, 0f, w, h)
        paint.color = surface
        paint.alpha = 255
        canvas.drawRoundRect(rect, 12f * d, 12f * d, paint)

        // Status bar clock, top-left.
        paint.color = accent
        paint.textSize = 14f * d
        canvas.drawText("9:41", 12f * d, 12f * d - paint.ascent(), paint)

        // Three quick-settings tiles, centred vertically.
        val tile = 16f * d
        val gap = 6f * d
        val tileRowWidth = tile * 3 + gap * 2
        val tileTop = (h - tile) / 2f
        var tileLeft = (w - tileRowWidth) / 2f
        paint.alpha = (255 * 0.9f).toInt()
        repeat(3) {
            rect.set(tileLeft, tileTop, tileLeft + tile, tileTop + tile)
            canvas.drawRoundRect(rect, 5f * d, 5f * d, paint)
            tileLeft += tile + gap
        }

        // Volume capsule near the bottom, with its filled portion.
        val capsuleWidth = w * 0.6f
        val capsuleHeight = 8f * d
        val capsuleLeft = (w - capsuleWidth) / 2f
        val capsuleTop = h - 12f * d - capsuleHeight
        val radius = capsuleHeight / 2f
        paint.alpha = (255 * 0.4f).toInt()
        rect.set(capsuleLeft, capsuleTop, capsuleLeft + capsuleWidth, capsuleTop + capsuleHeight)
        canvas.drawRoundRect(rect, radius, radius, paint)

        paint.alpha = 255
        rect.set(capsuleLeft, capsuleTop, capsuleLeft + capsuleWidth * 0.55f, capsuleTop + capsuleHeight)
        canvas.drawRoundRect(rect, radius, radius, paint)
    }

    private companion object {
        val DEFAULT_ACCENT = 0xFF3478F6.toInt()
        val DEFAULT_SURFACE = 0xFF1B1B1F.toInt()
    }
}
