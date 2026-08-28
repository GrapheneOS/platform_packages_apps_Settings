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

package com.android.settings.connecteddevice.associateddevice

import android.companion.Flags
import android.content.Context
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import android.security.authenticationpolicy.AuthenticationPolicyManager
import androidx.preference.PreferenceManager
import androidx.preference.PreferenceScreen
import androidx.test.core.app.ApplicationProvider
import com.android.settings.R
import com.android.settingslib.widget.CandidateInfo
import com.android.settingslib.widget.FooterPreference
import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.ArgumentMatchers.any
import org.mockito.ArgumentMatchers.eq
import org.mockito.Mock
import org.mockito.Mockito.doReturn
import org.mockito.Mockito.spy
import org.mockito.Mockito.verify
import org.mockito.MockitoAnnotations
import org.mockito.kotlin.whenever
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
@EnableFlags(Flags.FLAG_TRUST_PAIRING)
class DeviceAccessSinceLastUnlockFragmentTest {
    @get:Rule val setFlagsRule = SetFlagsRule()
    private lateinit var context: Context

    @Mock private lateinit var authenticationPolicyManager: AuthenticationPolicyManager
    private lateinit var fragment: TestFragment

    @Before
    fun setUp() {
        MockitoAnnotations.openMocks(this)
        val appContext: Context = ApplicationProvider.getApplicationContext()
        context = spy(appContext)
        doReturn(authenticationPolicyManager)
            .whenever(context)
            .getSystemService(AuthenticationPolicyManager::class.java)
        fragment = spy(TestFragment())
        doReturn(context).whenever(fragment).context
        fragment.onAttach(context)
    }

    @Test
    fun getCandidates_returnsFourOptions() {
        val candidates: List<CandidateInfo> = fragment.getCandidatesPublic()
        assertThat(candidates).hasSize(4)
        assertThat(candidates[0].key).isEqualTo("5")
        assertThat(candidates[1].key).isEqualTo("10")
        assertThat(candidates[2].key).isEqualTo("30")
        assertThat(candidates[3].key).isEqualTo("60")
    }

    @Test
    fun getDefaultKey_returnsStoredValue() {
        whenever(
                authenticationPolicyManager.getCrossDeviceLastStrongAuthenticationIntervalMinutes(
                    any()
                )
            )
            .thenReturn(30)
        assertThat(fragment.getDefaultKeyPublic()).isEqualTo("30")
    }

    @Test
    fun setDefaultKey_updatesStoredValue() {
        fragment.setDefaultKeyPublic("30")
        verify(authenticationPolicyManager)
            .setCrossDeviceLastStrongAuthenticationIntervalMinutes(any(), eq(30))
    }

    @Test
    fun addStaticPreferences_addsFooter() {
        val preferenceManager = PreferenceManager(context)
        val screen = preferenceManager.createPreferenceScreen(context)

        fragment.addStaticPreferencesPublic(screen)

        assertThat(screen.preferenceCount).isEqualTo(1)
        val footer = screen.getPreference(0) as FooterPreference
        assertThat(footer.isSelectable).isFalse()
        val title = footer.title
        assertThat(title).isNotNull()
        assertThat(title.toString())
            .isEqualTo(context.getString(R.string.device_access_since_last_unlock_footer))
    }

    // Test sub-class to expose protected methods of the fragment
    open class TestFragment : DeviceAccessSinceLastUnlockFragment() {
        fun getCandidatesPublic(): List<CandidateInfo> {
            return getCandidates()
        }

        fun getDefaultKeyPublic(): String {
            return defaultKey
        }

        fun setDefaultKeyPublic(key: String): Boolean {
            return setDefaultKey(key)
        }

        fun addStaticPreferencesPublic(screen: PreferenceScreen) {
            addStaticPreferences(screen)
        }
    }
}
