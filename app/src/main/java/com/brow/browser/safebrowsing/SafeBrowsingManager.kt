package com.brow.browser.safebrowsing

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothA2dp
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothHeadset
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class PairedBtDevice(
    val name: String,
    val address: String
)

data class SafeBrowsingState(
    val enabled: Boolean = false,
    val targetDeviceName: String? = null,
    val targetDeviceAddress: String? = null,
    val isTargetConnected: Boolean = false,
    val isTargetLinkPresentButNotAudioOutput: Boolean = false,
    val pairedDevices: List<PairedBtDevice> = emptyList(),
    val hasBluetoothPermission: Boolean = true
) {
    val isLocked: Boolean
        get() = enabled && !targetDeviceAddress.isNullOrBlank() && !isTargetConnected
}

class SafeBrowsingManager(private val context: Context) {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences("brow_safe_browsing", Context.MODE_PRIVATE)
    private val bluetoothManager = appContext.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val adapter: BluetoothAdapter? get() = bluetoothManager?.adapter
    private val mainHandler = Handler(Looper.getMainLooper())

    private val mediaAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE)
        .build()

    private val connectedAddresses = java.util.Collections.synchronizedSet(mutableSetOf<String>())

    private val _state = MutableStateFlow(
        SafeBrowsingState(
            enabled = prefs.getBoolean(KEY_ENABLED, false),
            targetDeviceName = prefs.getString(KEY_NAME, null),
            targetDeviceAddress = prefs.getString(KEY_ADDRESS, null),
            isTargetConnected = false,
            hasBluetoothPermission = hasConnectPermission()
        )
    )
    val state: StateFlow<SafeBrowsingState> = _state.asStateFlow()

    private val audioDeviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
            recomputeConnectionState()
        }

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
            recomputeConnectionState()
        }
    }

    private val btReceiver = object : BroadcastReceiver() {
        @SuppressLint("MissingPermission")
        override fun onReceive(ctx: Context?, intent: Intent?) {
            val action = intent?.action ?: return
            when (action) {
                AudioManager.ACTION_AUDIO_BECOMING_NOISY -> {
                    // Fires immediately before audio falls back to built-in speaker (e.g. multipoint switch)
                    _state.update { it.copy(isTargetConnected = false) }
                    recomputeConnectionState()
                }
                ACTION_A2DP_ACTIVE_DEVICE_CHANGED,
                ACTION_LE_AUDIO_ACTIVE_DEVICE_CHANGED,
                ACTION_STREAM_DEVICES_CHANGED -> {
                    recomputeConnectionState()
                }
                BluetoothDevice.ACTION_ACL_CONNECTED -> {
                    val dev = getParcelableDevice(intent)
                    dev?.address?.let { connectedAddresses.add(it.uppercase()) }
                    recomputeConnectionState()
                }
                BluetoothDevice.ACTION_ACL_DISCONNECTED -> {
                    val dev = getParcelableDevice(intent)
                    dev?.address?.let { connectedAddresses.remove(it.uppercase()) }
                    recomputeConnectionState()
                }
                BluetoothAdapter.ACTION_STATE_CHANGED -> {
                    val st = intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.ERROR)
                    if (st != BluetoothAdapter.STATE_ON) {
                        connectedAddresses.clear()
                    }
                    recomputeConnectionState()
                }
                BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED,
                BluetoothHeadset.ACTION_CONNECTION_STATE_CHANGED -> {
                    val dev = getParcelableDevice(intent)
                    val connState = intent.getIntExtra(BluetoothProfile.EXTRA_STATE, BluetoothProfile.STATE_DISCONNECTED)
                    dev?.address?.uppercase()?.let { addr ->
                        if (connState == BluetoothProfile.STATE_CONNECTED) {
                            connectedAddresses.add(addr)
                        } else if (connState == BluetoothProfile.STATE_DISCONNECTED) {
                            connectedAddresses.remove(addr)
                        }
                    }
                    recomputeConnectionState()
                }
            }
        }
    }

    init {
        registerReceiver()
        try {
            audioManager?.registerAudioDeviceCallback(audioDeviceCallback, mainHandler)
        } catch (_: Exception) {
        }
        refreshConnectionState()
    }

    fun hasConnectPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.BLUETOOTH_CONNECT
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun setEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_ENABLED, enabled).apply()
        _state.update { it.copy(enabled = enabled) }
        refreshConnectionState()
    }

    fun selectTargetDevice(device: PairedBtDevice) {
        prefs.edit()
            .putString(KEY_NAME, device.name)
            .putString(KEY_ADDRESS, device.address.uppercase())
            .apply()
        _state.update {
            it.copy(
                targetDeviceName = device.name,
                targetDeviceAddress = device.address.uppercase()
            )
        }
        refreshConnectionState()
    }

    @SuppressLint("MissingPermission")
    fun refreshConnectionState() {
        val permOk = hasConnectPermission()
        if (!permOk) {
            _state.update {
                it.copy(
                    hasBluetoothPermission = false,
                    isTargetConnected = false,
                    isTargetLinkPresentButNotAudioOutput = false
                )
            }
            return
        }

        val bt = adapter
        if (bt == null || !bt.isEnabled) {
            connectedAddresses.clear()
            _state.update {
                it.copy(
                    hasBluetoothPermission = true,
                    isTargetConnected = false,
                    isTargetLinkPresentButNotAudioOutput = false,
                    pairedDevices = emptyList()
                )
            }
            return
        }

        val freshConnected = mutableSetOf<String>()
        val bonded = try {
            bt.bondedDevices?.map { d ->
                val addr = d.address.uppercase()
                if (isDeviceConnectedReflective(d)) {
                    freshConnected.add(addr)
                }
                PairedBtDevice(
                    name = d.name?.takeIf { it.isNotBlank() } ?: addr,
                    address = addr
                )
            }?.sortedBy { it.name.lowercase() } ?: emptyList()
        } catch (_: Exception) {
            emptyList()
        }
        synchronized(connectedAddresses) {
            connectedAddresses.clear()
            connectedAddresses.addAll(freshConnected)
        }

        _state.update { it.copy(hasBluetoothPermission = true, pairedDevices = bonded) }

        queryProfile(bt, BluetoothProfile.A2DP)
        queryProfile(bt, BluetoothProfile.HEADSET)

        recomputeConnectionState()
    }

    @SuppressLint("MissingPermission")
    private fun queryProfile(bt: BluetoothAdapter, profile: Int) {
        try {
            bt.getProfileProxy(appContext, object : BluetoothProfile.ServiceListener {
                override fun onServiceConnected(prof: Int, proxy: BluetoothProfile?) {
                    try {
                        proxy?.connectedDevices?.forEach { dev ->
                            dev.address?.uppercase()?.let { connectedAddresses.add(it) }
                        }
                        recomputeConnectionState()
                    } catch (_: Exception) {
                    } finally {
                        try {
                            bt.closeProfileProxy(prof, proxy)
                        } catch (_: Exception) {
                        }
                    }
                }

                override fun onServiceDisconnected(prof: Int) {}
            }, profile)
        } catch (_: Exception) {
        }
    }

    /**
     * Checks whether Android's Audio Policy Manager is ACTUALLY routing media audio to the
     * selected Bluetooth device on THIS phone right now (and NOT to built-in speakers).
     *
     * Crucial for Samsung Galaxy Buds multipoint / Seamless Earbud Connection where two
     * Samsung devices both report Bluetooth ACL connected, but only ONE receives audio.
     */
    private fun isMediaAudioRoutedToTarget(targetAddress: String, targetName: String?): Boolean {
        val am = audioManager ?: return false

        // Android 13+ (API 33+): Ask AudioManager for the exact physical output devices
        // that will receive USAGE_MEDIA audio right now.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            try {
                val activeMediaOutputs = am.getAudioDevicesForAttributes(mediaAttributes)
                if (activeMediaOutputs.isNotEmpty()) {
                    val speakerActive = activeMediaOutputs.any { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
                    if (speakerActive) return false
                    return activeMediaOutputs.any { info ->
                        isBluetoothAudioOutput(info) && matchesTargetAudioDevice(info, targetAddress, targetName)
                    }
                }
            } catch (_: Exception) {
            }
        }

        // Fallback for Android 8–12 (API 26–32): Verify attached BT media output device + A2DP active
        return try {
            @Suppress("DEPRECATION")
            val a2dpOn = am.isBluetoothA2dpOn
            val outputs = am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            val hasMatchingBtOutput = outputs.any { info ->
                isBluetoothAudioOutput(info) && matchesTargetAudioDevice(info, targetAddress, targetName)
            }
            a2dpOn && hasMatchingBtOutput
        } catch (_: Exception) {
            false
        }
    }

    private fun isBluetoothAudioOutput(info: AudioDeviceInfo): Boolean {
        if (!info.isSink) return false
        return when (info.type) {
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
            AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
            AudioDeviceInfo.TYPE_HEARING_AID -> true
            else -> Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && (
                info.type == AudioDeviceInfo.TYPE_BLE_HEADSET ||
                    info.type == AudioDeviceInfo.TYPE_BLE_SPEAKER ||
                    (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && info.type == AudioDeviceInfo.TYPE_BLE_BROADCAST)
                )
        }
    }

    private fun matchesTargetAudioDevice(
        info: AudioDeviceInfo,
        targetAddress: String,
        targetName: String?
    ): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val addr = info.address?.trim()?.uppercase()
            if (!addr.isNullOrBlank() && addr == targetAddress) {
                return true
            }
        }
        val prodName = info.productName?.toString()?.trim()
        if (!prodName.isNullOrBlank() && !targetName.isNullOrBlank()) {
            if (prodName.equals(targetName.trim(), ignoreCase = true)) {
                return true
            }
        }
        return false
    }

    private fun recomputeConnectionState() {
        val btOn = try { adapter?.isEnabled == true } catch (_: Exception) { false }
        val targetAddr = _state.value.targetDeviceAddress?.uppercase()
        val targetName = _state.value.targetDeviceName
        if (!btOn || targetAddr.isNullOrBlank()) {
            _state.update {
                it.copy(
                    isTargetConnected = false,
                    isTargetLinkPresentButNotAudioOutput = false
                )
            }
            return
        }

        val audioRoutedHere = isMediaAudioRoutedToTarget(targetAddr, targetName)
        val aclLinkPresent = connectedAddresses.contains(targetAddr)

        _state.update {
            it.copy(
                isTargetConnected = audioRoutedHere,
                isTargetLinkPresentButNotAudioOutput = !audioRoutedHere && aclLinkPresent
            )
        }
    }

    private fun isDeviceConnectedReflective(device: BluetoothDevice): Boolean {
        return try {
            val method = device.javaClass.getMethod("isConnected")
            (method.invoke(device) as? Boolean) == true
        } catch (_: Exception) {
            false
        }
    }

    @Suppress("DEPRECATION")
    private fun getParcelableDevice(intent: Intent): BluetoothDevice? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
        } else {
            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
        }
    }

    private fun registerReceiver() {
        val filter = IntentFilter().apply {
            addAction(AudioManager.ACTION_AUDIO_BECOMING_NOISY)
            addAction(ACTION_A2DP_ACTIVE_DEVICE_CHANGED)
            addAction(ACTION_LE_AUDIO_ACTIVE_DEVICE_CHANGED)
            addAction(ACTION_STREAM_DEVICES_CHANGED)
            addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
            addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
            addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
            addAction(BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED)
            addAction(BluetoothHeadset.ACTION_CONNECTION_STATE_CHANGED)
        }
        ContextCompat.registerReceiver(
            appContext,
            btReceiver,
            filter,
            ContextCompat.RECEIVER_EXPORTED
        )
    }

    companion object {
        private const val KEY_ENABLED = "safe_browsing_enabled"
        private const val KEY_NAME = "safe_browsing_bt_name"
        private const val KEY_ADDRESS = "safe_browsing_bt_address"

        private const val ACTION_A2DP_ACTIVE_DEVICE_CHANGED =
            "android.bluetooth.a2dp.profile.action.ACTIVE_DEVICE_CHANGED"
        private const val ACTION_LE_AUDIO_ACTIVE_DEVICE_CHANGED =
            "android.bluetooth.action.LE_AUDIO_ACTIVE_DEVICE_CHANGED"
        private const val ACTION_STREAM_DEVICES_CHANGED =
            "android.media.STREAM_DEVICES_CHANGED_ACTION"
    }
}
