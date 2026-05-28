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

package com.android.settings.network.apn

import android.content.Context
import com.android.settings.overlay.FeatureFactory.Companion.featureFactory
import com.android.settingslib.datastore.ApiContext
import com.android.settingslib.metadata.preferencesapi.SafetyAnnotated
import com.android.settingslib.metadata.preferencesapi.types.EType
import com.android.settingslib.metadata.preferencesapi.types.FiniteOptionsType
import com.android.settingslib.metadata.preferencesapi.unsafe

/** A type representing an APN key. */
// This is only open to allow the companion object to be created. Do not subclass.
open class ApnKey : FiniteOptionsType<ApnsRepository.ApnKeyData, String> {
    private val repository
        get() = featureFactory.telephonyFeatureProvider.apnsRepository

    override val externalType: EType<String> = EType.String

    override fun getDescription(context: Context): String = "An APN Key"

    override fun getKey(): String = "ApnKey"

    override suspend fun getOptions(
        context: Context,
        apiContext: ApiContext,
    ): List<Pair<SafetyAnnotated<String>, SafetyAnnotated<String>>> {
        return repository.getApnList().map { it.key.unsafe() to it.description.unsafe() }.toList()
    }

    override fun convertInternalToExternal(internalValue: ApnsRepository.ApnKeyData): String =
        internalValue.key

    override fun convertExternalToInternal(externalValue: String): ApnsRepository.ApnKeyData {
        val apnData = repository.getApnKeyData(externalValue)
        return apnData ?: error("APN data not found!")
    }

    companion object : ApnKey()
}
