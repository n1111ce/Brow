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
import android.os.Build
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
    private val adapter: BluetoothAdapter? get() = bluetoothManager?.adapter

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

    private val btReceiver = object : BroadcastReceiver() {
        @SuppressLint("MissingPermission")
        override fun onReceive(ctx: Context?, intent: Intent?) {
            val action = intent?.action ?: return
            when (action) {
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
            _state.update { it.copy(hasBluetoothPermission = false, isTargetConnected = false) }
            return
        }

        val bt = adapter
        if (bt == null || !bt.isEnabled) {
            connectedAddresses.clear()
            _state.update {
                it.copy(
                    hasBluetoothPermission = true,
                    isTargetConnected = false,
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

        // Also query live A2DP & HEADSET profile proxies for active audio connections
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

    private fun recomputeConnectionState() {
        val btOn = try { adapter?.isEnabled == true } catch (_: Exception) { false }
        val target = _state.value.targetDeviceAddress?.uppercase()
        val isConn = btOn && !target.isNullOrBlank() && connectedAddresses.contains(target)
        _state.update { it.copy(isTargetConnected = isConn) }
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
    }
}
