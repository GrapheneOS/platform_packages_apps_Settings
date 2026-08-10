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

package com.android.settings.accessibility;

import static com.google.common.truth.Truth.assertThat;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.robolectric.Shadows.shadowOf;

import android.content.Context;
import android.content.pm.PackageManager;

import androidx.preference.Preference;
import androidx.preference.PreferenceCategory;
import androidx.recyclerview.widget.RecyclerView;
import androidx.recyclerview.widget.RecyclerViewAccessibilityDelegate;
import androidx.test.core.app.ApplicationProvider;

import com.android.settings.applications.SpacePreference;
import com.android.settingslib.widget.IllustrationPreference;
import com.android.settingslib.widget.LayoutPreference;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;

/** Tests for {@link AccessibilityFragmentUtils} */
@RunWith(RobolectricTestRunner.class)
public class AccessibilityFragmentUtilsTest {

    private final Context mContext = ApplicationProvider.getApplicationContext();

    @Test
    public void isPreferenceImportantToA11y_basicPreference_isImportant() {
        final Preference pref = new ShortcutPreference(mContext, /* attrs= */ null);

        assertThat(AccessibilityFragmentUtils.isPreferenceImportantToA11y(pref)).isTrue();
    }

    @Test
    public void isPreferenceImportantToA11y_illustrationPreference_hasContentDesc_isImportant() {
        final IllustrationPreference pref =
                new IllustrationPreference(mContext, /* attrs= */ null);
        pref.setContentDescription("content desc");

        assertThat(AccessibilityFragmentUtils.isPreferenceImportantToA11y(pref)).isTrue();
    }

    @Test
    public void isPreferenceImportantToA11y_illustrationPreference_noContentDesc_notImportant() {
        final IllustrationPreference pref =
                new IllustrationPreference(mContext, /* attrs= */ null);
        pref.setContentDescription(null);

        assertThat(AccessibilityFragmentUtils.isPreferenceImportantToA11y(pref)).isFalse();
    }

    @Test
    public void isPreferenceImportantToA11y_paletteListPreference_notImportant() {
        final PaletteListPreference pref =
                new PaletteListPreference(mContext, /* attrs= */ null);

        assertThat(AccessibilityFragmentUtils.isPreferenceImportantToA11y(pref)).isFalse();
    }

    @Test
    public void isPreferenceImportantToA11y_spacePreference_notImportant() {
        final SpacePreference pref = new SpacePreference(mContext, /* attrs= */ null);

        assertThat(AccessibilityFragmentUtils.isPreferenceImportantToA11y(pref)).isFalse();
    }

    @Test
    public void isPreferenceImportantToA11y_emptyPreferenceCategory_notImportant() {
        final PreferenceCategory category = new PreferenceCategory(mContext);
        category.setTitle(null);

        assertThat(AccessibilityFragmentUtils.isPreferenceImportantToA11y(category)).isFalse();
    }

    @Test
    public void isPreferenceImportantToA11y_spacesTitlePreferenceCategory_notImportant() {
        final PreferenceCategory category = new PreferenceCategory(mContext);
        category.setTitle("   ");

        assertThat(AccessibilityFragmentUtils.isPreferenceImportantToA11y(category)).isFalse();
    }

    @Test
    public void isPreferenceImportantToA11y_titledPreferenceCategory_isImportant() {
        final PreferenceCategory category = new PreferenceCategory(mContext);
        category.setTitle("Category Title");

        assertThat(AccessibilityFragmentUtils.isPreferenceImportantToA11y(category)).isTrue();
    }

    @Test
    public void isPreferenceImportantToA11y_emptyLayoutPreference_notImportant() {
        final LayoutPreference pref =
                new LayoutPreference(mContext, new android.view.View(mContext));
        pref.setTitle(null);
        pref.setSummary(null);

        assertThat(AccessibilityFragmentUtils.isPreferenceImportantToA11y(pref)).isFalse();
    }

    @Test
    public void isPreferenceImportantToA11y_titledLayoutPreference_isImportant() {
        final LayoutPreference pref =
                new LayoutPreference(mContext, new android.view.View(mContext));
        pref.setTitle("Title");

        assertThat(AccessibilityFragmentUtils.isPreferenceImportantToA11y(pref)).isTrue();
    }

    @Test
    public void addCollectionInfoToAccessibilityDelegate_nullDelegate_doesNotSetDelegate() {
        final RecyclerView recyclerView = mock(RecyclerView.class);
        when(recyclerView.getCompatAccessibilityDelegate()).thenReturn(null);

        final RecyclerView result =
                AccessibilityFragmentUtils.addCollectionInfoToAccessibilityDelegate(recyclerView);

        assertThat(result).isSameInstanceAs(recyclerView);
        verify(recyclerView, never()).setAccessibilityDelegateCompat(org.mockito.Mockito.any());
    }

    @Test
    public void
            addCollectionInfoToAccessibilityDelegate_nonPcFormFactor_returnsSuperItemDelegate() {
        shadowOf(mContext.getPackageManager()).setSystemFeature(PackageManager.FEATURE_PC, false);
        final RecyclerView recyclerView = new RecyclerView(mContext);
        final RecyclerViewAccessibilityDelegate originalDelegate =
                recyclerView.getCompatAccessibilityDelegate();

        AccessibilityFragmentUtils.addCollectionInfoToAccessibilityDelegate(recyclerView);

        final RecyclerViewAccessibilityDelegate wrapper =
                recyclerView.getCompatAccessibilityDelegate();
        assertThat(wrapper.getItemDelegate())
                .isSameInstanceAs(originalDelegate.getItemDelegate());
    }

    @Test
    public void addCollectionInfoToAccessibilityDelegate_pcFormFactor_returnsCustomItemDelegate() {
        shadowOf(mContext.getPackageManager()).setSystemFeature(PackageManager.FEATURE_PC, true);
        final RecyclerView recyclerView = new RecyclerView(mContext);
        final RecyclerViewAccessibilityDelegate originalDelegate =
                recyclerView.getCompatAccessibilityDelegate();

        AccessibilityFragmentUtils.addCollectionInfoToAccessibilityDelegate(recyclerView);

        final RecyclerViewAccessibilityDelegate wrapper =
                recyclerView.getCompatAccessibilityDelegate();
        assertThat(wrapper.getItemDelegate())
                .isNotSameInstanceAs(originalDelegate.getItemDelegate());
    }
}
