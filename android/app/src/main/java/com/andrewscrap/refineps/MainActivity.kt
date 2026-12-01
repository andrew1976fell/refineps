/*
 * MainActivity.kt — single-activity entry point
 *
 * Owns the Compose content tree and BLE permission handling.
 * All BLE and business logic lives in MainViewModel — this file only:
 *   1. Checks / requests BLE permissions before starting a scan
 *   2. Sets up the Compose surface and passes callbacks to MainScreen
 *
 * Permission split:
 *   API <= 30: BLUETOOTH, BLUETOOTH_ADMIN, ACCESS_FINE_LOCATION (legacy)
 *   API >= 31: BLUETOOTH_SCAN, BLUETOOTH_CONNECT (no location needed)
 *   Both sets are also declared in AndroidManifest.xml.
 *
 * Related:
 *   MainViewModel.kt            — BLE state and command logic
 *   ui/MainScreen.kt            — Compose UI
 *   AndroidManifest.xml         — permission declarations and feature requirements
 *   android/notes/ble.md        — BLE permission notes and Android version caveats
 */
package com.andrewscrap.refineps

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import com.andrewscrap.refineps.ui.MainScreen
import com.andrewscrap.refineps.ui.theme.RefinePSTheme

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val allGranted = permissions.values.all { it }
        if (allGranted) {
            viewModel.startScan()
        } else {
            Toast.makeText(this, "Bluetooth permissions required", Toast.LENGTH_LONG).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            RefinePSTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    val uiState by viewModel.uiState.collectAsState()

                    MainScreen(
                        uiState = uiState,
                        onScanClick = { checkPermissionsAndScan() },
                        onDisconnectClick = { viewModel.disconnect() },
                        onDutyAChange = { viewModel.setDutyA(it) },
                        onDutyANudge = { viewModel.nudgeDutyA(it) },
                        onDutyBChange = { viewModel.setDutyB(it) },
                        onFineToggle = { viewModel.setFineMode(it) },
                        onSendClick = { viewModel.sendCommand() }
                    )
                }
            }
        }
    }

    private fun checkPermissionsAndScan() {
        val permissions = getRequiredPermissions()
        val missingPermissions = permissions.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }

        if (missingPermissions.isEmpty()) {
            viewModel.startScan()
        } else {
            permissionLauncher.launch(missingPermissions.toTypedArray())
        }
    }

    private fun getRequiredPermissions(): List<String> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            listOf(
                Manifest.permission.BLUETOOTH_SCAN,
                Manifest.permission.BLUETOOTH_CONNECT
            )
        } else {
            listOf(
                Manifest.permission.BLUETOOTH,
                Manifest.permission.BLUETOOTH_ADMIN,
                Manifest.permission.ACCESS_FINE_LOCATION
            )
        }
    }
}
