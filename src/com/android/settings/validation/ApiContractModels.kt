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

package com.android.settings.validation

import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable

/** Data structures directly representing the static settings_api.json contract. */
@Serializable
data class ApiContractFile(
    val screens: List<ApiScreenContract>,
    val preferences: List<ApiPreferenceContract>,
)

@Serializable
data class ApiScreenContract(
    val screenKey: String,
    val purpose: String,
    val parameters: List<ApiParamContract>,
    val sensitivity: String,
    val permissions: List<String>,
    val preconditions: List<String>,
)

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class ApiPreferenceContract(
    val screenKey: String,
    val prefKey: String,
    val type: String,
    val purpose: String,
    val parameters: List<ApiParamContract>,
    val sensitivity: String,
    val get: ApiAccessContract?,
    val set: ApiAccessContract?,
    @EncodeDefault(EncodeDefault.Mode.NEVER) val introducedVersion: String? = null,
)

@Serializable
data class ApiAccessContract(val permissions: List<String>, val preconditions: List<String>)

@Serializable
data class ApiParamContract(
    val name: String,
    val type: String,
    val purpose: String,
    val required: Boolean,
)
