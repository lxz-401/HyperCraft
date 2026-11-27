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
package com.sevtinge.hypercraft.libhook.rules.systemui.statusbar.clock

import android.graphics.Typeface
import java.util.concurrent.ConcurrentHashMap

/**
 * Cached [Typeface] lookup for the Clock Studio.
 *
 * `Typeface.create()` is fairly expensive and runs on every `updateTime` pass,
 * so families and weights are cached for the lifetime of the SystemUI process.
 * Unknown families fall back to the platform default instead of throwing.
 */
object ClockTypography {

    private const val FAMILY_SYSTEM = "system"

    private val cache = ConcurrentHashMap<String, Typeface>()

    fun typeface(family: String, weight: Int): Typeface {
        val key = "$family:$weight"
        cache[key]?.let { return it }
        val resolved = runCatching {
            val base = if (family.isEmpty() || family == FAMILY_SYSTEM) {
                Typeface.DEFAULT
            } else {
                Typeface.create(family, Typeface.NORMAL)
            }
            Typeface.create(base, weight, false)
        }.getOrDefault(Typeface.DEFAULT)
        cache[key] = resolved
        return resolved
    }
}
