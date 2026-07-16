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

package com.android.settings.bluetooth.ui.composable

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.android.settings.R

/** A composable list item displaying information about a single audio stream. */
@Composable
fun AudioStreamRow(
    broadcastName: String,
    audioContextType: String,
    isEncrypted: Boolean,
    isStreamSynced: Boolean,
    onRowClick: () -> Unit,
    onGearClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val containerColor =
        if (isStreamSynced) {
            MaterialTheme.colorScheme.secondaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceBright
        }
    ListItem(
        modifier = modifier.clickable(onClick = onRowClick),
        colors = ListItemDefaults.colors(containerColor = containerColor),
        supportingContent = {
            Text(
                text = audioContextType,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        trailingContent = {
            Box(modifier = Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                if (isEncrypted && !isStreamSynced) {
                    Icon(
                        imageVector = Icons.Outlined.Lock,
                        contentDescription = stringResource(R.string.encrypted_summary),
                    )
                } else {
                    IconButton(onClick = onGearClick) {
                        Icon(
                            painter = painterResource(R.drawable.ic_settings_accent),
                            contentDescription = stringResource(R.string.go_to_settings),
                        )
                    }
                }
            }
        },
    ) {
        Text(text = broadcastName, color = MaterialTheme.colorScheme.onSurface)
    }
}
