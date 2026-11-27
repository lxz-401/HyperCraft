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
package com.sevtinge.hypercraft.prefs;

import android.content.Context;
import android.util.AttributeSet;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import fan.preference.DropDownPreference;

/**
 * Dropdown that also tolerates values stored as a number.
 *
 * <p>Style templates persist their values with the type recorded in the template
 * (for example {@code 500} for a weight or {@code 0.05} for letter spacing).
 * The stock dropdown calls {@link #getPersistedString} unconditionally, which
 * throws {@link ClassCastException} when the same key currently holds a number.
 * This class reads the raw value instead and re-persists it as the string the
 * dropdown expects.</p>
 */
public class NumericDropDownPreference extends DropDownPreference {

    public NumericDropDownPreference(@NonNull Context context) {
        this(context, null);
    }

    public NumericDropDownPreference(@NonNull Context context, @Nullable AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public NumericDropDownPreference(@NonNull Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
    }

    @Override
    protected void onSetInitialValue(@Nullable Object defaultValue) {
        String fallback = String.valueOf(defaultValue);
        String persisted;
        try {
            persisted = getPersistedString(fallback);
        } catch (ClassCastException ignored) {
            Object raw = getSharedPreferences().getAll().get(getKey());
            persisted = raw == null ? fallback : String.valueOf(raw);
        }
        setValue(persisted);
    }
}
