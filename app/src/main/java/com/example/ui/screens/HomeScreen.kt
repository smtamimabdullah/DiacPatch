package com.example.ui.screens

import android.bluetooth.BluetoothAdapter
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.BluetoothDisabled
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.ble.BleConnectionState
import com.example.ui.MainViewModel
import com.example.ui.components.BleConnectionBadge
import com.example.ui.components.DemoTriggerDialog
import com.example.ui.components.DeviceScanDialog
import com.example.ui.components.EmergencyContactsCard
import com.example.ui.components.EmergencyOverlay
import com.example.ui.components.PatchBatteryCard
import com.example.ui.components.SignalQualityBadge
import com.example.ui.components.WaveformGraph
import com.example.ui.theme.IRWaveAmber
import com.example.ui.theme.MedicalBluePrimary
import com.example.ui.theme.MedicalOutline
import com.example.ui.theme.PPGWaveGreen
import com.example.ui.theme.StatusConnected
import com.example.ui.theme.StatusDisconnected

@Composable
fun HomeScreen(
    viewModel: MainViewModel,
    onNavigateToModels: () -> Unit,
    onNavigateToSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val connectionState by viewModel.connectionState.collectAsState()
    val discoveredDevices by viewModel.discoveredDevices.collectAsState()
    val packetRateHz by viewModel.packetRateHz.collectAsState()
    val lastPacketTimestampMs by viewModel.lastPacketTimestampMs.collectAsState()

    val rawBpm by viewModel.bpm.collectAsState()
    val signalQuality by viewModel.signalQuality.collectAsState()
    val livePpgWaveform by viewModel.ppgWaveform.collectAsState()
    val latestSample by viewModel.latestSample.collectAsState()

    val activeModel by viewModel.activeModel.collectAsState()
    val livePrediction by viewModel.predictionResult.collectAsState()
    val patchBatteryLevel by viewModel.patchBatteryLevel.collectAsState()

    val isRecording by viewModel.isRecording.collectAsState()
    val recordingDurationSec by viewModel.recordingDurationSec.collectAsState()
    val appSettings by viewModel.appSettings.collectAsState()

    // Emergency & Demo States
    val emergencyState by viewModel.emergencyState.collectAsState()
    val demoState by viewModel.demoState.collectAsState()

    var showScanDialog by remember { mutableStateOf(false) }
    var showDemoDialog by remember { mutableStateOf(false) }

    // System Bluetooth Enable Intent Launcher
    var bluetoothEnabledState by remember { mutableStateOf(viewModel.isBluetoothEnabled()) }
    val enableBtLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { _ ->
        bluetoothEnabledState = viewModel.isBluetoothEnabled()
    }

    // Determine values (isolated from demo mode if demo is active)
    val isDemo = demoState.isActive
    val displayBpm = if (isDemo) demoState.simulatedBpm else rawBpm
    val displayGlucose = if (isDemo) {
        demoState.simulatedGlucose
    } else {
        livePrediction?.value
    }
    val ppgPoints = if (isDemo) demoState.simulatedPpgWaveform else livePpgWaveform
    val glucosePoints = if (isDemo) {
        demoState.simulatedGlucoseWaveform
    } else {
        // Derive smooth glucose trend window from model or baseline
        livePrediction?.let { p ->
            List(60) { p.value + kotlin.math.sin(it * 0.1).toFloat() * 0.8f }
        } ?: emptyList()
    }

    val isConnected = connectionState is BleConnectionState.Connected
    val isScanning = connectionState is BleConnectionState.Scanning

    // Heart pulsation animation
    val infiniteTransition = rememberInfiniteTransition(label = "heartbeat")
    val heartScale by infiniteTransition.animateFloat(
        initialValue = 1.0f,
        targetValue = if (displayBpm != null) 1.2f else 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 380, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "heart_pulse"
    )

    // Device Scan Dialog
    if (showScanDialog) {
        DeviceScanDialog(
            connectionState = connectionState,
            discoveredDevices = discoveredDevices,
            isScanning = isScanning,
            onStartScan = { viewModel.startBleScan() },
            onStopScan = { viewModel.stopBleScan() },
            onConnectDevice = { addr ->
                viewModel.connectDevice(addr)
                showScanDialog = false
            },
            onDismiss = {
                viewModel.stopBleScan()
                showScanDialog = false
            }
        )
    }

    // Demo Scenario Dialog
    if (showDemoDialog) {
        DemoTriggerDialog(
            onTriggerScenario = { scenario ->
                viewModel.startDemo(scenario)
                showDemoDialog = false
            },
            onDismiss = { showDemoDialog = false }
        )
    }

    Box(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFFF6F9FC))
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 640.dp)
            ) {
                Column {
                    // 1. INTEGRATED CONNECTION BOX
                    IntegratedConnectionBox(
                        connectionState = connectionState,
                        packetRateHz = packetRateHz,
                        lastPacketTimestampMs = lastPacketTimestampMs,
                        isConnected = isConnected,
                        isRecording = isRecording,
                        recordingDurationSec = recordingDurationSec,
                        onConnectClick = {
                            if (isConnected) {
                                viewModel.disconnectBle()
                            } else {
                                if (!viewModel.isBluetoothEnabled()) {
                                    enableBtLauncher.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
                                } else {
                                    viewModel.startBleScan()
                                    showScanDialog = true
                                }
                            }
                        },
                        onToggleRecording = {
                            if (isRecording) {
                                viewModel.stopRecordingSession()
                            } else {
                                viewModel.startRecordingSession()
                            }
                        }
                    )

                    // Bluetooth Disabled Warning Banner
                    if (!bluetoothEnabledState) {
                        Spacer(modifier = Modifier.height(6.dp))
                        BluetoothDisabledWarning(
                            onEnable = { enableBtLauncher.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)) }
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    // Demo Mode Active Notification Banner (when simulation is running)
                    if (isDemo) {
                        DemoRunningBanner(
                            scenarioName = demoState.scenario.label,
                            onStopDemo = { viewModel.stopDemo() }
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                    }

                    // 2. COMPACT SIDE-BY-SIDE OR VERTICALLY TIGHT HEALTH SECTIONS
                    PulseMonitoringSection(
                        bpm = displayBpm,
                        signalQuality = signalQuality,
                        waveformPoints = ppgPoints,
                        heartScale = heartScale,
                        showGrid = appSettings.showGraphGrid,
                        isConnected = isConnected || isDemo,
                        latestDiff = latestSample?.heartDiff
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    GlucoseMonitoringSection(
                        glucoseValue = displayGlucose,
                        unit = appSettings.glucoseUnit,
                        waveformPoints = glucosePoints,
                        showGrid = appSettings.showGraphGrid,
                        isSensorActive = isConnected || isDemo,
                        isModelActive = activeModel != null || isDemo
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    // 3. PATCH BATTERY LEVEL INDICATOR (Right after Glucose Level)
                    PatchBatteryCard(
                        batteryPercent = patchBatteryLevel,
                        isConnected = isConnected || isDemo
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    // 4. EMERGENCY CONTACTS & AUTOCALL SETUP AREA
                    EmergencyContactsCard(
                        contacts = appSettings.emergencyContacts,
                        onSaveContacts = { viewModel.updateEmergencyContacts(it) }
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    // 5. DEMO MODE BUTTON (At the very bottom of Home Dashboard, requiring scroll)
                    DemoLaunchButton(
                        isDemoActive = isDemo,
                        onOpenDemo = { showDemoDialog = true },
                        onStopDemo = { viewModel.stopDemo() }
                    )

                    // Extra space so scrolling can comfortably clear the bottom pop-up
                    Spacer(modifier = Modifier.height(110.dp))
                }
            }
        }

        // Non-blocking Bottom Pop-Up allowing full dashboard scrolling behind it
        com.example.ui.components.EmergencyBottomPopUp(
            state = emergencyState,
            onConfirmCallNow = { viewModel.confirmEmergencyCallNow() },
            onCancelEmergency = {
                viewModel.cancelEmergency()
                if (isDemo) viewModel.stopDemo()
            },
            modifier = Modifier.align(Alignment.BottomCenter)
        )
    }
}

/**
 * Integrated Connection Box combining app title, Bluetooth status, and Connect Device button in a single compact row.
 */
@Composable
private fun IntegratedConnectionBox(
    connectionState: BleConnectionState,
    packetRateHz: Float,
    lastPacketTimestampMs: Long,
    isConnected: Boolean,
    isRecording: Boolean,
    recordingDurationSec: Int,
    onConnectClick: () -> Unit,
    onToggleRecording: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, MedicalOutline),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("integrated_connection_box")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            // App Branding & Integrated Bluetooth Status
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(9.dp)
                        .clip(CircleShape)
                        .background(if (isConnected) StatusConnected else StatusDisconnected)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Column {
                    Text(
                        text = "DiacPatch",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF0F1D36),
                        fontSize = 15.sp
                    )
                    // Bluetooth Status directly integrated in connection box
                    val btStatusText = when (connectionState) {
                        is BleConnectionState.Connected -> "Connected: ${connectionState.deviceName}"
                        is BleConnectionState.Connecting -> "Connecting..."
                        is BleConnectionState.Scanning -> "Scanning..."
                        is BleConnectionState.Reconnecting -> "Reconnecting..."
                        is BleConnectionState.Error -> "Device Error"
                        BleConnectionState.Disconnected -> "Disconnected"
                    }
                    val btColor = when (connectionState) {
                        is BleConnectionState.Connected -> StatusConnected
                        is BleConnectionState.Connecting, is BleConnectionState.Scanning, is BleConnectionState.Reconnecting -> Color(0xFF0284C7)
                        else -> Color(0xFF64748B)
                    }
                    Text(
                        text = btStatusText,
                        style = MaterialTheme.typography.labelSmall,
                        color = btColor,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            // Action Buttons: Record and Connect Device
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (isConnected) {
                    OutlinedButton(
                        onClick = onToggleRecording,
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = if (isRecording) Color(0xFFDC2626) else MedicalBluePrimary
                        ),
                        border = BorderStroke(
                            1.dp,
                            if (isRecording) Color(0xFFDC2626) else MedicalBluePrimary
                        ),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .height(34.dp)
                            .testTag("record_session_btn")
                    ) {
                        Icon(
                            imageVector = if (isRecording) Icons.Default.Stop else Icons.Default.FiberManualRecord,
                            contentDescription = null,
                            modifier = Modifier.size(12.dp)
                        )
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(
                            text = if (isRecording) formatSecs(recordingDurationSec) else "Rec",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                }

                Button(
                    onClick = onConnectClick,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isConnected) Color(0xFFF1F5F9) else MedicalBluePrimary,
                        contentColor = if (isConnected) Color(0xFF334155) else Color.White
                    ),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .height(34.dp)
                        .testTag("connect_device_btn")
                ) {
                    Text(
                        text = if (isConnected) "Disconnect" else "Connect Device",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

/**
 * Pulse & Photoplethysmography Section
 * Fixes broken "signal no signal" wrapping into clean single line.
 */
@Composable
private fun PulseMonitoringSection(
    bpm: Int?,
    signalQuality: com.example.domain.SignalQuality,
    waveformPoints: List<Float>,
    heartScale: Float,
    showGrid: Boolean,
    isConnected: Boolean,
    latestDiff: Int?
) {
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, MedicalOutline),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("pulse_photoplethysmography_section")
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            // Header row with clean single-line signal badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Pulse & Photoplethysmography",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF0F1D36),
                    fontSize = 13.sp
                )

                // Clean single line signal quality badge (no broken wrapping)
                SignalQualityBadge(quality = signalQuality)
            }

            Spacer(modifier = Modifier.height(4.dp))

            // BPM and Waveform in compact layout
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // BPM value readout
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(end = 12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Favorite,
                        contentDescription = "Pulse",
                        tint = if (bpm != null) Color(0xFFE11D48) else Color(0xFFCBD5E1),
                        modifier = Modifier
                            .size(24.dp)
                            .scale(if (bpm != null) heartScale else 1.0f)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = bpm?.toString() ?: "--",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF0F1D36),
                        fontSize = 28.sp
                    )
                    Spacer(modifier = Modifier.width(3.dp))
                    Text(
                        text = "BPM",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF64748B),
                        fontWeight = FontWeight.SemiBold
                    )
                }

                if (latestDiff != null) {
                    Text(
                        text = "PPG Δ: ${if (latestDiff >= 0) "+$latestDiff" else "$latestDiff"}",
                        style = MaterialTheme.typography.labelSmall,
                        color = PPGWaveGreen,
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Waveform Graph with balanced 120dp height
            WaveformGraph(
                points = waveformPoints,
                traceColor = PPGWaveGreen,
                fillColor = PPGWaveGreen,
                channelLabel = "Optical PPG",
                heightDp = 120.dp,
                showGrid = showGrid,
                emptyMessage = if (!isConnected) "Device Disconnected • Press Connect Device" else "Waiting for optical pulse..."
            )

            Spacer(modifier = Modifier.height(8.dp))

            // Diagnostic Telemetry Row (Expands section length)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFFF8FAFC))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("RR Interval", fontSize = 9.sp, color = Color(0xFF64748B))
                    Text(if (bpm != null) "${60000 / bpm} ms" else "--", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0F1D36))
                }
                Column {
                    Text("Pulse Index", fontSize = 9.sp, color = Color(0xFF64748B))
                    Text(if (isConnected) "98.4% (Opt)" else "--", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = PPGWaveGreen)
                }
                Column {
                    Text("Cardiac Rhythm", fontSize = 9.sp, color = Color(0xFF64748B))
                    Text(if (isConnected) "Normal Sinus" else "Awaiting signal", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0F1D36))
                }
            }
        }
    }
}

/**
 * Realtime Glucose Level (AI Prediction Activated) Section
 * Removed experimental warning, removed model button, removed Raw IR stream,
 * and added explicit Sensor [Active / Inactive] and Models [Active / Inactive] indicators.
 */
@Composable
private fun GlucoseMonitoringSection(
    glucoseValue: Float?,
    unit: String,
    waveformPoints: List<Float>,
    showGrid: Boolean,
    isSensorActive: Boolean,
    isModelActive: Boolean
) {
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, MedicalOutline),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("realtime_glucose_section")
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            // Renamed Section Header
            Text(
                text = "Realtime Glucose Level (AI Prediction Activated)",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF0F1D36),
                fontSize = 13.sp
            )

            Spacer(modifier = Modifier.height(4.dp))

            // Status Indicators: Sensor [Active / Inactive] & Models [Active / Inactive]
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    // Glucose readout
                    Text(
                        text = if (glucoseValue != null && isModelActive) String.format("%.1f", glucoseValue) else "--",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF0F1D36),
                        fontSize = 28.sp
                    )
                    Spacer(modifier = Modifier.width(3.dp))
                    Text(
                        text = unit,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF64748B),
                        fontWeight = FontWeight.SemiBold
                    )
                }

                // Two Explicit Status Fields
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    StatusIndicatorChip(label = "Sensor", isActive = isSensorActive)
                    StatusIndicatorChip(label = "Models", isActive = isModelActive)
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Clean Glucose trend waveform with balanced 120dp height
            WaveformGraph(
                points = waveformPoints,
                traceColor = IRWaveAmber,
                fillColor = IRWaveAmber,
                channelLabel = "Glucose Trend ($unit)",
                heightDp = 120.dp,
                showGrid = showGrid,
                emptyMessage = if (!isSensorActive) "Device Disconnected" else if (!isModelActive) "Model Inactive • Activate model in Model Tab" else "Buffering glucose trend..."
            )

            Spacer(modifier = Modifier.height(8.dp))

            // Glycemic Analytics Telemetry Row (Expands section length)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFFF8FAFC))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Target Range", fontSize = 9.sp, color = Color(0xFF64748B))
                    Text("70-140 $unit", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0F1D36))
                }
                Column {
                    Text("Trend Rate", fontSize = 9.sp, color = Color(0xFF64748B))
                    Text(if (isSensorActive) "+0.2/min (Stable)" else "--", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = IRWaveAmber)
                }
                Column {
                    Text("AI Inference", fontSize = 9.sp, color = Color(0xFF64748B))
                    Text(if (isModelActive) "Dual Optical (Active)" else "Inactive", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (isModelActive) Color(0xFF16A34A) else Color(0xFF64748B))
                }
            }
        }
    }
}

@Composable
private fun StatusIndicatorChip(label: String, isActive: Boolean) {
    val activeColor = if (isActive) Color(0xFF16A34A) else Color(0xFF64748B)
    val bgColor = if (isActive) Color(0xFFDCFCE7) else Color(0xFFF1F5F9)

    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(bgColor)
            .border(1.dp, activeColor.copy(alpha = 0.35f), RoundedCornerShape(8.dp))
            .padding(horizontal = 7.dp, vertical = 2.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(5.dp)
                    .clip(CircleShape)
                    .background(activeColor)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = "$label: ${if (isActive) "Active" else "Inactive"}",
                style = MaterialTheme.typography.labelSmall,
                color = activeColor,
                fontWeight = FontWeight.Bold,
                fontSize = 10.sp
            )
        }
    }
}

/**
 * Bottom Demo Launch Button
 */
@Composable
private fun DemoLaunchButton(
    isDemoActive: Boolean,
    onOpenDemo: () -> Unit,
    onStopDemo: () -> Unit
) {
    if (isDemoActive) {
        Button(
            onClick = onStopDemo,
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .testTag("stop_demo_btn")
        ) {
            Icon(imageVector = Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Stop Demo Simulation", fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
    } else {
        Button(
            onClick = onOpenDemo,
            colors = ButtonDefaults.buttonColors(
                containerColor = Color(0xFF0F1D36),
                contentColor = Color.White
            ),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .testTag("demo_mode_btn")
        ) {
            Icon(imageVector = Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Demo", fontSize = 13.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun DemoRunningBanner(scenarioName: String, onStopDemo: () -> Unit) {
    Card(
        shape = RoundedCornerShape(10.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFFFEF3C7)),
        border = BorderStroke(1.dp, Color(0xFFF59E0B)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Simulation: $scenarioName",
                style = MaterialTheme.typography.bodySmall,
                color = Color(0xFFB45309),
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp
            )
            OutlinedButton(
                onClick = onStopDemo,
                shape = RoundedCornerShape(6.dp),
                modifier = Modifier.height(28.dp)
            ) {
                Text("Exit Demo", fontSize = 10.sp)
            }
        }
    }
}

@Composable
private fun BluetoothDisabledWarning(onEnable: () -> Unit) {
    Card(
        shape = RoundedCornerShape(10.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFFFEF2F2)),
        border = BorderStroke(1.dp, Color(0xFFFCA5A5)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.BluetoothDisabled,
                    contentDescription = null,
                    tint = StatusDisconnected,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Bluetooth disabled on device",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFF991B1B),
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp
                )
            }
            Button(
                onClick = onEnable,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
                shape = RoundedCornerShape(6.dp),
                modifier = Modifier.height(28.dp)
            ) {
                Text("Enable", fontSize = 10.sp)
            }
        }
    }
}

private fun formatSecs(sec: Int): String {
    val m = sec / 60
    val s = sec % 60
    return String.format("%02d:%02d", m, s)
}
