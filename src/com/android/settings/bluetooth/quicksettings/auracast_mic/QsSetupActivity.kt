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
import android.app.settings.SettingsEnums
import android.bluetooth.BluetoothAdapter
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Bundle
import android.provider.Settings
import android.text.Editable
import android.text.TextWatcher
import android.text.method.PasswordTransformationMethod
import android.util.Log
import android.view.View
import android.view.Window
import android.view.inputmethod.InputMethodManager
import android.widget.CheckBox
import android.widget.ImageView
import android.widget.Toast
import androidx.core.net.toUri
import com.android.settings.R
import com.android.settings.overlay.FeatureFactory
import com.google.android.material.button.MaterialButton
import com.google.android.material.materialswitch.MaterialSwitch
import com.google.android.material.textfield.TextInputLayout
import kotlin.time.Duration.Companion.seconds

open class QsSetupActivity : Activity() {
    private val metricsFeatureProvider = FeatureFactory.featureFactory.metricsFeatureProvider

    private lateinit var layoutName: TextInputLayout
    private lateinit var layoutCode: TextInputLayout
    private lateinit var btnStart: MaterialButton
    private lateinit var btnMute: MaterialButton
    private lateinit var switchPrivate: MaterialSwitch
    private lateinit var layoutPassword: View
    private lateinit var tvPasswordError: View
    private lateinit var ivUmoImage: ImageView
    private lateinit var btnAddImage: MaterialButton
    private lateinit var cbShowPassword: CheckBox

    private var stateReceiver: BroadcastReceiver? = null
    private var targetDevice: AudioDeviceInfo? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Log.i(TAG, "onCreate")

        // Remove title bar if any, make window float like a dialog
        requestWindowFeature(Window.FEATURE_NO_TITLE)
        setContentView(R.layout.activity_auracast_mic_setup)
        setFinishOnTouchOutside(true)

        initViews()
        setupListeners()
    }

    override fun onStart() {
        super.onStart()
        Log.i(TAG, "onStart")
        registerStateReceiver()
        targetDevice = getTargetAudioDevice()
        syncUiState()
    }

    override fun onStop() {
        super.onStop()
        Log.i(TAG, "onStop")
        unregisterStateReceiver()
    }

    private fun initViews() {
        layoutName = findViewById(R.id.layoutName)
        layoutCode = findViewById(R.id.layoutCode)
        btnStart = findViewById(R.id.btnStart)
        btnMute = findViewById(R.id.btnMute)
        switchPrivate = findViewById(R.id.switchPrivate)
        layoutPassword = findViewById(R.id.layoutPassword)
        tvPasswordError = findViewById(R.id.tvPasswordError)
        ivUmoImage = findViewById(R.id.ivUmoImage)
        btnAddImage = findViewById(R.id.btnAddImage)
        cbShowPassword = findViewById(R.id.cbShowPassword)
    }

    private fun setupListeners() {
        btnMute.setOnClickListener {
            Log.d(TAG, "btnMute clicked")
            val toggleIntent =
                Intent(this, AuracastMicService::class.java).apply {
                    action = AuracastMicService.ACTION_TOGGLE_MUTE
                }
            startService(toggleIntent)
        }

        btnAddImage.setOnClickListener {
            if (AuracastMicService.isServiceRunning) return@setOnClickListener
            Log.d(TAG, "btnAddImage clicked")
            try {
                val intent =
                    Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                        type = "image/*"
                        addCategory(Intent.CATEGORY_OPENABLE)
                    }
                startActivityForResult(intent, REQUEST_CODE_PICK_IMAGE)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to start image picker", e)
                Toast.makeText(
                        this,
                        getString(R.string.auracast_mic_add_image_error),
                        Toast.LENGTH_SHORT,
                    )
                    .show()
            }
        }

        val textWatcher =
            object : TextWatcher {
                override fun beforeTextChanged(
                    s: CharSequence?,
                    start: Int,
                    count: Int,
                    after: Int,
                ) {}

                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}

                override fun afterTextChanged(s: Editable?) {
                    validateForm()
                }
            }
        layoutName.editText?.addTextChangedListener(textWatcher)
        layoutCode.editText?.addTextChangedListener(textWatcher)

        val imm = getSystemService(InputMethodManager::class.java)
        switchPrivate.setOnCheckedChangeListener { _, isChecked ->
            if (isChecked) {
                layoutPassword.visibility = View.VISIBLE
                val savedCode =
                    try {
                        Settings.Secure.getString(contentResolver, "bluetooth_le_broadcast_code")
                    } catch (e: Exception) {
                        null
                    }
                val codeToSet =
                    if (!savedCode.isNullOrEmpty()) savedCode
                    else getString(R.string.auracast_mic_default_password)
                layoutCode.editText?.setText(codeToSet)
                layoutCode.editText?.setSelection(layoutCode.editText?.text?.length ?: 0)
            } else {
                layoutPassword.visibility = View.GONE
                layoutCode.editText?.setText("")
                imm?.hideSoftInputFromWindow(layoutCode.editText?.windowToken, 0)
            }
            validateForm()
        }

        cbShowPassword.setOnCheckedChangeListener { _, isChecked ->
            if (isChecked) {
                layoutCode.editText?.transformationMethod = null
            } else {
                layoutCode.editText?.transformationMethod =
                    PasswordTransformationMethod.getInstance()
            }
            layoutCode.editText?.setSelection(layoutCode.editText?.text?.length ?: 0)
        }

        btnStart.setOnClickListener { onStartButtonClicked() }
    }

    private fun onStartButtonClicked() {
        Log.i(TAG, "btnStart clicked: isMicServiceActive=${AuracastMicService.isServiceRunning}")
        // Debounce locking mechanism: disable button immediately upon click
        // to prevent rapid multi-tap race conditions
        btnStart.isEnabled = false
        btnStart.alpha = ALPHA_DISABLED
        btnStart.postDelayed({ validateForm() }, 1.5.seconds.inWholeMilliseconds)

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
            return
        }

        val name = layoutName.editText?.text?.toString()?.trim() ?: ""
        val code =
            if (switchPrivate.isChecked) {
                layoutCode.editText?.text?.toString()?.trim() ?: ""
            } else {
                ""
            }

        val broadcastName = name

        if (
            checkSelfPermission(Manifest.permission.RECORD_AUDIO) !=
                PackageManager.PERMISSION_GRANTED
        ) {
            Log.i(TAG, "Requesting RECORD_AUDIO permission")
            validateForm()
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), REQUEST_CODE_MIC)
            return
        }

        val micType = targetDevice?.type ?: 0
        metricsFeatureProvider.action(
            applicationContext,
            SettingsEnums.ACTION_AURACAST_LIVE_MIC_START_CLICK,
            micType,
        )

        Log.i(TAG, "Starting AuracastMicService name=$broadcastName, hasCode=${code.isNotEmpty()}")

        val serviceIntent =
            Intent(this, AuracastMicService::class.java).apply {
                action = AuracastMicService.ACTION_START_BROADCAST
                putExtra(AuracastMicService.EXTRA_BROADCAST_NAME, broadcastName)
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
            Settings.Secure.putString(contentResolver, "bluetooth_le_broadcast_name", broadcastName)
            Settings.Secure.putString(contentResolver, "bluetooth_le_broadcast_code", code)
            Log.i(TAG, "Successfully synchronized broadcast name and code back to Settings.Secure")
        } catch (e: Exception) {
            Log.w(TAG, "Failed to write secure settings", e)
        }

        startService(serviceIntent)
        Log.i(TAG, "Start intent sent, waiting for SERVICE_STATE_CHANGED broadcast...")
    }

    private fun registerStateReceiver() {
        if (stateReceiver != null) return
        stateReceiver =
            object : BroadcastReceiver() {
                override fun onReceive(context: Context?, intent: Intent?) {
                    val action = intent?.action
                    if (action == AuracastMicService.ACTION_SERVICE_STATE_CHANGED) {
                        Log.i(TAG, "Received SERVICE_STATE_CHANGED broadcast, synchronizing UI...")
                        val active = AuracastMicService.isServiceRunning
                        updateServiceStateUi(active)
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

    private fun syncUiState() {
        val secureImageUri =
            try {
                Settings.Secure.getString(contentResolver, "bluetooth_le_broadcast_image_uri")
            } catch (e: Exception) {
                null
            }
        if (!secureImageUri.isNullOrEmpty()) {
            try {
                ivUmoImage.setImageURI(secureImageUri.toUri())
            } catch (e: Exception) {
                Log.w(TAG, "Failed to load secure image uri", e)
            }
        }

        val secureName =
            try {
                Settings.Secure.getString(contentResolver, "bluetooth_le_broadcast_name")
            } catch (e: Exception) {
                null
            }
        val cleanName =
            secureName?.takeIf { it.isNotEmpty() }
                ?: getString(R.string.auracast_mic_default_broadcast_name)

        val secureCode =
            try {
                Settings.Secure.getString(contentResolver, "bluetooth_le_broadcast_code")
            } catch (e: Exception) {
                null
            }
        val cleanCode =
            if (secureCode == null) {
                layoutCode.editText?.text?.toString() ?: ""
            } else {
                secureCode
            }
        val isEncrypted = cleanCode.isNotEmpty()

        layoutName.editText?.setText(cleanName)
        switchPrivate.isChecked = isEncrypted
        if (isEncrypted) {
            layoutPassword.visibility = View.VISIBLE
            layoutCode.editText?.setText(cleanCode)
        } else {
            layoutPassword.visibility = View.GONE
            layoutCode.editText?.setText("")
        }

        updateServiceStateUi(AuracastMicService.isServiceRunning)
    }

    private fun updateServiceStateUi(active: Boolean) {
        Log.i(TAG, "Updating UI state, active=$active")
        layoutName.isEnabled = !active
        layoutCode.isEnabled = !active
        switchPrivate.isEnabled = !active
        btnAddImage.isEnabled = !active
        btnAddImage.alpha = if (!active) ALPHA_ENABLED else ALPHA_DISABLED
        cbShowPassword.isEnabled = !active
        cbShowPassword.alpha = if (!active) ALPHA_ENABLED else ALPHA_DISABLED

        if (active) {
            btnStart.text = getString(R.string.auracast_mic_end_btn)
            btnMute.visibility = View.VISIBLE
            btnMute.text =
                if (AuracastMicService.isMuted) getString(R.string.auracast_mic_unmute_btn)
                else getString(R.string.auracast_mic_mute_btn)
        } else {
            btnStart.text = getString(R.string.auracast_mic_start_btn)
            btnMute.visibility = View.GONE
        }

        validateForm()
    }

    private fun getTargetAudioDevice(): AudioDeviceInfo? {
        val audioManager = getSystemService(AudioManager::class.java)
        val allDevices = audioManager?.getDevices(AudioManager.GET_DEVICES_INPUTS) ?: emptyArray()

        // Filter out only TYPE_BUILTIN_MIC and wired accessories
        // (TYPE_WIRED_HEADSET, TYPE_WIRED_HEADPHONES, TYPE_USB_HEADSET)
        val filteredDevices = allDevices.filter { info ->
            info.type == AudioDeviceInfo.TYPE_BUILTIN_MIC ||
                info.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                info.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                info.type == AudioDeviceInfo.TYPE_USB_HEADSET
        }

        // Check if we have any wired microphone connected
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

    private fun validateForm() {
        Log.v(TAG, "Validating form, isServiceRunning=${AuracastMicService.isServiceRunning}")
        if (AuracastMicService.isServiceRunning) {
            btnStart.isEnabled = true
            btnStart.alpha = ALPHA_ENABLED
            tvPasswordError.visibility = View.GONE
            return
        }

        val name = layoutName.editText?.text?.toString()?.trim() ?: ""
        val isValidName = name.length in 4..32

        if (!switchPrivate.isChecked) {
            tvPasswordError.visibility = View.GONE
            btnStart.isEnabled = isValidName
            btnStart.alpha = if (btnStart.isEnabled) ALPHA_ENABLED else ALPHA_DISABLED
        } else {
            val code = layoutCode.editText?.text?.toString() ?: ""
            val codeBytes = code.toByteArray(Charsets.UTF_8)
            // Must contain 4-16 characters
            // and use only letters, numbers and symbols (no whitespace or control chars)
            val isValidPassword =
                code.matches(Regex("^[\\p{L}\\p{N}\\p{P}\\p{S}]+$")) && (codeBytes.size in 4..16)
            if (code.isEmpty()) {
                tvPasswordError.visibility = View.VISIBLE
                btnStart.isEnabled = false
            } else if (!isValidPassword) {
                tvPasswordError.visibility = View.VISIBLE
                btnStart.isEnabled = false
            } else {
                tvPasswordError.visibility = View.GONE
                btnStart.isEnabled = isValidName
            }
            btnStart.alpha = if (btnStart.isEnabled) ALPHA_ENABLED else ALPHA_DISABLED
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray,
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQUEST_CODE_MIC) {
            if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                btnStart.isEnabled = true
                btnStart.performClick()
            }
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != REQUEST_CODE_PICK_IMAGE || resultCode != Activity.RESULT_OK) return

        data?.data?.let { uri ->
            Log.d(TAG, "Selected image uri: $uri")
            try {
                contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            } catch (e: Exception) {
                Log.w(TAG, "takePersistableUriPermission not applicable", e)
            }
            ivUmoImage.setImageURI(uri)
            try {
                Settings.Secure.putString(
                    contentResolver,
                    "bluetooth_le_broadcast_image_uri",
                    uri.toString(),
                )
            } catch (e: Exception) {
                Log.w(TAG, "Failed to save secure image uri", e)
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        Log.i(TAG, "onDestroy")
    }

    companion object {
        private const val TAG = "QsSetupActivity"
        private const val REQUEST_CODE_MIC = 101
        private const val REQUEST_CODE_PICK_IMAGE = 102
        private const val ALPHA_ENABLED = 1.0f
        private const val ALPHA_DISABLED = 0.5f
    }
}
