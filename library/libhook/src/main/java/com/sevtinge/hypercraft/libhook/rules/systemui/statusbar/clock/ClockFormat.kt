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
 *
 * Characters inside a `'...'` literal are never interpreted, so quoted text
 * such as `'Hours'` keeps its meaning. `''` is the SimpleDateFormat escape for
 * a literal apostrophe, which the scanners consume as a pair.
 */
object ClockFormat {

    private const val QUOTE = '\''

    /** Pattern letters that select the hour field. */
    private const val HOUR_TOKENS = "HhKk"

    /**
     * Returns [pattern] with the 12-hour conversion and an `a` marker applied
     * when [showAmPm] is true (an existing marker is kept rather than
     * duplicated), or with the marker removed when it is false.
     */
    fun withAmPm(pattern: String, showAmPm: Boolean): String {
        if (pattern.isEmpty()) return pattern
        return pattern.split("\n").joinToString("\n") { line ->
            when {
                line.isEmpty() || !hasTimeToken(line) -> line
                showAmPm -> addAmPm(line)
                else -> removeAmPm(line)
            }
        }
    }

    private fun addAmPm(line: String): String {
        val converted = convertHours(line)
        // A marker may be leading (`a hh:mm`) as well as trailing; converting the
        // hour field first keeps `HH:mm a` a 12-hour clock instead of `14:30 PM`.
        if (hasMarker(converted)) return converted
        return converted.trimEnd() + " a"
    }

    private fun removeAmPm(line: String): String {
        if (!hasMarker(line)) return line
        val out = StringBuilder(line.length)
        var quoted = false
        var index = 0
        while (index < line.length) {
            val ch = line[index]
            if (ch == QUOTE) {
                // `''` is the SimpleDateFormat escape for a literal apostrophe.
                if (index + 1 < line.length && line[index + 1] == QUOTE) {
                    out.append(QUOTE).append(QUOTE)
                    index += 2
                    continue
                }
                quoted = !quoted
                out.append(ch)
                index++
                continue
            }
            if (!quoted) {
                if (ch == 'a') {
                    // Drop the separator that belongs to the marker, so
                    // `hh:mm a` becomes `hh:mm` and `a hh:mm` becomes `HH:mm`.
                    if (out.isNotEmpty() && out.last() == ' ') {
                        out.setLength(out.length - 1)
                    } else if (index + 1 < line.length && line[index + 1] == ' ') {
                        index++
                    }
                    index++
                    continue
                }
                if (ch == 'h') {
                    out.append('H')
                    index++
                    continue
                }
            }
            out.append(ch)
            index++
        }
        return out.toString()
    }

    /** Converts an unquoted 24-hour `H`/`k` field to the 12-hour `h` field. */
    private fun convertHours(line: String): String {
        val out = StringBuilder(line.length)
        var quoted = false
        var index = 0
        while (index < line.length) {
            val ch = line[index]
            if (ch == QUOTE) {
                if (index + 1 < line.length && line[index + 1] == QUOTE) {
                    out.append(QUOTE).append(QUOTE)
                    index += 2
                    continue
                }
                quoted = !quoted
                out.append(ch)
                index++
                continue
            }
            out.append(if (!quoted && (ch == 'H' || ch == 'k')) 'h' else ch)
            index++
        }
        return out.toString()
    }

    private fun hasMarker(line: String): Boolean =
        anyUnquoted(line) { it == 'a' }

    private fun hasTimeToken(line: String): Boolean =
        anyUnquoted(line) { it in HOUR_TOKENS }

    private inline fun anyUnquoted(line: String, predicate: (Char) -> Boolean): Boolean {
        var quoted = false
        var index = 0
        while (index < line.length) {
            val ch = line[index]
            if (ch == QUOTE) {
                if (index + 1 < line.length && line[index + 1] == QUOTE) {
                    index += 2
                    continue
                }
                quoted = !quoted
                index++
                continue
            }
            if (!quoted && predicate(ch)) return true
            index++
        }
        return false
    }
}
