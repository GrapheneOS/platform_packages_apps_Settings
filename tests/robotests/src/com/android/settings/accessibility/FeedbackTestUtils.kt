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

package com.android.settings.accessibility

import android.content.Context
import org.mockito.kotlin.spy
import org.mockito.kotlin.whenever

object FeedbackTestUtils {
    /**
     * Creates a spied ContextWrapper around the provided [baseContext] that mocks the
     * config_launch_feedback_reporter_in_new_task boolean resource to return [launchInNewTask].
     */
    fun createSpiedContextWithFeedbackFlag(
        baseContext: Context,
        launchInNewTask: Boolean,
    ): Context {
        val spiedResources = spy(baseContext.resources)
        whenever(
                spiedResources.getBoolean(
                    com.android.settings.R.bool.config_launch_feedback_reporter_in_new_task
                )
            )
            .thenReturn(launchInNewTask)

        return object : android.content.ContextWrapper(baseContext) {
            override fun getResources(): android.content.res.Resources {
                return spiedResources
            }

            override fun getSystemService(name: String): Any? {
                if (Context.LAYOUT_INFLATER_SERVICE == name) {
                    val inflater = super.getSystemService(name) as android.view.LayoutInflater
                    return inflater.cloneInContext(this)
                }
                return super.getSystemService(name)
            }
        }
    }
}
