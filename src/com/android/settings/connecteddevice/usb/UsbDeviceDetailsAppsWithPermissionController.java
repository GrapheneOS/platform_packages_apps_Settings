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

package com.android.settings.connecteddevice.usb;

import android.annotation.Nullable;
import android.app.Application;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.drawable.Drawable;
import android.hardware.usb.UsbDevice;
import android.hardware.usb.UsbManager;
import android.view.View;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.lifecycle.DefaultLifecycleObserver;
import androidx.lifecycle.LifecycleOwner;
import androidx.preference.Preference;
import androidx.preference.PreferenceCategory;
import androidx.preference.PreferenceScreen;
import androidx.preference.PreferenceViewHolder;

import com.android.internal.annotations.Initializer;
import com.android.internal.annotations.VisibleForTesting;
import com.android.settings.R;
import com.android.settingslib.applications.AppUtils;
import com.android.settingslib.applications.ApplicationsState;
import com.android.settingslib.utils.ThreadUtils;
import com.android.settingslib.widget.AppPreference;
import com.android.settingslib.widget.LayoutPreference;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Manages the list of applications with permission to access a specific {@link UsbDevice}. */
public class UsbDeviceDetailsAppsWithPermissionController extends UsbDeviceDetailsController
        implements ApplicationsState.Callbacks, DefaultLifecycleObserver {
    private static final String KEY_USB_DEVICE_DETAILS_APPS_WITH_PERMISSION =
            "usb_device_details_apps_with_permission";
    private static final String KEY_USB_DEVICE_DETAILS_EMPTY_APPS_LIST_WITH_PERMISSION =
            "usb_device_details_empty_apps_list_with_permission";
    private static final String KEY_USB_DEVICE_DETAILS_APP_PREFIX = "usb_device_details_app_";

    private static class UsbPermissionAppFilter implements ApplicationsState.AppFilter {
        private volatile Set<String> mPackagesWithPermission = new HashSet<>();

        private void setPackages(@NonNull Collection<String> packages) {
            mPackagesWithPermission = new HashSet<>(packages);
        }

        @Override
        public void init() {}

        @Override
        public boolean filterApp(ApplicationsState.AppEntry info) {
            if (info == null || info.info == null) {
                return false;
            }

            return mPackagesWithPermission.contains(info.info.packageName);
        }
    }

    @VisibleForTesting(visibility = VisibleForTesting.Visibility.PRIVATE)
    static String createUsbDeviceDetailsAppPreferenceKey(@NonNull String packageName, int uid) {
        return KEY_USB_DEVICE_DETAILS_APP_PREFIX + packageName + '_' + uid;
    }

    private class UsbDeviceDetailsAppPreference extends AppPreference {
        private final String mRemovePermissionButtonContentDescription;
        private final View.OnClickListener mRemovePermissionButtonOnClickListener;

        UsbDeviceDetailsAppPreference(
                @NonNull Context context, @NonNull ApplicationsState.AppEntry appEntry) {
            super(context);

            mRemovePermissionButtonContentDescription =
                    context.getString(
                            R.string.usb_device_details_remove_device_access_permission_for_app,
                            appEntry.label,
                            mUsbBackend.getDeviceName(mUsbDevice));
            mRemovePermissionButtonOnClickListener =
                    (View v) -> {
                        mUsbBackend.revokeDevicePermission(mUsbDevice, appEntry.info.packageName);
                    };

            setTitle(appEntry.label);
            setWidgetLayoutResource(R.layout.usb_device_details_remove_permission_button);
            setSelectable(false);
        }

        @Override
        public void onBindViewHolder(@NonNull PreferenceViewHolder holder) {
            super.onBindViewHolder(holder);

            final View removePermissionButton =
                    holder.findViewById(R.id.usb_device_details_remove_permission_button);
            if (removePermissionButton != null) {
                removePermissionButton.setContentDescription(
                        mRemovePermissionButtonContentDescription);
                removePermissionButton.setOnClickListener(mRemovePermissionButtonOnClickListener);
            }
        }
    }

    private final IntentFilter mIntentFilter =
            new IntentFilter(UsbManager.ACTION_USB_PERMISSION_CHANGED);
    private final BroadcastReceiver mUsbPermissionChangedReceiver =
            new BroadcastReceiver() {
                @Override
                public void onReceive(Context context, Intent intent) {
                    if (intent == null) {
                        return;
                    }

                    if (UsbManager.ACTION_USB_PERMISSION_CHANGED.equals(intent.getAction())) {
                        final UsbDevice usbDevice =
                                intent.getParcelableExtra(UsbManager.EXTRA_DEVICE, UsbDevice.class);
                        if (usbDevice != null && usbDevice.equals(mUsbDevice)) {
                            refreshAppList();
                        }
                    }
                }
            };

    private final UsbPermissionAppFilter mPermissionFilter = new UsbPermissionAppFilter();
    private final ApplicationsState mApplicationsState;
    private final ApplicationsState.Session mApplicationsStateSession;

    @Nullable private LayoutPreference mEmptyListPreference = null;
    private Map<String, UsbDeviceDetailsAppPreference> mKeyToUsbDeviceDetailsAppPreference =
            new HashMap<>();
    private boolean mIsLastStateEmptyList = false;

    private PreferenceCategory mPreferenceCategory;

    public UsbDeviceDetailsAppsWithPermissionController(
            @NonNull Context context,
            @NonNull UsbDeviceDetailsFragment fragment,
            @NonNull UsbBackend usbBackend,
            @NonNull UsbDevice usbDevice) {
        super(context, fragment, usbBackend, usbDevice);

        mApplicationsState =
                ApplicationsState.getInstance((Application) mContext.getApplicationContext());
        mApplicationsStateSession =
                mApplicationsState.newSession(this, mFragment.getSettingsLifecycle());

        mFragment.getSettingsLifecycle().addObserver(this);
    }

    @Override
    @Initializer
    public void displayPreference(PreferenceScreen screen) {
        super.displayPreference(screen);

        mPreferenceCategory = screen.findPreference(getPreferenceKey());
        if (mPreferenceCategory == null) {
            return;
        }

        mPreferenceCategory.setOrderingAsAdded(false);
    }

    @Override
    public void onStart(@NonNull LifecycleOwner owner) {
        mContext.registerReceiver(
                mUsbPermissionChangedReceiver, mIntentFilter, Context.RECEIVER_NOT_EXPORTED);
    }

    @Override
    public void onStop(@NonNull LifecycleOwner owner) {
        mContext.unregisterReceiver(mUsbPermissionChangedReceiver);
    }

    private void refreshAppList() {
        if (mPreferenceCategory == null) {
            return;
        }

        final List<String> packagesWithPermission =
                mUsbBackend.getPackagesWithPermission(mUsbDevice);
        if (packagesWithPermission.isEmpty()) {
            showEmptyListPreference();
            return;
        }

        mPermissionFilter.setPackages(packagesWithPermission);
        mApplicationsStateSession.rebuild(mPermissionFilter, ApplicationsState.ALPHA_COMPARATOR);
    }

    private void showEmptyListPreference() {
        // The empty preference is already visible.
        if (mPreferenceCategory.findPreference(
                        KEY_USB_DEVICE_DETAILS_EMPTY_APPS_LIST_WITH_PERMISSION)
                != null) {
            return;
        }

        if (mEmptyListPreference == null) {
            mEmptyListPreference = new LayoutPreference(mContext, R.layout.preference_empty_list);
            mEmptyListPreference.setSelectable(false);
            mEmptyListPreference.setKey(KEY_USB_DEVICE_DETAILS_EMPTY_APPS_LIST_WITH_PERMISSION);

            final TextView titleView = mEmptyListPreference.findViewById(android.R.id.title);
            if (titleView != null) {
                titleView.setText(R.string.usb_device_details_no_apps_with_permission);
            }
        }

        mPreferenceCategory.removeAll();
        mPreferenceCategory.setTitle(null);
        mPreferenceCategory.addPreference(mEmptyListPreference);

        mKeyToUsbDeviceDetailsAppPreference.clear();
        mIsLastStateEmptyList = true;
    }

    @SuppressWarnings("FutureReturnValueIgnored")
    private void updateIcon(
            @NonNull Preference preference, @NonNull ApplicationsState.AppEntry appEntry) {
        synchronized (appEntry) {
            final Drawable cachedIcon = AppUtils.getIconFromCache(appEntry);
            if (cachedIcon != null && appEntry.mounted) {
                preference.setIcon(cachedIcon);
            } else {
                ThreadUtils.postOnBackgroundThread(
                        () -> {
                            final Drawable icon = AppUtils.getIcon(mContext, appEntry);
                            if (icon != null) {
                                ThreadUtils.postOnMainThread(() -> preference.setIcon(icon));
                            }
                        });
            }
        }
    }

    private UsbDeviceDetailsAppPreference createUsbDeviceDetailsAppPreference(
            @NonNull ApplicationsState.AppEntry appEntry) {
        final UsbDeviceDetailsAppPreference preference =
                new UsbDeviceDetailsAppPreference(mContext, appEntry);
        updateIcon(preference, appEntry);
        // TODO(b/494201974): Add a summary if this app opens automatically when this device
        // is connected.
        preference.setKey(
                createUsbDeviceDetailsAppPreferenceKey(
                        appEntry.info.packageName, appEntry.info.uid));

        return preference;
    }

    private void showAppPreferences(@NonNull List<ApplicationsState.AppEntry> apps) {
        final HashMap<String, UsbDeviceDetailsAppPreference> newKeyToUsbDeviceDetailsAppPreference =
                new HashMap<>();

        for (final ApplicationsState.AppEntry appEntry : apps) {
            if (appEntry == null || appEntry.info == null || appEntry.info.packageName == null) {
                continue;
            }

            final String preferenceKey =
                    createUsbDeviceDetailsAppPreferenceKey(
                            appEntry.info.packageName, appEntry.info.uid);

            UsbDeviceDetailsAppPreference preference =
                    mKeyToUsbDeviceDetailsAppPreference.get(preferenceKey);
            if (preference == null) {
                preference = createUsbDeviceDetailsAppPreference(appEntry);

                // Set title and remove EmptyListPreference. Kept inside the loop to avoid UI
                // flickering.
                if (mIsLastStateEmptyList) {
                    mPreferenceCategory.removePreference(mEmptyListPreference);
                }
                if (mPreferenceCategory.getPreferenceCount() == 0) {
                    mPreferenceCategory.setTitle(R.string.usb_device_details_apps_with_permission);
                }

                mPreferenceCategory.addPreference(preference);
                mIsLastStateEmptyList = false;
            }

            newKeyToUsbDeviceDetailsAppPreference.put(preferenceKey, preference);
        }

        for (final Map.Entry<String, UsbDeviceDetailsAppPreference> entry :
                mKeyToUsbDeviceDetailsAppPreference.entrySet()) {
            if (!newKeyToUsbDeviceDetailsAppPreference.containsKey(entry.getKey())) {
                mPreferenceCategory.removePreference(entry.getValue());
            }
        }

        mKeyToUsbDeviceDetailsAppPreference = newKeyToUsbDeviceDetailsAppPreference;

        // Fallback in case all app entries are null or lack information.
        if (mKeyToUsbDeviceDetailsAppPreference.isEmpty()) {
            showEmptyListPreference();
        }
    }

    @Override
    public String getPreferenceKey() {
        return KEY_USB_DEVICE_DETAILS_APPS_WITH_PERMISSION;
    }

    @Override
    public void onRebuildComplete(ArrayList<ApplicationsState.AppEntry> apps) {
        if (apps == null || apps.isEmpty()) {
            showEmptyListPreference();
        } else {
            AppUtils.preloadTopIcons(
                    mContext,
                    apps,
                    mContext.getResources().getInteger(R.integer.config_num_visible_app_icons));
            showAppPreferences(apps);
        }
    }

    @Override
    public void onPackageListChanged() {
        refreshAppList();
    }

    @Override
    public void onLoadEntriesCompleted() {
        refreshAppList();
    }

    // Unused ApplicationsState.Callbacks

    @Override
    public void onPackageIconChanged() {
        // We ensure icons are loaded when their item is displayed.
        // However, there can be an issue when the app icon is updated in the background;
        // if the user is still on the page, they may see a stale icon.
    }

    @Override
    public void onRunningStateChanged(boolean running) {}

    @Override
    public void onPackageSizeChanged(String packageName) {}

    @Override
    public void onAllSizesComputed() {}

    @Override
    public void onLauncherInfoChanged() {}
}
