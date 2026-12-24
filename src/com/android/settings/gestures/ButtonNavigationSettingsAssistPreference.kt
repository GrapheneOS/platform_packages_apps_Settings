package com.android.settings.gestures

import android.content.Context
import android.provider.Settings
import com.android.settings.R
import com.android.settings.core.BasePreferenceController
import com.android.settingslib.datastore.KeyValueStore
import com.android.settingslib.datastore.SettingsSecureStore
import com.android.settingslib.metadata.PreferenceAvailabilityProvider
import com.android.settingslib.metadata.SwitchPreference
import com.android.settingslib.metadata.UI_ONLY_PREFERENCE
import com.android.settingslib.metadata.preferencesapi.Stability

/**
 * "Hold Home for Assistant" switch of the button navigation screen.
 */
class ButtonNavigationSettingsAssistPreference :
    SwitchPreference(
        KEY,
        R.string.assistant_long_press_home_gesture_purpose,
        R.string.assistant_long_press_home_gesture_title,
        R.string.assistant_long_press_home_gesture_summary,
    ),
    PreferenceAvailabilityProvider {

    override fun tags(context: Context) = arrayOf(UI_ONLY_PREFERENCE)

    override fun storage(context: Context): KeyValueStore =
        SettingsSecureStore.get(context).apply {
            setDefaultValue(
                KEY,
                context.resources.getBoolean(
                    com.android.internal.R.bool.config_assistLongPressHomeEnabledDefault
                ),
            )
        }

    override val availabilityDescription =
        "Contextual search must be unsupported and the device must support button navigation."

    override fun getAvailabilityStability() = Stability.STABLE_UNTIL_APK_UPDATE

    override fun isAvailable(context: Context) =
        ButtonNavigationSettingsAssistController.getAvailabilityStatus(context) == BasePreferenceController.AVAILABLE

    companion object {
        const val KEY = Settings.Secure.ASSIST_LONG_PRESS_HOME_ENABLED
    }
}
