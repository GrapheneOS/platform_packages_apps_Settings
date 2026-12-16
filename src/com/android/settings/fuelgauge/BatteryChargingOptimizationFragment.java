package com.android.settings.fuelgauge;

import android.ext.power.BatteryChargeLimit;
import android.ext.settings.BoolSetting;
import android.icu.text.NumberFormat;
import android.os.RemoteException;
import android.util.Log;

import com.android.settings.R;
import com.android.settings.ext.BoolSettingFragment;
import com.android.settingslib.widget.FooterPreference;
import com.google.android.settings.fuelgauge.GoogleBattery;

import vendor.google.google_battery.IGoogleBattery;

public class BatteryChargingOptimizationFragment extends BoolSettingFragment {
    private static final String TAG = "BatteryChargingOptimizationFragment";

    @Override
    protected boolean interceptMainSwitchChange(boolean newValue) {
        if (BatteryChargeLimit.isMotorolaDevice()) {
            // BatteryService observes the global setting and applies it through IMotoHealth.
            return false;
        }
        int policy = newValue ?
                IGoogleBattery.BatteryChargingPolicy.LONGLIFE :
                IGoogleBattery.BatteryChargingPolicy.DEFAULT;

        // block setting update if policy update fails
        return !setChargingPolicy(policy);
    }

    static boolean setChargingPolicy(int policy) {
        IGoogleBattery service = GoogleBattery.getService();
        if (service == null) {
            return false;
        }
        try {
            service.setChargingPolicy(policy);
            Log.d(TAG, "setChargingPolicy to " + policy);
            return true;
        } catch (RemoteException e) {
            Log.e(TAG, "", e);
            return false;
        }
    }

    @Override
    protected BoolSetting getSetting() {
        return BatteryChargeLimit.getSetting();
    }

    @Override
    protected CharSequence getTitle() {
        return getText(R.string.charging_optimization_title);
    }

    @Override
    protected CharSequence getMainSwitchTitle() {
        if (BatteryChargeLimit.isMotorolaDevice()) {
            return getText(R.string.battery_protection_use_toggle_title);
        }
        return requireContext().getString(
                R.string.charging_optimization_entry_summary_charge_limit,
                NumberFormat.getPercentInstance().format(BatteryChargeLimit.CHARGE_LEVEL / 100f));
    }

    @Override
    protected void onMainSwitchChanged(boolean state) {
        if (footer != null) {
            footer.setVisible(state);
        }
    }

    private FooterPreference footer;

    @Override
    protected FooterPreference makeFooterPref(FooterPreference.Builder builder) {
        if (BatteryChargeLimit.isMotorolaDevice()) {
            // The switch title omits the threshold, so show the explanation in both states.
            return builder.setTitle(getText(R.string.battery_protection_summary)).build();
        }

        builder.setTitle(requireContext().getString(
                R.string.charging_optimization_footer_message_charging_limit,
                NumberFormat.getPercentInstance().format(BatteryChargeLimit.CHARGE_LEVEL / 100f),
                NumberFormat.getPercentInstance().format(1f)));

        FooterPreference pref = builder.build();
        pref.setVisible(getSetting().get(requireContext()));
        this.footer = pref;
        return pref;
    }
}
