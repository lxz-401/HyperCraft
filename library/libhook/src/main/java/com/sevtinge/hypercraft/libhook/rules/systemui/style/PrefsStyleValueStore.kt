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

import com.sevtinge.hypercraft.common.utils.PrefsBridge

/**
 * [StyleValueStore] backed by [PrefsBridge].
 *
 * Writes go through [PrefsBridge.putByApp] so only the app process mutates
 * preferences; hook processes keep treating them as read-only. Reading a key
 * always yields its catalog default when unset, so [read] never returns null.
 */
class PrefsStyleValueStore : StyleValueStore {

    override fun read(key: String): Any {
        val spec = StyleKeyCatalog.require(key)
        return when (spec.type) {
            StyleValueType.BOOLEAN ->
                PrefsBridge.getBoolean(key, spec.defaultValue as Boolean)
            StyleValueType.INT ->
                PrefsBridge.getInt(key, spec.defaultValue as Int)
            StyleValueType.FLOAT ->
                PrefsBridge.getFloat(key, spec.defaultValue as Float)
            StyleValueType.STRING ->
                PrefsBridge.getString(key, spec.defaultValue as String)
            StyleValueType.STRING_SET ->
                PrefsBridge.getStringSet(key, spec.defaultValue as Set<String>)
                    ?: spec.defaultValue
        }
    }

    override fun write(key: String, value: Any) {
        PrefsBridge.putByApp(key, value)
    }

    override fun erase(key: String) {
        PrefsBridge.removeByApp(key)
    }
}
