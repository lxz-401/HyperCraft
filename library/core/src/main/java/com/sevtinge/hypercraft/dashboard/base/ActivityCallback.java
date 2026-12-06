/*
 * This file is part of HyperCraft.

 * HyperCraft is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as
 * published by the Free Software Foundation, either version 3 of the
 * License.

 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU Affero General Public License for more details.

 * You should have received a copy of the GNU Affero General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.

 * Copyright (C) 2023-2026 HyperCraft Contributions
 */
package com.sevtinge.hypercraft.dashboard.base;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.text.TextUtils;

import androidx.fragment.app.Fragment;
import androidx.preference.Preference;

import com.sevtinge.hypercraft.common.log.AndroidLog;
import com.sevtinge.hypercraft.dashboard.SubSettings;
import com.sevtinge.hypercraft.prefs.XmlPreference;
import com.sevtinge.hypercraft.utils.SettingLauncherHelper;

public interface ActivityCallback {

    default void replaceFragment(Fragment fragment, String tag) {
        //mFragmentManager.beginTransaction().replace(R.id.frame_content, fragment, tag).commit();
    }

    default Bundle getArguments(Intent intent) {
        Bundle args = intent.getBundleExtra(":settings:show_fragment_args");
        String showFragmentTitle = intent.getStringExtra(":settings:show_fragment_title");
        int showFragmentTitleResId = intent.getIntExtra(":settings:show_fragment_title_resid", 0);
        if (args != null) {
            args.putString(":fragment:show_title", showFragmentTitle);
            args.putInt(":fragment:show_title_resid", showFragmentTitleResId);
        }
        return args;
    }

    default String getInitialFragmentName(Intent intent) {
        return intent.getStringExtra(":settings:show_fragment");
    }

    default Fragment getTargetFragment(Context context, String initialFragmentName, Bundle savedInstanceState) {
        try {
            return Fragment.instantiate(context, initialFragmentName, savedInstanceState);
        } catch (Exception e) {
            AndroidLog.e("ActivityCallback", "getTargetFragment failed", e);
            return null;
        }
    }

    default void onStartSubSettingsForArguments(Context context, Preference preference, boolean isAddPreferenceKey) {
        onStartSettingsForArguments(context, SubSettings.class, preference, isAddPreferenceKey);
    }

    default void onStartSettingsForArguments(Context context, Class<?> cls, Preference preference, boolean isAddPreferenceKey) {
        Bundle args = null;

        if (isAddPreferenceKey) {
            args = new Bundle();
            args.putString("key", preference.getKey());
        }

        if (preference instanceof XmlPreference xmlPreference) {
            if (args == null) args = new Bundle();
            args.putInt(":settings:fragment_resId", xmlPreference.getInflatedXml());
        } else {
            Intent intent = preference.getIntent();
            if (intent != null) {
                Bundle bundle = intent.getExtras();
                if (bundle != null) {
                    String xmlPath = bundle.getString("inflatedXml");
                    if (!TextUtils.isEmpty(xmlPath)) {
                        if (args == null) args = new Bundle();
                        String[] split = xmlPath.split("\\/");

                        if (split.length == 3) {
                            int extension = split[2].indexOf('.');
                            String resourceName = extension >= 0 ? split[2].substring(0, extension) : split[2];
                            if (!TextUtils.isEmpty(resourceName)) {
                                args.putInt(":settings:fragment_resId", context.getResources().getIdentifier(resourceName, split[1], context.getPackageName()));
                            }
                        }
                    }
                }
            }
        }

        String mFragmentName = preference.getFragment();
        CharSequence title = preference.getTitle();
        String mTitle = title != null ? title.toString() : "";
        // `<extra>` entries on the preference become fragment arguments, so a
        // preference can scope the screen it opens (e.g. style_category).
        Bundle extras = preference.getExtras();
        if (extras != null && !extras.isEmpty()) {
            if (args == null) args = new Bundle();
            args.putAll(extras);
        }
        SettingLauncherHelper.onStartSettingsForArguments(context, cls, mFragmentName, args, mTitle);
    }
}
