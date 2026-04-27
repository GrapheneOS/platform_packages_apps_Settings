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

package com.android.settings.fuelgauge

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.content.pm.PackageManager.ApplicationInfoFlags
import android.platform.test.annotations.DisableFlags
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.settings.flags.Flags
import com.android.settings.fuelgauge.AdvancedPowerUsageDetail.EXTRA_PACKAGE_NAME
import com.android.settings.fuelgauge.AdvancedPowerUsageDetail.EXTRA_UID
import com.android.settings.fuelgauge.AdvancedPowerUsageDetailScreen.Companion.SWITCH_KEY
import com.android.settings.fuelgauge.BatteryOptimizeHistoricalLogEntry.Action
import com.android.settings.fuelgauge.batteryusage.BatteryDiffData
import com.android.settings.fuelgauge.batteryusage.BatteryDiffEntry
import com.android.settings.overlay.FeatureFactory
import com.android.settings.testutils2.ApiTester
import com.android.settings.testutils2.FailedPreconditionException
import com.android.settings.testutils2.Parameters
import com.android.settingslib.metadata.preferencesapi.types.TimeDuration
import com.google.common.truth.Truth.assertThat
import org.junit.After
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.ArgumentMatchers.anyInt
import org.mockito.kotlin.any
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.spy
import org.mockito.kotlin.stub
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowPackageManager

@RunWith(AndroidJUnit4::class)
class AdvancedPowerUsageDetailScreenTest {

    @get:Rule val setFlagsRule = SetFlagsRule()

    private val mockFeatureFactory = mock<FeatureFactory>()
    private val mockPackageManager = mock<PackageManager>()

    private lateinit var context: Context
    private lateinit var tester: ApiTester
    private lateinit var screen: AdvancedPowerUsageDetailScreen

    @Before
    fun setUp() {
        val baseContext = ApplicationProvider.getApplicationContext<Context>()
        context = spy(baseContext)
        FeatureFactory.setFactory(context, mockFeatureFactory)
        context.stub { on { packageManager } doReturn mockPackageManager }

        val testAppInfo =
            ApplicationInfo().apply {
                this.packageName = PACKAGE_NAME
                this.uid = UID
            }
        mockPackageManager.stub {
            on { getPackageUidAsUser(eq(PACKAGE_NAME), anyInt()) } doReturn UID
            on { getInstalledApplicationsAsUser(any<ApplicationInfoFlags>(), anyInt()) } doReturn
                listOf(testAppInfo)
        }
        screen = AdvancedPowerUsageDetailScreen()
        tester = ApiTester(screen, context)
    }

    fun createBatteryDiffData(
        packageName: String = "com.abc",
        foregroundServiceUsageTimeInMs: Long = 86,
        backgroundUsageTimeInMs: Long = 456,
        screenOnTimeInMs: Long = 2000,
        consumePower: Double = 83.0,
        otherConsumePower: Double = 17.0,
    ): BatteryDiffData? {
        val batteryDiffEntry = BatteryDiffEntry(
            context,
            /* uid= */ 0,
            /* userId= */ 0,
            "key",
            /* isHidden= */ false,
            /* componentId= */ -1,
            /* legacyPackageName= */packageName,
            "legacyLabel",
            0,
            /* foregroundUsageTimeInMs= */ 123,
            foregroundServiceUsageTimeInMs,
            backgroundUsageTimeInMs,
            screenOnTimeInMs,
            consumePower,
            /* foregroundUsageConsumePower= */ 0.0,
            /* foregroundServiceUsageConsumePower= */ 0.0,
            /* backgroundUsageConsumePower= */ 0.0,
            /* cachedUsageConsumePower= */ 0.0
        )
        val otherDiffEntry = BatteryDiffEntry(
            context,
            /* uid= */ 0,
            /* userId= */ 0,
            "legacyKey",
            /* isHidden= */ false,
            /* componentId= */ -1,
            /* legacyPackageName= */ "com.legacy.packageName",
            "legacyLabel",
            0,
            /* foregroundUsageTimeInMs= */ 123,
            /* foregroundServiceUsageTimeInMs= */ 12,
            /* backgroundUsageTimeInMs= */ 13,
            /* screenOnTimeInMs= */1200,
            /* otherConsumePower= */ otherConsumePower,
            /* foregroundUsageConsumePower= */ 0.0,
            /* foregroundServiceUsageConsumePower= */ 0.0,
            /* backgroundUsageConsumePower= */ 0.0,
            /* cachedUsageConsumePower= */ 0.0
        )

        return BatteryDiffData(
            context,
            /* startTimestamp= */ 100L,
            /* endTimestamp= */ 200L,
            /* startBatteryLevel= */ 10,
            /* endBatteryLevel= */ 5,
            /* screenOnTime= */ 342,
            /* appDiffEntries= */ mutableListOf(
                batteryDiffEntry,
                otherDiffEntry
            ),
            /* systemDiffEntries= */ mutableListOf(),
            /* systemAppsPackageNames= */ emptySet(),
            /* systemAppsUids= */ emptySet(),
            /* isAccumulated= */ true,
        )
    }

    @After
    fun cleanUp() {
        ShadowPackageManager.reset()
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q3)
    fun getScreen_flagEnabled_isNotNull() {
        assertThat(tester.getScreen()).isNotNull()
    }

    @Test
    @DisableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q3)
    fun getScreen_flagDisabled_isNull() {
        assertThat(tester.getScreen()).isNull()
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q3)
    @Config(shadows = [ShadowBatteryOptimizeUtils::class])
    fun getLaunchIntent_mutableMode_hasIntent() {
        ShadowBatteryOptimizeUtils.setDisableForOptimizeModeOnly(false)
        ShadowBatteryOptimizeUtils.setSystemOrDefaultApp(false)
        tester.initializeScreenParameters(Parameters(EXTRA_PACKAGE_NAME to PACKAGE_NAME))

        val extras = tester.getLaunchScreenExtras()
        assertThat(extras.keySet()).hasSize(2)
        assertThat(extras.getString(EXTRA_PACKAGE_NAME)).isEqualTo(PACKAGE_NAME)
        assertThat(extras.getInt(EXTRA_UID)).isEqualTo(UID)
        assertThat(tester.getLaunchIntent()).isNotNull()
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q3)
    @Config(shadows = [ShadowBatteryOptimizeUtils::class])
    fun getLaunchIntent_immutableMode_hasIntent() {
        ShadowBatteryOptimizeUtils.setDisableForOptimizeModeOnly(true)
        ShadowBatteryOptimizeUtils.setSystemOrDefaultApp(false)
        tester.initializeScreenParameters(Parameters(EXTRA_PACKAGE_NAME to PACKAGE_NAME))

        val extras = tester.getLaunchScreenExtras()
        assertThat(extras.keySet()).hasSize(2)
        assertThat(extras.getString(EXTRA_PACKAGE_NAME)).isEqualTo(PACKAGE_NAME)
        assertThat(extras.getInt(EXTRA_UID)).isEqualTo(UID)
        assertThat(tester.getLaunchIntent()).isNotNull()
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q3)
    @Config(shadows = [ShadowBatteryOptimizeUtils::class])
    fun getBackgroundUsageAllowabilitySwitch_returnExpectedResult() {
        ShadowBatteryOptimizeUtils.setDisableForOptimizeModeOnly(false)
        ShadowBatteryOptimizeUtils.setSystemOrDefaultApp(false)
        tester.initializeScreenParameters(Parameters(EXTRA_PACKAGE_NAME to PACKAGE_NAME))
        tester.getLaunchIntent()

        ShadowBatteryOptimizeUtils.setMode(BatteryOptimizeUtils.MODE_OPTIMIZED)
        assertThat(tester.get<Boolean>(SWITCH_KEY)).isTrue()

        ShadowBatteryOptimizeUtils.setMode(BatteryOptimizeUtils.MODE_UNRESTRICTED)
        assertThat(tester.get<Boolean>(SWITCH_KEY)).isTrue()

        ShadowBatteryOptimizeUtils.setMode(BatteryOptimizeUtils.MODE_RESTRICTED)
        assertThat(tester.get<Boolean>(SWITCH_KEY)).isFalse()
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q3)
    @Config(shadows = [ShadowBatteryOptimizeUtils::class])
    fun setBackgroundUsageAllowabilitySwitch_disableForOptimizeModeOnly_throwFailedPreconditionException() {
        setupTesterAndShadows(disableForOptimizeModeOnly = true, isSystemOrDefaultApp = false)

        assertThrows(FailedPreconditionException::class.java) { tester.set(SWITCH_KEY, true) }
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q3)
    @Config(shadows = [ShadowBatteryOptimizeUtils::class])
    fun setBackgroundUsageAllowabilitySwitch_systemApp_throwFailedPreconditionException() {
        setupTesterAndShadows(disableForOptimizeModeOnly = false, isSystemOrDefaultApp = true)

        assertThrows(FailedPreconditionException::class.java) { tester.set(SWITCH_KEY, true) }
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q3)
    @Config(shadows = [ShadowBatteryOptimizeUtils::class])
    fun setBackgroundUsageAllowabilitySwitch_normalApp_returnExpectedResult() {
        setupTesterAndShadows(disableForOptimizeModeOnly = false, isSystemOrDefaultApp = false)

        // Original mode: Restricted + Toggle on
        ShadowBatteryOptimizeUtils.setMode(BatteryOptimizeUtils.MODE_RESTRICTED)
        tester.set(SWITCH_KEY, true)
        ShadowBatteryOptimizeUtils.assertAppUsageState(
            BatteryOptimizeUtils.MODE_OPTIMIZED,
            Action.SETTINGS_API_APPLY,
        )

        // Original mode: Optimized + Toggle on
        ShadowBatteryOptimizeUtils.setMode(BatteryOptimizeUtils.MODE_OPTIMIZED)
        tester.set(SWITCH_KEY, true)
        ShadowBatteryOptimizeUtils.assertAppUsageState(
            BatteryOptimizeUtils.MODE_OPTIMIZED,
            Action.UNKNOWN,
        ) // skip for the same mode

        // Original mode: Unrestricted + Toggle on
        ShadowBatteryOptimizeUtils.setMode(BatteryOptimizeUtils.MODE_UNRESTRICTED)
        tester.set(SWITCH_KEY, true)
        ShadowBatteryOptimizeUtils.assertAppUsageState(
            BatteryOptimizeUtils.MODE_UNRESTRICTED,
            Action.UNKNOWN,
        ) // skip for the same mode

        // Original mode: Restricted + Toggle off
        ShadowBatteryOptimizeUtils.setMode(BatteryOptimizeUtils.MODE_RESTRICTED)
        tester.set(SWITCH_KEY, false)
        ShadowBatteryOptimizeUtils.assertAppUsageState(
            BatteryOptimizeUtils.MODE_RESTRICTED,
            Action.UNKNOWN,
        ) // skip for the same mode

        // Original mode: Optimized + Toggle off
        ShadowBatteryOptimizeUtils.setMode(BatteryOptimizeUtils.MODE_OPTIMIZED)
        tester.set(SWITCH_KEY, false)
        ShadowBatteryOptimizeUtils.assertAppUsageState(
            BatteryOptimizeUtils.MODE_RESTRICTED,
            Action.SETTINGS_API_APPLY,
        )

        // Original mode: Unrestricted + Toggle off
        ShadowBatteryOptimizeUtils.setMode(BatteryOptimizeUtils.MODE_UNRESTRICTED)
        tester.set(SWITCH_KEY, false)
        ShadowBatteryOptimizeUtils.assertAppUsageState(
            BatteryOptimizeUtils.MODE_RESTRICTED,
            Action.SETTINGS_API_APPLY,
        )
    }

    /**
     * battery_usage_screen_time
     */


    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q3)
    @Config(shadows = [ShadowBatteryOptimizeUtils::class])
    fun getBatteryUsageScreenTime_appInDiff_useCaching_noPreviousElement_isCorrect() {

        setupTesterAndShadows(batteryUsageDataFetcher = { _ ->
            createBatteryDiffData(
                packageName = "com.abc",
                screenOnTimeInMs = 2000,
            )
        })
        AdvancedPowerUsageDetailScreen.useCaching = true
        AdvancedPowerUsageDetailScreen.cachedBatteryDiffData = AdvancedPowerUsageDetailScreen.BatteryDiffDataState.Unretrieved

        assertThat(tester.get<TimeDuration>("battery_usage_screen_time")).isEqualTo(2)
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q3)
    @Config(shadows = [ShadowBatteryOptimizeUtils::class])
    fun getBatteryUsageScreenTime_appInDiff_useCaching_noPreviousElement_putsElementInCache() {
        setupTesterAndShadows()
        AdvancedPowerUsageDetailScreen.useCaching = true
        AdvancedPowerUsageDetailScreen.cachedBatteryDiffData = AdvancedPowerUsageDetailScreen.BatteryDiffDataState.Unretrieved

        tester.get<TimeDuration>("battery_usage_screen_time")

        assertThat(AdvancedPowerUsageDetailScreen.cachedBatteryDiffData is AdvancedPowerUsageDetailScreen.BatteryDiffDataState.Retrieved).isTrue()
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q3)
    @Config(shadows = [ShadowBatteryOptimizeUtils::class])
    fun getBatteryUsageScreenTime_noAppInDiff_is0() {
        setupTesterAndShadows(batteryUsageDataFetcher = { _ ->
            createBatteryDiffData(
                packageName = "com.abc2",
                screenOnTimeInMs = 2000,
            )
        })
        AdvancedPowerUsageDetailScreen.useCaching = true
        AdvancedPowerUsageDetailScreen.cachedBatteryDiffData = AdvancedPowerUsageDetailScreen.BatteryDiffDataState.Unretrieved

        assertThat(tester.get<TimeDuration>("battery_usage_screen_time")).isEqualTo(0)
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q3)
    @Config(shadows = [ShadowBatteryOptimizeUtils::class])
    fun getBatteryUsageScreenTime_appInDiff_useCaching_previousElement_isCorrectFromCache() {
        setupTesterAndShadows(batteryUsageDataFetcher = { _ ->
            createBatteryDiffData(
                packageName = "com.abc",
                screenOnTimeInMs = 3000,
            )
        })
        AdvancedPowerUsageDetailScreen.useCaching = true
        AdvancedPowerUsageDetailScreen.cachedBatteryDiffData = AdvancedPowerUsageDetailScreen.BatteryDiffDataState.Retrieved(
            createBatteryDiffData(
                packageName = "com.abc",
                screenOnTimeInMs = 2000,
            )
        )
        assertThat(tester.get<TimeDuration>("battery_usage_screen_time")).isEqualTo(2)
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q3)
    @Config(shadows = [ShadowBatteryOptimizeUtils::class])
    fun getBatteryUsageScreenTime_appInDiff_noCaching_isCorrect() {
        setupTesterAndShadows(batteryUsageDataFetcher = { _ ->
            createBatteryDiffData(
                packageName = "com.abc",
                screenOnTimeInMs = 2000,
            )
        })
        assertThat(tester.get<TimeDuration>("battery_usage_screen_time")).isEqualTo(2)
    }

    /**
     * battery_usage_background_time
     */

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q3)
    @Config(shadows = [ShadowBatteryOptimizeUtils::class])
    fun getBatteryUsageBackgroundTime_appInDiff_useCaching_noPreviousElement_isCorrect() {
        setupTesterAndShadows(batteryUsageDataFetcher = { _ ->
            createBatteryDiffData(
                packageName = "com.abc",
                backgroundUsageTimeInMs = 3000,
                foregroundServiceUsageTimeInMs = 6000
            )
        })
        AdvancedPowerUsageDetailScreen.useCaching = true
        AdvancedPowerUsageDetailScreen.cachedBatteryDiffData = AdvancedPowerUsageDetailScreen.BatteryDiffDataState.Unretrieved

        assertThat(tester.get<TimeDuration>("battery_usage_background_time")).isEqualTo(9)
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q3)
    @Config(shadows = [ShadowBatteryOptimizeUtils::class])
    fun getBatteryUsageBackgroundTime_appInDiff_useCaching_noPreviousElement_putsElementInCache() {
        setupTesterAndShadows()
        AdvancedPowerUsageDetailScreen.useCaching = true
        AdvancedPowerUsageDetailScreen.cachedBatteryDiffData = AdvancedPowerUsageDetailScreen.BatteryDiffDataState.Unretrieved

        tester.get<TimeDuration>("battery_usage_background_time")

        assertThat(AdvancedPowerUsageDetailScreen.cachedBatteryDiffData is AdvancedPowerUsageDetailScreen.BatteryDiffDataState.Retrieved).isTrue()
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q3)
    @Config(shadows = [ShadowBatteryOptimizeUtils::class])
    fun getBatteryUsageBackgroundTime_noAppInDiff_is0() {
        setupTesterAndShadows(batteryUsageDataFetcher = { _ ->
            createBatteryDiffData(
                packageName = "com.abc2",
                backgroundUsageTimeInMs = 3000,
                foregroundServiceUsageTimeInMs = 6000
            )
        })
        AdvancedPowerUsageDetailScreen.useCaching = true
        AdvancedPowerUsageDetailScreen.cachedBatteryDiffData = AdvancedPowerUsageDetailScreen.BatteryDiffDataState.Unretrieved
        assertThat(tester.get<TimeDuration>("battery_usage_background_time")).isEqualTo(0)
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q3)
    @Config(shadows = [ShadowBatteryOptimizeUtils::class])
    fun getBatteryUsageBackgroundTime_appInDiff_useCaching_previousElement_isCorrectFromCache() {
        setupTesterAndShadows(batteryUsageDataFetcher = { _ ->
            createBatteryDiffData(
                packageName = "com.abc",
                backgroundUsageTimeInMs = 10000,
                foregroundServiceUsageTimeInMs = 2000
            )
        })
        AdvancedPowerUsageDetailScreen.useCaching = true
        AdvancedPowerUsageDetailScreen.cachedBatteryDiffData = AdvancedPowerUsageDetailScreen.BatteryDiffDataState.Retrieved(
            createBatteryDiffData(
                packageName = "com.abc",
                backgroundUsageTimeInMs = 3000,
                foregroundServiceUsageTimeInMs = 6000
            )
        )
        assertThat(tester.get<TimeDuration>("battery_usage_background_time")).isEqualTo(9)
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q3)
    @Config(shadows = [ShadowBatteryOptimizeUtils::class])
    fun getBatteryUsageBackgroundTime_appInDiff_noCaching_isCorrect() {
        setupTesterAndShadows(batteryUsageDataFetcher = { _ ->
            createBatteryDiffData(
                packageName = "com.abc",
                backgroundUsageTimeInMs = 3000,
                foregroundServiceUsageTimeInMs = 6000
            )
        })
        assertThat(tester.get<TimeDuration>("battery_usage_background_time")).isEqualTo(9)
    }

    /**
     * battery_usage_percentage
     */

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q3)
    @Config(shadows = [ShadowBatteryOptimizeUtils::class])
    fun getBatteryUsagePercentage_appInDiff_useCaching_noPreviousElement_isCorrect() {
        setupTesterAndShadows(batteryUsageDataFetcher = {
            createBatteryDiffData(
                packageName = "com.abc",
                consumePower = 73.0,
                otherConsumePower = 27.0
            )
        })
        AdvancedPowerUsageDetailScreen.useCaching = true
        AdvancedPowerUsageDetailScreen.cachedBatteryDiffData = AdvancedPowerUsageDetailScreen.BatteryDiffDataState.Unretrieved
        assertThat(tester.get<Int>("battery_usage_percentage")).isEqualTo(73)
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q3)
    @Config(shadows = [ShadowBatteryOptimizeUtils::class])
    fun getBatteryUsagePercentage_appInDiff_useCaching_noPreviousElement_putsElementInCache() {
        setupTesterAndShadows()
        AdvancedPowerUsageDetailScreen.useCaching = true
        AdvancedPowerUsageDetailScreen.cachedBatteryDiffData = AdvancedPowerUsageDetailScreen.BatteryDiffDataState.Unretrieved

        tester.get<Int>("battery_usage_percentage")

        assertThat(AdvancedPowerUsageDetailScreen.cachedBatteryDiffData is AdvancedPowerUsageDetailScreen.BatteryDiffDataState.Retrieved).isTrue()
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q3)
    @Config(shadows = [ShadowBatteryOptimizeUtils::class])
    fun getBatteryUsagePercentage_noAppInDiff_is0() {
        setupTesterAndShadows(batteryUsageDataFetcher = {
            createBatteryDiffData(
                packageName = "com.abc2",
                consumePower = 73.0,
                otherConsumePower = 27.0
            )
        })
        AdvancedPowerUsageDetailScreen.useCaching = true
        AdvancedPowerUsageDetailScreen.cachedBatteryDiffData = AdvancedPowerUsageDetailScreen.BatteryDiffDataState.Unretrieved
        assertThat(tester.get<Int>("battery_usage_percentage")).isEqualTo(0)
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q3)
    @Config(shadows = [ShadowBatteryOptimizeUtils::class])
    fun getBatteryUsagePercentage_appInDiff_useCaching_previousElement_isCorrectFromCache() {
        setupTesterAndShadows(batteryUsageDataFetcher = { _ ->
            createBatteryDiffData(
                packageName = "com.abc",
                consumePower = 73.0,
                otherConsumePower = 27.0
            )
        })
        AdvancedPowerUsageDetailScreen.useCaching = true
        AdvancedPowerUsageDetailScreen.cachedBatteryDiffData = AdvancedPowerUsageDetailScreen.BatteryDiffDataState.Retrieved(
            createBatteryDiffData(
                packageName = "com.abc",
                consumePower = 32.0,
                otherConsumePower = 68.0
            )
        )

        assertThat(tester.get<Int>("battery_usage_percentage")).isEqualTo(32)
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q3)
    @Config(shadows = [ShadowBatteryOptimizeUtils::class])
    fun getBatteryUsagePercentage_appInDiff_noCaching_isCorrect() {
        setupTesterAndShadows(batteryUsageDataFetcher = {
            createBatteryDiffData(
                packageName = "com.abc",
                consumePower = 73.0,
                otherConsumePower = 27.0
            )
        })

        assertThat(tester.get<Int>("battery_usage_percentage")).isEqualTo(73)
    }


    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q3)
    @Config(shadows = [ShadowBatteryOptimizeUtils::class])
    fun onUseCacheChanged_toTrue_cacheIsInvalidated() {
        setupTesterAndShadows()
        AdvancedPowerUsageDetailScreen.useCaching = false
        AdvancedPowerUsageDetailScreen.cachedBatteryDiffData = AdvancedPowerUsageDetailScreen.BatteryDiffDataState.Retrieved(
            createBatteryDiffData()
        )

        AdvancedPowerUsageDetailScreen.useCaching = true

        assertThat(
            AdvancedPowerUsageDetailScreen.cachedBatteryDiffData
        ).isEqualTo(AdvancedPowerUsageDetailScreen.BatteryDiffDataState.Unretrieved)
    }

    @Test
    @EnableFlags(Flags.FLAG_CATALYST_MIGRATION_26Q3)
    @Config(shadows = [ShadowBatteryOptimizeUtils::class])
    fun onUseCacheChanged_toFalse_cacheIsInvalidated() {
        setupTesterAndShadows()
        AdvancedPowerUsageDetailScreen.useCaching = true
        AdvancedPowerUsageDetailScreen.cachedBatteryDiffData = AdvancedPowerUsageDetailScreen.BatteryDiffDataState.Retrieved(
            createBatteryDiffData()
        )

        AdvancedPowerUsageDetailScreen.useCaching = false

        assertThat(
            AdvancedPowerUsageDetailScreen.cachedBatteryDiffData
        ).isEqualTo(AdvancedPowerUsageDetailScreen.BatteryDiffDataState.Unretrieved)
    }

    private fun setupTesterAndShadows(
        disableForOptimizeModeOnly: Boolean = false,
        isSystemOrDefaultApp: Boolean = false,
        batteryUsageDataFetcher: suspend (Context) -> BatteryDiffData? = {
            createBatteryDiffData()
        }
    ) {
        ShadowBatteryOptimizeUtils.setDisableForOptimizeModeOnly(disableForOptimizeModeOnly)
        ShadowBatteryOptimizeUtils.setSystemOrDefaultApp(isSystemOrDefaultApp)
        screen.batteryUsageDataFetcher = batteryUsageDataFetcher
        tester.initializeScreenParameters(Parameters(EXTRA_PACKAGE_NAME to PACKAGE_NAME))
        AdvancedPowerUsageDetailScreen.useCaching = false
        AdvancedPowerUsageDetailScreen.cachedBatteryDiffData = AdvancedPowerUsageDetailScreen.BatteryDiffDataState.Unretrieved
        tester.getLaunchIntent()
    }

    companion object {
        private const val PACKAGE_NAME = "com.abc"
        private const val UID = 10123
    }
}
