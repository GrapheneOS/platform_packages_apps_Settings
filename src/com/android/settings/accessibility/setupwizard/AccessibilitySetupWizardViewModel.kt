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

package com.android.settings.accessibility.setupwizard

import android.app.Application
import android.content.ComponentName
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.android.settings.accessibility.data.AccessibilityRepository
import com.android.settings.accessibility.data.AccessibilityRepositoryProvider
import com.android.settings.accessibility.setupwizard.data.AccessibilityServiceDataBuilder
import com.android.settings.accessibility.setupwizard.data.ServiceData
import com.android.settings.accessibility.setupwizard.data.ServiceDataBuilder
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/**
 * ViewModel for Accessibility Setup Wizard screens.
 *
 * This ViewModel explicitly holds the StateFlows for known accessibility services to ensure data
 * (especially resized icons) is preserved across fragment view recreations.
 */
class AccessibilitySetupWizardViewModel(
    application: Application,
    private val repository: AccessibilityRepository,
    private val builder: ServiceDataBuilder,
) : AndroidViewModel(application) {

    // TalkBack / Screen Reader
    val screenReaderData =
        createServiceFlow(com.android.internal.R.string.config_defaultAccessibilityService)

    // Select to Speak
    val selectToSpeakData =
        createServiceFlow(com.android.internal.R.string.config_defaultSelectToSpeakService)

    private fun createServiceFlow(resId: Int): StateFlow<ServiceData?> {
        val componentName =
            ComponentName.unflattenFromString(getApplication<Application>().getString(resId))
                ?: return MutableStateFlow(ServiceData(isVisible = false))

        return repository
            .getAccessibilityServiceInfoFlow(componentName)
            .distinctUntilChanged()
            .map { info -> builder.build(info) }
            .stateIn(scope = viewModelScope, started = SharingStarted.Lazily, initialValue = null)
    }

    companion object {
        fun provideFactory(application: Application): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return create(application) as T
                }
            }

        @JvmStatic
        fun create(application: Application): AccessibilitySetupWizardViewModel {
            return AccessibilitySetupWizardViewModel(
                application,
                AccessibilityRepositoryProvider.get(application),
                AccessibilityServiceDataBuilder(application),
            )
        }
    }
}
