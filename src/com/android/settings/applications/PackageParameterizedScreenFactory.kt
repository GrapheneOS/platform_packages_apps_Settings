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

package com.android.settings.applications

import android.content.Context
import android.os.Bundle
import com.android.settingslib.metadata.KeyParametersSchema
import com.android.settingslib.metadata.ParameterizedPreferenceScreenArgumentsFactory
import com.android.settingslib.metadata.ValidatedKeyParameters
import com.android.settingslib.spaprivileged.model.app.AppListRepositoryImpl
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map

/** A helper factory to reduce boilerplate for package-parameterized screens. */
class PackageParameterizedScreenFactory(
    private val paramName: String,
    private val type: InstalledPackageName = InstalledPackageName,
    private val required: Boolean = true,
    private val packageFlowProvider: (Context) -> Flow<String> = { context ->
        flow {
            val repo = AppListRepositoryImpl(context)
            repo.loadAndMaybeExcludeSystemApps(context.userId, true).forEach { app ->
                emit(app.packageName)
            }
        }
    },
) : ParameterizedPreferenceScreenArgumentsFactory {

    override val parametersSchema = KeyParametersSchema {
        parameter(paramName, "The package name of the app", required = required, type = type)
    }

    override fun keyParameters(context: Context): Flow<ValidatedKeyParameters> {
        return parameters(context).map { bundle -> parametersSchema.prepare(bundle) }
    }

    @Deprecated(
        "This method will be removed once the catalyst framework stops passing the arguments as a bundle. Use keyParameters instead."
    )
    fun parameters(context: Context): Flow<Bundle> =
        packageFlowProvider(context).map { pkg -> Bundle(1).apply { putString(paramName, pkg) } }
}
