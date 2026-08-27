package com.android.settings;

import static com.google.common.truth.Truth.assertThat;

import android.content.Context;

import androidx.preference.Preference;
import androidx.preference.PreferenceCategory;
import androidx.preference.PreferenceScreen;
import androidx.test.core.app.ApplicationProvider;

import com.android.settings.display.ExternalDisplayPreferenceController;
import com.android.settings.testutils.XmlTestUtils;
import com.android.settings.utils.DesktopSettingsUtils;
import com.android.settingslib.core.AbstractPreferenceController;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.Mockito;
import org.robolectric.RobolectricTestRunner;

import java.util.ArrayList;
import java.util.List;

// LINT.IfChange
@RunWith(RobolectricTestRunner.class)
public class DisplaySettingsTest {

    @Test
    public void testPreferenceControllers_getPreferenceKeys_existInPreferenceScreen() {
        final Context context = ApplicationProvider.getApplicationContext();
        final DisplaySettings fragment = new DisplaySettings();
        final List<String> preferenceScreenKeys = XmlTestUtils.getKeysFromPreferenceXml(context,
                fragment.getPreferenceScreenResId());
        final List<String> preferenceKeys = new ArrayList<>();

        for (AbstractPreferenceController controller : fragment.createPreferenceControllers(context)) {
            preferenceKeys.add(controller.getPreferenceKey());
        }
        // Nightmode is currently hidden
        preferenceKeys.remove("night_mode");

        // External display is dynamically added in the ExternalDisplayPreferenceController, not in
        // the xml.
        if (DesktopSettingsUtils.shouldShowExternalDisplaySettings(context)) {
            preferenceKeys.remove(
                    ExternalDisplayPreferenceController.PREF_KEY_EXTERNAL_DISPLAY_CATEGORY);
        }

        assertThat(preferenceScreenKeys).containsAtLeastElementsIn(preferenceKeys);
    }

    @Test
    public void updatePreferenceCategoryVisibility_childVisible_categoryVisible() {
        final DisplaySettings fragment = Mockito.spy(new DisplaySettings());
        final PreferenceScreen mockScreen = Mockito.mock(PreferenceScreen.class);
        final PreferenceCategory mockCategory = Mockito.mock(PreferenceCategory.class);
        final Preference mockPreference = Mockito.mock(Preference.class);
        Mockito.doReturn(mockScreen).when(fragment).getPreferenceScreen();
        Mockito.doReturn(mockCategory).when(mockScreen)
                .findPreference(DisplaySettings.KEY_CATEGORY_OTHER);
        Mockito.doReturn(1).when(mockCategory).getPreferenceCount();
        Mockito.doReturn(mockPreference).when(mockCategory).getPreference(0);
        Mockito.doReturn(true).when(mockPreference).isVisible();

        fragment.updatePreferenceCategoryVisibility(DisplaySettings.KEY_CATEGORY_OTHER);

        Mockito.verify(mockCategory).setVisible(true);
    }

    @Test
    public void updatePreferenceCategoryVisibility_childInvisible_categoryHidden() {
        final DisplaySettings fragment = Mockito.spy(new DisplaySettings());
        final PreferenceScreen mockScreen = Mockito.mock(PreferenceScreen.class);
        final PreferenceCategory mockCategory = Mockito.mock(PreferenceCategory.class);
        final Preference mockPreference = Mockito.mock(Preference.class);
        Mockito.doReturn(mockScreen).when(fragment).getPreferenceScreen();
        Mockito.doReturn(mockCategory).when(mockScreen)
                .findPreference(DisplaySettings.KEY_CATEGORY_OTHER);
        Mockito.doReturn(1).when(mockCategory).getPreferenceCount();
        Mockito.doReturn(mockPreference).when(mockCategory).getPreference(0);
        Mockito.doReturn(false).when(mockPreference).isVisible();

        fragment.updatePreferenceCategoryVisibility(DisplaySettings.KEY_CATEGORY_OTHER);

        Mockito.verify(mockCategory).setVisible(false);
    }

    @Test
    public void renameBrightnessCategory_desktopUiEnabled_renamesBrightnessCategory() {
        android.os.SystemProperties.set("persist.sys.settings.enable_desktop_ui", "true");
        final DisplaySettings fragment = new DisplaySettings();
        final PreferenceScreen mockScreen = Mockito.mock(PreferenceScreen.class);
        final PreferenceCategory mockCategory = Mockito.mock(PreferenceCategory.class);
        Mockito.doReturn(mockCategory).when(mockScreen)
                .findPreference(DisplaySettings.KEY_CATEGORY_BRIGHTNESS);

        fragment.renameBrightnessCategory(mockScreen);

        Mockito.verify(mockCategory).setTitle(R.string.category_name_brightness_desktop);
        android.os.SystemProperties.set("persist.sys.settings.enable_desktop_ui", "false");
    }

    @Test
    public void renameBrightnessCategory_desktopUiDisabled_keepsDefaultBrightnessCategory() {
        android.os.SystemProperties.set("persist.sys.settings.enable_desktop_ui", "false");
        final DisplaySettings fragment = new DisplaySettings();
        final PreferenceScreen mockScreen = Mockito.mock(PreferenceScreen.class);
        final PreferenceCategory mockCategory = Mockito.mock(PreferenceCategory.class);
        Mockito.doReturn(mockCategory).when(mockScreen)
                .findPreference(DisplaySettings.KEY_CATEGORY_BRIGHTNESS);

        fragment.renameBrightnessCategory(mockScreen);

        Mockito.verify(mockCategory, Mockito.never()).setTitle(Mockito.anyInt());
        Mockito.verify(mockCategory, Mockito.never()).setTitle(Mockito.any(CharSequence.class));
    }
}
// LINT.ThenChange(display/DisplayScreenTest.kt, display/DisplayApiScreenTest.kt)
