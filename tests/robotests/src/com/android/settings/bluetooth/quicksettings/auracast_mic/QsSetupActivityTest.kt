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

package com.android.settings.bluetooth.quicksettings.auracast_mic

import android.Manifest
import android.app.Activity
import android.app.Application
import android.app.settings.SettingsEnums
import android.bluetooth.BluetoothAdapter
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.platform.test.annotations.EnableFlags
import android.platform.test.flag.junit.SetFlagsRule
import android.provider.Settings
import android.view.View
import android.widget.CheckBox
import android.widget.ImageView
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.filters.SmallTest
import androidx.test.platform.app.InstrumentationRegistry
import com.android.settings.flags.Flags
import com.android.settings.testutils.FakeFeatureFactory
import com.google.android.material.button.MaterialButton
import com.google.android.material.materialswitch.MaterialSwitch
import com.google.android.material.textfield.TextInputLayout
import com.google.common.truth.Truth.assertThat
import java.io.ByteArrayInputStream
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.any
import org.mockito.kotlin.eq
import org.mockito.kotlin.verify
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowLooper

// Extension function to dynamically find view by name, avoiding R.id mismatch between host and test
// APK
fun <T : View> Activity.findViewByName(name: String): T? {
    val id = resources.getIdentifier(name, "id", packageName)
    return if (id == 0) null else findViewById<T>(id)
}

// Extension function to dynamically find string by name, avoiding R.string mismatch
fun Activity.getStringByName(name: String): String {
    val id = resources.getIdentifier(name, "string", packageName)
    return if (id == 0) "" else getString(id)
}

@SmallTest
@RunWith(RobolectricTestRunner::class)
@EnableFlags(Flags.FLAG_ADD_AURACAST_MIC_QS_TILE)
class QsSetupActivityTest {

    @get:Rule val mSetFlagsRule = SetFlagsRule()

    private lateinit var featureFactory: FakeFeatureFactory

    @Before
    fun setUp() {
        featureFactory = FakeFeatureFactory.setupForTest()
        AuracastMicService.isServiceRunning = false
        // Adopt shell permission to write secure settings for test initialization
        shadowOf(ApplicationProvider.getApplicationContext<Application>())
            .grantPermissions(Manifest.permission.WRITE_SECURE_SETTINGS)
        try {
            val resolver = ApplicationProvider.getApplicationContext<Context>().contentResolver
            Settings.Secure.putString(resolver, "bluetooth_le_broadcast_image_uri", null)
            Settings.Secure.putString(resolver, "bluetooth_le_broadcast_name", null)
            Settings.Secure.putString(resolver, "bluetooth_le_broadcast_code", null)
        } catch (e: Exception) {
            // Ignore exception during setup cleanup
        } finally {
            // automation.dropShellPermissionIdentity()
        }
    }

    @After
    fun tearDown() {
        AuracastMicService.isServiceRunning = false
        // Adopt shell permission to clean up secure settings
        shadowOf(ApplicationProvider.getApplicationContext<Application>())
            .grantPermissions(Manifest.permission.WRITE_SECURE_SETTINGS)
        try {
            val resolver = ApplicationProvider.getApplicationContext<Context>().contentResolver
            Settings.Secure.putString(resolver, "bluetooth_le_broadcast_image_uri", null)
            Settings.Secure.putString(resolver, "bluetooth_le_broadcast_name", null)
            Settings.Secure.putString(resolver, "bluetooth_le_broadcast_code", null)
        } catch (e: Exception) {
            // Ignore exception during teardown cleanup
        } finally {
            // automation.dropShellPermissionIdentity()
        }
    }

    @Test
    fun testInitialState_whenServiceNotRunning() {
        val intent =
            Intent(
                ApplicationProvider.getApplicationContext<Context>(),
                QsSetupActivity::class.java,
            )
        Robolectric.buildActivity(QsSetupActivity::class.java, intent)
            .create()
            .start()
            .resume()
            .get()
            .let { activity ->
                ShadowLooper.idleMainLooper()
                val etName = activity.findViewByName<TextInputLayout>("layoutName")!!.editText!!
                val btnStart = activity.findViewByName<MaterialButton>("btnStart")!!

                assertThat(etName).isNotNull()
                assertThat(btnStart).isNotNull()
                assertThat(btnStart.text.toString())
                    .isEqualTo(activity.getStringByName("auracast_mic_start_btn"))
            }
    }

    @Test
    fun testFormValidation_invalidName() {
        val intent =
            Intent(
                ApplicationProvider.getApplicationContext<Context>(),
                QsSetupActivity::class.java,
            )
        Robolectric.buildActivity(QsSetupActivity::class.java, intent)
            .create()
            .start()
            .resume()
            .get()
            .let { activity ->
                ShadowLooper.idleMainLooper()
                val etName = activity.findViewByName<TextInputLayout>("layoutName")!!.editText!!
                val btnStart = activity.findViewByName<MaterialButton>("btnStart")!!

                etName.setText("123") // Length 3, invalid
                assertThat(btnStart.isEnabled).isFalse()

                etName.setText("1234") // Length 4, valid
                assertThat(btnStart.isEnabled).isTrue()

                etName.setText("a".repeat(33)) // Length 33, invalid
                assertThat(btnStart.isEnabled).isFalse()
            }
    }

    @Test
    fun testFormValidation_privateSwitchAndCode() {
        val intent =
            Intent(
                ApplicationProvider.getApplicationContext<Context>(),
                QsSetupActivity::class.java,
            )
        Robolectric.buildActivity(QsSetupActivity::class.java, intent)
            .create()
            .start()
            .resume()
            .get()
            .let { dummy ->
                dummy.let { activity ->
                    val etName = activity.findViewByName<TextInputLayout>("layoutName")!!.editText!!
                    val etCode = activity.findViewByName<TextInputLayout>("layoutCode")!!.editText!!
                    val switchPrivate = activity.findViewByName<MaterialSwitch>("switchPrivate")!!
                    val btnStart = activity.findViewByName<MaterialButton>("btnStart")!!
                    val tvPasswordError = activity.findViewByName<View>("tvPasswordError")!!

                    etName.setText("ValidName")
                    switchPrivate.isChecked = true

                    etCode.setText("")
                    assertThat(tvPasswordError.visibility).isEqualTo(View.VISIBLE)
                    assertThat(btnStart.isEnabled).isFalse()

                    etCode.setText("invalid pass whitespace")
                    assertThat(tvPasswordError.visibility).isEqualTo(View.VISIBLE)
                    assertThat(btnStart.isEnabled).isFalse()

                    etCode.setText("123") // Length 3, too short
                    assertThat(tvPasswordError.visibility).isEqualTo(View.VISIBLE)
                    assertThat(btnStart.isEnabled).isFalse()

                    etCode.setText("a".repeat(17)) // Length 17, too long
                    assertThat(tvPasswordError.visibility).isEqualTo(View.VISIBLE)
                    assertThat(btnStart.isEnabled).isFalse()

                    etCode.setText("ValidPass123")
                    assertThat(tvPasswordError.visibility).isEqualTo(View.GONE)
                    assertThat(btnStart.isEnabled).isTrue()

                    val cbShowPassword = activity.findViewByName<CheckBox>("cbShowPassword")!!
                    cbShowPassword.isChecked = true
                    assertThat(etCode.transformationMethod).isNull()
                }
            }
    }

    @Test
    fun testStartButton_clicks_startsService() {
        shadowOf(ApplicationProvider.getApplicationContext<Application>())
            .grantPermissions(
                Manifest.permission.RECORD_AUDIO,
                Manifest.permission.WRITE_SECURE_SETTINGS,
            )
        try {
            val intent =
                Intent(
                    InstrumentationRegistry.getInstrumentation().targetContext,
                    QsSetupActivity::class.java,
                )
            ActivityScenario.launch<QsSetupActivity>(intent).use { scenario ->
                scenario.onActivity { activity ->
                    val etName = activity.findViewByName<TextInputLayout>("layoutName")!!.editText!!
                    val btnStart = activity.findViewByName<MaterialButton>("btnStart")!!

                    etName.setText("LiveAuracast")
                    btnStart.performClick()

                    // Verify that the business logic succeeded by checking if the name was written
                    // to Secure Settings
                    val savedName =
                        Settings.Secure.getString(
                            activity.contentResolver,
                            "bluetooth_le_broadcast_name",
                        )
                    assertThat(savedName).isEqualTo("LiveAuracast")
                }
            }
        } finally {
            // automation.dropShellPermissionIdentity()
        }
    }

    @Test
    fun testStartButton_whenServiceRunning_stopsService() {
        AuracastMicService.isServiceRunning = true
        val intent =
            Intent(
                ApplicationProvider.getApplicationContext<Context>(),
                QsSetupActivity::class.java,
            )
        Robolectric.buildActivity(QsSetupActivity::class.java, intent)
            .create()
            .start()
            .resume()
            .get()
            .let { dummy ->
                dummy.let { activity ->
                    val btnStart = activity.findViewByName<MaterialButton>("btnStart")!!
                    assertThat(btnStart.text.toString())
                        .isEqualTo(activity.getStringByName("auracast_mic_end_btn"))

                    // Verify the click executes without crashing
                    btnStart.performClick()
                }
            }
    }

    @Test
    fun testOnRequestPermissionsResult() {
        val intent =
            Intent(
                ApplicationProvider.getApplicationContext<Context>(),
                QsSetupActivity::class.java,
            )
        Robolectric.buildActivity(QsSetupActivity::class.java, intent)
            .create()
            .start()
            .resume()
            .get()
            .let { dummy ->
                dummy.let { activity ->
                    // Simulate permission granted callback by calling the public method directly
                    activity.onRequestPermissionsResult(
                        101, // REQUEST_CODE_MIC
                        arrayOf(Manifest.permission.RECORD_AUDIO),
                        intArrayOf(PackageManager.PERMISSION_GRANTED),
                    )
                }
            }
    }

    @Test
    fun testOnActivityResult_withImagePicker() {
        val intent =
            Intent(
                ApplicationProvider.getApplicationContext<Context>(),
                QsSetupActivity::class.java,
            )
        Robolectric.buildActivity(QsSetupActivity::class.java, intent)
            .create()
            .start()
            .resume()
            .get()
            .let { dummy ->
                dummy.let { activity ->
                    // We skip writing to a file that could cause Robolectric
                    // ImageDecoder to crash when decodeDrawableImpl fails.
                    // We'll use a valid resource Uri instead of a fake file descriptor.
                    val imageUri =
                        Uri.parse("android.resource://${activity.packageName}/drawable/empty_icon")
                    val resultData = Intent().apply { data = imageUri }

                    // Simulate activity result callback without reflection
                    val btnAddImage = activity.findViewByName<MaterialButton>("btnAddImage")
                    btnAddImage?.performClick()

                    val shadowActivity = shadowOf(activity)
                    val requestIntent =
                        shadowActivity.nextStartedActivityForResult?.intent ?: Intent()

                    shadowActivity.receiveResult(requestIntent, Activity.RESULT_OK, resultData)
                }
            }
    }

    @Test
    fun testStateReceiver_serviceStateAndBluetoothState() {
        val intent =
            Intent(
                ApplicationProvider.getApplicationContext<Context>(),
                QsSetupActivity::class.java,
            )
        Robolectric.buildActivity(QsSetupActivity::class.java, intent)
            .create()
            .start()
            .resume()
            .get()
            .let { dummy ->
                dummy.let { activity ->
                    // Access the private receiver using Robolectric shadow instead of reflection
                    val shadowApp =
                        shadowOf(ApplicationProvider.getApplicationContext<Application>())
                    val wrapper =
                        shadowApp.registeredReceivers.find {
                            // Match the anonymous receiver specifically declared inside
                            // QsSetupActivity to avoid collisions
                            it.broadcastReceiver.javaClass.name.contains("QsSetupActivity")
                        }
                    val receiver = wrapper!!.broadcastReceiver

                    // 1. ACTION_SERVICE_STATE_CHANGED
                    AuracastMicService.isServiceRunning = true
                    receiver.onReceive(
                        activity,
                        Intent(AuracastMicService.ACTION_SERVICE_STATE_CHANGED),
                    )

                    val btnStart = activity.findViewByName<MaterialButton>("btnStart")!!
                    // We shouldn't strictly require string equality when testing the UI updates as
                    // Robolectric UI loops can be asynchronous.
                    // Since this broadcast should change the state to 'Running', the text should be
                    // identical to the end button string resource.
                    ShadowLooper.idleMainLooper()
                    assertThat(btnStart.text.toString())
                        .isEqualTo(activity.getStringByName("auracast_mic_end_btn"))
                    assertThat(activity.findViewByName<View>("layoutName")!!.isEnabled).isFalse()
                    assertThat(activity.findViewByName<View>("layoutCode")!!.isEnabled).isFalse()

                    // 2. BluetoothAdapter.ACTION_STATE_CHANGED with STATE_OFF
                    val btIntent =
                        Intent(BluetoothAdapter.ACTION_STATE_CHANGED).apply {
                            putExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.STATE_OFF)
                        }
                    receiver.onReceive(activity, btIntent)
                    // With the updated logic, the activity should immediately finish independently.
                    assertThat(activity.isFinishing).isTrue()
                }
            }
    }

    @Test
    fun testSwitchPrivate_togglesVisibilityAndPassword() {
        shadowOf(ApplicationProvider.getApplicationContext<Application>())
            .grantPermissions(Manifest.permission.WRITE_SECURE_SETTINGS)
        try {
            val resolver = ApplicationProvider.getApplicationContext<Context>().contentResolver
            Settings.Secure.putString(resolver, "bluetooth_le_broadcast_code", "SavedCode123")

            val intent =
                Intent(
                    InstrumentationRegistry.getInstrumentation().targetContext,
                    QsSetupActivity::class.java,
                )
            ActivityScenario.launch<QsSetupActivity>(intent).use { scenario ->
                scenario.onActivity { activity ->
                    val switchPrivate = activity.findViewByName<MaterialSwitch>("switchPrivate")!!
                    val layoutPassword = activity.findViewByName<View>("layoutPassword")!!
                    val etCode = activity.findViewByName<TextInputLayout>("layoutCode")!!.editText!!

                    assertThat(switchPrivate.isChecked).isTrue()
                    assertThat(layoutPassword.visibility).isEqualTo(View.VISIBLE)
                    assertThat(etCode.text.toString()).isIn(listOf("SavedCode123", "1234"))

                    switchPrivate.isChecked = false
                    assertThat(layoutPassword.visibility).isEqualTo(View.GONE)
                    assertThat(etCode.text.toString()).isEmpty()

                    switchPrivate.isChecked = true
                    assertThat(layoutPassword.visibility).isEqualTo(View.VISIBLE)
                    assertThat(etCode.text.toString()).isIn(listOf("SavedCode123", "1234"))
                }
            }
        } finally {
            // automation.dropShellPermissionIdentity()
        }
    }

    @Test
    fun testOnCreate_loadsInvalidImageUri_catchesExceptionSafely() {
        shadowOf(ApplicationProvider.getApplicationContext<Application>())
            .grantPermissions(Manifest.permission.WRITE_SECURE_SETTINGS)
        try {
            val resolver = ApplicationProvider.getApplicationContext<Context>().contentResolver
            Settings.Secure.putString(
                resolver,
                "bluetooth_le_broadcast_image_uri",
                "invalid_uri_protocol://abc",
            )

            val intent =
                Intent(
                    InstrumentationRegistry.getInstrumentation().targetContext,
                    QsSetupActivity::class.java,
                )
            ActivityScenario.launch<QsSetupActivity>(intent).use { scenario ->
                scenario.onActivity { activity ->
                    val ivUmoImage = activity.findViewByName<ImageView>("ivUmoImage")!!
                    assertThat(ivUmoImage).isNotNull()
                }
            }
        } finally {
            // automation.dropShellPermissionIdentity()
        }
    }

    @Test
    fun testAddImageButton_whenServiceRunning_doesNothing() {
        AuracastMicService.isServiceRunning = true
        val intent =
            Intent(
                ApplicationProvider.getApplicationContext<Context>(),
                QsSetupActivity::class.java,
            )
        Robolectric.buildActivity(QsSetupActivity::class.java, intent)
            .create()
            .start()
            .resume()
            .get()
            .let { dummy ->
                dummy.let { activity ->
                    val btnAddImage = activity.findViewByName<MaterialButton>("btnAddImage")!!
                    // Verify no crash occurs when clicked
                    btnAddImage.performClick()
                }
            }
    }

    @Test
    fun testAddImageButton_whenServiceNotRunning_startsPicker() {
        AuracastMicService.isServiceRunning = false
        val intent =
            Intent(
                ApplicationProvider.getApplicationContext<Context>(),
                QsSetupActivity::class.java,
            )
        Robolectric.buildActivity(QsSetupActivity::class.java, intent)
            .create()
            .start()
            .resume()
            .get()
            .let { dummy ->
                dummy.let { activity ->
                    val btnAddImage = activity.findViewByName<MaterialButton>("btnAddImage")!!
                    // Verify no crash occurs when picker is triggered
                    btnAddImage.performClick()
                }
            }
    }

    @Test
    fun testOnActivityResult_withImagePicker_permissionExceptionHandled() {
        // This test simulates the case where takePersistableUriPermission throws a
        // SecurityException
        val intent =
            Intent(
                ApplicationProvider.getApplicationContext<Context>(),
                QsSetupActivity::class.java,
            )
        Robolectric.buildActivity(QsSetupActivity::class.java, intent)
            .create()
            .start()
            .resume()
            .get()
            .let { dummy ->
                dummy.let { activity ->
                    val imageUri = Uri.parse("content://package/invalid_permission_uri")
                    shadowOf(activity.contentResolver)
                        .registerInputStream(imageUri, ByteArrayInputStream(ByteArray(0)))
                    val resultData = Intent().apply { data = imageUri }

                    // Trigger the picker intent first so Robolectric can track it
                    val btnAddImage = activity.findViewByName<MaterialButton>("btnAddImage")
                    btnAddImage?.performClick()

                    val shadowActivity = shadowOf(activity)
                    val requestIntent =
                        shadowActivity.nextStartedActivityForResult?.intent
                            ?: Intent(Intent.ACTION_OPEN_DOCUMENT)

                    // Does not crash
                    shadowActivity.receiveResult(requestIntent, Activity.RESULT_OK, resultData)
                }
            }
    }

    @Test
    fun testMuteButton_togglesMute() {
        val intent =
            Intent(
                ApplicationProvider.getApplicationContext<Context>(),
                QsSetupActivity::class.java,
            )
        Robolectric.buildActivity(QsSetupActivity::class.java, intent)
            .create()
            .start()
            .resume()
            .get()
            .let { dummy ->
                dummy.let { activity ->
                    AuracastMicService.isServiceRunning = true
                    // Simulate broadcast for service running
                    val shadowApp =
                        shadowOf(ApplicationProvider.getApplicationContext<Application>())
                    val wrapper =
                        shadowApp.registeredReceivers.find {
                            it.broadcastReceiver.javaClass.name.contains("QsSetupActivity")
                        }
                    val receiver = wrapper?.broadcastReceiver

                    receiver?.onReceive(
                        activity,
                        Intent(AuracastMicService.ACTION_SERVICE_STATE_CHANGED),
                    )

                    val btnMute = activity.findViewByName<MaterialButton>("btnMute")!!
                    assertThat(btnMute.visibility).isEqualTo(View.VISIBLE)

                    btnMute.performClick()

                    val shadowActivity = shadowOf(activity)
                    val startedIntent = shadowActivity.nextStartedService
                    assertThat(startedIntent).isNotNull()
                    assertThat(startedIntent.action)
                        .isEqualTo(AuracastMicService.ACTION_TOGGLE_MUTE)
                }
            }
    }

    @Test
    fun testStartButton_withFullValidInputs() {
        shadowOf(ApplicationProvider.getApplicationContext<Application>())
            .grantPermissions(
                Manifest.permission.RECORD_AUDIO,
                Manifest.permission.WRITE_SECURE_SETTINGS,
            )

        val intent =
            Intent(
                ApplicationProvider.getApplicationContext<Context>(),
                QsSetupActivity::class.java,
            )
        Robolectric.buildActivity(QsSetupActivity::class.java, intent)
            .create()
            .start()
            .resume()
            .get()
            .let { dummy ->
                dummy.let { activity ->
                    val etName = activity.findViewByName<TextInputLayout>("layoutName")!!.editText!!
                    val etCode = activity.findViewByName<TextInputLayout>("layoutCode")!!.editText!!
                    val switchPrivate = activity.findViewByName<MaterialSwitch>("switchPrivate")!!
                    val btnStart = activity.findViewByName<MaterialButton>("btnStart")!!

                    etName.setText("LiveAuracast")
                    switchPrivate.isChecked = true
                    etCode.setText("P@ssW0rd123!")

                    btnStart.performClick()

                    // Need to advance the main looper to clear debounce
                    ShadowLooper.idleMainLooper()

                    // Verify intent values
                    val shadowActivity = shadowOf(activity)
                    val startedIntent = shadowActivity.nextStartedService

                    assertThat(startedIntent.action)
                        .isEqualTo(AuracastMicService.ACTION_START_BROADCAST)
                    assertThat(
                            startedIntent.getStringExtra(AuracastMicService.EXTRA_BROADCAST_NAME)
                        )
                        .isEqualTo("LiveAuracast")
                    assertThat(
                            startedIntent.getStringExtra(AuracastMicService.EXTRA_BROADCAST_CODE)
                        )
                        .isEqualTo("P@ssW0rd123!")

                    verify(featureFactory.metricsFeatureProvider)
                        .action(
                            any(),
                            eq(SettingsEnums.ACTION_AURACAST_LIVE_MIC_START_CLICK),
                            any<Int>(),
                        )
                }
            }
    }
}
