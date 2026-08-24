/*
 * Copyright (C) 2024 The Android Open Source Project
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

package com.android.settings.connecteddevice.audiosharing.audiostreams;

import static com.google.common.truth.Truth.assertThat;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import android.bluetooth.BluetoothLeBroadcastSubgroup;
import org.robolectric.shadows.ShadowLooper;
import android.bluetooth.BluetoothLeAudioContentMetadata;
import android.bluetooth.BluetoothLeBroadcastMetadata;
import android.bluetooth.BluetoothLeBroadcastReceiveState;
import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.preference.PreferenceManager;
import androidx.preference.PreferenceScreen;
import androidx.preference.PreferenceViewHolder;
import androidx.test.core.app.ApplicationProvider;

import com.android.settings.R;
import com.android.settings.connecteddevice.audiosharing.audiostreams.AudioStreamsProgressCategoryController.AudioStreamState;
import com.android.settingslib.widget.SettingsThemeHelper;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.Mock;
import org.mockito.junit.MockitoJUnit;
import org.mockito.junit.MockitoRule;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.Implementation;
import org.robolectric.annotation.Implements;

import java.util.Collections;

@RunWith(RobolectricTestRunner.class)
@Config(shadows = {AudioStreamPreferenceTest.ShadowSettingsThemeHelper.class})
public class AudioStreamPreferenceTest {
    @Implements(SettingsThemeHelper.class)
    public static class ShadowSettingsThemeHelper {
        private static boolean sIsExpressiveTheme;

        @Implementation
        public static boolean isExpressiveTheme(@NonNull Context context) {
            return sIsExpressiveTheme;
        }

        static void setExpressiveTheme(boolean isExpressiveTheme) {
            sIsExpressiveTheme = isExpressiveTheme;
        }
    }
    private static final int BROADCAST_ID = 1;
    private static final String BROADCAST_NAME = "broadcast_name";
    private static final String PROGRAM_NAME = "program_name";
    private static final int BROADCAST_RSSI = 1;
    @Rule public final MockitoRule mMockitoRule = MockitoJUnit.rule();
    private final Context mContext = ApplicationProvider.getApplicationContext();
    private AudioStreamPreference mPreference;
    @Mock private BluetoothLeBroadcastMetadata mBluetoothLeBroadcastMetadata;
    @Mock private BluetoothLeBroadcastReceiveState mBluetoothLeBroadcastReceiveState;
    @Mock private BluetoothLeAudioContentMetadata mBluetoothLeAudioContentMetadata;

    @Before
    public void setUp() {
        mPreference = new AudioStreamPreference(mContext, null);
        when(mBluetoothLeBroadcastMetadata.getBroadcastId()).thenReturn(BROADCAST_ID);
        when(mBluetoothLeBroadcastMetadata.getBroadcastName()).thenReturn(BROADCAST_NAME);
        when(mBluetoothLeBroadcastMetadata.getRssi()).thenReturn(BROADCAST_RSSI);
        when(mBluetoothLeBroadcastReceiveState.getBroadcastId()).thenReturn(BROADCAST_ID);
        when(mBluetoothLeBroadcastReceiveState.getSubgroupMetadata())
                .thenReturn(Collections.singletonList(mBluetoothLeAudioContentMetadata));
        when(mBluetoothLeAudioContentMetadata.getProgramInfo()).thenReturn(PROGRAM_NAME);
    }

    @Test
    public void createNewPreference_shouldSetIcon() {
        assertThat(mPreference.getIcon()).isNotNull();
    }

    @Test
    public void onBind_shouldHideDivider() {
        PreferenceViewHolder holder =
                PreferenceViewHolder.createInstanceForTests(
                        LayoutInflater.from(mContext)
                                .inflate(mPreference.getLayoutResource(), null));
        View divider =
                holder.findViewById(
                        com.android.settingslib.widget.preference.twotarget.R.id
                                .two_target_divider);
        assertThat(divider).isNotNull();

        mPreference.onBindViewHolder(holder);

        assertThat(divider.getVisibility()).isEqualTo(View.GONE);
    }

    @Test
    public void setAudioStreamMetadata_shouldUpdateMetadata() {
        AudioStreamPreference p =
                AudioStreamPreference.fromMetadata(
                        mContext, mBluetoothLeBroadcastMetadata, SourceOriginForLogging.UNKNOWN);
        BluetoothLeBroadcastMetadata metadata = mock(BluetoothLeBroadcastMetadata.class);
        p.setAudioStreamMetadata(metadata);

        assertThat(p.getAudioStreamMetadata()).isEqualTo(metadata);
    }

    @Test
    public void setAudioStreamMetadata_syncedState_shouldUpdateSummary() {
        AudioStreamPreference p =
                AudioStreamPreference.fromMetadata(
                        mContext, mBluetoothLeBroadcastMetadata, SourceOriginForLogging.UNKNOWN);
        p.setAudioStreamState(AudioStreamState.SYNCED);

        BluetoothLeBroadcastMetadata metadata = mock(BluetoothLeBroadcastMetadata.class);
        when(metadata.getBroadcastName()).thenReturn("New Broadcast Name");
        BluetoothLeBroadcastSubgroup subgroup = mock(BluetoothLeBroadcastSubgroup.class);
        BluetoothLeAudioContentMetadata contentMetadata =
                mock(BluetoothLeAudioContentMetadata.class);
        when(contentMetadata.getProgramInfo()).thenReturn("New Program Info");
        when(subgroup.getContentMetadata()).thenReturn(contentMetadata);
        when(metadata.getSubgroups()).thenReturn(Collections.singletonList(subgroup));

        p.setAudioStreamMetadata(metadata);

        ShadowLooper.idleMainLooper();

        assertThat(p.getSummary().toString()).isEqualTo("New Program Info");
    }

    @Test
    public void onBind_connected_shouldHighlight() {
        PreferenceViewHolder holder =
                PreferenceViewHolder.createInstanceForTests(
                        LayoutInflater.from(mContext)
                                .inflate(mPreference.getLayoutResource(), null));
        mPreference.setIsConnected(true);

        mPreference.onBindViewHolder(holder);

        assertThat(holder.itemView.getBackground()).isNotNull();
    }

    @Test
    public void setAudioStreamMetadata_syncedState_programInfoMatchesTitle_shouldSetEmptySummary() {
        AudioStreamPreference p =
                AudioStreamPreference.fromMetadata(
                        mContext, mBluetoothLeBroadcastMetadata, SourceOriginForLogging.UNKNOWN);
        p.setAudioStreamState(AudioStreamState.SYNCED);

        BluetoothLeBroadcastMetadata metadata = mock(BluetoothLeBroadcastMetadata.class);
        when(metadata.getBroadcastName()).thenReturn("Same Name");
        BluetoothLeBroadcastSubgroup subgroup = mock(BluetoothLeBroadcastSubgroup.class);
        BluetoothLeAudioContentMetadata contentMetadata =
                mock(BluetoothLeAudioContentMetadata.class);
        when(contentMetadata.getProgramInfo()).thenReturn("Same Name");
        when(subgroup.getContentMetadata()).thenReturn(contentMetadata);
        when(metadata.getSubgroups()).thenReturn(Collections.singletonList(subgroup));

        p.setAudioStreamMetadata(metadata);

        ShadowLooper.idleMainLooper();

        assertThat(p.getSummary().toString()).isEmpty();
    }

    @Test
    public void setAudioStreamMetadata_syncedState_emptyProgramInfo_shouldSetEmptySummary() {
        AudioStreamPreference p =
                AudioStreamPreference.fromMetadata(
                        mContext, mBluetoothLeBroadcastMetadata, SourceOriginForLogging.UNKNOWN);
        p.setAudioStreamState(AudioStreamState.SYNCED);

        BluetoothLeBroadcastMetadata metadata = mock(BluetoothLeBroadcastMetadata.class);
        when(metadata.getBroadcastName()).thenReturn("Broadcast Name");
        when(metadata.getSubgroups()).thenReturn(Collections.emptyList());

        p.setAudioStreamMetadata(metadata);

        ShadowLooper.idleMainLooper();

        assertThat(p.getSummary().toString()).isEmpty();
    }

    @Test
    public void setAudioStreamMetadata_notSyncedState_shouldNotUpdateSummary() {
        AudioStreamPreference p =
                AudioStreamPreference.fromMetadata(
                        mContext, mBluetoothLeBroadcastMetadata, SourceOriginForLogging.UNKNOWN);
        p.setAudioStreamState(AudioStreamState.SOURCE_ADDED);
        p.setSummary("Existing Summary");

        BluetoothLeBroadcastMetadata metadata = mock(BluetoothLeBroadcastMetadata.class);
        when(metadata.getBroadcastName()).thenReturn("New Broadcast Name");
        BluetoothLeBroadcastSubgroup subgroup = mock(BluetoothLeBroadcastSubgroup.class);
        BluetoothLeAudioContentMetadata contentMetadata =
                mock(BluetoothLeAudioContentMetadata.class);
        when(contentMetadata.getProgramInfo()).thenReturn("New Program Info");
        when(subgroup.getContentMetadata()).thenReturn(contentMetadata);
        when(metadata.getSubgroups()).thenReturn(Collections.singletonList(subgroup));

        p.setAudioStreamMetadata(metadata);

        ShadowLooper.idleMainLooper();

        assertThat(p.getSummary().toString()).isEqualTo("Existing Summary");
    }

    @Test
    public void setAudioStreamState_shouldUpdateState() {
        AudioStreamPreference p =
                AudioStreamPreference.fromMetadata(
                        mContext, mBluetoothLeBroadcastMetadata, SourceOriginForLogging.UNKNOWN);
        AudioStreamState state = AudioStreamState.SOURCE_ADDED;
        p.setAudioStreamState(state);

        assertThat(p.getAudioStreamState()).isEqualTo(state);
    }

    @Test
    public void fromMetadata_shouldReturnBroadcastInfo() {
        AudioStreamPreference p =
                AudioStreamPreference.fromMetadata(
                        mContext, mBluetoothLeBroadcastMetadata, SourceOriginForLogging.UNKNOWN);
        assertThat(p.getAudioStreamBroadcastId()).isEqualTo(BROADCAST_ID);
        assertThat(p.getAudioStreamBroadcastName()).isEqualTo(BROADCAST_NAME);
        assertThat(p.getAudioStreamRssi()).isEqualTo(BROADCAST_RSSI);
    }

    @Test
    public void fromReceiveState_shouldReturnBroadcastInfo() {
        AudioStreamPreference p =
                AudioStreamPreference.fromReceiveState(mContext, mBluetoothLeBroadcastReceiveState);
        assertThat(p.getAudioStreamBroadcastId()).isEqualTo(BROADCAST_ID);
        assertThat(p.getAudioStreamBroadcastName()).isEqualTo(PROGRAM_NAME);
        assertThat(p.getAudioStreamRssi()).isEqualTo(Integer.MAX_VALUE);
    }

    @Test
    public void shouldHideSecondTarget_connected() {
        mPreference.setIsConnected(true);
        assertThat(mPreference.shouldHideSecondTarget()).isTrue();
    }

    @Test
    public void shouldHideSecondTarget_notEncrypted() {
        when(mBluetoothLeBroadcastMetadata.isEncrypted()).thenReturn(false);
        AudioStreamPreference p =
                AudioStreamPreference.fromMetadata(
                        mContext, mBluetoothLeBroadcastMetadata, SourceOriginForLogging.UNKNOWN);
        assertThat(p.shouldHideSecondTarget()).isTrue();
    }

    @Test
    public void shouldShowSecondTarget_encrypted() {
        when(mBluetoothLeBroadcastMetadata.isEncrypted()).thenReturn(true);
        AudioStreamPreference p =
                AudioStreamPreference.fromMetadata(
                        mContext, mBluetoothLeBroadcastMetadata, SourceOriginForLogging.UNKNOWN);
        assertThat(p.shouldHideSecondTarget()).isFalse();
        assertThat(p.getSecondTargetResId()).isEqualTo(R.layout.preference_widget_lock);
    }

    @Test
    public void secondTargetResId_shouldReturnLockLayoutId() {
        assertThat(mPreference.getSecondTargetResId()).isEqualTo(R.layout.preference_widget_lock);
    }

    @Test
    public void getBackgroundRes_legacyTheme_highlighted_returnsHighlighted() {
        ShadowSettingsThemeHelper.setExpressiveTheme(false);
        assertThat(mPreference.getBackgroundRes(true))
                .isEqualTo(R.drawable.preference_background_highlighted);
    }

    @Test
    public void getBackgroundRes_legacyTheme_notHighlighted_returnsNormal() {
        ShadowSettingsThemeHelper.setExpressiveTheme(false);
        assertThat(mPreference.getBackgroundRes(false))
                .isEqualTo(R.drawable.preference_background);
    }

    @Test
    public void getBackgroundRes_expressiveTheme_noParent_returnsRoundBackground() {
        ShadowSettingsThemeHelper.setExpressiveTheme(true);
        assertThat(mPreference.getBackgroundRes(true))
                .isEqualTo(
                        com.android.settingslib.widget.theme.R.drawable
                                .settingslib_round_background_highlighted);
        assertThat(mPreference.getBackgroundRes(false))
                .isEqualTo(
                        com.android.settingslib.widget.theme.R.drawable
                                .settingslib_round_background);
    }

    @Test
    public void getBackgroundRes_expressiveTheme_singleItem_returnsRoundBackground() {
        ShadowSettingsThemeHelper.setExpressiveTheme(true);
        PreferenceScreen screen = new PreferenceManager(mContext).createPreferenceScreen(mContext);
        screen.addPreference(mPreference);

        assertThat(mPreference.getBackgroundRes(true))
                .isEqualTo(
                        com.android.settingslib.widget.theme.R.drawable
                                .settingslib_round_background_highlighted);
        assertThat(mPreference.getBackgroundRes(false))
                .isEqualTo(
                        com.android.settingslib.widget.theme.R.drawable
                                .settingslib_round_background);
    }

    @Test
    public void getBackgroundRes_expressiveTheme_multipleItems_returnsPositionedBackgrounds() {
        ShadowSettingsThemeHelper.setExpressiveTheme(true);
        PreferenceScreen screen = new PreferenceManager(mContext).createPreferenceScreen(mContext);
        AudioStreamPreference prefTop = new AudioStreamPreference(mContext, null);
        AudioStreamPreference prefCenter = new AudioStreamPreference(mContext, null);
        AudioStreamPreference prefBottom = new AudioStreamPreference(mContext, null);

        screen.addPreference(prefTop);
        screen.addPreference(prefCenter);
        screen.addPreference(prefBottom);

        assertThat(prefTop.getBackgroundRes(true))
                .isEqualTo(
                        com.android.settingslib.widget.theme.R.drawable
                                .settingslib_round_background_top_highlighted);
        assertThat(prefTop.getBackgroundRes(false))
                .isEqualTo(
                        com.android.settingslib.widget.theme.R.drawable
                                .settingslib_round_background_top);

        assertThat(prefCenter.getBackgroundRes(true))
                .isEqualTo(
                        com.android.settingslib.widget.theme.R.drawable
                                .settingslib_round_background_center_highlighted);
        assertThat(prefCenter.getBackgroundRes(false))
                .isEqualTo(
                        com.android.settingslib.widget.theme.R.drawable
                                .settingslib_round_background_center);

        assertThat(prefBottom.getBackgroundRes(true))
                .isEqualTo(
                        com.android.settingslib.widget.theme.R.drawable
                                .settingslib_round_background_bottom_highlighted);
        assertThat(prefBottom.getBackgroundRes(false))
                .isEqualTo(
                        com.android.settingslib.widget.theme.R.drawable
                                .settingslib_round_background_bottom);
    }
}
