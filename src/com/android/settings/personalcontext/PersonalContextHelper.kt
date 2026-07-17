/*
 * Copyright (C) 2026 The Android Open Source Project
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

package com.android.settings.personalcontext

import android.content.Context
import android.os.ServiceManager.ServiceNotFoundException
import android.service.personalcontext.PersonalContextManager

/** Helper extension to get Personal Context manager service, catching exceptions if not found. */
fun Context.getPersonalContextManager(): PersonalContextManager? {
    if (
        !resources.getBoolean(
            com.android.internal.R.bool.config_enablePersonalContextManagerService
        )
    ) {
        return null
    }
    return try {
        getSystemService(PersonalContextManager::class.java)
    } catch (e: ServiceNotFoundException) {
        null
    }
}

/** Helper extension to check if Personal Context service is available on the device. */
fun Context.isPersonalContextAvailable(): Boolean {
    return getPersonalContextManager() != null
}
