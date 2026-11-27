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

/**
 * Pure helpers that add or remove an AM/PM marker in a MIUI clock format
 * pattern. Kept free of Android types so it can be unit tested on the JVM.
 *
 * MIUI format patterns may contain several lines (the two-line clock styles);
 * a line is only touched when it actually renders a time token (`H`, `h`, `K`
 * or `k`), so a date line such as `M/d E` keeps its previous meaning.
 */
object ClockFormat {

    /** A time token that is not part of a longer alphabetic run. */
    private val TIME_TOKEN = Regex("(^|[^A-Za-z])([HhKk])")

    /** An AM/PM suffix that already is the last character of the line. */
    private val TRAILING_AM_PM = Regex("\\s+a\\s*$")

    /**
     * Returns [pattern] with the 12-hour conversion and a trailing `a` applied
     * when [showAmPm] is true, or with the marker removed when it is false.
     */
    fun withAmPm(pattern: String, showAmPm: Boolean): String {
        if (pattern.isEmpty()) return pattern
        return pattern.split("\n").joinToString("\n") { line ->
            when {
                line.isEmpty() || !TIME_TOKEN.containsMatchIn(line) -> line
                showAmPm -> addAmPm(line)
                else -> removeAmPm(line)
            }
        }
    }

    private fun addAmPm(line: String): String {
        if (TRAILING_AM_PM.containsMatchIn(line)) return line
        val converted = line.replace("HH", "hh").replace('H', 'h')
        return converted.trimEnd() + " a"
    }

    private fun removeAmPm(line: String): String {
        val trimmed = line.trimEnd()
        if (!TRAILING_AM_PM.containsMatchIn(trimmed)) return line
        return trimmed
            .replace(TRAILING_AM_PM, "")
            .replace("hh", "HH")
            .replace('h', 'H')
    }
}
