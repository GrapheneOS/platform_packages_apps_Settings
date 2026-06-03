/*
 * Copyright (C) 2021 The Android Open Source Project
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

package com.android.settings.accessibility;

import static com.google.common.truth.Truth.assertThat;

import android.app.settings.SettingsEnums;
import android.content.Context;

import androidx.fragment.app.testing.FragmentScenario;
import androidx.test.core.app.ApplicationProvider;

import com.android.settings.R;
import com.android.settings.accessibility.buttonshortcutsetting.ui.ButtonShortcutSettingScreen;

import org.junit.After;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.junit.MockitoJUnit;
import org.mockito.junit.MockitoRule;
import org.robolectric.RobolectricTestRunner;

/** Tests for {@link AccessibilityButtonFragment}. */
@RunWith(RobolectricTestRunner.class)
public class AccessibilityButtonFragmentTest {

    @Rule
    public MockitoRule mMockitoRule = MockitoJUnit.rule();
    private final Context mContext = ApplicationProvider.getApplicationContext();
    private FragmentScenario<AccessibilityButtonFragment> mFragmentScenario;

    @After
    public void cleanUp() {
        if (mFragmentScenario != null) {
            mFragmentScenario.close();
        }
    }

    @Test
    public void getMetricsCategory_returnsCorrectCategory() {
        assertThat(new AccessibilityButtonFragment().getMetricsCategory()).isEqualTo(
                SettingsEnums.ACCESSIBILITY_BUTTON_SETTINGS);
    }

    @Test
    public void getLogTag_returnsCorrectTag() {
        assertThat(new AccessibilityButtonFragment().getLogTag())
                .isEqualTo("AccessibilityButtonFragment");
    }

    @Test
    public void launchFragment_setCorrectTitle() {
        mFragmentScenario = launchFragment();

        mFragmentScenario.onFragment(fragment -> {
            assertThat(fragment.getActivity().getTitle().toString()).isEqualTo(
                    mContext.getString(R.string.accessibility_button_title));
        });
    }

    @Test
    public void getPreferenceScreenBindingKey_returnsCorrespondingScreenKey() {
        assertThat(new AccessibilityButtonFragment().getPreferenceScreenBindingKey(mContext))
                .isEqualTo(ButtonShortcutSettingScreen.KEY);
    }

    private FragmentScenario<AccessibilityButtonFragment> launchFragment() {
        return FragmentScenario.launch(AccessibilityButtonFragment.class);
    }
}
