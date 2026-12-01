/*
 * MainScreen.kt — root Compose screen and all UI components
 *
 * Single-screen layout (no navigation). Components:
 *   StatusChip       — connection state badge in the top bar
 *   ConnectionButton — "Scan & Connect" / spinner+Cancel / "Disconnect"
 *                      depending on ConnectionState
 *   ChannelControls  — CH1 duty_a (Power %) and duty_b (Pulse low %) sliders
 *                      (0.1 % resolution; -0.1 / +0.1 buttons for exact steps on
 *                      Power) plus Send button; disabled when not CONNECTED
 *   TelemetryCard    — displays last received telemetry JSON (pretty-printed)
 *   LogWindow        — scrolling log of last 20 BLE events, auto-scrolls to bottom
 *
 * Current limitations:
 *   - Controls CH1 only — multi-channel UI not yet built
 *   - No alloff button
 *   - No freq_carrier or freq_switch controls
 *   - No profile UI
 *   - TelemetryCard shows raw JSON; no parsed voltage/current display
 *
 * UI is stateless — reads UiState from MainViewModel via StateFlow,
 * fires callbacks for user actions. No BLE logic here.
 *
 * Related:
 *   MainViewModel.kt            — UiState source and callback handlers
 *   android/notes/ui.md         — screen structure and what still needs building
 */
package com.andrewscrap.refineps.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.andrewscrap.refineps.UiState
import com.andrewscrap.refineps.ble.ConnectionState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    uiState: UiState,
    onScanClick: () -> Unit,
    onDisconnectClick: () -> Unit,
    onDutyAChange: (Double) -> Unit,
    onDutyANudge: (Double) -> Unit,
    onDutyBChange: (Double) -> Unit,
    onFineToggle: (Boolean) -> Unit,
    onSendClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("RefinePS") },
                actions = {
                    StatusChip(uiState.connectionState, uiState.deviceName)
                }
            )
        }
    ) { padding ->
        Column(
            modifier = modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Connection button
            ConnectionButton(
                connectionState = uiState.connectionState,
                onScanClick = onScanClick,
                onDisconnectClick = onDisconnectClick
            )

            // Channel 1 Controls
            ChannelControls(
                dutyA = uiState.dutyA,
                dutyB = uiState.dutyB,
                fineMode = uiState.fineMode,
                sliderMin = uiState.sliderMin,
                sliderMax = uiState.sliderMax,
                enabled = uiState.connectionState == ConnectionState.CONNECTED,
                onDutyAChange = onDutyAChange,
                onDutyANudge = onDutyANudge,
                onDutyBChange = onDutyBChange,
                onFineToggle = onFineToggle,
                onSendClick = onSendClick
            )

            // Telemetry display
            TelemetryCard(telemetry = uiState.lastTelemetry)

            // Log window
            LogWindow(logs = uiState.logLines)
        }
    }
}

/** One decimal place, always with a dot (never a locale comma). */
private fun fmt1(v: Double): String = String.format(java.util.Locale.US, "%.1f", v)

@Composable
private fun StatusChip(connectionState: ConnectionState, deviceName: String?) {
    val (text, color) = when (connectionState) {
        ConnectionState.DISCONNECTED -> "Disconnected" to MaterialTheme.colorScheme.error
        ConnectionState.SCANNING -> "Scanning..." to MaterialTheme.colorScheme.tertiary
        ConnectionState.CONNECTING -> "Connecting..." to MaterialTheme.colorScheme.tertiary
        ConnectionState.CONNECTED -> (deviceName ?: "Connected") to MaterialTheme.colorScheme.primary
    }

    SuggestionChip(
        onClick = {},
        label = { Text(text) },
        colors = SuggestionChipDefaults.suggestionChipColors(
            containerColor = color.copy(alpha = 0.2f),
            labelColor = color
        ),
        modifier = Modifier.padding(end = 8.dp)
    )
}

@Composable
private fun ConnectionButton(
    connectionState: ConnectionState,
    onScanClick: () -> Unit,
    onDisconnectClick: () -> Unit
) {
    when (connectionState) {
        ConnectionState.DISCONNECTED -> {
            Button(
                onClick = onScanClick,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Scan & Connect")
            }
        }
        ConnectionState.SCANNING, ConnectionState.CONNECTING -> {
            OutlinedButton(
                onClick = onDisconnectClick,
                modifier = Modifier.fillMaxWidth()
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp
                )
                Spacer(Modifier.width(8.dp))
                Text("Cancel")
            }
        }
        ConnectionState.CONNECTED -> {
            OutlinedButton(
                onClick = onDisconnectClick,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = MaterialTheme.colorScheme.error
                )
            ) {
                Text("Disconnect")
            }
        }
    }
}

@Composable
private fun ChannelControls(
    dutyA: Double,
    dutyB: Double,
    fineMode: Boolean,
    sliderMin: Double,
    sliderMax: Double,
    enabled: Boolean,
    onDutyAChange: (Double) -> Unit,
    onDutyANudge: (Double) -> Unit,
    onDutyBChange: (Double) -> Unit,
    onFineToggle: (Boolean) -> Unit,
    onSendClick: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = "Channel 1",
                style = MaterialTheme.typography.titleMedium
            )

            // Power % slider — supports Fine mode (narrow window, 10x resolution)
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val powerLabel = if (fineMode) {
                        "Power: ${fmt1(dutyA)}% (fine ${fmt1(sliderMin)}-${fmt1(sliderMax)}%)"
                    } else {
                        "Power: ${fmt1(dutyA)}%"
                    }
                    Text(powerLabel)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Fine")
                        Checkbox(
                            checked = fineMode,
                            onCheckedChange = onFineToggle,
                            enabled = enabled
                        )
                    }
                }
                Slider(
                    value = dutyA.toFloat().coerceIn(sliderMin.toFloat(), sliderMax.toFloat()),
                    onValueChange = { onDutyAChange(it.toDouble()) },
                    valueRange = sliderMin.toFloat()..sliderMax.toFloat(),
                    enabled = enabled
                )
                // Exact 0.1 % steps for light loads, where a finger on the slider is too coarse
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { onDutyANudge(-0.1) },
                        enabled = enabled,
                        modifier = Modifier.weight(1f)
                    ) { Text("-0.1") }
                    OutlinedButton(
                        onClick = { onDutyANudge(0.1) },
                        enabled = enabled,
                        modifier = Modifier.weight(1f)
                    ) { Text("+0.1") }
                }
            }

            // Pulse low % slider
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Pulse low %")
                    Text("${fmt1(dutyB)}%")
                }
                Slider(
                    value = dutyB.toFloat(),
                    onValueChange = { onDutyBChange(it.toDouble()) },
                    valueRange = 0f..100f,
                    enabled = enabled
                )
            }

            Button(
                onClick = onSendClick,
                enabled = enabled,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Send")
            }
        }
    }
}

@Composable
private fun TelemetryCard(telemetry: String) {
    Card(
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp)
        ) {
            Text(
                text = "Telemetry",
                style = MaterialTheme.typography.titleMedium
            )
            Spacer(Modifier.height(8.dp))
            if (telemetry.isNotEmpty()) {
                Text(
                    text = telemetry,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.sp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            MaterialTheme.colorScheme.surfaceVariant,
                            MaterialTheme.shapes.small
                        )
                        .padding(8.dp)
                )
            } else {
                Text(
                    text = "No telemetry received",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp
                )
            }
        }
    }
}

@Composable
private fun LogWindow(logs: List<String>) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .height(200.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp)
        ) {
            Text(
                text = "Log",
                style = MaterialTheme.typography.titleMedium
            )
            Spacer(Modifier.height(8.dp))

            val listState = rememberLazyListState()

            LaunchedEffect(logs.size) {
                if (logs.isNotEmpty()) {
                    listState.animateScrollToItem(logs.size - 1)
                }
            }

            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        MaterialTheme.colorScheme.surfaceVariant,
                        MaterialTheme.shapes.small
                    )
                    .padding(8.dp)
            ) {
                items(logs) { log ->
                    Text(
                        text = log,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        lineHeight = 14.sp
                    )
                }
            }
        }
    }
}
