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

package com.android.settings.applications.appinfo;

import static com.google.common.truth.Truth.assertThat;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.platform.test.annotations.DisableFlags;
import android.platform.test.annotations.EnableFlags;
import android.platform.test.flag.junit.SetFlagsRule;
import android.view.View;

import androidx.preference.Preference;
import androidx.preference.PreferenceScreen;

import com.android.settings.R;
import com.android.settings.core.BasePreferenceController;
import com.android.settingslib.widget.FooterPreference;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;

@RunWith(RobolectricTestRunner.class)
public class RegisteredAppStoreFooterPreferenceControllerTest {

    private static final String TEST_HELP_URL = "https://example.com/help";

    @Rule
    public final SetFlagsRule mSetFlagsRule = new SetFlagsRule();

    @Mock
    private PackageManager mPackageManager;

    private Context mContext;
    private RegisteredAppStoreFooterPreferenceController mController;

    @Before
    public void setUp() {
        MockitoAnnotations.initMocks(this);
        mContext = spy(RuntimeEnvironment.application);
        when(mContext.getPackageManager()).thenReturn(mPackageManager);
        when(mContext.getString(com.android.internal.R.string.config_registeredAppStoreHelpUrl))
                .thenReturn(TEST_HELP_URL);
        mController = new RegisteredAppStoreFooterPreferenceController(mContext, "test_key");
        mController.setPackageName("Package1");
    }

    @Test
    @EnableFlags(android.permission.flags.Flags.FLAG_REGISTERED_APP_STORE)
    public void getAvailabilityStatus_rasFlagEnabled_isRas_shouldReturnAvailable() {
        when(mPackageManager.isQualifiedRegisteredAppStore("Package1")).thenReturn(true);

        assertThat(mController.getAvailabilityStatus())
                .isEqualTo(BasePreferenceController.AVAILABLE);
    }

    @Test
    @EnableFlags(android.permission.flags.Flags.FLAG_REGISTERED_APP_STORE)
    public void getAvailabilityStatus_rasFlagEnabled_notRas_shouldReturnConditionallyUnavailable() {
        when(mPackageManager.isQualifiedRegisteredAppStore("Package1")).thenReturn(false);

        assertThat(mController.getAvailabilityStatus())
                .isEqualTo(BasePreferenceController.CONDITIONALLY_UNAVAILABLE);
    }

    @Test
    @DisableFlags(android.permission.flags.Flags.FLAG_REGISTERED_APP_STORE)
    public void getAvailabilityStatus_rasFlagDisabled_isRas_shouldReturnConditionallyUnavailable() {
        when(mPackageManager.isQualifiedRegisteredAppStore("Package1")).thenReturn(true);

        assertThat(mController.getAvailabilityStatus())
                .isEqualTo(BasePreferenceController.CONDITIONALLY_UNAVAILABLE);
    }

    @Test
    public void setupFooter_setsLearnMoreTextAndAction() {
        FooterPreference footer = mock(FooterPreference.class);
        mController.setupFooter(footer);

        verify(footer).setLearnMoreText(mContext.getText(R.string.ras_store_learn_more_text));
        verify(footer).setLearnMoreAction(any());
    }

    @Test
    public void setupFooter_clickLearnMore_startsActivityWithCorrectIntent() {
        FooterPreference footer = mock(FooterPreference.class);
        mController.setupFooter(footer);

        ArgumentCaptor<View.OnClickListener> captor =
                ArgumentCaptor.forClass(View.OnClickListener.class);
        verify(footer).setLearnMoreAction(captor.capture());

        captor.getValue().onClick(null);

        ArgumentCaptor<Intent> intentCaptor = ArgumentCaptor.forClass(Intent.class);
        verify(mContext).startActivity(intentCaptor.capture());
        Intent intent = intentCaptor.getValue();
        assertThat(intent.getAction()).isEqualTo(Intent.ACTION_VIEW);
        assertThat(intent.getData()).isEqualTo(Uri.parse(TEST_HELP_URL));
        assertThat(intent.getFlags() & Intent.FLAG_ACTIVITY_NEW_TASK)
                .isEqualTo(Intent.FLAG_ACTIVITY_NEW_TASK);
    }

    @Test
    public void setupFooter_clickLearnMore_activityNotFound_doesNotCrash() {
        FooterPreference footer = mock(FooterPreference.class);
        mController.setupFooter(footer);

        ArgumentCaptor<View.OnClickListener> captor =
                ArgumentCaptor.forClass(View.OnClickListener.class);
        verify(footer).setLearnMoreAction(captor.capture());

        doThrow(new ActivityNotFoundException()).when(mContext).startActivity(any(Intent.class));

        // Should catch ActivityNotFoundException and not crash
        captor.getValue().onClick(null);
    }

    @Test
    public void setupFooter_emptyHelpUri_doesNotSetLearnMore() {
        Context context = spy(mContext);
        when(context.getString(com.android.internal.R.string.config_registeredAppStoreHelpUrl))
                .thenReturn("");
        RegisteredAppStoreFooterPreferenceController controller =
                new RegisteredAppStoreFooterPreferenceController(context, "test_key");
        FooterPreference footer = mock(FooterPreference.class);
        controller.setupFooter(footer);

        verify(footer, never()).setLearnMoreText(any());
        verify(footer, never()).setLearnMoreAction(any());
    }

    @Test
    public void displayPreference_findsPreferenceAndSetsUpFooter() {
        PreferenceScreen screen = mock(PreferenceScreen.class);
        FooterPreference footer = mock(FooterPreference.class);
        when(screen.findPreference(mController.getPreferenceKey())).thenReturn(footer);

        mController.displayPreference(screen);

        verify(footer).setLearnMoreText(mContext.getText(R.string.ras_store_learn_more_text));
        verify(footer).setLearnMoreAction(any());
    }

    @Test
    public void updateState_footerPreference_setsUpFooter() {
        FooterPreference footer = mock(FooterPreference.class);

        mController.updateState(footer);

        verify(footer).setLearnMoreText(mContext.getText(R.string.ras_store_learn_more_text));
        verify(footer).setLearnMoreAction(any());
    }

    @Test
    public void updateState_notFooterPreference_doesNotCrash() {
        Preference regularPref = mock(Preference.class);

        mController.updateState(regularPref);

        // No exception thrown
    }
}
