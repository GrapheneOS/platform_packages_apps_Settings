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

package com.android.settings.applications.appinfo;

import static com.google.common.truth.Truth.assertThat;

import android.content.Context;

import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.android.settings.core.BasePreferenceController;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.when;

import android.app.LocaleManager;
import android.content.pm.ApplicationInfo;
import android.os.LocaleList;
import java.util.Locale;
import android.platform.test.annotations.DisableFlags;
import android.platform.test.annotations.EnableFlags;
import android.platform.test.flag.junit.SetFlagsRule;

import com.android.settings.R;

import org.junit.Rule;
import org.mockito.MockitoAnnotations;

@RunWith(AndroidJUnit4.class)
public class AppLocalePreferenceControllerTest {

    @Rule
    public final SetFlagsRule mSetFlagsRule = new SetFlagsRule();

    private Context mContext;
    private boolean mCanDisplayLocaleUi;
    private AppLocalePreferenceController mController;

    @Before
    public void setUp() {
        MockitoAnnotations.initMocks(this);
        mContext = ApplicationProvider.getApplicationContext();

        mController = new AppLocalePreferenceController(mContext, "test_key") {
            @Override
            boolean canDisplayLocaleUi() {
                return mCanDisplayLocaleUi;
            }
        };
    }

    @Test
    public void getAvailabilityStatus_canShowUi_shouldReturnAvailable() {
        mCanDisplayLocaleUi = true;

        assertThat(mController.getAvailabilityStatus())
                .isEqualTo(BasePreferenceController.AVAILABLE);
    }

    @Test
    public void getAvailabilityStatus_canNotShowUi_shouldReturnUnavailable() {
        mCanDisplayLocaleUi = false;

        assertThat(mController.getAvailabilityStatus())
                .isEqualTo(BasePreferenceController.CONDITIONALLY_UNAVAILABLE);
    }

    @Test
    @EnableFlags(android.multiuser.Flags.FLAG_FIX_HSU_OWN_PACKAGE_NOT_FOUND_CRASH)
    public void getSummary_createContextThrowsException_returnsSystemLocaleSummary() {
        Context mockContext = spy(mContext);
        doThrow(new IllegalStateException()).when(mockContext).createContextAsUser(any(), anyInt());
        ApplicationInfo appInfo = new ApplicationInfo();
        appInfo.uid = 123;
        appInfo.packageName = "test.package";

        CharSequence summary = AppLocaleDetails.getSummary(mockContext, appInfo);

        int resId = mContext.getResources().getIdentifier(
                "preference_of_system_locale_summary", "string", mContext.getPackageName());
        assertThat(summary.toString()).isEqualTo(mContext.getString(resId));
    }

    @Test
    @DisableFlags(android.multiuser.Flags.FLAG_FIX_HSU_OWN_PACKAGE_NOT_FOUND_CRASH)
    public void getSummary_createContextThrowsException_throwsException() {
        Context mockContext = spy(mContext);
        doThrow(new IllegalStateException()).when(mockContext).createContextAsUser(any(), anyInt());
        ApplicationInfo appInfo = new ApplicationInfo();
        appInfo.uid = 123;
        appInfo.packageName = "test.package";

        org.junit.Assert.assertThrows(IllegalStateException.class,
                () -> AppLocaleDetails.getSummary(mockContext, appInfo));
    }

    @Test
    @EnableFlags(android.multiuser.Flags.FLAG_FIX_HSU_OWN_PACKAGE_NOT_FOUND_CRASH)
    public void getSummary_appLocaleNull_returnsSystemLocaleSummary() {
        Context mockContext = spy(mContext);
        Context mockContextAsUser = spy(mContext);
        doReturn(mockContextAsUser).when(mockContext).createContextAsUser(any(), anyInt());
        ApplicationInfo appInfo = new ApplicationInfo();
        appInfo.uid = 123;
        appInfo.packageName = "test.package";

        CharSequence summary = AppLocaleDetails.getSummary(mockContext, appInfo);

        int resId = mContext.getResources().getIdentifier(
                "preference_of_system_locale_summary", "string", mContext.getPackageName());
        assertThat(summary.toString()).isEqualTo(mContext.getString(resId));
    }

    @Test
    @DisableFlags(android.multiuser.Flags.FLAG_FIX_HSU_OWN_PACKAGE_NOT_FOUND_CRASH)
    public void getSummary_appLocaleNull_flagDisabled_returnsSystemLocaleSummary() {
        Context mockContext = spy(mContext);
        Context mockContextAsUser = spy(mContext);
        doReturn(mockContextAsUser).when(mockContext).createContextAsUser(any(), anyInt());
        ApplicationInfo appInfo = new ApplicationInfo();
        appInfo.uid = 123;
        appInfo.packageName = "test.package";

        CharSequence summary = AppLocaleDetails.getSummary(mockContext, appInfo);

        int resId = mContext.getResources().getIdentifier(
                "preference_of_system_locale_summary", "string", mContext.getPackageName());
        assertThat(summary.toString()).isEqualTo(mContext.getString(resId));
    }

    @Test
    @EnableFlags(android.multiuser.Flags.FLAG_FIX_HSU_OWN_PACKAGE_NOT_FOUND_CRASH)
    public void getSummary_appLocaleNotNull_returnsDisplayName() {
        Context mockContext = spy(mContext);
        Context mockContextAsUser = spy(mContext);
        LocaleManager mockLocaleManager = mock(LocaleManager.class);
        LocaleList localeList = LocaleList.forLanguageTags("en-US");
        when(mockContextAsUser.getSystemService(LocaleManager.class)).thenReturn(mockLocaleManager);
        when(mockLocaleManager.getApplicationLocales("test.package")).thenReturn(localeList);
        doReturn(mockContextAsUser).when(mockContext).createContextAsUser(any(), anyInt());

        ApplicationInfo appInfo = new ApplicationInfo();
        appInfo.uid = 123;
        appInfo.packageName = "test.package";

        CharSequence summary = AppLocaleDetails.getSummary(mockContext, appInfo);

        assertThat(summary.toString()).contains("English");
    }

    @Test
    @DisableFlags(android.multiuser.Flags.FLAG_FIX_HSU_OWN_PACKAGE_NOT_FOUND_CRASH)
    public void getSummary_appLocaleNotNull_flagDisabled_returnsDisplayName() {
        Context mockContext = spy(mContext);
        Context mockContextAsUser = spy(mContext);
        LocaleManager mockLocaleManager = mock(LocaleManager.class);
        LocaleList localeList = LocaleList.forLanguageTags("en-US");
        when(mockContextAsUser.getSystemService(LocaleManager.class)).thenReturn(mockLocaleManager);
        when(mockLocaleManager.getApplicationLocales("test.package")).thenReturn(localeList);
        doReturn(mockContextAsUser).when(mockContext).createContextAsUser(any(), anyInt());

        ApplicationInfo appInfo = new ApplicationInfo();
        appInfo.uid = 123;
        appInfo.packageName = "test.package";

        CharSequence summary = AppLocaleDetails.getSummary(mockContext, appInfo);

        assertThat(summary.toString()).contains("English");
    }
}
