/*
 * Copyright (C) 2025 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.android.settings.appinteraction

import android.content.Context
import android.content.pm.PackageManager
import android.os.UserManager
import android.permission.flags.Flags

/** AppInteractionAccess specific utility functions */
object AppInteractionAccessUtil {
    fun isAppInteractionAccessEnabled(context: Context): Boolean {
        val packageManager = context.getPackageManager()
        val userManager = context.getSystemService(Context.USER_SERVICE) as UserManager
        return Flags.appFunctionAccessApiEnabled() &&
            Flags.appFunctionAccessUiEnabled() &&
            !userManager.isProfile &&
            !packageManager.hasSystemFeature(PackageManager.FEATURE_AUTOMOTIVE) &&
            !packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK) &&
            !packageManager.hasSystemFeature(PackageManager.FEATURE_WATCH)
    }
}
