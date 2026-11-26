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
package com.sevtinge.hypercraft.hooker.systemui;

import androidx.annotation.NonNull;
import androidx.preference.Preference;

import com.sevtinge.hypercraft.core.R;
import com.sevtinge.hypercraft.dashboard.DashboardFragment;
import com.sevtinge.hypercraft.libhook.rules.systemui.style.StylePreset;

/**
 * Style preset manager screen: apply a built-in style bundle in one step.
 * Style templates are managed from the template gallery entry.
 */
public class StylePresetSettings extends DashboardFragment
    implements Preference.OnPreferenceChangeListener {

    @Override
    public int getPreferenceScreenResId() {
        return R.xml.system_ui_style_presets;
    }

    @Override
    public void initPrefs() {
        Preference preset = findPreference("prefs_key_style_preset");
        if (preset != null) {
            preset.setOnPreferenceChangeListener(this);
        }
    }

    @Override
    public boolean onPreferenceChange(@NonNull Preference preference, @NonNull Object newValue) {
        if ("prefs_key_style_preset".equals(preference.getKey())) {
            StylePreset.byId(String.valueOf(newValue)).apply();
        }
        return true;
    }
}
