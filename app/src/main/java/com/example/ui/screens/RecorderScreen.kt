package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.activity.compose.BackHandler
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.FiberManualRecord
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.audio.BitDepth
import com.example.audio.ChannelMode
import com.example.audio.RecordingPhase
import com.example.audio.SampleRateOption
import com.example.ui.StudioRoute
import com.example.ui.StudioViewModel
import com.example.ui.components.AnalogVuMeter
import com.example.ui.components.LiveWaveformStrip
import com.example.ui.components.MetallicCard
import com.example.ui.components.StudioBadge
import com.example.ui.components.StudioFader
import com.example.ui.components.StudioSectionHeader
import com.example.ui.components.formatDuration
import com.example.ui.theme.BrushedSilverBright
import com.example.ui.theme.BrushedSilverDim
import com.example.ui.theme.BrushedSilverMid
import com.example.ui.theme.CyanStudio
import com.example.ui.theme.CyanStudioDim
import com.example.ui.theme.LedAmberWarn
import com.example.ui.theme.LedRecordRed
import com.example.ui.theme.LedRecordRedDim
import com.example.ui.theme.StudioPanelDark
import com.example.ui.theme.StudioVoid

@Composable
fun RecorderScreen(
    viewModel: StudioViewModel,
    onNavigate: (StudioRoute) -> Unit
) {
    val context = LocalContext.current
    val phase by viewModel.recorder.phase.collectAsStateWithLifecycle()
    val elapsedMs by viewModel.recorder.elapsedMs.collectAsStateWithLifecycle()
    val telemetry by viewModel.recorder.telemetry.collectAsStateWithLifecycle()
    val inputGainDb by viewModel.recorder.inputGainDb.collectAsStateWithLifecycle()
    val availableMics by viewModel.recorder.availableMics.collectAsStateWithLifecycle()
    val selectedDeviceId by viewModel.recorder.selectedDeviceId.collectAsStateWithLifecycle()
    val recError by viewModel.recorder.errorMessage.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val activeRecording by viewModel.activeRecording.collectAsStateWithLifecycle()
    val isPlaying by viewModel.player.isPlaying.collectAsStateWithLifecycle()
    val playTelemetry by viewModel.player.telemetry.collectAsStateWithLifecycle()
    val headphoneMonitor by viewModel.recorder.headphoneMonitorEnabled.collectAsStateWithLifecycle()

    var hasMicPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        )
    }
    var micDropdownOpen by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasMicPermission = granted
        if (granted) {
            viewModel.recorder.refreshMicrophones()
            viewModel.startIdleMicMonitor()
        }
    }

    LaunchedEffect(hasMicPermission) {
        if (hasMicPermission && phase == RecordingPhase.IDLE) {
            viewModel.startIdleMicMonitor()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            viewModel.stopIdleMicMonitor()
        }
    }

    val meterTelemetry = if (isPlaying && phase == RecordingPhase.IDLE) playTelemetry else telemetry
    val selectedMicName = availableMics.firstOrNull { it.id == (selectedDeviceId ?: -1) }?.name ?: "System Default Mic"

    BackHandler { onNavigate(StudioRoute.HOME) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IconButton(
                    onClick = { onNavigate(StudioRoute.HOME) },
                    modifier = Modifier.testTag("recorder_back_home_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back to Home",
                        tint = BrushedSilverBright
                    )
                }
                Box(modifier = Modifier.weight(1f)) {
                    StudioSectionHeader(
                        title = "Studio Recorder",
                        subtitle = "Lossless PCM AudioRecord Engine",
                        trailing = {
                            val badgeText = when (phase) {
                                RecordingPhase.RECORDING -> "REC LIVE"
                                RecordingPhase.PAUSED -> "PAUSED"
                                RecordingPhase.IDLE -> "STANDBY"
                            }
                            val badgeColor = when (phase) {
                                RecordingPhase.RECORDING -> LedRecordRed
                                RecordingPhase.PAUSED -> LedAmberWarn
                                RecordingPhase.IDLE -> CyanStudio
                            }
                            StudioBadge(text = badgeText, accent = badgeColor)
                        }
                    )
                }
            }
        }

        if (!hasMicPermission) {
            item {
                MetallicCard(modifier = Modifier.fillMaxWidth(), highlightCyan = true) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Rounded.Mic, contentDescription = null, tint = CyanStudio, modifier = Modifier.size(34.dp))
                        Text(
                            text = "Microphone Access Required",
                            style = MaterialTheme.typography.titleMedium,
                            color = BrushedSilverBright
                        )
                        Text(
                            text = "Grant RECORD_AUDIO permission to drive the real analog VU meter and capture lossless studio vocals.",
                            style = MaterialTheme.typography.bodySmall,
                            color = BrushedSilverDim
                        )
                        Button(
                            onClick = { permissionLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                            colors = ButtonDefaults.buttonColors(containerColor = CyanStudio, contentColor = StudioVoid),
                            modifier = Modifier.testTag("grant_mic_permission_button")
                        ) {
                            Text("ENABLE MICROPHONE")
                        }
                    }
                }
            }
        }

        // Real Analog VU Meter
        item {
            AnalogVuMeter(
                telemetry = meterTelemetry,
                cyanBacklight = settings.vuBacklightCyan,
                onResetClip = { viewModel.recorder.resetClipIndicator() }
            )
        }

        // Timecode + Live Waveform
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom
                ) {
                    Text(
                        text = formatDuration(elapsedMs),
                        style = MaterialTheme.typography.displaySmall.copy(
                            fontFamily = MaterialTheme.typography.labelMedium.fontFamily,
                            fontSize = 36.sp,
                            letterSpacing = 2.sp
                        ),
                        color = if (phase == RecordingPhase.RECORDING) LedRecordRed else BrushedSilverBright
                    )
                    Text(
                        text = "${settings.sampleRate / 1000}kHz • ${settings.bitDepth.label} • ${settings.channels.label}",
                        style = MaterialTheme.typography.labelSmall,
                        color = CyanStudio
                    )
                }
                LiveWaveformStrip(
                    bars = telemetry.waveformBars,
                    isRecording = phase == RecordingPhase.RECORDING
                )
            }
        }

        if (recError != null) {
            item {
                MetallicCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = recError.orEmpty(),
                        color = LedRecordRed,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
        }

        // Tactile Transport Deck (Record / Pause / Resume / Stop / Retake)
        item {
            MetallicCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 20.dp) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 18.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Retake / Discard button
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        OutlinedButton(
                            onClick = { viewModel.retakeRecording() },
                            enabled = phase != RecordingPhase.IDLE,
                            shape = CircleShape,
                            contentPadding = PaddingValues(0.dp),
                            modifier = Modifier
                                .size(54.dp)
                                .testTag("recorder_retake_button")
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Retake", modifier = Modifier.size(22.dp))
                        }
                        Spacer(Modifier.height(4.dp))
                        Text("RETAKE", style = MaterialTheme.typography.labelSmall, color = BrushedSilverDim)
                    }

                    // Primary Record / Pause / Resume button
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            modifier = Modifier
                                .size(82.dp)
                                .clip(CircleShape)
                                .background(
                                    Brush.radialGradient(
                                        listOf(
                                            if (phase == RecordingPhase.RECORDING) LedAmberWarn.copy(alpha = 0.35f) else LedRecordRed.copy(alpha = 0.4f),
                                            LedRecordRedDim
                                        )
                                    )
                                )
                                .border(
                                    width = 2.dp,
                                    color = if (phase == RecordingPhase.RECORDING) LedAmberWarn else LedRecordRed,
                                    shape = CircleShape
                                )
                                .clickable {
                                    if (!hasMicPermission) {
                                        permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                    } else {
                                        when (phase) {
                                            RecordingPhase.IDLE -> viewModel.startRecording()
                                            RecordingPhase.RECORDING -> viewModel.pauseRecording()
                                            RecordingPhase.PAUSED -> viewModel.resumeRecording()
                                        }
                                    }
                                }
                                .testTag("recorder_primary_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = when (phase) {
                                    RecordingPhase.RECORDING -> Icons.Rounded.Pause
                                    RecordingPhase.PAUSED -> Icons.Rounded.PlayArrow
                                    RecordingPhase.IDLE -> Icons.Rounded.FiberManualRecord
                                },
                                contentDescription = when (phase) {
                                    RecordingPhase.RECORDING -> "Pause Recording"
                                    RecordingPhase.PAUSED -> "Resume Recording"
                                    RecordingPhase.IDLE -> "Start Recording"
                                },
                                tint = if (phase == RecordingPhase.RECORDING) LedAmberWarn else LedRecordRed,
                                modifier = Modifier.size(38.dp)
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = when (phase) {
                                RecordingPhase.RECORDING -> "PAUSE"
                                RecordingPhase.PAUSED -> "RESUME"
                                RecordingPhase.IDLE -> "RECORD"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = BrushedSilverBright,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    // Stop & Save button
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Button(
                            onClick = { viewModel.stopAndSaveRecording() },
                            enabled = phase != RecordingPhase.IDLE,
                            shape = CircleShape,
                            contentPadding = PaddingValues(0.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = CyanStudio,
                                contentColor = StudioVoid,
                                disabledContainerColor = CyanStudioDim.copy(alpha = 0.35f)
                            ),
                            modifier = Modifier
                                .size(54.dp)
                                .testTag("recorder_stop_button")
                        ) {
                            Icon(Icons.Rounded.Stop, contentDescription = "Stop and Save", modifier = Modifier.size(24.dp))
                        }
                        Spacer(Modifier.height(4.dp))
                        Text("STOP", style = MaterialTheme.typography.labelSmall, color = BrushedSilverDim)
                    }
                }
            }
        }

        // Microphone Selection & Input Gain Control
        item {
            MetallicCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "INPUT PREAMP & ROUTING",
                        style = MaterialTheme.typography.labelMedium,
                        color = BrushedSilverDim,
                        letterSpacing = 1.2.sp
                    )
                    Box(modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = {
                                viewModel.recorder.refreshMicrophones()
                                micDropdownOpen = true
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("mic_selector_button"),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Rounded.Mic, contentDescription = null, modifier = Modifier.size(18.dp), tint = CyanStudio)
                            Spacer(Modifier.width(8.dp))
                            Text(selectedMicName, modifier = Modifier.weight(1f), color = BrushedSilverBright)
                            Icon(Icons.Rounded.ArrowDropDown, contentDescription = null, tint = BrushedSilverMid)
                        }
                        DropdownMenu(
                            expanded = micDropdownOpen,
                            onDismissRequest = { micDropdownOpen = false },
                            modifier = Modifier.background(StudioPanelDark)
                        ) {
                            availableMics.forEach { mic ->
                                DropdownMenuItem(
                                    text = {
                                        Column {
                                            Text(mic.name, color = BrushedSilverBright)
                                            Text(mic.typeLabel, style = MaterialTheme.typography.labelSmall, color = BrushedSilverDim)
                                        }
                                    },
                                    onClick = {
                                        viewModel.recorder.selectMicrophone(if (mic.id == -1) null else mic.id)
                                        micDropdownOpen = false
                                    }
                                )
                            }
                        }
                    }

                    StudioFader(
                        label = "Input Gain",
                        value = inputGainDb,
                        valueRange = -12f..24f,
                        valueText = "${if (inputGainDb >= 0f) "+" else ""}${"%.1f".format(inputGainDb)} dB",
                        onValueChange = { viewModel.recorder.setInputGainDb(it) }
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Headphones,
                                contentDescription = null,
                                tint = if (headphoneMonitor) CyanStudio else BrushedSilverDim,
                                modifier = Modifier.size(20.dp)
                            )
                            Column {
                                Text(
                                    text = "Live Headphone Monitor",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = BrushedSilverBright
                                )
                                Text(
                                    text = "Use wired headphones to prevent echo feedback",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = BrushedSilverDim
                                )
                            }
                        }
                        Switch(
                            checked = headphoneMonitor,
                            onCheckedChange = { viewModel.recorder.setHeadphoneMonitorEnabled(it) },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = StudioVoid,
                                checkedTrackColor = CyanStudio
                            ),
                            modifier = Modifier.testTag("recorder_monitor_switch")
                        )
                    }
                }
            }
        }

        // Capture Format Controls
        item {
            MetallicCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "CAPTURE FORMAT",
                        style = MaterialTheme.typography.labelMedium,
                        color = BrushedSilverDim,
                        letterSpacing = 1.2.sp
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SampleRateOption.entries.forEach { sr ->
                            FilterChip(
                                selected = settings.sampleRate == sr.hz,
                                enabled = phase == RecordingPhase.IDLE,
                                onClick = { viewModel.updateSettings { it.copy(sampleRate = sr.hz) } },
                                label = { Text(sr.label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = CyanStudioDim,
                                    selectedLabelColor = CyanStudio
                                )
                            )
                        }
                        BitDepth.entries.forEach { bd ->
                            FilterChip(
                                selected = settings.bitDepth == bd,
                                enabled = phase == RecordingPhase.IDLE,
                                onClick = { viewModel.updateSettings { it.copy(bitDepth = bd) } },
                                label = { Text(bd.label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = CyanStudioDim,
                                    selectedLabelColor = CyanStudio
                                )
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ChannelMode.entries.forEach { ch ->
                            FilterChip(
                                selected = settings.channels == ch,
                                enabled = phase == RecordingPhase.IDLE,
                                onClick = { viewModel.updateSettings { it.copy(channels = ch) } },
                                label = { Text(ch.label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = CyanStudioDim,
                                    selectedLabelColor = CyanStudio
                                )
                            )
                        }
                    }
                }
            }
        }

        // Active Take Post-Processing Quick Actions
        if (activeRecording != null && phase == RecordingPhase.IDLE) {
            item {
                MetallicCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        IconButton(onClick = { viewModel.togglePlayback() }) {
                            Icon(
                                imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = "Play Active Take",
                                tint = CyanStudio
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(activeRecording?.title.orEmpty(), style = MaterialTheme.typography.titleMedium, color = BrushedSilverBright)
                            Text("Ready for vocal chain", style = MaterialTheme.typography.bodySmall, color = BrushedSilverDim)
                        }
                        IconButton(onClick = { onNavigate(StudioRoute.PRESETS) }) {
                            Icon(Icons.Outlined.GraphicEq, contentDescription = "Open Vocal Presets", tint = BrushedSilverBright)
                        }
                        IconButton(onClick = { onNavigate(StudioRoute.AI_ENHANCE) }) {
                            Icon(Icons.Outlined.AutoAwesome, contentDescription = "Open AI Enhance", tint = CyanStudio)
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(10.dp)) }
    }
}
