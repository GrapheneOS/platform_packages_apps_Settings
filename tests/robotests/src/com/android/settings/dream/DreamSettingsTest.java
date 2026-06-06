/*
 * Copyright (C) 2017 The Android Open Source Project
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

package com.android.settings.dream;

import static com.google.common.truth.Truth.assertThat;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import android.content.BroadcastReceiver;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.database.ContentObserver;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.platform.test.annotations.DisableFlags;
import android.platform.test.annotations.EnableFlags;
import android.platform.test.flag.junit.SetFlagsRule;
import android.provider.Settings;
import android.service.dreams.DreamService;
import android.service.dreams.Flags;

import androidx.fragment.app.FragmentActivity;
import androidx.preference.Preference;
import androidx.preference.PreferenceManager;
import androidx.preference.PreferenceScreen;
import androidx.test.core.app.ApplicationProvider;

import com.android.settings.R;
import com.android.settings.testutils.shadow.ShadowFragment;
import com.android.settingslib.dream.DreamBackend;
import com.android.settingslib.dream.DreamBackend.WhenToDream;

import org.junit.After;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.util.ReflectionHelpers;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;

@Config(shadows = ShadowFragment.class)
@RunWith(RobolectricTestRunner.class)
public class DreamSettingsTest {

    private static final List<String> KEYS = Arrays.asList(
            DreamSettings.WHILE_CHARGING_ONLY,
            DreamSettings.WHILE_DOCKED_ONLY,
            DreamSettings.EITHER_CHARGING_OR_DOCKED,
            DreamSettings.WHILE_POSTURED_ONLY,
            DreamSettings.NEVER_DREAM
    );

    @WhenToDream
    private static final int[] SETTINGS = {
            DreamBackend.WHILE_CHARGING,
            DreamBackend.WHILE_DOCKED,
            DreamBackend.WHILE_CHARGING_OR_DOCKED,
            DreamBackend.WHILE_POSTURED,
            DreamBackend.NEVER,
    };

    private static final int[] RES_IDS = {
            R.string.screensaver_settings_summary_sleep,
            R.string.screensaver_settings_summary_dock,
            R.string.screensaver_settings_summary_either_long,
            R.string.screensaver_settings_summary_postured,
            R.string.screensaver_settings_summary_never
    };

    private static final int[] RES_IDS_NO_BATTERY = {
            R.string.screensaver_settings_summary_sleep,
            R.string.screensaver_settings_summary_dock_and_charging,
            R.string.screensaver_settings_summary_either_long,
            R.string.screensaver_settings_summary_postured_and_charging,
            R.string.screensaver_settings_summary_never
    };

    @Mock
    private Preference mDreamPickerPref;
    @Mock
    private Preference mComplicationsTogglePref;
    @Mock
    private Preference mHomeControllerTogglePref;
    @Mock
    private LowLightModePreference mLowLightModeTogglePref;
    @Mock
    private DreamPickerController mDreamPickerController;
    @Mock
    private DreamHomeControlsPreferenceController mDreamHomeControlsPreferenceController;
    @Mock
    private LowLightModePreferenceController mLowLightModePreferenceController;
    @Captor
    private ArgumentCaptor<DreamPickerController.Callback> mDreamPickerCallbackCaptor;

    @Rule
    public final SetFlagsRule mSetFlagsRule = new SetFlagsRule();

    @After
    public void tearDown() {
        ReflectionHelpers.setStaticField(DreamBackend.class, "sInstance", null);
        android.provider.Settings.Secure.putString(
                ApplicationProvider.getApplicationContext().getContentResolver(),
                android.provider.Settings.Secure.SCREENSAVER_COMPONENTS,
                null
        );
    }

    @Test
    public void getSettingFromPrefKey() {
        for (int i = 0; i < KEYS.size(); i++) {
            assertThat(DreamSettings.getSettingFromPrefKey(KEYS.get(i))).isEqualTo(SETTINGS[i]);
        }
        // Default case
        assertThat(DreamSettings.getSettingFromPrefKey("garbage value"))
                .isEqualTo(DreamBackend.NEVER);
    }

    @Test
    public void getKeyFromSetting() {
        for (int i = 0; i < SETTINGS.length; i++) {
            assertThat(DreamSettings.getKeyFromSetting(SETTINGS[i])).isEqualTo(KEYS.get(i));
        }
        // Default
        assertThat(DreamSettings.getKeyFromSetting(-1))
                .isEqualTo(DreamSettings.NEVER_DREAM);
    }

    @Test
    public void getDreamSettingDescriptionResId() {
        for (int i = 0; i < SETTINGS.length; i++) {
            assertThat(DreamSettings.getDreamSettingDescriptionResId(
                    SETTINGS[i], /* enabledOnBattery= */ false))
                    .isEqualTo(RES_IDS_NO_BATTERY[i]);
            assertThat(DreamSettings.getDreamSettingDescriptionResId(
                    SETTINGS[i], /* enabledOnBattery= */ true))
                    .isEqualTo(RES_IDS[i]);
        }
        // Default
        assertThat(DreamSettings.getDreamSettingDescriptionResId(-1, /* enabledOnBattery= */ false))
                .isEqualTo(R.string.screensaver_settings_summary_never);
        assertThat(DreamSettings.getDreamSettingDescriptionResId(-1, /* enabledOnBattery= */ true))
                .isEqualTo(R.string.screensaver_settings_summary_never);
    }

    @Test
    public void summaryText_whenDreamsAreOff() {
        final String fakeSummaryOff = "test dream off";
        final DreamBackend mockBackend = mock(DreamBackend.class);
        final Context mockContext = mock(Context.class);
        when(mockBackend.isEnabled()).thenReturn(false);
        when(mockContext.getString(R.string.screensaver_settings_summary_off)).thenReturn(
                fakeSummaryOff);

        assertThat(DreamSettings.getSummaryTextFromBackend(mockBackend, mockContext)).isEqualTo(
                fakeSummaryOff);
    }

    @Test
    public void summaryTest_WhenDreamsAreOn() {
        final Context context = ApplicationProvider.getApplicationContext();
        final String fakeName = "test_name";
        final DreamBackend mockBackend = mock(DreamBackend.class);
        when(mockBackend.isEnabled()).thenReturn(true);
        when(mockBackend.getActiveDreamName()).thenReturn(fakeName);
        when(mockBackend.getActiveDreams()).thenReturn(
                Arrays.asList(new android.content.ComponentName("pkg", "comp1"))
        );

        String expected = "On / " + fakeName;
        assertThat(DreamSettings.getSummaryTextFromBackend(mockBackend, context).toString())
                .isEqualTo(expected);
    }

    @Test
    public void summaryTest_WhenMultipleDreamsAreOn() {
        final Context context = ApplicationProvider.getApplicationContext();
        final String fakeName = "test_name";
        final DreamBackend mockBackend = mock(DreamBackend.class);
        when(mockBackend.isEnabled()).thenReturn(true);
        when(mockBackend.getActiveDreamName()).thenReturn(fakeName);
        when(mockBackend.getActiveDreams()).thenReturn(
                Arrays.asList(
                        new android.content.ComponentName("pkg", "comp1"),
                        new android.content.ComponentName("pkg", "comp2")
                )
        );

        String expected = "On / " + fakeName + " and 1 more";
        assertThat(DreamSettings.getSummaryTextFromBackend(mockBackend, context).toString())
                .isEqualTo(expected);
    }

    @Test
    public void summaryTest_WhenMoreThanTwoDreamsAreOn() {
        final Context context = ApplicationProvider.getApplicationContext();
        final String fakeName = "test_name";
        final DreamBackend mockBackend = mock(DreamBackend.class);
        when(mockBackend.isEnabled()).thenReturn(true);
        when(mockBackend.getActiveDreamName()).thenReturn(fakeName);
        when(mockBackend.getActiveDreams()).thenReturn(
                Arrays.asList(
                        new android.content.ComponentName("pkg", "comp1"),
                        new android.content.ComponentName("pkg", "comp2"),
                        new android.content.ComponentName("pkg", "comp3")
                )
        );

        String expected = "On / " + fakeName + " and 2 more";
        assertThat(DreamSettings.getSummaryTextFromBackend(mockBackend, context).toString())
                .isEqualTo(expected);
    }

    @Test
    public void complicationsToggle_addAndRemoveActiveDreamChangeCallback() {
        MockitoAnnotations.initMocks(this);

        final Context context = ApplicationProvider.getApplicationContext();
        final DreamSettings dreamSettings = prepareDreamSettings(context);

        dreamSettings.onAttach(context);
        dreamSettings.onCreate(Bundle.EMPTY);
        verify(mDreamPickerController).addCallback(mDreamPickerCallbackCaptor.capture());

        dreamSettings.onDestroy();
        verify(mDreamPickerController).removeCallback(mDreamPickerCallbackCaptor.getValue());
    }

    @Test
    @DisableFlags(Flags.FLAG_DREAMS_SWITCHER)
    public void complicationsToggle_showWhenDreamSupportsComplications() {
        MockitoAnnotations.initMocks(this);

        final Context context = ApplicationProvider.getApplicationContext();
        final DreamSettings dreamSettings = prepareDreamSettings(context);

        // Active dream supports complications
        final DreamBackend.DreamInfo activeDream = new DreamBackend.DreamInfo();
        activeDream.supportsComplications = true;
        when(mDreamPickerController.getActiveDreamInfo()).thenReturn(activeDream);

        dreamSettings.onAttach(context);
        dreamSettings.onCreate(Bundle.EMPTY);

        // Verify dream complications toggle is visible
        verify(mComplicationsTogglePref).setVisible(true);
    }

    @Test
    @DisableFlags(Flags.FLAG_DREAMS_SWITCHER)
    public void complicationsToggle_hideWhenDreamDoesNotSupportComplications() {
        MockitoAnnotations.initMocks(this);

        final Context context = ApplicationProvider.getApplicationContext();
        final DreamSettings dreamSettings = prepareDreamSettings(context);

        // Active dream does not support complications
        final DreamBackend.DreamInfo activeDream = new DreamBackend.DreamInfo();
        activeDream.supportsComplications = false;
        when(mDreamPickerController.getActiveDreamInfo()).thenReturn(activeDream);

        dreamSettings.onAttach(context);
        dreamSettings.onCreate(Bundle.EMPTY);

        // Verify dream complications toggle is hidden
        verify(mComplicationsTogglePref).setVisible(false);
    }

    @Test
    @DisableFlags(Flags.FLAG_DREAMS_SWITCHER)
    public void complicationsToggle_showWhenSwitchToDreamSupportsComplications() {
        MockitoAnnotations.initMocks(this);

        final Context context = ApplicationProvider.getApplicationContext();
        final DreamSettings dreamSettings = prepareDreamSettings(context);

        // Active dream does not support complications
        final DreamBackend.DreamInfo activeDream = new DreamBackend.DreamInfo();
        activeDream.supportsComplications = false;
        when(mDreamPickerController.getActiveDreamInfo()).thenReturn(activeDream);

        dreamSettings.onAttach(context);
        dreamSettings.onCreate(Bundle.EMPTY);

        // Verify dream complications toggle is hidden
        verify(mComplicationsTogglePref).setVisible(false);
        verify(mDreamPickerController).addCallback(mDreamPickerCallbackCaptor.capture());

        // Active dream changes to one that supports complications
        activeDream.supportsComplications = true;
        mDreamPickerCallbackCaptor.getValue().onActiveDreamChanged();

        // Verify dream complications toggle is shown
        verify(mComplicationsTogglePref).setVisible(true);
    }

    @Test
    @EnableFlags(Flags.FLAG_DREAMS_SWITCHER)
    public void complicationsToggle_multiSelect_showWhenAnyDreamSupportsComplications() {
        MockitoAnnotations.initMocks(this);

        final Context context = ApplicationProvider.getApplicationContext();

        final DreamBackend mockBackend = mock(DreamBackend.class);
        when(mockBackend.isDreamSwitcherEnabled()).thenReturn(true);
        when(mockBackend.isEnabled()).thenReturn(true);
        ReflectionHelpers.setStaticField(DreamBackend.class, "sInstance", mockBackend);

        final DreamSettings dreamSettings = prepareDreamSettings(context);

        // One dream supports complications, one does not
        final DreamBackend.DreamInfo dream1 = new DreamBackend.DreamInfo();
        dream1.supportsComplications = true;
        final DreamBackend.DreamInfo dream2 = new DreamBackend.DreamInfo();
        dream2.supportsComplications = false;

        when(mDreamPickerController.getSelectedDreams())
                .thenReturn(Arrays.asList(dream1, dream2));

        dreamSettings.onAttach(context);
        dreamSettings.onCreate(Bundle.EMPTY);

        // Verify dream complications toggle is visible
        verify(mComplicationsTogglePref).setVisible(true);
    }

    @Test
    @EnableFlags(Flags.FLAG_DREAMS_SWITCHER)
    public void complicationsToggle_multiSelect_hideWhenNoDreamSupportsComplications() {
        MockitoAnnotations.initMocks(this);

        final Context context = ApplicationProvider.getApplicationContext();

        final DreamBackend mockBackend = mock(DreamBackend.class);
        when(mockBackend.isDreamSwitcherEnabled()).thenReturn(true);
        when(mockBackend.isEnabled()).thenReturn(true);
        ReflectionHelpers.setStaticField(DreamBackend.class, "sInstance", mockBackend);

        final DreamSettings dreamSettings = prepareDreamSettings(context);

        // Neither dream supports complications
        final DreamBackend.DreamInfo dream1 = new DreamBackend.DreamInfo();
        dream1.supportsComplications = false;
        final DreamBackend.DreamInfo dream2 = new DreamBackend.DreamInfo();
        dream2.supportsComplications = false;

        when(mDreamPickerController.getSelectedDreams())
                .thenReturn(Arrays.asList(dream1, dream2));

        dreamSettings.onAttach(context);
        dreamSettings.onCreate(Bundle.EMPTY);

        // Verify dream complications toggle is hidden
        verify(mComplicationsTogglePref).setVisible(false);
    }

    @Test
    @DisableFlags(Flags.FLAG_DREAMS_SWITCHER)
    public void homeControlToggle_enableWhenDreamCategoryIsDefault() {
        MockitoAnnotations.initMocks(this);

        final Context context = ApplicationProvider.getApplicationContext();
        final DreamSettings dreamSettings = prepareDreamSettings(context);

         // Active dream does not support complications
        final DreamBackend.DreamInfo activeDream = new DreamBackend.DreamInfo();
        activeDream.dreamCategory = DreamService.DREAM_CATEGORY_DEFAULT;

        when(mDreamPickerController.getActiveDreamInfo()).thenReturn(activeDream);

        dreamSettings.onAttach(context);
        dreamSettings.onCreate(Bundle.EMPTY);

        verify(mHomeControllerTogglePref).setEnabled(true);
    }

    @Test
    @DisableFlags(Flags.FLAG_DREAMS_SWITCHER)
    public void homePanelToggle_disableWhenDreamCategoryIsHomePanel() {
        MockitoAnnotations.initMocks(this);

        final Context context = ApplicationProvider.getApplicationContext();
        final DreamSettings dreamSettings = prepareDreamSettings(context);

        // Active dream does not support complications
        final DreamBackend.DreamInfo activeDream = new DreamBackend.DreamInfo();
        activeDream.dreamCategory = DreamService.DREAM_CATEGORY_HOME_PANEL;

        when(mDreamPickerController.getActiveDreamInfo()).thenReturn(activeDream);

        dreamSettings.onAttach(context);
        dreamSettings.onCreate(Bundle.EMPTY);

        verify(mHomeControllerTogglePref).setEnabled(false);
    }

    @Test
    @DisableFlags(Flags.FLAG_DREAMS_SWITCHER)
    public void homePanelToggle_disableWhenSwitchingFromDefaultToHomePanel() {
        MockitoAnnotations.initMocks(this);

        final Context context = ApplicationProvider.getApplicationContext();
        final DreamSettings dreamSettings = prepareDreamSettings(context);

        // Active dream does not support complications
        final DreamBackend.DreamInfo activeDream = new DreamBackend.DreamInfo();
        activeDream.dreamCategory = DreamService.DREAM_CATEGORY_DEFAULT;

        when(mDreamPickerController.getActiveDreamInfo()).thenReturn(activeDream);

        dreamSettings.onAttach(context);
        dreamSettings.onCreate(Bundle.EMPTY);

        verify(mHomeControllerTogglePref).setEnabled(true);
        verify(mDreamPickerController).addCallback(mDreamPickerCallbackCaptor.capture());

        activeDream.dreamCategory = DreamService.DREAM_CATEGORY_HOME_PANEL;
        mDreamPickerCallbackCaptor.getValue().onActiveDreamChanged();
        verify(mHomeControllerTogglePref).setEnabled(false);
    }

    @Test
    @DisableFlags(Flags.FLAG_DREAMS_SWITCHER)
    public void homePanelToggle_showWhenSwitchingFromHomePanelToDefault() {
        MockitoAnnotations.initMocks(this);

        final Context context = ApplicationProvider.getApplicationContext();
        final DreamSettings dreamSettings = prepareDreamSettings(context);

        // Active dream does not support complications
        final DreamBackend.DreamInfo activeDream = new DreamBackend.DreamInfo();
        activeDream.dreamCategory = DreamService.DREAM_CATEGORY_HOME_PANEL;

        when(mDreamPickerController.getActiveDreamInfo()).thenReturn(activeDream);

        dreamSettings.onAttach(context);
        dreamSettings.onCreate(Bundle.EMPTY);

        verify(mHomeControllerTogglePref).setEnabled(false);
        verify(mDreamPickerController).addCallback(mDreamPickerCallbackCaptor.capture());

        final DreamBackend mockBackend = mock(DreamBackend.class);
        when(mockBackend.isEnabled()).thenReturn(true);
        ReflectionHelpers.setStaticField(DreamBackend.class, "sInstance", mockBackend);

        activeDream.dreamCategory = DreamService.DREAM_CATEGORY_DEFAULT;
        mDreamPickerCallbackCaptor.getValue().onActiveDreamChanged();
        verify(mHomeControllerTogglePref).setEnabled(true);
    }

    @Test
    @EnableFlags(Flags.FLAG_DREAMS_SWITCHER)
    public void homePanelToggle_multiSelect_enableWhenAnyDreamIsCompatible() {
        MockitoAnnotations.initMocks(this);

        final Context context = ApplicationProvider.getApplicationContext();

        final DreamBackend mockBackend = mock(DreamBackend.class);
        when(mockBackend.isDreamSwitcherEnabled()).thenReturn(true);
        when(mockBackend.isEnabled()).thenReturn(true);
        ReflectionHelpers.setStaticField(DreamBackend.class, "sInstance", mockBackend);

        final DreamSettings dreamSettings = prepareDreamSettings(context);

        // One compatible dream, one incompatible dream
        final DreamBackend.DreamInfo compatibleDream = new DreamBackend.DreamInfo();
        compatibleDream.dreamCategory = DreamService.DREAM_CATEGORY_DEFAULT;
        final DreamBackend.DreamInfo incompatibleDream = new DreamBackend.DreamInfo();
        incompatibleDream.dreamCategory = DreamService.DREAM_CATEGORY_HOME_PANEL;

        when(mDreamPickerController.getSelectedDreams())
                .thenReturn(Arrays.asList(compatibleDream, incompatibleDream));

        dreamSettings.onAttach(context);
        dreamSettings.onCreate(Bundle.EMPTY);

        verify(mHomeControllerTogglePref).setEnabled(true);
    }

    @Test
    @EnableFlags(Flags.FLAG_DREAMS_SWITCHER)
    public void homePanelToggle_multiSelect_disableWhenNoDreamIsCompatible() {
        MockitoAnnotations.initMocks(this);

        final Context context = ApplicationProvider.getApplicationContext();

        final DreamBackend mockBackend = mock(DreamBackend.class);
        when(mockBackend.isDreamSwitcherEnabled()).thenReturn(true);
        when(mockBackend.isEnabled()).thenReturn(true);
        ReflectionHelpers.setStaticField(DreamBackend.class, "sInstance", mockBackend);

        final DreamSettings dreamSettings = prepareDreamSettings(context);

        // Only incompatible dreams
        final DreamBackend.DreamInfo incompatibleDream1 = new DreamBackend.DreamInfo();
        incompatibleDream1.dreamCategory = DreamService.DREAM_CATEGORY_HOME_PANEL;
        final DreamBackend.DreamInfo incompatibleDream2 = new DreamBackend.DreamInfo();
        incompatibleDream2.dreamCategory = DreamService.DREAM_CATEGORY_HOME_PANEL;

        when(mDreamPickerController.getSelectedDreams())
                .thenReturn(Arrays.asList(incompatibleDream1, incompatibleDream2));

        dreamSettings.onAttach(context);
        dreamSettings.onCreate(Bundle.EMPTY);

        verify(mHomeControllerTogglePref).setEnabled(false);
    }

    @Test
    public void lowLightModeToggle_respondsToContentObserver() {
        MockitoAnnotations.initMocks(this);

        final Context context = ApplicationProvider.getApplicationContext();
        final DreamSettings dreamSettings = prepareDreamSettings(context);

        final DreamBackend mockBackend = mock(DreamBackend.class);
        ReflectionHelpers.setStaticField(DreamBackend.class, "sInstance", mockBackend);

        dreamSettings.onAttach(context);
        dreamSettings.onCreate(Bundle.EMPTY);
        reset(mLowLightModeTogglePref);

        // Get the observer
        final ContentObserver observer = ReflectionHelpers.getField(dreamSettings,
                "mSettingsObserver");

        // Simulate disable
        when(mockBackend.isEnabled()).thenReturn(false);
        observer.onChange(false);
        verify(mLowLightModeTogglePref).setEnabled(false);

        // Simulate enable
        when(mockBackend.isEnabled()).thenReturn(true);
        observer.onChange(false);
        verify(mLowLightModeTogglePref).setEnabled(true);
    }

    @Test
    public void onResume_dreamsAreRefreshed() {
        MockitoAnnotations.initMocks(this);

        final Context context = ApplicationProvider.getApplicationContext();
        final DreamSettings dreamSettings = spy(prepareDreamSettings(context));

        final FragmentActivity activity = spy(ActivityController.of(new FragmentActivity()).get());
        doReturn(activity).when(dreamSettings).getActivity();

        final DreamBackend.DreamInfo activeDream = new DreamBackend.DreamInfo();
        activeDream.dreamCategory = DreamService.DREAM_CATEGORY_DEFAULT;
        when(mDreamPickerController.getActiveDreamInfo()).thenReturn(activeDream);

        dreamSettings.onAttach(context);
        dreamSettings.onCreate(Bundle.EMPTY);
        dreamSettings.onResume();

        verify(mDreamPickerController).refreshDreamsList();
    }

    @Test
    public void packageObserverRegisteredAndUnregistered() {
        MockitoAnnotations.initMocks(this);

        final Context context = ApplicationProvider.getApplicationContext();
        final DreamSettings dreamSettings = spy(prepareDreamSettings(context));

        final FragmentActivity activity = spy(ActivityController.of(new FragmentActivity()).get());
        doReturn(activity).when(dreamSettings).getActivity();

        final DreamBackend.DreamInfo activeDream = new DreamBackend.DreamInfo();
        activeDream.dreamCategory = DreamService.DREAM_CATEGORY_DEFAULT;
        when(mDreamPickerController.getActiveDreamInfo()).thenReturn(activeDream);

        dreamSettings.onAttach(context);
        dreamSettings.onCreate(Bundle.EMPTY);
        dreamSettings.onResume();

        final ArgumentCaptor<BroadcastReceiver> captor =
                ArgumentCaptor.forClass(BroadcastReceiver.class);
        verify(activity).registerReceiver(captor.capture(), any());

        dreamSettings.onPause();

        verify(activity).unregisterReceiver(captor.getValue());
    }

    @Test
    public void packageChangedBroadcastRefreshesDreamsList() {
        MockitoAnnotations.initMocks(this);

        final Context context = ApplicationProvider.getApplicationContext();
        final DreamSettings dreamSettings = spy(prepareDreamSettings(context));

        final FragmentActivity activity = spy(ActivityController.of(new FragmentActivity()).get());
        doReturn(activity).when(dreamSettings).getActivity();

        final DreamBackend.DreamInfo activeDream = new DreamBackend.DreamInfo();
        activeDream.dreamCategory = DreamService.DREAM_CATEGORY_DEFAULT;
        when(mDreamPickerController.getActiveDreamInfo()).thenReturn(activeDream);

        final Handler handler = mock(Handler.class);
        when(dreamSettings.getHandler()).thenReturn(handler);

        dreamSettings.onAttach(context);
        dreamSettings.onCreate(Bundle.EMPTY);
        dreamSettings.onResume();

        clearInvocations(mDreamPickerController);

        final ArgumentCaptor<BroadcastReceiver> receiverCaptor =
                ArgumentCaptor.forClass(BroadcastReceiver.class);
        verify(activity).registerReceiver(receiverCaptor.capture(), any());

        receiverCaptor.getValue().onReceive(context, new Intent());

        final ArgumentCaptor<Runnable> runnableCaptor = ArgumentCaptor.forClass(Runnable.class);
        verify(handler).postDelayed(runnableCaptor.capture(), anyLong());

        runnableCaptor.getValue().run();
        verify(mDreamPickerController).refreshDreamsList();
    }

    @Test
    public void contentObserverRegisteredAndUnregistered() {
        MockitoAnnotations.initMocks(this);

        final Context context = spy(ApplicationProvider.getApplicationContext());
        final ContentResolver contentResolver = mock(ContentResolver.class);
        when(context.getContentResolver()).thenReturn(contentResolver);

        final DreamSettings dreamSettings = prepareDreamSettings(context);

        dreamSettings.onAttach(context);
        dreamSettings.onCreate(Bundle.EMPTY);

        final ArgumentCaptor<ContentObserver> captor =
                ArgumentCaptor.forClass(ContentObserver.class);
        final Uri uri = Settings.Secure.getUriFor(Settings.Secure.SCREENSAVER_ENABLED);
        verify(contentResolver).registerContentObserver(eq(uri), eq(false), captor.capture());

        dreamSettings.onDestroy();
        verify(contentResolver).unregisterContentObserver(captor.getValue());
    }

    private DreamSettings prepareDreamSettings(Context context) {
        final TestDreamSettings dreamSettings = new TestDreamSettings(context);
        final Bundle extras = new Bundle();

        when(mDreamPickerController.getPreferenceKey()).thenReturn(DreamPickerController.PREF_KEY);
        when(mDreamHomeControlsPreferenceController.getPreferenceKey())
                .thenReturn(DreamHomeControlsPreferenceController.PREF_KEY);
        when(mDreamPickerPref.getExtras()).thenReturn(extras);
        when(mDreamPickerPref.getKey()).thenReturn(DreamPickerController.PREF_KEY);
        when(mComplicationsTogglePref.getKey()).thenReturn(
                DreamComplicationPreferenceController.PREF_KEY);
        when(mHomeControllerTogglePref.getExtras()).thenReturn(extras);
        when(mHomeControllerTogglePref.getKey()).thenReturn(
                DreamHomeControlsPreferenceController.PREF_KEY);
        when(mDreamHomeControlsPreferenceController.getAvailabilityStatus())
                .thenReturn(mDreamHomeControlsPreferenceController.AVAILABLE);
        when(mLowLightModeTogglePref.getExtras()).thenReturn(extras);
        when(mLowLightModeTogglePref.getKey())
                .thenReturn(LowLightModePreferenceController.PREF_KEY);
        when(mLowLightModePreferenceController.getPreferenceKey())
                .thenReturn(LowLightModePreferenceController.PREF_KEY);
        dreamSettings.addPreference(DreamPickerController.PREF_KEY, mDreamPickerPref);
        dreamSettings.addPreference(DreamComplicationPreferenceController.PREF_KEY,
                mComplicationsTogglePref);
        dreamSettings.addPreference(DreamHomeControlsPreferenceController.PREF_KEY,
                mHomeControllerTogglePref);
        dreamSettings.addPreference(LowLightModePreferenceController.PREF_KEY,
                mLowLightModeTogglePref);
        dreamSettings.setDreamPickerController(mDreamPickerController);
        dreamSettings
                .setDreamHomeControlsPreferenceController(mDreamHomeControlsPreferenceController);
        dreamSettings.setLowLightModePreferenceController(mLowLightModePreferenceController);

        return dreamSettings;
    }

    private static class TestDreamSettings extends DreamSettings {

        private final Context mContext;
        private final PreferenceManager mPreferenceManager;

        private final HashMap<String, Preference> mPreferences = new HashMap<>();

        TestDreamSettings(Context context) {
            super();
            mContext = context;
            mPreferenceManager = new PreferenceManager(context);
            mPreferenceManager.setPreferences(mPreferenceManager.createPreferenceScreen(context));
        }

        @Override
        public int getPreferenceScreenResId() {
            return R.xml.placeholder_prefs;
        }

        @Override
        public PreferenceScreen getPreferenceScreen() {
            return mPreferenceManager.getPreferenceScreen();
        }

        @Override
        public PreferenceManager getPreferenceManager() {
            return mPreferenceManager;
        }

        @Override
        public Context getContext() {
            return mContext;
        }

        @Override
        public <T extends Preference> T findPreference(CharSequence key) {
            return (T) mPreferences.get(key);
        }

        void addPreference(String key, Preference preference) {
            mPreferences.put(key, preference);
        }
    }
}
