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
package com.sevtinge.hypercraft.libhook.rules.systemui.statusbar.battery

import com.sevtinge.hypercraft.common.log.XposedLog
import io.github.lingqiqi5211.ezhooktool.xposed.dsl.createBeforeHooks
import io.github.lingqiqi5211.ezhooktool.xposed.dsl.getObjectFieldOrNull
import java.util.concurrent.atomic.AtomicBoolean

/**
 * MIUI's `NetworkSpeedView.onDarkChanged` forwards to `updateLightDarkTint$1`,
 * which calls `setTextColor()` on both `mNetworkSpeedNumberText` and
 * `mNetworkSpeedUnitText` without any null check. A `NetworkSpeedView` that is
 * built programmatically (as the battery text icons are) never runs
 * `onFinishInflate()`, so those fields stay null until they are assigned
 * explicitly, and SystemUI crashes while the keyguard icon group is registered.
 *
 * The text icons assign both fields when they are created; this guard keeps an
 * unexpected construction path from taking SystemUI down in a crash loop.
 */
internal object NetworkSpeedViewTintGuard {

    private const val TAG = "NetworkSpeedViewTintGuard"
    private const val METHOD_ON_DARK_CHANGED = "onDarkChanged"
    private const val FIELD_NETWORK_SPEED_NUMBER_TEXT = "mNetworkSpeedNumberText"
    private const val FIELD_NETWORK_SPEED_UNIT_TEXT = "mNetworkSpeedUnitText"

    private val installed = AtomicBoolean(false)

    fun install(nsvCls: Class<*>, packageName: String) {
        if (!installed.compareAndSet(false, true)) return

        runCatching {
            nsvCls.declaredMethods
                .filter {
                    it.name == METHOD_ON_DARK_CHANGED && it.parameterCount == 3
                }
                .createBeforeHooks { param ->
                    val view = param.thisObject
                    if (view.getObjectFieldOrNull(FIELD_NETWORK_SPEED_NUMBER_TEXT) == null ||
                        view.getObjectFieldOrNull(FIELD_NETWORK_SPEED_UNIT_TEXT) == null
                    ) {
                        param.result = null
                    }
                }
        }.onFailure {
            XposedLog.e(TAG, packageName, "Failed to hook NetworkSpeedView.onDarkChanged: ${it.message}")
        }
    }
}
