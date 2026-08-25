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

package com.android.settings.appfunctions.utils

import android.content.Context
import android.content.pm.ApplicationInfo
import android.provider.Settings.Global
import com.android.settings.appfunctions.executors.APP_FUNCTION_INCLUDE_SCREEN_KEY_IN_DESCRIPTION
import com.android.settingslib.graph.PreconditionState
import com.android.settingslib.graph.ScreenDefinition
import com.android.settingslib.graph.proto.PreconditionStability

/**
 * Builds a single description paragraph from a list of description parts.
 *
 * Each non-blank part is joined by [separator], and any accidental double periods (`..`) are
 * normalized to a single period (`.`).
 */
fun buildDescriptionParagraph(vararg parts: CharSequence?, separator: String = ". "): String {
    return parts
        .filterNotNull()
        .filter { it.isNotBlank() }
        .joinToString(separator)
        .replace("..", ".")
}

/**
 * Builds the description for a Catalyst preference screen from its definition and preconditions.
 */
fun buildScreenDescription(
    context: Context,
    screenDef: ScreenDefinition,
    preconditionStates: Map<String, PreconditionState>,
): String {
    val list = mutableListOf<String>()
    if (shouldIncludeScreenKey(context)) {
        list.add("[key=${screenDef.key}]")
    }
    if (screenDef.purpose.isNotEmpty()) {
        list.add(screenDef.purpose)
    }

    val accessRelations = screenDef.preconditions
    val accessDescriptions =
        accessRelations
            .map { it.preconditionKey }
            .mapNotNull { preconditionStates[it]?.definition?.description }
            .filter { it.isNotEmpty() }
    if (accessDescriptions.isNotEmpty()) {
        list.add("Preconditions to accessing: ${accessDescriptions.joinToString(", ")}.")
    }

    val accessPrecondStates =
        accessRelations.map { it.preconditionKey }.mapNotNull { preconditionStates[it] }
    val stableAccessFailures =
        accessPrecondStates
            .mapNotNull { precondState ->
                val instances = precondState.instances ?: emptySet()
                if (instances.isEmpty()) {
                    null
                } else {
                    val failures = instances.filter {
                        !it.allowed &&
                            it.stabilityLevel ==
                                PreconditionStability.STABLE_UNTIL_APK_UPDATE.number
                    }
                    if (failures.size == instances.size) {
                        failures
                            .mapNotNull { it.disallowedReason }
                            .firstOrNull { it.isNotEmpty() }
                    } else {
                        null
                    }
                }
            }
            .toSet()
    if (stableAccessFailures.isNotEmpty()) {
        list.add(
            "This is permanently unavailable on this device due to: ${stableAccessFailures.joinToString(", ")}."
        )
    }

    return buildDescriptionParagraph(*list.toTypedArray())
}

private fun shouldIncludeScreenKey(context: Context): Boolean {
    val isDebuggable =
        (context.applicationContext.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
    return isDebuggable &&
        Global.getInt(
            context.contentResolver,
            APP_FUNCTION_INCLUDE_SCREEN_KEY_IN_DESCRIPTION,
            0,
        ) == 1
}

