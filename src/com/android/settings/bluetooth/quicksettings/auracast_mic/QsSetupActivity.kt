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
import android.app.settings.SettingsEnums
import android.bluetooth.BluetoothAdapter
import android.content.ActivityNotFoundException
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.ImageDecoder
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.util.Log
import android.view.ViewGroup
import android.view.Window
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.layout.ContentScale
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
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toDrawable
import androidx.core.net.toUri
import com.android.settings.R
import com.android.settings.overlay.FeatureFactory
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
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
    private var imageUriState by mutableStateOf<Uri?>(null)

    private val pickImageLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode != RESULT_OK) return@registerForActivityResult

            result.data?.data?.let { uri ->
                Log.d(TAG, "Selected image uri: $uri")
                try {
                    contentResolver.takePersistableUriPermission(
                        uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION,
                    )
                } catch (e: SecurityException) {
                    Log.w(TAG, "takePersistableUriPermission not applicable", e)
                }
                imageUriState = uri
                try {
                    Settings.Secure.putString(contentResolver, SECURE_KEY_IMAGE_URI, uri.toString())
                } catch (e: SecurityException) {
                    Log.w(TAG, "Failed to save secure image uri", e)
                }
            }
        }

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

        syncInitialData()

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
                                imageUri = imageUriState,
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
                                onAddImageClicked = {
                                    if (AuracastMicService.isServiceRunning)
                                        return@QsSetupContent
                                    Log.d(TAG, "btnAddImage clicked")
                                    try {
                                        val intent =
                                            Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                                                type = "image/*"
                                                addCategory(Intent.CATEGORY_OPENABLE)
                                            }
                                        pickImageLauncher.launch(intent)
                                    } catch (e: ActivityNotFoundException) {
                                        Log.e(TAG, "Failed to start image picker", e)
                                        Toast.makeText(
                                                this@QsSetupActivity,
                                                getString(R.string.auracast_mic_add_image_error),
                                                Toast.LENGTH_SHORT,
                                            )
                                            .show()
                                    }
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
        return secureName?.takeIf { it.isNotEmpty() }
            ?: getString(R.string.auracast_mic_default_broadcast_name)
    }

    private fun getSecureCode(): String? {
        return try {
            Settings.Secure.getString(contentResolver, SECURE_KEY_BROADCAST_CODE)
        } catch (e: SecurityException) {
            Log.w(TAG, "Failed to read secure broadcast code", e)
            null
        }
    }

    private fun syncInitialData() {
        val secureImageUri =
            try {
                Settings.Secure.getString(contentResolver, SECURE_KEY_IMAGE_URI)
            } catch (e: SecurityException) {
                Log.w(TAG, "Failed to read secure image uri", e)
                null
            }
        if (!secureImageUri.isNullOrEmpty()) {
            try {
                imageUriState = secureImageUri.toUri()
            } catch (e: IllegalArgumentException) {
                Log.w(TAG, "Failed to load secure image uri", e)
            }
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

    companion object {
        internal const val TAG = "QsSetupActivity"
        private const val SECURE_KEY_BROADCAST_NAME = "bluetooth_le_broadcast_name"
        private const val SECURE_KEY_BROADCAST_CODE = "bluetooth_le_broadcast_code"
        private const val SECURE_KEY_IMAGE_URI = "bluetooth_le_broadcast_image_uri"
        private const val KEY_PENDING_BROADCAST_NAME = "pending_broadcast_name"
        private const val KEY_PENDING_BROADCAST_CODE = "pending_broadcast_code"
        internal const val MAX_IMAGE_DIMENSION = 800
        internal const val BUTTON_LOCK_TIMEOUT_MS = 5000L
    }
}

private val PASSWORD_REGEX = Regex("^[\\p{L}\\p{N}\\p{P}\\p{S}]+$")

@Composable
fun QsSetupContent(
    isServiceRunning: Boolean,
    isMuted: Boolean,
    isProcessing: Boolean,
    imageUri: Uri?,
    initialName: String,
    initialCode: String?,
    onProcessingChange: (Boolean) -> Unit,
    onStartClicked: (String, String) -> Boolean,
    onMuteClicked: () -> Unit,
    onAddImageClicked: () -> Unit,
    onTimeoutReset: () -> Unit,
) {
    val context = LocalContext.current
    val isPrivateInitial = initialCode != ""
    val codeInitial = initialCode ?: context.getString(R.string.auracast_mic_default_password)

    var name by rememberSaveable { mutableStateOf(initialName) }
    var isPrivate by rememberSaveable { mutableStateOf(isPrivateInitial) }
    var code by rememberSaveable { mutableStateOf(codeInitial) }
    var showPassword by rememberSaveable { mutableStateOf(false) }

    // Validation
    val isValidName = name.trim().length in 4..32
    val codeBytes = code.toByteArray(Charsets.UTF_8)
    val isValidPassword = code.matches(PASSWORD_REGEX) && (codeBytes.size in 4..16)

    val passwordErrorVisible = isPrivate && (code.isNotEmpty() && !isValidPassword)
    val isCodeEmpty = isPrivate && code.isEmpty()

    val startButtonEnabled =
        if (isServiceRunning) {
            true
        } else {
            if (!isPrivate) {
                isValidName
            } else {
                !isCodeEmpty && isValidPassword && isValidName
            }
        }

    Column(
        modifier =
            Modifier.fillMaxWidth()
                .padding(dimensionResource(id = R.dimen.auracast_mic_setup_padding_large))
                .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = stringResource(id = R.string.auracast_mic_title),
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface,
            modifier =
                Modifier.padding(
                    bottom = dimensionResource(id = R.dimen.auracast_mic_setup_margin_xlarge)
                ),
        )

        ImagePickerCard(
            imageUri = imageUri,
            isServiceRunning = isServiceRunning,
            onAddImageClicked = onAddImageClicked,
        )

        SecuritySettingsSection(
            initialCode = initialCode,
            name = name,
            code = code,
            isPrivate = isPrivate,
            showPassword = showPassword,
            isServiceRunning = isServiceRunning,
            passwordErrorVisible = passwordErrorVisible,
            isCodeEmpty = isCodeEmpty,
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
fun ImagePickerCard(
    imageUri: Uri?,
    isServiceRunning: Boolean,
    ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    onAddImageClicked: () -> Unit,
) {
    val context = LocalContext.current
    Row(
        modifier =
            Modifier.fillMaxWidth()
                .padding(bottom = dimensionResource(id = R.dimen.auracast_mic_setup_margin_xlarge)),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Card(
            modifier =
                Modifier.padding(
                        end = dimensionResource(id = R.dimen.auracast_mic_setup_margin_normal)
                    )
                    .size(dimensionResource(id = R.dimen.auracast_mic_setup_umo_image_size)),
            shape =
                RoundedCornerShape(
                    dimensionResource(id = R.dimen.auracast_mic_setup_image_corner_radius)
                ),
            colors =
                CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.tertiaryContainer
                ),
        ) {
            var bitmap by remember(imageUri) { mutableStateOf<ImageBitmap?>(null) }

            if (imageUri != null) {
                LaunchedEffect(imageUri) {
                    try {
                        val bm =
                            withContext(ioDispatcher) {
                                val source =
                                    ImageDecoder.createSource(context.contentResolver, imageUri)
                                ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                                    val maxDim = QsSetupActivity.MAX_IMAGE_DIMENSION
                                    val width = info.size.width
                                    val height = info.size.height
                                    if (width > maxDim || height > maxDim) {
                                        val scale = maxDim.toFloat() / maxOf(width, height)
                                        decoder.setTargetSize(
                                            (width * scale).toInt().coerceAtLeast(1),
                                            (height * scale).toInt().coerceAtLeast(1),
                                        )
                                    }
                                }
                            }
                        bitmap = bm?.asImageBitmap()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: IOException) {
                        Log.e(QsSetupActivity.TAG, "Failed to read image IO", e)
                        bitmap = null
                    } catch (e: SecurityException) {
                        Log.e(QsSetupActivity.TAG, "Failed to read image Security", e)
                        bitmap = null
                    } catch (e: IllegalArgumentException) {
                        Log.e(QsSetupActivity.TAG, "Failed to decode image Args", e)
                        bitmap = null
                    }
                }
            }

            val imagePainter =
                bitmap?.let { BitmapPainter(it) } ?: painterResource(id = R.drawable.bg_umo_default)

            Image(
                painter = imagePainter,
                contentDescription = null,
                modifier = Modifier.fillMaxSize().testTag("ivUmoImage"),
                contentScale = ContentScale.Crop,
            )
        }

        OutlinedButton(
            onClick = onAddImageClicked,
            enabled = !isServiceRunning,
            modifier = Modifier.testTag("btnAddImage"),
            shape =
                RoundedCornerShape(
                    dimensionResource(id = R.dimen.auracast_mic_setup_button_corner_radius)
                ),
            contentPadding =
                PaddingValues(
                    horizontal = dimensionResource(id = R.dimen.auracast_mic_setup_padding_small),
                    vertical = 8.dp,
                ),
        ) {
            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(text = stringResource(id = R.string.auracast_mic_add_image_label))
        }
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
    passwordErrorVisible: Boolean,
    isCodeEmpty: Boolean,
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
                            onCodeChange(
                                initialCode?.takeIf { it.isNotEmpty() }
                                    ?: context.getString(R.string.auracast_mic_default_password)
                            )
                        } else if (!checked) {
                            onCodeChange("")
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

    OutlinedTextField(
        value = name,
        onValueChange = onNameChange,
        label = { Text(stringResource(id = R.string.auracast_mic_broadcast_name_label)) },
        trailingIcon = {
            if (name.isNotEmpty()) {
                IconButton(onClick = { onNameChange("") }, enabled = !isServiceRunning) {
                    Icon(
                        imageVector = Icons.Filled.Cancel,
                        contentDescription = stringResource(id = R.string.clear),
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
            OutlinedTextField(
                value = code,
                onValueChange = onCodeChange,
                label = { Text(stringResource(id = R.string.auracast_mic_password_label)) },
                isError = passwordErrorVisible || isCodeEmpty,
                trailingIcon = {
                    if (code.isNotEmpty()) {
                        IconButton(onClick = { onCodeChange("") }, enabled = !isServiceRunning) {
                            Icon(
                                imageVector = Icons.Filled.Cancel,
                                contentDescription = stringResource(id = R.string.clear),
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

            if (passwordErrorVisible || isCodeEmpty) {
                Text(
                    text = stringResource(id = R.string.auracast_mic_password_error),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                    modifier =
                        Modifier.padding(
                                top =
                                    dimensionResource(id = R.dimen.auracast_mic_setup_margin_xsmall)
                            )
                            .testTag("tvPasswordError"),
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
