package com.brow.browser

import android.Manifest
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.sp
import com.brow.browser.ui.BrowRootScreen
import com.brow.browser.ui.BrowViewModel
import com.brow.browser.ui.theme.BrowTheme
import com.brow.browser.ui.theme.SurfaceSlate
import com.brow.browser.ui.theme.TextPrimary
import com.brow.browser.ui.theme.TextSecondary

class MainActivity : ComponentActivity() {

    private val viewModel: BrowViewModel by viewModels()

    private val vpnPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            viewModel.vpnManager.connect()
        }
    }

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* Permission granted or declined */ }

    private val bluetoothPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.safeBrowsingManager.refreshConnectionState()
        if (!granted) {
            Toast.makeText(this, "Bluetooth permission needed for Safe Browsing", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(0xFF111114.toInt()),
            navigationBarStyle = SystemBarStyle.dark(0xFF09090B.toInt())
        )
        super.onCreate(savedInstanceState)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
            ) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }

        val previousCrashLog = BrowApp.readAndClearCrashLog(this)

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (!viewModel.goBack()) {
                    isEnabled = false
                    onBackPressedDispatcher.onBackPressed()
                    isEnabled = true
                }
            }
        })

        handleIncomingIntent(intent)

        setContent {
            BrowTheme {
                var crashLogToShow by remember { mutableStateOf(previousCrashLog) }
                val isFullscreen by viewModel.isFullscreen.collectAsState()

                LaunchedEffect(isFullscreen) {
                    val controller = WindowCompat.getInsetsController(window, window.decorView)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        val lp = window.attributes
                        lp.layoutInDisplayCutoutMode = if (isFullscreen) {
                            WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                        } else {
                            WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_DEFAULT
                        }
                        window.attributes = lp
                    }
                    if (isFullscreen) {
                        controller.systemBarsBehavior =
                            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                        controller.hide(WindowInsetsCompat.Type.systemBars())
                        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    } else {
                        controller.show(WindowInsetsCompat.Type.systemBars())
                        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    }
                }

                BrowRootScreen(
                    viewModel = viewModel,
                    onRequestVpnConnect = { requestVpnConnect() },
                    onRequestBluetoothPermission = { requestBluetoothPermission() }
                )

                if (crashLogToShow != null) {
                    val logText = crashLogToShow!!
                    AlertDialog(
                        onDismissRequest = { crashLogToShow = null },
                        containerColor = SurfaceSlate,
                        title = { Text("Diagnostic Report", color = TextPrimary) },
                        text = {
                            Text(
                                text = logText.take(2500),
                                color = TextSecondary,
                                fontSize = 11.sp,
                                modifier = Modifier.verticalScroll(rememberScrollState())
                            )
                        },
                        confirmButton = {
                            Button(onClick = {
                                val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText("Brow Diagnostic Report", logText))
                                Toast.makeText(this@MainActivity, "Report copied", Toast.LENGTH_SHORT).show()
                                crashLogToShow = null
                            }) { Text("Copy Report") }
                        },
                        dismissButton = {
                            TextButton(onClick = { crashLogToShow = null }) { Text("Dismiss") }
                        }
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        val data = intent?.dataString
        if (!data.isNullOrBlank() && (data.startsWith("http://") || data.startsWith("https://"))) {
            viewModel.openUrlInNewTab(data)
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.safeBrowsingManager.refreshConnectionState()
        viewModel.onAppForegrounded()
    }

    override fun onStop() {
        super.onStop()
        viewModel.onAppBackgrounded()
    }

    override fun onDestroy() {
        if (isFinishing) {
            com.brow.browser.media.MediaPlaybackController.stopAllPlayback(this)
        }
        super.onDestroy()
    }

    private fun requestBluetoothPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_CONNECT)
                != PackageManager.PERMISSION_GRANTED
            ) {
                viewModel.suppressNextForegroundEnforce()
                bluetoothPermissionLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT)
                return
            }
        }
        viewModel.safeBrowsingManager.refreshConnectionState()
    }

    private fun requestVpnConnect() {
        val prepareIntent = viewModel.vpnManager.prepareVpnIntent()
        if (prepareIntent != null) {
            viewModel.suppressNextForegroundEnforce()
            vpnPermissionLauncher.launch(prepareIntent)
        } else {
            viewModel.vpnManager.connect()
        }
    }
}
