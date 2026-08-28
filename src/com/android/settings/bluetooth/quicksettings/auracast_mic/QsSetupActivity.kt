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
import android.accessibilityservice.AccessibilityServiceInfo
import android.app.settings.SettingsEnums
import android.bluetooth.BluetoothAdapter
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Color
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Bundle
import android.provider.Settings
import android.util.Log
import android.view.ViewGroup
import android.view.Window
import android.view.accessibility.AccessibilityManager
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.annotation.VisibleForTesting
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.core.graphics.drawable.toDrawable
import androidx.lifecycle.lifecycleScope
import com.android.settings.R
import com.android.settings.overlay.FeatureFactory
import com.android.settingslib.accessibility.AccessibilityUtils
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

open class QsSetupActivity : ComponentActivity() {
    private val metricsFeatureProvider = FeatureFactory.featureFactory.metricsFeatureProvider

    private var stateReceiver: BroadcastReceiver? = null
    private var targetDevice: AudioDeviceInfo? = null

    private var pendingBroadcastName: String? = null
    private var pendingBroadcastCode: String? = null

    private var isServiceRunningState by mutableStateOf(AuracastMicService.isServiceRunning)
    private var isMutedState by mutableStateOf(AuracastMicService.isMuted)
    private var isProcessingState by mutableStateOf(false)

    private val recordAudioPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { isGranted ->
            if (isGranted) {
                val name = pendingBroadcastName
                val code = pendingBroadcastCode
                if (name != null && code != null) {
                    isProcessingState = true
                    val started = onStartButtonClicked(name, code)
                    if (!started) isProcessingState = false
                }
            }
            pendingBroadcastName = null
            pendingBroadcastCode = null
        }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        pendingBroadcastName?.let { outState.putString(KEY_PENDING_BROADCAST_NAME, it) }
        pendingBroadcastCode?.let { outState.putString(KEY_PENDING_BROADCAST_CODE, it) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState != null) {
            pendingBroadcastName = savedInstanceState.getString(KEY_PENDING_BROADCAST_NAME)
            pendingBroadcastCode = savedInstanceState.getString(KEY_PENDING_BROADCAST_CODE)
        }
        Log.i(TAG, "onCreate")

        requestWindowFeature(Window.FEATURE_NO_TITLE)
        setFinishOnTouchOutside(true)

        val initialName = getSecureName()
        val initialCode = getSecureCode()
        val composeView =
            ComposeView(this).apply {
                setContent {
                    val isDarkTheme = isSystemInDarkTheme()
                    val colorScheme =
                        if (isDarkTheme) dynamicDarkColorScheme(this@QsSetupActivity)
                        else dynamicLightColorScheme(this@QsSetupActivity)

                    MaterialTheme(colorScheme = colorScheme) {
                        // No padding here; the margins are applied on the outer ComposeView
                        // LayoutParams
                        // exactly as they were in the original MaterialCardView XML.
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape =
                                RoundedCornerShape(
                                    dimensionResource(
                                        id = R.dimen.auracast_mic_setup_card_corner_radius
                                    )
                                ),
                            color = MaterialTheme.colorScheme.surface,
                            tonalElevation =
                                dimensionResource(id = R.dimen.auracast_mic_setup_card_elevation),
                        ) {
                            QsSetupContent(
                                isServiceRunning = isServiceRunningState,
                                isMuted = isMutedState,
                                isProcessing = isProcessingState,
                                initialName = initialName,
                                initialCode = initialCode,
                                onProcessingChange = { isProcessingState = it },
                                onStartClicked = ::onStartButtonClicked,
                                onMuteClicked = {
                                    Log.d(TAG, "btnMute clicked")
                                    val toggleIntent =
                                        Intent(this@QsSetupActivity, AuracastMicService::class.java)
                                            .apply {
                                                action = AuracastMicService.ACTION_TOGGLE_MUTE
                                            }
                                    startService(toggleIntent)
                                },
                                onTimeoutReset = {
                                    Log.w(
                                        TAG,
                                        "Start/End operation timed out, " +
                                            BUTTON_LOCK_TIMEOUT_MS +
                                            "ms, forcefully resetting Auracast Mic states",
                                    )
                                    val resetIntent =
                                        Intent(this@QsSetupActivity, AuracastMicService::class.java)
                                            .apply {
                                                action = AuracastMicService.ACTION_STOP_BROADCAST
                                            }
                                    startService(resetIntent)
                                    isServiceRunningState = false
                                    isMutedState = false
                                },
                                onTurnOffTalkBack = { turnOffTalkBack() },
                                onFinish = { finish() },
                            )
                        }
                    }
                }
            }

        val margin = resources.getDimensionPixelSize(R.dimen.auracast_mic_setup_margin_normal)
        val layoutParams =
            FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                )
                .apply {
                    marginStart = margin
                    marginEnd = margin
                }
        setContentView(composeView, layoutParams)

        // Force the window to span the physical screen width
        window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)

        // Clear any built-in padding from the DecorView background
        window.setBackgroundDrawable(Color.TRANSPARENT.toDrawable())

        // Ensure DecorView has zero default padding
        window.decorView.setPadding(0, 0, 0, 0)
    }

    override fun onStart() {
        super.onStart()
        Log.i(TAG, "onStart")
        registerStateReceiver()
        targetDevice = getTargetAudioDevice()
        syncState()
    }

    override fun onStop() {
        super.onStop()
        Log.i(TAG, "onStop")
        unregisterStateReceiver()
    }

    override fun onDestroy() {
        super.onDestroy()
        Log.i(TAG, "onDestroy")
    }

    private fun getSecureName(): String {
        val secureName =
            try {
                Settings.Secure.getString(contentResolver, SECURE_KEY_BROADCAST_NAME)
            } catch (e: SecurityException) {
                Log.w(TAG, "Failed to read secure broadcast name", e)
                null
            }
        return secureName?.takeIf { it.isNotBlank() }
            ?: AuracastMicService.getDefaultBroadcastName(this)
    }

    private fun getSecureCode(): String? {
        return try {
            Settings.Secure.getString(contentResolver, SECURE_KEY_BROADCAST_CODE)
        } catch (e: SecurityException) {
            Log.w(TAG, "Failed to read secure broadcast code", e)
            null
        }
    }

    private fun syncState() {
        isServiceRunningState = AuracastMicService.isServiceRunning
        isMutedState = AuracastMicService.isMuted
    }

    private fun onStartButtonClicked(name: String, code: String): Boolean {
        Log.i(TAG, "btnStart clicked: isMicServiceActive=${AuracastMicService.isServiceRunning}")

        if (AuracastMicService.isServiceRunning) {
            Log.i(
                TAG,
                "Stopping Broadcast via dialog, waiting for SERVICE_STATE_CHANGED broadcast...",
            )
            val stopIntent =
                Intent(this, AuracastMicService::class.java).apply {
                    action = AuracastMicService.ACTION_STOP_BROADCAST
                }
            startService(stopIntent)
            return true
        }

        if (
            checkSelfPermission(Manifest.permission.RECORD_AUDIO) !=
                PackageManager.PERMISSION_GRANTED
        ) {
            Log.i(TAG, "Requesting RECORD_AUDIO permission")
            pendingBroadcastName = name
            pendingBroadcastCode = code
            recordAudioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            return false
        }

        val micType = targetDevice?.type ?: 0
        metricsFeatureProvider.action(
            applicationContext,
            SettingsEnums.ACTION_AURACAST_LIVE_MIC_START_CLICK,
            micType,
        )

        Log.i(TAG, "Starting AuracastMicService name=$name, hasCode=${code.isNotEmpty()}")

        val serviceIntent =
            Intent(this, AuracastMicService::class.java).apply {
                action = AuracastMicService.ACTION_START_BROADCAST
                putExtra(AuracastMicService.EXTRA_BROADCAST_NAME, name)
                if (code.isNotEmpty()) {
                    putExtra(AuracastMicService.EXTRA_BROADCAST_CODE, code)
                }

                val selectedDeviceId = targetDevice?.id ?: 0
                val isBuiltIn = targetDevice?.type == AudioDeviceInfo.TYPE_BUILTIN_MIC
                val cleanMicName =
                    if (isBuiltIn) {
                        getString(R.string.auracast_mic_default_built_in_mic_name)
                    } else {
                        targetDevice?.productName?.toString()
                            ?: getString(R.string.auracast_mic_default_wired_mic_name)
                    }
                Log.i(
                    TAG,
                    "Exclusively bundle target mic ID: $selectedDeviceId, Name: $cleanMicName",
                )
                putExtra(AuracastMicService.EXTRA_MIC_DEVICE_ID, selectedDeviceId)
                putExtra(AuracastMicService.EXTRA_MIC_DEVICE_NAME, cleanMicName)
            }

        try {
            Settings.Secure.putString(contentResolver, SECURE_KEY_BROADCAST_NAME, name)
            Settings.Secure.putString(contentResolver, SECURE_KEY_BROADCAST_CODE, code)
            Log.i(TAG, "Successfully synchronized broadcast name and code back to Settings.Secure")
        } catch (e: SecurityException) {
            Log.w(TAG, "Failed to write secure settings", e)
        }

        startService(serviceIntent)
        Log.i(TAG, "Start intent sent, waiting for SERVICE_STATE_CHANGED broadcast...")
        return true
    }

    private fun registerStateReceiver() {
        if (stateReceiver != null) return
        stateReceiver =
            object : BroadcastReceiver() {
                override fun onReceive(context: Context?, intent: Intent?) {
                    val action = intent?.action
                    if (action == AuracastMicService.ACTION_SERVICE_STATE_CHANGED) {
                        Log.i(TAG, "Received SERVICE_STATE_CHANGED broadcast, synchronizing UI...")
                        syncState()
                    } else if (action == BluetoothAdapter.ACTION_STATE_CHANGED) {
                        val state = intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, -1)
                        if (
                            state == BluetoothAdapter.STATE_TURNING_OFF ||
                                state == BluetoothAdapter.STATE_OFF
                        ) {
                            Log.i(TAG, "Bluetooth turning off detected, destroy activity")
                            finish()
                        }
                    }
                }
            }
        val filter =
            IntentFilter().apply {
                addAction(AuracastMicService.ACTION_SERVICE_STATE_CHANGED)
                addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
            }
        registerReceiver(stateReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
    }

    private fun unregisterStateReceiver() {
        stateReceiver?.let {
            unregisterReceiver(it)
            stateReceiver = null
        }
    }

    private fun getTargetAudioDevice(): AudioDeviceInfo? {
        val audioManager = getSystemService(AudioManager::class.java)
        val allDevices = audioManager?.getDevices(AudioManager.GET_DEVICES_INPUTS) ?: emptyArray()

        val filteredDevices = allDevices.filter { info ->
            info.type == AudioDeviceInfo.TYPE_BUILTIN_MIC ||
                info.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                info.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                info.type == AudioDeviceInfo.TYPE_USB_HEADSET
        }

        val wiredDevice = filteredDevices.firstOrNull { info ->
            info.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                info.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                info.type == AudioDeviceInfo.TYPE_USB_HEADSET
        }

        return if (wiredDevice != null) {
            Log.i(TAG, "Wired mic detected, selecting exclusively: ID: ${wiredDevice.id}")
            wiredDevice
        } else {
            val builtinMic = filteredDevices.firstOrNull {
                it.type == AudioDeviceInfo.TYPE_BUILTIN_MIC
            }
            Log.i(TAG, "No wired mic detected, falling back to built-in mic: ID: ${builtinMic?.id}")
            builtinMic
        }
    }

    @VisibleForTesting
    internal fun turnOffTalkBack(dispatcher: CoroutineDispatcher = Dispatchers.IO) {
        lifecycleScope.launch {
            try {
                val enabledServices = getEnabledScreenReaderServices(this@QsSetupActivity)
                if (enabledServices.isNotEmpty()) {
                    setAccessibilityServiceOff(this@QsSetupActivity, enabledServices, dispatcher)
                }
            } catch (e: SecurityException) {
                Log.w(TAG, "Failed to turn off accessibility services due to security exception", e)
            } catch (e: IllegalStateException) {
                Log.w(TAG, "Failed to turn off accessibility services due to illegal state", e)
            }
        }
    }

    companion object {
        internal const val TAG = "QsSetupActivity"
        private const val SECURE_KEY_BROADCAST_NAME = "bluetooth_le_broadcast_name"
        private const val SECURE_KEY_BROADCAST_CODE = "bluetooth_le_broadcast_code"
        private const val KEY_PENDING_BROADCAST_NAME = "pending_broadcast_name"
        private const val KEY_PENDING_BROADCAST_CODE = "pending_broadcast_code"
        internal const val BUTTON_LOCK_TIMEOUT_MS = 5000L
    }
}

internal fun getEnabledScreenReaderServices(context: Context): Set<ComponentName> {
    val manager = context.getSystemService(AccessibilityManager::class.java) ?: return emptySet()
    val screenReaderServices =
        context.resources.getStringArray(R.array.config_preinstalled_screen_reader_services).toSet()
    if (screenReaderServices.isEmpty()) return emptySet()
    return manager
        .getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
        .orEmpty()
        .mapNotNull { it.componentName }
        .filter { screenReaderServices.contains(it.flattenToString()) }
        .toSet()
}

internal suspend fun setAccessibilityServiceOff(
    context: Context,
    services: Set<ComponentName>,
    dispatcher: CoroutineDispatcher = Dispatchers.IO,
) =
    withContext(dispatcher) {
        for (service in services) {
            AccessibilityUtils.setAccessibilityServiceState(context, service, false)
        }
    }

private val PASSWORD_REGEX = Regex("^[\\p{L}\\p{N}\\p{P}\\p{S}]+$")

@Composable
fun QsSetupContent(
    isServiceRunning: Boolean,
    isMuted: Boolean,
    isProcessing: Boolean,
    initialName: String,
    initialCode: String?,
    onProcessingChange: (Boolean) -> Unit,
    onStartClicked: (String, String) -> Boolean,
    onMuteClicked: () -> Unit,
    onTimeoutReset: () -> Unit,
    onTurnOffTalkBack: () -> Unit = {},
    onFinish: () -> Unit = {},
) {
    val context = LocalContext.current
    val isPrivateInitial = initialCode != ""
    val codeInitial = initialCode ?: context.getString(R.string.auracast_mic_default_password)

    var name by rememberSaveable { mutableStateOf(initialName) }
    var isPrivate by rememberSaveable { mutableStateOf(isPrivateInitial) }
    var code by rememberSaveable { mutableStateOf(codeInitial) }
    var showPassword by rememberSaveable { mutableStateOf(false) }

    var showTalkBackDialog by rememberSaveable {
        mutableStateOf(!isServiceRunning && getEnabledScreenReaderServices(context).isNotEmpty())
    }

    // Validation
    val isValidName = name.trim().length in 4..32
    val codeBytes = code.toByteArray(Charsets.UTF_8)
    val isValidPassword = code.matches(PASSWORD_REGEX) && (codeBytes.size in 4..16)

    val passwordErrorVisible = isPrivate && !isValidPassword

    val startButtonEnabled =
        if (isServiceRunning) {
            true
        } else {
            if (!isPrivate) {
                isValidName
            } else {
                isValidPassword && isValidName
            }
        }

    if (showTalkBackDialog) {
        TalkBackConfirmationDialog(
            onDismiss = {
                showTalkBackDialog = false
                onFinish()
            },
            onConfirm = {
                showTalkBackDialog = false
                onTurnOffTalkBack()
            },
        )
    }

    Column(
        modifier =
            Modifier.fillMaxWidth()
                .padding(dimensionResource(id = R.dimen.auracast_mic_setup_padding_large))
                .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(
            modifier =
                Modifier.padding(
                        bottom = dimensionResource(id = R.dimen.auracast_mic_setup_margin_normal)
                    )
                    .background(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = RoundedCornerShape(percent = 50),
                    )
                    .padding(
                        horizontal =
                            dimensionResource(id = R.dimen.auracast_mic_setup_padding_small),
                        vertical = dimensionResource(id = R.dimen.auracast_mic_setup_padding_tiny),
                    )
                    .testTag("chipPreview"),
            horizontalArrangement =
                Arrangement.spacedBy(
                    dimensionResource(id = R.dimen.auracast_mic_setup_padding_xsmall)
                ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painter = painterResource(id = R.drawable.gs_google_labs_vd_theme_24),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier =
                    Modifier.size(dimensionResource(id = R.dimen.auracast_mic_setup_margin_normal)),
            )
            Text(
                text = stringResource(id = R.string.auracast_mic_preview),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
            )
        }

        Text(
            text = stringResource(id = R.string.auracast_mic_title),
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface,
            modifier =
                Modifier.padding(
                    bottom = dimensionResource(id = R.dimen.auracast_mic_setup_margin_small)
                ),
        )
        Text(
            text = stringResource(id = R.string.auracast_mic_subheader),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier =
                Modifier.padding(
                    bottom = dimensionResource(id = R.dimen.auracast_mic_setup_margin_xlarge)
                ),
        )

        SecuritySettingsSection(
            initialCode = initialCode,
            name = name,
            code = code,
            isPrivate = isPrivate,
            showPassword = showPassword,
            isServiceRunning = isServiceRunning,
            nameErrorVisible = !isValidName,
            passwordErrorVisible = passwordErrorVisible,
            onNameChange = { name = it },
            onCodeChange = { code = it },
            onPrivateChange = { isPrivate = it },
            onShowPasswordChange = { showPassword = it },
        )

        ActionButtonsSection(
            isServiceRunning = isServiceRunning,
            isMuted = isMuted,
            isProcessing = isProcessing,
            startButtonEnabled = startButtonEnabled,
            name = name,
            code = code,
            isPrivate = isPrivate,
            onProcessingChange = onProcessingChange,
            onMuteClicked = onMuteClicked,
            onStartClicked = onStartClicked,
            onTimeoutReset = onTimeoutReset,
        )
    }
}

@Composable
fun SecuritySettingsSection(
    initialCode: String?,
    name: String,
    code: String,
    isPrivate: Boolean,
    showPassword: Boolean,
    isServiceRunning: Boolean,
    nameErrorVisible: Boolean,
    passwordErrorVisible: Boolean,
    onNameChange: (String) -> Unit,
    onCodeChange: (String) -> Unit,
    onPrivateChange: (Boolean) -> Unit,
    onShowPasswordChange: (Boolean) -> Unit,
) {
    val context = LocalContext.current
    Row(
        modifier =
            Modifier.fillMaxWidth()
                .padding(bottom = dimensionResource(id = R.dimen.auracast_mic_setup_margin_large))
                .toggleable(
                    value = isPrivate,
                    onValueChange = { checked ->
                        onPrivateChange(checked)
                        if (checked && code.isEmpty()) {
                            onCodeChange(context.getString(R.string.auracast_mic_default_password))
                        }
                    },
                    enabled = !isServiceRunning,
                    role = Role.Switch,
                )
                .testTag("switchPrivate"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.Default.Lock,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier =
                Modifier.padding(
                        end = dimensionResource(id = R.dimen.auracast_mic_setup_margin_normal)
                    )
                    .size(dimensionResource(id = R.dimen.auracast_mic_setup_icon_size)),
        )

        Column(
            modifier =
                Modifier.weight(1f)
                    .padding(end = dimensionResource(id = R.dimen.auracast_mic_setup_margin_normal))
        ) {
            Text(
                text = stringResource(id = R.string.auracast_mic_private_channel),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = stringResource(id = R.string.auracast_mic_private_channel_summary),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier =
                    Modifier.padding(
                        top = dimensionResource(id = R.dimen.auracast_mic_setup_margin_tiny)
                    ),
            )
        }

        Switch(
            checked = isPrivate,
            onCheckedChange = null,
            thumbContent =
                if (isPrivate) {
                    {
                        Icon(
                            imageVector = Icons.Filled.Check,
                            contentDescription = null,
                            modifier = Modifier.size(SwitchDefaults.IconSize),
                        )
                    }
                } else {
                    {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = null,
                            modifier = Modifier.size(SwitchDefaults.IconSize),
                        )
                    }
                },
            enabled = !isServiceRunning,
        )
    }

    var nameErrorText: (@Composable () -> Unit)? = null
    if (nameErrorVisible) {
        nameErrorText = {
            Text(
                text =
                    stringResource(id = R.string.audio_streams_main_page_name_dialog_format_alert),
                modifier = Modifier.testTag("tvNameError"),
            )
        }
    }
    OutlinedTextField(
        value = name,
        onValueChange = onNameChange,
        label = { Text(stringResource(id = R.string.auracast_mic_broadcast_name_label)) },
        isError = nameErrorVisible,
        supportingText = nameErrorText,
        trailingIcon = {
            if (name.isNotEmpty()) {
                IconButton(onClick = { onNameChange("") }, enabled = !isServiceRunning) {
                    Icon(
                        imageVector = Icons.Filled.Cancel,
                        contentDescription =
                            stringResource(id = R.string.auracast_mic_clear_broadcast_name),
                    )
                }
            }
        },
        enabled = !isServiceRunning,
        singleLine = true,
        modifier =
            Modifier.fillMaxWidth()
                .padding(
                    start = dimensionResource(id = R.dimen.auracast_mic_setup_margin_medium),
                    end = dimensionResource(id = R.dimen.auracast_mic_setup_margin_medium),
                    bottom = dimensionResource(id = R.dimen.auracast_mic_setup_margin_medium),
                )
                .testTag("layoutName"),
    )

    if (isPrivate) {
        Column(
            modifier =
                Modifier.fillMaxWidth()
                    .padding(
                        start = dimensionResource(id = R.dimen.auracast_mic_setup_margin_medium),
                        end = dimensionResource(id = R.dimen.auracast_mic_setup_margin_medium),
                        bottom = dimensionResource(id = R.dimen.auracast_mic_setup_margin_large),
                    )
                    .testTag("layoutPassword")
        ) {
            var passwordErrorText: (@Composable () -> Unit)? = null
            if (passwordErrorVisible) {
                passwordErrorText = {
                    Text(
                        text = stringResource(id = R.string.auracast_mic_password_error),
                        modifier = Modifier.testTag("tvPasswordError"),
                    )
                }
            }
            OutlinedTextField(
                value = code,
                onValueChange = onCodeChange,
                label = { Text(stringResource(id = R.string.auracast_mic_password_label)) },
                isError = passwordErrorVisible,
                supportingText = passwordErrorText,
                trailingIcon = {
                    if (code.isNotEmpty()) {
                        IconButton(onClick = { onCodeChange("") }, enabled = !isServiceRunning) {
                            Icon(
                                imageVector = Icons.Filled.Cancel,
                                contentDescription =
                                    stringResource(id = R.string.auracast_mic_clear_password),
                            )
                        }
                    }
                },
                enabled = !isServiceRunning,
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                visualTransformation =
                    if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth().testTag("layoutCode"),
            )

            Row(
                modifier =
                    Modifier.padding(
                            top = dimensionResource(id = R.dimen.auracast_mic_setup_margin_small)
                        )
                        .toggleable(
                            value = showPassword,
                            onValueChange = onShowPasswordChange,
                            enabled = !isServiceRunning,
                            role = Role.Checkbox,
                        ),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(
                    checked = showPassword,
                    onCheckedChange = null,
                    enabled = !isServiceRunning,
                    modifier = Modifier.testTag("cbShowPassword"),
                )
                Text(
                    text = stringResource(id = R.string.auracast_mic_show_password),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
fun ActionButtonsSection(
    isServiceRunning: Boolean,
    isMuted: Boolean,
    isProcessing: Boolean,
    startButtonEnabled: Boolean,
    name: String,
    code: String,
    isPrivate: Boolean,
    onProcessingChange: (Boolean) -> Unit,
    onMuteClicked: () -> Unit,
    onStartClicked: (String, String) -> Boolean,
    onTimeoutReset: () -> Unit,
) {
    // Reset processing state immediately when the actual background service state changes.
    // Changing `isProcessing` to false here will automatically CANCEL the BUTTON_LOCK_TIMEOUT_MS
    // timeout coroutine below!
    LaunchedEffect(isServiceRunning) { onProcessingChange(false) }

    // Watchdog Timeout: Fired only if isProcessing remains true for BUTTON_LOCK_TIMEOUT_MS
    LaunchedEffect(isProcessing) {
        if (isProcessing) {
            delay(QsSetupActivity.BUTTON_LOCK_TIMEOUT_MS)
            onProcessingChange(false)
            onTimeoutReset() // Force reset all states
        }
    }

    Row(
        modifier =
            Modifier.fillMaxWidth()
                .padding(top = dimensionResource(id = R.dimen.auracast_mic_setup_padding_small)),
        horizontalArrangement =
            Arrangement.spacedBy(
                dimensionResource(id = R.dimen.auracast_mic_setup_margin_normal),
                Alignment.End,
            ),
    ) {
        if (isServiceRunning) {
            Button(
                onClick = onMuteClicked,
                enabled = !isProcessing, // Disable Mute button while stopping the service
                modifier = Modifier.testTag("btnMute"),
            ) {
                Text(
                    text =
                        stringResource(
                            id =
                                if (isMuted) R.string.auracast_mic_unmute_btn
                                else R.string.auracast_mic_mute_btn
                        )
                )
            }
        }

        Button(
            onClick = {
                onProcessingChange(true)
                val started = onStartClicked(name.trim(), if (isPrivate) code.trim() else "")
                if (!started) onProcessingChange(false)
            },
            enabled = startButtonEnabled && !isProcessing,
            modifier = Modifier.testTag("btnStart"),
        ) {
            Text(
                text =
                    stringResource(
                        id =
                            if (isServiceRunning) R.string.auracast_mic_end_btn
                            else R.string.auracast_mic_start_btn
                    )
            )
        }
    }
}

@Composable
fun TalkBackConfirmationDialog(onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                painter = painterResource(id = R.drawable.ic_voice_selection),
                contentDescription = null,
                modifier =
                    Modifier.size(dimensionResource(id = R.dimen.auracast_mic_setup_icon_size))
                        .testTag("dialogIcon"),
            )
        },
        title = {
            Text(
                text = stringResource(id = R.string.auracast_mic_dialog_turn_off_talkback_title),
                style = MaterialTheme.typography.headlineSmall,
                textAlign = TextAlign.Center,
                modifier = Modifier.testTag("dialogTitle"),
            )
        },
        text = {
            Text(
                text = stringResource(id = R.string.auracast_mic_dialog_turn_off_talkback_subtitle),
                style = MaterialTheme.typography.bodySmall,
                textAlign = TextAlign.Center,
                modifier = Modifier.testTag("dialogSubtitle"),
            )
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.testTag("dialogCancelButton")) {
                Text(text = stringResource(id = R.string.cancel))
            }
        },
        confirmButton = {
            Button(onClick = onConfirm, modifier = Modifier.testTag("dialogTurnOffButton")) {
                Text(
                    text =
                        stringResource(id = R.string.auracast_mic_dialog_turn_off_talkback_button)
                )
            }
        },
        modifier = Modifier.testTag("dialogTurnOffTalkBack"),
    )
}
