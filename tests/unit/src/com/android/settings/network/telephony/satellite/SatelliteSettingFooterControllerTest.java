/*
 * Copyright (C) 2025 The Android Open Source Project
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

package com.android.settings.network.telephony.satellite;

import static android.telephony.CarrierConfigManager.CARRIER_ROAMING_NTN_CONNECT_AUTOMATIC;
import static android.telephony.CarrierConfigManager.CARRIER_ROAMING_NTN_CONNECT_HYBRID;
import static android.telephony.CarrierConfigManager.CARRIER_ROAMING_NTN_CONNECT_MANUAL;
import static android.telephony.CarrierConfigManager.KEY_EMERGENCY_MESSAGING_SUPPORTED_BOOL;
import static android.telephony.CarrierConfigManager.KEY_SATELLITE_CARRIER_WEBSITE_CONTAIN_SUPPORTED_APPS_BOOL;

import static com.android.settings.network.telephony.satellite.SatelliteSettingFooterController
    .KEY_FOOTER_PREFERENCE;

import static com.google.common.truth.Truth.assertThat;

import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import android.content.Context;
import android.os.Looper;
import android.telephony.TelephonyManager;

import androidx.preference.PreferenceManager;
import androidx.preference.PreferenceScreen;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.android.settings.network.telephony.CarrierConfigRepository;
import com.android.settings.testutils.FakeFeatureFactory;
import com.android.settings.testutils.ResourcesUtils;
import com.android.settingslib.widget.FooterPreference;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.MockitoJUnit;
import org.mockito.junit.MockitoRule;

import java.util.List;

@RunWith(AndroidJUnit4.class)
public class SatelliteSettingFooterControllerTest {
    private static final int TEST_SUB_ID = 5;
    private static final String TEST_OPERATOR_NAME = "test_operator_name";

    @Rule
    public final MockitoRule mMockitoRule = MockitoJUnit.rule();

    private Context mContext;
    private SatelliteSettingFooterController mController;
    private FakeFeatureFactory mFakeFeatureFactory;
    private CarrierConfigRepository mCarrierConfigRepository;

    @Mock
    private SatelliteSettingsRepository mSatelliteSettingsRepository;
    @Mock
    private FooterPreference mFooterPreference;
    @Mock
    private TelephonyManager mTelephonyManager;

    @Before
    public void setUp() {
        if (Looper.myLooper() == null) {
            Looper.prepare();
        }
        mContext = spy(ApplicationProvider.getApplicationContext());
        mFakeFeatureFactory = FakeFeatureFactory.setupForTest();
        when(mFakeFeatureFactory.mTelephonyFeatureProvider.getSatelliteSettingsRepository())
                .thenReturn(mSatelliteSettingsRepository);
        mCarrierConfigRepository = new CarrierConfigRepository(mContext);
        when(mFakeFeatureFactory.mTelephonyFeatureProvider.getCarrierConfigRepository())
                .thenReturn(mCarrierConfigRepository);

        when(mContext.getSystemService(TelephonyManager.class)).thenReturn(mTelephonyManager);
        when(mTelephonyManager.getSimOperatorName(anyInt())).thenReturn(TEST_OPERATOR_NAME);

        CarrierConfigRepository.Companion.resetForTest();
        CarrierConfigRepository.Companion.setStringForTest(TEST_SUB_ID,
                "satellite_information_redirect_url_string", "http://example.com");

        mController = new SatelliteSettingFooterController(mContext, KEY_FOOTER_PREFERENCE);
    }

    @Test
    public void displayPreferenceScreen_updateContent_hasBasicContent() {
        mController = new SatelliteSettingFooterController(mContext,
                KEY_FOOTER_PREFERENCE) {
            @Override
            protected List<String> getSatelliteDataOptimizedApps() {
                return List.of("com.android.settings");
            }
        };
        CarrierConfigRepository.Companion.setBooleanForTest(TEST_SUB_ID,
                KEY_SATELLITE_CARRIER_WEBSITE_CONTAIN_SUPPORTED_APPS_BOOL, true);
        when(mSatelliteSettingsRepository.getSatelliteNtnConnectType(anyInt())).thenReturn(
                CARRIER_ROAMING_NTN_CONNECT_MANUAL);

        PreferenceScreen screen = new PreferenceManager(mContext).createPreferenceScreen(mContext);
        when(mFooterPreference.getKey()).thenReturn(KEY_FOOTER_PREFERENCE);
        screen.addPreference(mFooterPreference);
        mController.init(TEST_SUB_ID);

        mController.displayPreference(screen);

        ArgumentCaptor<CharSequence> summary = ArgumentCaptor.forClass(CharSequence.class);
                verify(mFooterPreference).setSummary(summary.capture());
        assertThat(
                summary.getValue().toString()).contains(ResourcesUtils.getResourcesString(mContext,
                        "satellite_footer_content_section_8"));
        assertThat(
                summary.getValue().toString()).contains(ResourcesUtils.getResourcesString(mContext,
                        "satellite_footer_content_section_0"));
        assertThat(
                summary.getValue().toString()).contains(ResourcesUtils.getResourcesString(mContext,
                        "satellite_footer_content_section_1"));
        assertThat(
                summary.getValue().toString()).contains(ResourcesUtils.getResourcesString(mContext,
                        "satellite_footer_content_section_2"));
        assertThat(
                summary.getValue().toString()).contains(ResourcesUtils.getResourcesString(mContext,
                        "satellite_footer_content_section_3"));
        assertThat(
                summary.getValue().toString()).contains(ResourcesUtils.getResourcesString(mContext,
                        "satellite_footer_content_section_4"));
    }

    @Test
    public void displayPreferenceScreen_updateContent_hasBasicContentWithCarrierAppString() {
        when(mSatelliteSettingsRepository.getSatelliteNtnConnectType(anyInt())).thenReturn(
                CARRIER_ROAMING_NTN_CONNECT_MANUAL);
        mController = new SatelliteSettingFooterController(mContext,
                KEY_FOOTER_PREFERENCE) {
            @Override
            protected List<String> getSatelliteDataOptimizedApps() {
                return List.of("com.android.settings");
            }
        };
        CarrierConfigRepository.Companion.setBooleanForTest(TEST_SUB_ID,
                KEY_SATELLITE_CARRIER_WEBSITE_CONTAIN_SUPPORTED_APPS_BOOL, true);
        PreferenceScreen screen = new PreferenceManager(mContext).createPreferenceScreen(mContext);
        when(mFooterPreference.getKey()).thenReturn(KEY_FOOTER_PREFERENCE);
        screen.addPreference(mFooterPreference);
        mController.init(TEST_SUB_ID);

        mController.displayPreference(screen);

        ArgumentCaptor<CharSequence> summary = ArgumentCaptor.forClass(CharSequence.class);
        verify(mFooterPreference).setSummary(summary.capture());

    }


    @Test
    public void displayPreferenceScreen_manualTypeAndNoEntitlement() {
        when(mSatelliteSettingsRepository.getSatelliteNtnConnectType(anyInt())).thenReturn(
                CARRIER_ROAMING_NTN_CONNECT_MANUAL);
        when(mSatelliteSettingsRepository.isSatelliteEntitlementSupported(anyInt())).thenReturn(
                false);

        PreferenceScreen screen = new PreferenceManager(mContext).createPreferenceScreen(mContext);
        when(mFooterPreference.getKey()).thenReturn(KEY_FOOTER_PREFERENCE);
        screen.addPreference(mFooterPreference);
        mController.init(TEST_SUB_ID);
        mController.setCarrierRoamingNtnAvailability(true, true, 0);

        mController.displayPreference(screen);

        ArgumentCaptor<CharSequence> summary = ArgumentCaptor.forClass(CharSequence.class);
        verify(mFooterPreference).setSummary(summary.capture());

        assertThat(
                summary.getValue().toString().contains(ResourcesUtils.getResourcesString(mContext,
                        "satellite_footer_content_section_7", TEST_OPERATOR_NAME))).isTrue();
        assertThat(
                summary.getValue().toString().contains(ResourcesUtils.getResourcesString(mContext,
                        "satellite_footer_content_section_5"))).isFalse();
    }

    @Test
    public void displayPreferenceScreen_autoTypeAndNoEntitlement() {
        when(mSatelliteSettingsRepository.getSatelliteNtnConnectType(anyInt())).thenReturn(
            CARRIER_ROAMING_NTN_CONNECT_AUTOMATIC);
        when(mSatelliteSettingsRepository.isSatelliteEntitlementSupported(anyInt())).thenReturn(
            false);

        PreferenceScreen screen = new PreferenceManager(mContext).createPreferenceScreen(mContext);
        when(mFooterPreference.getKey()).thenReturn(KEY_FOOTER_PREFERENCE);
        screen.addPreference(mFooterPreference);
        mController.init(TEST_SUB_ID);
        mController.setCarrierRoamingNtnAvailability(true, true, 0);

        mController.displayPreference(screen);

        ArgumentCaptor<CharSequence> summary = ArgumentCaptor.forClass(CharSequence.class);
        verify(mFooterPreference).setSummary(summary.capture());

        assertThat(
            summary.getValue().toString().contains(ResourcesUtils.getResourcesString(mContext,
                "satellite_footer_content_section_5"))).isTrue();
    }

    @Test
    public void displayPreferenceScreen_manualTypeAndHasEntitlement() {
        when(mSatelliteSettingsRepository.getSatelliteNtnConnectType(anyInt())).thenReturn(
                CARRIER_ROAMING_NTN_CONNECT_MANUAL);
        when(mSatelliteSettingsRepository.isSatelliteEntitlementSupported(anyInt())).thenReturn(
                true);

        PreferenceScreen screen = new PreferenceManager(mContext).createPreferenceScreen(mContext);
        when(mFooterPreference.getKey()).thenReturn(KEY_FOOTER_PREFERENCE);
        screen.addPreference(mFooterPreference);
        mController.init(TEST_SUB_ID);
        mController.setCarrierRoamingNtnAvailability(true, true, 0);

        mController.displayPreference(screen);

        ArgumentCaptor<CharSequence> summary = ArgumentCaptor.forClass(CharSequence.class);
        verify(mFooterPreference).setSummary(summary.capture());

        assertThat(
                summary.getValue().toString().contains(ResourcesUtils.getResourcesString(mContext,
                        "satellite_footer_content_section_7", TEST_OPERATOR_NAME))).isTrue();
        assertThat(
                summary.getValue().toString().contains(ResourcesUtils.getResourcesString(mContext,
                        "satellite_footer_content_section_5"))).isFalse();
    }

    @Test
    public void displayPreferenceScreen_autoTypeAndHasEntitlement() {
        when(mSatelliteSettingsRepository.getSatelliteNtnConnectType(anyInt())).thenReturn(
                CARRIER_ROAMING_NTN_CONNECT_AUTOMATIC);
        when(mSatelliteSettingsRepository.isSatelliteEntitlementSupported(anyInt())).thenReturn(
                true);

        PreferenceScreen screen = new PreferenceManager(mContext).createPreferenceScreen(mContext);
        when(mFooterPreference.getKey()).thenReturn(KEY_FOOTER_PREFERENCE);
        screen.addPreference(mFooterPreference);
        mController = new SatelliteSettingFooterController(mContext,
                KEY_FOOTER_PREFERENCE) {
            @Override
            protected boolean isSatelliteEligible() {
                return true;
            }
        };
        mController.init(TEST_SUB_ID);
        mController.setCarrierRoamingNtnAvailability(true, true, 0);

        mController.displayPreference(screen);

        ArgumentCaptor<CharSequence> summary = ArgumentCaptor.forClass(CharSequence.class);
        verify(mFooterPreference).setSummary(summary.capture());

        assertThat(
                summary.getValue().toString().contains(ResourcesUtils.getResourcesString(mContext,
                        "satellite_footer_content_section_5"))).isTrue();
        assertThat(
                summary.getValue().toString().contains(ResourcesUtils.getResourcesString(mContext,
                        "satellite_footer_content_section_7", TEST_OPERATOR_NAME))).isTrue();
    }

    @Test
    public void displayPreferenceScreen_hybridTypeAndEligible() {
        when(mSatelliteSettingsRepository.getSatelliteNtnConnectType(anyInt())).thenReturn(
                CARRIER_ROAMING_NTN_CONNECT_HYBRID);
        when(mSatelliteSettingsRepository.isSatelliteEntitlementSupported(anyInt())).thenReturn(
                true);

        PreferenceScreen screen = new PreferenceManager(mContext).createPreferenceScreen(mContext);
        when(mFooterPreference.getKey()).thenReturn(KEY_FOOTER_PREFERENCE);
        screen.addPreference(mFooterPreference);
        mController = new SatelliteSettingFooterController(mContext,
                KEY_FOOTER_PREFERENCE) {
            @Override
            protected boolean isSatelliteEligible() {
                return true;
            }
        };
        mController.init(TEST_SUB_ID);
        mController.setCarrierRoamingNtnAvailability(true, true, 0);

        mController.displayPreference(screen);

        ArgumentCaptor<CharSequence> summary = ArgumentCaptor.forClass(CharSequence.class);
        verify(mFooterPreference).setSummary(summary.capture());

        assertThat(
                summary.getValue().toString().contains(ResourcesUtils.getResourcesString(mContext,
                        "satellite_footer_content_section_5"))).isTrue();
        assertThat(
                summary.getValue().toString().contains(ResourcesUtils.getResourcesString(mContext,
                        "satellite_footer_content_section_7", TEST_OPERATOR_NAME))).isTrue();
    }

    @Test
    public void displayPreferenceScreen_hybridTypeAndIneligible() {
        when(mSatelliteSettingsRepository.getSatelliteNtnConnectType(anyInt())).thenReturn(
                CARRIER_ROAMING_NTN_CONNECT_HYBRID);
        when(mSatelliteSettingsRepository.isSatelliteEntitlementSupported(anyInt())).thenReturn(
                true);

        PreferenceScreen screen = new PreferenceManager(mContext).createPreferenceScreen(mContext);
        when(mFooterPreference.getKey()).thenReturn(KEY_FOOTER_PREFERENCE);
        screen.addPreference(mFooterPreference);
        mController = new SatelliteSettingFooterController(mContext,
                KEY_FOOTER_PREFERENCE) {
            @Override
            protected boolean isSatelliteEligible() {
                return false;
            }
        };
        mController.init(TEST_SUB_ID);
        mController.setCarrierRoamingNtnAvailability(true, true, 0);

        mController.displayPreference(screen);

        ArgumentCaptor<CharSequence> summary = ArgumentCaptor.forClass(CharSequence.class);
        verify(mFooterPreference).setSummary(summary.capture());

        assertThat(
                summary.getValue().toString().contains(ResourcesUtils.getResourcesString(mContext,
                        "satellite_footer_content_section_5"))).isFalse();
        assertThat(
                summary.getValue().toString().contains(ResourcesUtils.getResourcesString(mContext,
                        "satellite_footer_content_section_7", TEST_OPERATOR_NAME))).isTrue();
    }

    @Test
    public void displayPreferenceScreen_hybridTypeAndNoEntitlement() {
        // Verifies footer content for HYBRID connection type without entitlement support.
        // In this case, section 7 and 8 should be displayed.
        when(mSatelliteSettingsRepository.getSatelliteNtnConnectType(anyInt())).thenReturn(
                CARRIER_ROAMING_NTN_CONNECT_HYBRID);
        when(mSatelliteSettingsRepository.isSatelliteEntitlementSupported(anyInt())).thenReturn(
                false);

        PreferenceScreen screen = new PreferenceManager(mContext).createPreferenceScreen(mContext);
        when(mFooterPreference.getKey()).thenReturn(KEY_FOOTER_PREFERENCE);
        screen.addPreference(mFooterPreference);
        mController.init(TEST_SUB_ID);
        mController.setCarrierRoamingNtnAvailability(true, true, 0);

        // Trigger preference display
        mController.displayPreference(screen);

        // Capture and verify the summary
        ArgumentCaptor<CharSequence> summary = ArgumentCaptor.forClass(CharSequence.class);
        verify(mFooterPreference).setSummary(summary.capture());

        // Assert that the correct sections are present or absent
        assertThat(
                summary.getValue().toString().contains(ResourcesUtils.getResourcesString(mContext,
                        "satellite_footer_content_section_7", TEST_OPERATOR_NAME))).isTrue();
        assertThat(
                summary.getValue().toString().contains(ResourcesUtils.getResourcesString(mContext,
                        "satellite_footer_content_section_5"))).isFalse();
    }

    @Test
    public void displayPreferenceScreen_emergencyMessageIsSupport_noSection6String() {
        // Verifies footer content for HYBRID connection type without entitlement support.
        // In this case, section 7 and 8 should be displayed.
        when(mSatelliteSettingsRepository.getSatelliteNtnConnectType(anyInt())).thenReturn(
                CARRIER_ROAMING_NTN_CONNECT_HYBRID);
        when(mSatelliteSettingsRepository.isSatelliteEntitlementSupported(anyInt())).thenReturn(
                false);
        CarrierConfigRepository.Companion.setBooleanForTest(TEST_SUB_ID,
                KEY_EMERGENCY_MESSAGING_SUPPORTED_BOOL, true);
        PreferenceScreen screen = new PreferenceManager(mContext).createPreferenceScreen(mContext);
        when(mFooterPreference.getKey()).thenReturn(KEY_FOOTER_PREFERENCE);
        screen.addPreference(mFooterPreference);
        mController.init(TEST_SUB_ID);
        mController.setCarrierRoamingNtnAvailability(true, true, 0);

        // Trigger preference display
        mController.displayPreference(screen);

        // Capture and verify the summary
        ArgumentCaptor<CharSequence> summary = ArgumentCaptor.forClass(CharSequence.class);
        verify(mFooterPreference).setSummary(summary.capture());

        assertThat(
                summary.getValue().toString().contains(ResourcesUtils.getResourcesString(mContext,
                        "satellite_footer_content_section_6"))).isFalse();
    }
}
