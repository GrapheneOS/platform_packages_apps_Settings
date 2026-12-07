package com.android.settings.users;

import static com.google.common.truth.Truth.assertThat;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import android.content.pm.UserInfo;
import android.os.UserHandle;
import android.os.UserManager;

import androidx.preference.TwoStatePreference;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.util.ReflectionHelpers;

import java.util.Map;

@RunWith(RobolectricTestRunner.class)
public class UserDisablePermissionsSettingsTest {

    private static final int USER_ID = 10;

    @Mock
    private UserManager mUserManager;
    @Mock
    private TwoStatePreference mCameraPref;
    @Mock
    private TwoStatePreference mLocationPref;
    @Mock
    private TwoStatePreference mMicrophonePref;

    @Before
    public void setUp() {
        MockitoAnnotations.initMocks(this);
        when(mUserManager.isAdminUser()).thenReturn(true);
    }

    @Test
    public void isAvailable_adminForSecondaryUser_returnTrue() {
        UserInfo user = new UserInfo(USER_ID, "Tom", null,
                UserInfo.FLAG_FULL | UserInfo.FLAG_INITIALIZED,
                UserManager.USER_TYPE_FULL_SECONDARY);

        assertThat(UserDisablePermissionsSettings.isAvailable(mUserManager, user)).isTrue();
    }

    @Test
    public void isAvailable_adminForSecondaryAdminUser_returnTrue() {
        UserInfo user = new UserInfo(USER_ID, "Andy", null,
                UserInfo.FLAG_FULL | UserInfo.FLAG_INITIALIZED | UserInfo.FLAG_ADMIN,
                UserManager.USER_TYPE_FULL_SECONDARY);

        assertThat(UserDisablePermissionsSettings.isAvailable(mUserManager, user)).isTrue();
    }

    @Test
    public void isAvailable_adminForRestrictedProfile_returnTrue() {
        UserInfo user = new UserInfo(USER_ID, "Rob", null,
                UserInfo.FLAG_FULL | UserInfo.FLAG_INITIALIZED | UserInfo.FLAG_RESTRICTED,
                UserManager.USER_TYPE_FULL_RESTRICTED);

        assertThat(UserDisablePermissionsSettings.isAvailable(mUserManager, user)).isTrue();
    }

    @Test
    public void isAvailable_nonAdmin_returnFalse() {
        when(mUserManager.isAdminUser()).thenReturn(false);
        UserInfo user = new UserInfo(USER_ID, "Tom", null,
                UserInfo.FLAG_FULL | UserInfo.FLAG_INITIALIZED,
                UserManager.USER_TYPE_FULL_SECONDARY);

        assertThat(UserDisablePermissionsSettings.isAvailable(mUserManager, user)).isFalse();
    }

    @Test
    public void isAvailable_noUser_returnFalse() {
        assertThat(UserDisablePermissionsSettings.isAvailable(mUserManager, null)).isFalse();
    }

    @Test
    public void isAvailable_systemUser_returnFalse() {
        UserInfo user = new UserInfo(UserHandle.USER_SYSTEM, "Owner", null,
                UserInfo.FLAG_FULL | UserInfo.FLAG_INITIALIZED | UserInfo.FLAG_SYSTEM
                        | UserInfo.FLAG_ADMIN,
                UserManager.USER_TYPE_FULL_SYSTEM);

        assertThat(UserDisablePermissionsSettings.isAvailable(mUserManager, user)).isFalse();
    }

    @Test
    public void isAvailable_mainUser_returnFalse() {
        UserInfo user = new UserInfo(USER_ID, "Jerry", null,
                UserInfo.FLAG_FULL | UserInfo.FLAG_INITIALIZED | UserInfo.FLAG_MAIN
                        | UserInfo.FLAG_ADMIN,
                UserManager.USER_TYPE_FULL_SECONDARY);

        assertThat(UserDisablePermissionsSettings.isAvailable(mUserManager, user)).isFalse();
    }

    @Test
    public void isAvailable_guest_returnFalse() {
        UserInfo user = new UserInfo(USER_ID, "Guest", null,
                UserInfo.FLAG_FULL | UserInfo.FLAG_INITIALIZED | UserInfo.FLAG_GUEST,
                UserManager.USER_TYPE_FULL_GUEST);

        assertThat(UserDisablePermissionsSettings.isAvailable(mUserManager, user)).isFalse();
    }

    @Test
    public void isAvailable_profile_returnFalse() {
        UserInfo user = new UserInfo(USER_ID, "Work", null,
                UserInfo.FLAG_PROFILE | UserInfo.FLAG_INITIALIZED,
                UserManager.USER_TYPE_PROFILE_MANAGED);

        assertThat(UserDisablePermissionsSettings.isAvailable(mUserManager, user)).isFalse();
    }

    @Test
    public void disablePendingPermission_camera_disablesCameraOfTargetUser() {
        assertDisablesPendingPermission("disable_camera",
                UserManager.DISALLOW_CAMERA_PERMANENTLY);
    }

    @Test
    public void disablePendingPermission_location_disablesLocationOfTargetUser() {
        assertDisablesPendingPermission("disable_location",
                UserManager.DISALLOW_LOCATION_PERMANENTLY);
    }

    @Test
    public void disablePendingPermission_microphone_disablesMicrophoneOfTargetUser() {
        assertDisablesPendingPermission("disable_microphone",
                UserManager.DISALLOW_MICROPHONE_PERMANENTLY);
    }

    @Test
    public void disablePendingPermission_nothingPending_disablesNothing() {
        UserDisablePermissionsSettings fragment = createFragment(/* pendingPreferenceKey= */ null);

        ReflectionHelpers.callInstanceMethod(fragment, "disablePendingPermission");

        verify(mUserManager, never())
                .setUserRestriction(anyString(), anyBoolean(), any(UserHandle.class));
    }

    /**
     * Checks that confirming the switch with the given key sets only the given restriction, on the
     * user whose permissions are being disabled, and that the switch then can't be turned off.
     */
    private void assertDisablesPendingPermission(String preferenceKey, String restriction) {
        UserDisablePermissionsSettings fragment = createFragment(preferenceKey);
        when(mUserManager.hasUserRestrictionForUser(restriction, UserHandle.of(USER_ID)))
                .thenReturn(true);

        ReflectionHelpers.callInstanceMethod(fragment, "disablePendingPermission");

        verify(mUserManager).setUserRestriction(restriction, true, UserHandle.of(USER_ID));
        verify(mUserManager).setUserRestriction(anyString(), anyBoolean(), any(UserHandle.class));
        Map<String, TwoStatePreference> preferences = Map.of(
                "disable_camera", mCameraPref,
                "disable_location", mLocationPref,
                "disable_microphone", mMicrophonePref);
        preferences.forEach((key, preference) -> {
            boolean disabled = key.equals(preferenceKey);
            verify(preference).setChecked(disabled);
            verify(preference).setEnabled(!disabled);
        });
        assertThat((String) ReflectionHelpers.getField(fragment, "mPendingPreferenceKey"))
                .isNull();
    }

    private UserDisablePermissionsSettings createFragment(String pendingPreferenceKey) {
        UserDisablePermissionsSettings fragment = spy(new UserDisablePermissionsSettings());
        doReturn(mCameraPref).when(fragment).findPreference("disable_camera");
        doReturn(mLocationPref).when(fragment).findPreference("disable_location");
        doReturn(mMicrophonePref).when(fragment).findPreference("disable_microphone");
        ReflectionHelpers.setField(fragment, "mUserManager", mUserManager);
        ReflectionHelpers.setField(fragment, "mUserInfo", new UserInfo(USER_ID, "Tom", null,
                UserInfo.FLAG_FULL | UserInfo.FLAG_INITIALIZED,
                UserManager.USER_TYPE_FULL_SECONDARY));
        ReflectionHelpers.setField(fragment, "mPendingPreferenceKey", pendingPreferenceKey);
        return fragment;
    }
}
