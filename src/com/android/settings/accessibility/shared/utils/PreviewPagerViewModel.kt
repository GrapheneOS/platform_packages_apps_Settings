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

package com.android.settings.accessibility.shared.utils

import android.content.Context
import android.content.ContextWrapper
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider

/**
 * A generic ViewModel used to persist page indices of preview pagers across configuration changes.
 * Scoped to the host FragmentActivity.
 */
class PreviewPagerViewModel : ViewModel() {
    private val pageIndices = HashMap<String, Int>()

    /** Returns the cached page index for the given [key], or null if not cached. */
    fun getPageIndex(key: String): Int? = pageIndices[key]

    /** Sets the cached page index for the given [key]. */
    fun setPageIndex(key: String, index: Int) {
        pageIndices[key] = index
    }

    companion object {
        /**
         * Returns the Activity-scoped PreviewPagerViewModel, or null if the context is not
         * associated with a FragmentActivity.
         */
        @JvmStatic
        fun get(context: Context): PreviewPagerViewModel? {
            val activity = context.findActivity() ?: return null
            if (activity.isFinishing || activity.isDestroyed) {
                return null
            }
            return try {
                ViewModelProvider(activity)[PreviewPagerViewModel::class.java]
            } catch (_: IllegalStateException) {
                null
            }
        }
    }
}

private fun Context.findActivity(): FragmentActivity? {
    if (this is FragmentActivity) {
        return this
    }
    if (this is ContextWrapper) {
        return baseContext.findActivity()
    }
    return null
}
