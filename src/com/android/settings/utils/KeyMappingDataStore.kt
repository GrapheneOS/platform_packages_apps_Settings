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

package com.android.settings.utils

import com.android.settingslib.datastore.KeyValueStore
import com.android.settingslib.datastore.KeyValueStoreDelegate

/** A [KeyValueStoreDelegate] wrapper that maps a preference UI key to a storage key. */
class KeyMappingDataStore(
    override val keyValueStoreDelegate: KeyValueStore,
    private val key: String,
    private val storageKey: String,
) : KeyValueStoreDelegate {

    private fun mapKey(k: String) = if (k == key) storageKey else k

    override fun contains(key: String): Boolean = super.contains(mapKey(key))

    override fun <T : Any> getDefaultValue(key: String, valueType: Class<T>): T? =
        super.getDefaultValue(mapKey(key), valueType)

    override fun <T : Any> getValue(key: String, valueType: Class<T>): T? =
        super.getValue(mapKey(key), valueType)

    override fun getBoolean(key: String): Boolean? = super.getBoolean(mapKey(key))

    override fun getFloat(key: String): Float? = super.getFloat(mapKey(key))

    override fun getInt(key: String): Int? = super.getInt(mapKey(key))

    override fun getLong(key: String): Long? = super.getLong(mapKey(key))

    override fun getString(key: String): String? = super.getString(mapKey(key))

    override fun <T : Any> setValue(key: String, valueType: Class<T>, value: T?) =
        super.setValue(mapKey(key), valueType, value)

    override fun setBoolean(key: String, value: Boolean?) = super.setBoolean(mapKey(key), value)

    override fun setFloat(key: String, value: Float?) = super.setFloat(mapKey(key), value)

    override fun setInt(key: String, value: Int?) = super.setInt(mapKey(key), value)

    override fun setLong(key: String, value: Long?) = super.setLong(mapKey(key), value)

    override fun setString(key: String, value: String?) = super.setString(mapKey(key), value)

    // TODO: b/542163918 observation mechanism not working
}

fun KeyValueStore.withKeyMapping(key: String, storageKey: String): KeyValueStore =
    KeyMappingDataStore(this, key, storageKey)
