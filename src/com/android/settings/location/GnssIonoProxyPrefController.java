package com.android.settings.location;

import android.content.Context;
import android.ext.settings.GnssSettings;

import androidx.preference.PreferenceScreen;

import com.android.settings.R;
import com.android.settings.ext.IntSettingPrefController;
import com.android.settings.ext.RadioButtonPickerFragment2;

public class GnssIonoProxyPrefController extends IntSettingPrefController {
    public GnssIonoProxyPrefController(Context context, String key) {
        super(context, key, GnssSettings.IONO_SETTING);
    }

    @Override
    public int getAvailabilityStatus() {
        return GnssSettings.isIonoProxySupported(mContext)
                ? super.getAvailabilityStatus() : UNSUPPORTED_ON_DEVICE;
    }

    @Override
    public void addPrefsAfterList(RadioButtonPickerFragment2 fragment, PreferenceScreen screen) {
        addFooterPreference(screen, R.string.gnss_iono_footer);
    }

    @Override
    protected void getEntries(Entries entries) {
        entries.add(R.string.gnss_iono_grapheneos, GnssSettings.IONO_SERVER_GRAPHENEOS);
        entries.add(R.string.gnss_iono_standard, GnssSettings.IONO_SERVER_STANDARD);
        entries.add(R.string.switch_off_text, GnssSettings.IONO_DISABLED);
    }
}
