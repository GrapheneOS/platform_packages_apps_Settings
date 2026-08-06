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

package com.android.settings.safetycenter

import android.safetycenter.SafetyCenterEntry
import android.safetycenter.SafetyCenterIssue
import com.android.settingslib.widget.BannerMessagePreference
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SafetyCenterSeverityConverterTest {

    @Test
    fun toEntrySeverityLevel_criticalWarning_returnsCriticalWarning() {
        assertThat(
                SafetyCenterSeverityConverter.toEntrySeverityLevel(
                    SafetyCenterIssue.ISSUE_SEVERITY_LEVEL_CRITICAL_WARNING
                )
            )
            .isEqualTo(SafetyCenterEntry.ENTRY_SEVERITY_LEVEL_CRITICAL_WARNING)
    }

    @Test
    fun toEntrySeverityLevel_recommendation_returnsRecommendation() {
        assertThat(
                SafetyCenterSeverityConverter.toEntrySeverityLevel(
                    SafetyCenterIssue.ISSUE_SEVERITY_LEVEL_RECOMMENDATION
                )
            )
            .isEqualTo(SafetyCenterEntry.ENTRY_SEVERITY_LEVEL_RECOMMENDATION)
    }

    @Test
    fun toEntrySeverityLevel_ok_returnsOk() {
        assertThat(
                SafetyCenterSeverityConverter.toEntrySeverityLevel(
                    SafetyCenterIssue.ISSUE_SEVERITY_LEVEL_OK
                )
            )
            .isEqualTo(SafetyCenterEntry.ENTRY_SEVERITY_LEVEL_OK)
    }

    @Test
    fun toEntrySeverityLevel_unknown_returnsUnknown() {
        assertThat(SafetyCenterSeverityConverter.toEntrySeverityLevel(/* issueSeverityLevel= */ -1))
            .isEqualTo(SafetyCenterEntry.ENTRY_SEVERITY_LEVEL_UNKNOWN)
    }

    @Test
    fun toBannerAttentionLevel_criticalWarning_returnsHigh() {
        assertThat(
                SafetyCenterSeverityConverter.toBannerAttentionLevel(
                    SafetyCenterIssue.ISSUE_SEVERITY_LEVEL_CRITICAL_WARNING
                )
            )
            .isEqualTo(BannerMessagePreference.AttentionLevel.HIGH)
    }

    @Test
    fun toBannerAttentionLevel_recommendation_returnsMedium() {
        assertThat(
                SafetyCenterSeverityConverter.toBannerAttentionLevel(
                    SafetyCenterIssue.ISSUE_SEVERITY_LEVEL_RECOMMENDATION
                )
            )
            .isEqualTo(BannerMessagePreference.AttentionLevel.MEDIUM)
    }

    @Test
    fun toBannerAttentionLevel_ok_returnsLow() {
        assertThat(
                SafetyCenterSeverityConverter.toBannerAttentionLevel(
                    SafetyCenterIssue.ISSUE_SEVERITY_LEVEL_OK
                )
            )
            .isEqualTo(BannerMessagePreference.AttentionLevel.LOW)
    }

    @Test
    fun toBannerAttentionLevel_unknown_returnsLow() {
        assertThat(
                SafetyCenterSeverityConverter.toBannerAttentionLevel(/* issueSeverityLevel= */ -1)
            )
            .isEqualTo(BannerMessagePreference.AttentionLevel.LOW)
    }
}
