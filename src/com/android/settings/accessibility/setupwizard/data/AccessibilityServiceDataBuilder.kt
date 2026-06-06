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

package com.android.settings.accessibility.setupwizard.data

import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import androidx.core.graphics.createBitmap
import com.android.settings.R
import com.android.settings.Utils
import com.android.settings.accessibility.extensions.getFeatureName
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext

/** Interface for building [ServiceData] from [AccessibilityServiceInfo]. */
interface ServiceDataBuilder {
    suspend fun build(info: AccessibilityServiceInfo?): ServiceData?
}

/** Concrete implementation of [ServiceDataBuilder]. */
class AccessibilityServiceDataBuilder(
    context: Context,
    private val backgroundDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : ServiceDataBuilder {

    private val context = context.applicationContext

    /**
     * Builds the data model.
     *
     * Note: Resizes icons on the calling thread (should be Dispatchers.IO).
     */
    override suspend fun build(info: AccessibilityServiceInfo?): ServiceData =
        withContext(backgroundDispatcher) {
            if (info == null) {
                return@withContext ServiceData(isVisible = false)
            }

            ServiceData(
                isVisible = true,
                title = info.getFeatureName(context),
                iconBitmap = createResizedIcon(info),
            )
        }

    private fun createResizedIcon(info: AccessibilityServiceInfo): Bitmap {
        val pm = context.packageManager
        val icon = info.resolveInfo.loadIcon(pm)
        val adaptiveIcon = Utils.getAdaptiveIcon(context, icon, Color.WHITE)

        // TODO (b/467926454): Applied theme to customize the icon size of item to avoid resize
        // function entirely.
        val sizePx = context.resources.getDimensionPixelSize(R.dimen.accessibility_icon_size)
        val bitmap = createBitmap(sizePx, sizePx)
        val canvas = Canvas(bitmap)
        adaptiveIcon.setBounds(0, 0, canvas.width, canvas.height)
        adaptiveIcon.draw(canvas)

        return bitmap
    }
}
