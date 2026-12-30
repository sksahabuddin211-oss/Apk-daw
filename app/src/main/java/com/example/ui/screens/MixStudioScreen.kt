package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.OpenableColumns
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.audio.ExportFormat
import com.example.ui.StudioViewModel
import com.example.ui.components.CompGold
import com.example.ui.components.DoublerTeal
import com.example.ui.components.EqColorLow
import com.example.ui.components.EqColorPres
import com.example.ui.components.LimiterCoral
import com.example.ui.components.LufsMeterStrip
import com.example.ui.components.MetallicCard
import com.example.ui.components.PluginRackCard
import com.example.ui.components.RotaryKnob
import com.example.ui.components.SatAmber
import com.example.ui.components.StudioBadge
import com.example.ui.components.StudioFader
import com.example.ui.components.formatShortDuration
import com.example.ui.theme.BrushedSilverBright
import com.example.ui.theme.BrushedSilverDim
import com.example.ui.theme.BrushedSilverMid
import com.example.ui.theme.CyanStudio
import com.example.ui.theme.CyanStudioDim
import com.example.ui.theme.LedRecordRed
import com.example.ui.theme.MetallicBorder
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StudioPanelDark
import com.example.ui.theme.StudioRackWell
import com.example.ui.theme.StudioVoid
import kotlin.math.roundToInt

@Composable
fun MixStudioScreen(
    viewModel: StudioViewModel
) {
    val context = LocalContext.current

    val activeRecording by viewModel.activeRecording.collectAsStateWithLifecycle()
    val originalWav by viewModel.originalWav.collectAsStateWithLifecycle()
    val processedWav by viewModel.processedWav.collectAsStateWithLifecycle()
    val musicTitle by viewModel.musicTitle.collectAsStateWithLifecycle()
    val musicWav by viewModel.musicWav.collectAsStateWithLifecycle()
    val mixParams by viewModel.mixParams.collectAsStateWithLifecycle()
    val isOverdubRecording by viewModel.isOverdubRecording.collectAsStateWithLifecycle()
    val isMixingExport by viewModel.isMixingExport.collectAsStateWithLifecycle()

    val isPlaying by viewModel.mixEngine.isPlaying.collectAsStateWithLifecycle()
    val loopEnabled by viewModel.mixEngine.loopEnabled.collectAsStateWithLifecycle()
    val positionMs by viewModel.mixEngine.positionMs.collectAsStateWithLifecycle()
    val durationMs by viewModel.mixEngine.durationMs.collectAsStateWithLifecycle()
    val telemetry by viewModel.mixEngine.telemetry.collectAsStateWithLifecycle()

    DisposableEffect(Unit) {
        viewModel.syncMixVoiceFromActive()
        onDispose {
            viewModel.mixEngine.pause()
        }
    }

    val openMusicLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            val name = queryDisplayName(context, uri) ?: "Imported Beat"
            viewModel.importMusicUri(uri, name)
        }
    }

    val recordPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.startOverdubRecording()
        } else {
            viewModel.showMessage("Microphone permission is required for overdub recording")
        }
    }

    val hasVoice = (processedWav ?: originalWav) != null
    val hasMusic = musicWav != null
    val hasAnyAudio = hasVoice || hasMusic

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        // Sticky Audition Transport & LUFS Bar
        MetallicCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp, bottom = 10.dp),
            highlightCyan = isPlaying
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IconButton(
                        onClick = { viewModel.mixEngine.togglePlay() },
                        enabled = hasAnyAudio && !isOverdubRecording,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(CircleShape)
                            .background(if (isPlaying) CyanStudio else StudioRackWell)
                            .testTag("mix_play_pause_button")
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (isPlaying) "Pause Mix" else "Play Mix",
                            tint = if (isPlaying) StudioVoid else CyanStudio
                        )
                    }

                    IconButton(
                        onClick = { viewModel.mixEngine.setLoopEnabled(!loopEnabled) },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (loopEnabled) CyanStudioDim else StudioRackWell)
                            .testTag("mix_loop_toggle")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Repeat,
                            contentDescription = "Toggle Mix Loop",
                            tint = if (loopEnabled) CyanStudio else BrushedSilverDim
                        )
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "MIX CONSOLE",
                            style = MaterialTheme.typography.titleSmall,
                            color = BrushedSilverBright,
                            letterSpacing = 1.4.sp,
                            maxLines = 1
                        )
                        Text(
                            text = "${formatShortDuration(positionMs)} / ${formatShortDuration(durationMs)}",
                            fontFamily = MonoFontFamily,
                            fontSize = 11.sp,
                            color = if (isPlaying) CyanStudio else BrushedSilverDim
                        )
                    }

                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(
                                if (telemetry.isClipping) LimiterCoral
                                else if (isPlaying) EqColorLow
                                else BrushedSilverDim.copy(alpha = 0.4f)
                            )
                    )
                    Text(
                        text = if (telemetry.isClipping) "CLIP" else "OK",
                        fontFamily = MonoFontFamily,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (telemetry.isClipping) LimiterCoral else BrushedSilverDim
                    )
                }

                Slider(
                    value = if (durationMs > 0L) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f,
                    onValueChange = { frac ->
                        if (durationMs > 0L) viewModel.mixEngine.seekToMs((frac * durationMs).toLong())
                    },
                    enabled = durationMs > 0L && !isOverdubRecording,
                    colors = SliderDefaults.colors(
                        thumbColor = CyanStudio,
                        activeTrackColor = CyanStudio,
                        inactiveTrackColor = StudioRackWell
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(28.dp)
                        .testTag("mix_seek_slider")
                )

                LufsMeterStrip(lufsDb = telemetry.masterLufs)
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Section Heading
            item {
                Column(modifier = Modifier.padding(top = 2.dp)) {
                    Text(
                        text = "VOICE + MUSIC MIX STUDIO",
                        style = MaterialTheme.typography.headlineSmall,
                        color = BrushedSilverBright,
                        letterSpacing = 1.6.sp
                    )
                    Text(
                        text = "Import beat • Overdub in headphones • Auto-duck • Export",
                        style = MaterialTheme.typography.bodySmall,
                        color = BrushedSilverDim
                    )
                }
            }

            // MUSIC / BEAT TRACK CARD
            item {
                MetallicCard(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = 18.dp,
                    highlightCyan = hasMusic
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(RoundedCornerShape(9.dp))
                                        .background(DoublerTeal.copy(alpha = 0.16f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.LibraryMusic,
                                        contentDescription = null,
                                        tint = DoublerTeal,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "CH 2 • MUSIC / BEAT",
                                        fontFamily = MonoFontFamily,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = DoublerTeal,
                                        letterSpacing = 1.sp
                                    )
                                    Text(
                                        text = musicTitle ?: "No beat loaded (MP3, WAV, M4A, AAC, OGG, FLAC)",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (hasMusic) BrushedSilverBright else BrushedSilverDim,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            if (hasMusic) {
                                IconButton(
                                    onClick = { viewModel.clearMusicTrack() },
                                    modifier = Modifier.testTag("mix_clear_music_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Clear Music Track",
                                        tint = BrushedSilverDim
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { openMusicLauncher.launch(arrayOf("audio/*")) },
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .testTag("mix_import_beat_button"),
                                border = androidx.compose.foundation.BorderStroke(1.dp, DoublerTeal.copy(alpha = 0.7f)),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.LibraryMusic,
                                    contentDescription = null,
                                    tint = DoublerTeal,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = if (hasMusic) "CHANGE BEAT" else "IMPORT BEAT",
                                    fontFamily = MonoFontFamily,
                                    fontSize = 11.sp,
                                    color = DoublerTeal,
                                    maxLines = 1
                                )
                            }

                            Button(
                                onClick = {
                                    if (isOverdubRecording) {
                                        viewModel.stopOverdubRecording()
                                    } else {
                                        val granted = ContextCompat.checkSelfPermission(
                                            context,
                                            Manifest.permission.RECORD_AUDIO
                                        ) == PackageManager.PERMISSION_GRANTED
                                        if (granted) {
                                            viewModel.startOverdubRecording()
                                        } else {
                                            recordPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                        }
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (isOverdubRecording) LedRecordRed else StudioRackWell,
                                    contentColor = if (isOverdubRecording) Color.White else BrushedSilverBright
                                ),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .border(
                                        1.dp,
                                        if (isOverdubRecording) LedRecordRed else MetallicBorder.copy(alpha = 0.6f),
                                        RoundedCornerShape(12.dp)
                                    )
                                    .testTag("mix_overdub_record_button")
                            ) {
                                Icon(
                                    imageVector = if (isOverdubRecording) Icons.Rounded.Stop else Icons.Rounded.Mic,
                                    contentDescription = null,
                                    tint = if (isOverdubRecording) Color.White else LedRecordRed,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = if (isOverdubRecording) "STOP REC" else "OVERDUB",
                                    fontFamily = MonoFontFamily,
                                    fontSize = 11.sp,
                                    maxLines = 1
                                )
                            }
                        }

                        // Music Mute / Solo + Live VU
                        ChannelHeaderRow(
                            vuDb = telemetry.musicVuDb,
                            accent = DoublerTeal,
                            muted = mixParams.musicMuted,
                            solo = mixParams.musicSolo,
                            onToggleMute = { viewModel.updateMixParams { it.copy(musicMuted = !it.musicMuted) } },
                            onToggleSolo = { viewModel.updateMixParams { it.copy(musicSolo = !it.musicSolo) } },
                            tagPrefix = "mix_music"
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            StudioFader(
                                label = "Music Level",
                                value = mixParams.musicGainDb,
                                valueRange = -24f..6f,
                                valueText = formatDb(mixParams.musicGainDb),
                                onValueChange = { v -> viewModel.updateMixParams { it.copy(musicGainDb = v) } },
                                modifier = Modifier.weight(1f),
                                enabled = hasMusic
                            )
                            RotaryKnob(
                                label = "Pan",
                                value = mixParams.musicPan,
                                valueRange = -1f..1f,
                                valueText = formatPan(mixParams.musicPan),
                                defaultValue = 0f,
                                accentColor = DoublerTeal,
                                size = 60.dp,
                                bipolar = true,
                                enabled = hasMusic,
                                onValueChange = { v -> viewModel.updateMixParams { it.copy(musicPan = v) } }
                            )
                        }
                    }
                }
            }

            // VOICE TRACK CARD
            item {
                MetallicCard(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = 18.dp,
                    highlightCyan = hasVoice
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "CH 1 • LEAD VOCAL",
                                    fontFamily = MonoFontFamily,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = CyanStudio,
                                    letterSpacing = 1.sp
                                )
                                Text(
                                    text = when {
                                        activeRecording != null && processedWav != null -> "${activeRecording!!.title} (FX Processed)"
                                        activeRecording != null -> activeRecording!!.title
                                        else -> "Record or select a take in Library"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (hasVoice) BrushedSilverBright else BrushedSilverDim,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(
                                onClick = { viewModel.syncMixVoiceFromActive() },
                                modifier = Modifier.testTag("mix_sync_voice_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = "Use Active Vocal Take",
                                    tint = CyanStudio
                                )
                            }
                        }

                        ChannelHeaderRow(
                            vuDb = telemetry.voiceVuDb,
                            accent = CyanStudio,
                            muted = mixParams.voiceMuted,
                            solo = mixParams.voiceSolo,
                            onToggleMute = { viewModel.updateMixParams { it.copy(voiceMuted = !it.voiceMuted) } },
                            onToggleSolo = { viewModel.updateMixParams { it.copy(voiceSolo = !it.voiceSolo) } },
                            tagPrefix = "mix_voice"
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            StudioFader(
                                label = "Vocal Level",
                                value = mixParams.voiceGainDb,
                                valueRange = -24f..12f,
                                valueText = formatDb(mixParams.voiceGainDb),
                                onValueChange = { v -> viewModel.updateMixParams { it.copy(voiceGainDb = v) } },
                                modifier = Modifier.weight(1f),
                                enabled = hasVoice
                            )
                            RotaryKnob(
                                label = "Pan",
                                value = mixParams.voicePan,
                                valueRange = -1f..1f,
                                valueText = formatPan(mixParams.voicePan),
                                defaultValue = 0f,
                                accentColor = CyanStudio,
                                size = 60.dp,
                                bipolar = true,
                                enabled = hasVoice,
                                onValueChange = { v -> viewModel.updateMixParams { it.copy(voicePan = v) } }
                            )
                        }

                        // Timing Sync / Offset Nudger
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(StudioRackWell)
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "TIMING SYNC / OFFSET",
                                    fontFamily = MonoFontFamily,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = BrushedSilverMid,
                                    letterSpacing = 0.8.sp
                                )
                                Text(
                                    text = "${if (mixParams.voiceOffsetMs > 0f) "+" else ""}${mixParams.voiceOffsetMs.roundToInt()} ms",
                                    fontFamily = MonoFontFamily,
                                    fontSize = 11.sp,
                                    color = CyanStudio
                                )
                            }
                            Slider(
                                value = mixParams.voiceOffsetMs,
                                onValueChange = { v -> viewModel.updateMixParams { it.copy(voiceOffsetMs = v) } },
                                valueRange = -1000f..1000f,
                                colors = SliderDefaults.colors(
                                    thumbColor = BrushedSilverBright,
                                    activeTrackColor = CyanStudio,
                                    inactiveTrackColor = StudioVoid
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(28.dp)
                                    .testTag("mix_offset_slider")
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                NudgeButton("-10 ms", Modifier.weight(1f)) {
                                    viewModel.updateMixParams {
                                        it.copy(voiceOffsetMs = (it.voiceOffsetMs - 10f).coerceIn(-1000f, 1000f))
                                    }
                                }
                                NudgeButton("0 ms", Modifier.weight(1f)) {
                                    viewModel.updateMixParams { it.copy(voiceOffsetMs = 0f) }
                                }
                                NudgeButton("+10 ms", Modifier.weight(1f)) {
                                    viewModel.updateMixParams {
                                        it.copy(voiceOffsetMs = (it.voiceOffsetMs + 10f).coerceIn(-1000f, 1000f))
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // AUTO SIDECHAIN DUCKING & VOCAL POCKET EQ
            item {
                PluginRackCard(
                    title = "Auto Sidechain Ducking",
                    modelBadge = "DUCK ${"%.1f".format(telemetry.duckingDb)} dB",
                    enabled = mixParams.duckingEnabled,
                    accentColor = CompGold,
                    onToggle = { on -> viewModel.updateMixParams { it.copy(duckingEnabled = on) } }
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        RotaryKnob(
                            label = "Duck Amount",
                            value = mixParams.duckAmount,
                            valueRange = 0f..0.85f,
                            valueText = "${(mixParams.duckAmount * 100).roundToInt()}%",
                            defaultValue = 0.38f,
                            accentColor = CompGold,
                            size = 72.dp,
                            enabled = mixParams.duckingEnabled,
                            onValueChange = { v -> viewModel.updateMixParams { it.copy(duckAmount = v) } }
                        )
                        RotaryKnob(
                            label = "Release",
                            value = mixParams.duckReleaseMs,
                            valueRange = 60f..700f,
                            valueText = "${mixParams.duckReleaseMs.roundToInt()} ms",
                            defaultValue = 260f,
                            accentColor = CompGold,
                            size = 72.dp,
                            enabled = mixParams.duckingEnabled,
                            onValueChange = { v -> viewModel.updateMixParams { it.copy(duckReleaseMs = v) } }
                        )
                    }
                }
            }

            item {
                PluginRackCard(
                    title = "Vocal Pocket EQ",
                    modelBadge = "MID SCOOP ON MUSIC",
                    enabled = mixParams.pocketEqEnabled,
                    accentColor = EqColorPres,
                    onToggle = { on -> viewModel.updateMixParams { it.copy(pocketEqEnabled = on) } }
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        RotaryKnob(
                            label = "Pocket Freq",
                            value = mixParams.pocketFreqHz,
                            valueRange = 800f..4500f,
                            valueText = "${"%.1f".format(mixParams.pocketFreqHz / 1000f)} kHz",
                            defaultValue = 2200f,
                            accentColor = EqColorPres,
                            size = 72.dp,
                            enabled = mixParams.pocketEqEnabled,
                            onValueChange = { v -> viewModel.updateMixParams { it.copy(pocketFreqHz = v) } }
                        )
                        RotaryKnob(
                            label = "Pocket Cut",
                            value = mixParams.pocketCutDb,
                            valueRange = -8f..0f,
                            valueText = "${"%.1f".format(mixParams.pocketCutDb)} dB",
                            defaultValue = -3.0f,
                            accentColor = EqColorPres,
                            size = 72.dp,
                            enabled = mixParams.pocketEqEnabled,
                            onValueChange = { v -> viewModel.updateMixParams { it.copy(pocketCutDb = v) } }
                        )
                    }
                }
            }

            // MASTER BUS & MIXDOWN EXPORT
            item {
                MetallicCard(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = 18.dp,
                    highlightCyan = true
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = "MASTER BUS & EXPORT",
                                    fontFamily = MonoFontFamily,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = BrushedSilverBright,
                                    letterSpacing = 1.2.sp
                                )
                                Text(
                                    text = "Glue reverb • Brickwall limiter • Stereo mixdown",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = BrushedSilverDim
                                )
                            }
                            StudioBadge(
                                text = if (telemetry.isClipping) "CLIP" else "CLEAN",
                                accent = if (telemetry.isClipping) LimiterCoral else EqColorLow
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            RotaryKnob(
                                label = "Glue Reverb",
                                value = mixParams.glueReverbMix,
                                valueRange = 0f..0.4f,
                                valueText = "${(mixParams.glueReverbMix * 100 / 0.4f).roundToInt()}%",
                                defaultValue = 0.08f,
                                accentColor = SatAmber,
                                size = 72.dp,
                                onValueChange = { v -> viewModel.updateMixParams { it.copy(glueReverbMix = v) } }
                            )
                            RotaryKnob(
                                label = "Limiter Ceil",
                                value = mixParams.masterLimiterCeilingDb,
                                valueRange = -6f..-0.05f,
                                valueText = "${"%.1f".format(mixParams.masterLimiterCeilingDb)} dB",
                                defaultValue = -0.5f,
                                accentColor = LimiterCoral,
                                size = 72.dp,
                                onValueChange = { v -> viewModel.updateMixParams { it.copy(masterLimiterCeilingDb = v) } }
                            )
                        }

                        if (isMixingExport) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = "Rendering stereo mixdown...",
                                    fontFamily = MonoFontFamily,
                                    fontSize = 11.sp,
                                    color = CyanStudio
                                )
                                LinearProgressIndicator(
                                    color = CyanStudio,
                                    trackColor = StudioRackWell,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(3.dp))
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { viewModel.bounceAndExportMix(ExportFormat.WAV, shareAfter = false) },
                                enabled = hasAnyAudio && !isMixingExport && !isOverdubRecording,
                                shape = RoundedCornerShape(12.dp),
                                border = androidx.compose.foundation.BorderStroke(1.dp, BrushedSilverMid.copy(alpha = 0.5f)),
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .testTag("mix_export_wav_button")
                            ) {
                                Text(
                                    text = "WAV",
                                    fontFamily = MonoFontFamily,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = BrushedSilverBright,
                                    maxLines = 1
                                )
                            }
                            Button(
                                onClick = { viewModel.bounceAndExportMix(ExportFormat.MP3, shareAfter = false) },
                                enabled = hasAnyAudio && !isMixingExport && !isOverdubRecording,
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = CyanStudio,
                                    contentColor = StudioVoid
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .testTag("mix_export_mp3_button")
                            ) {
                                Text(
                                    text = "MP3",
                                    fontFamily = MonoFontFamily,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                            }
                            Button(
                                onClick = { viewModel.bounceAndExportMix(ExportFormat.MP3, shareAfter = true) },
                                enabled = hasAnyAudio && !isMixingExport && !isOverdubRecording,
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = EqColorLow,
                                    contentColor = StudioVoid
                                ),
                                modifier = Modifier
                                    .weight(1.3f)
                                    .minimumInteractiveComponentSize()
                                    .testTag("mix_share_mp3_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Share,
                                    contentDescription = null,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = "SHARE",
                                    fontFamily = MonoFontFamily,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChannelHeaderRow(
    vuDb: Float,
    accent: Color,
    muted: Boolean,
    solo: Boolean,
    onToggleMute: () -> Unit,
    onToggleSolo: () -> Unit,
    tagPrefix: String
) {
    val norm = ((vuDb + 48f) / 48f).coerceIn(0f, 1f)
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        LinearProgressIndicator(
            progress = { if (muted) 0f else norm },
            color = if (vuDb > -1f) LimiterCoral else accent,
            trackColor = StudioRackWell,
            modifier = Modifier
                .weight(1f)
                .height(8.dp)
                .clip(RoundedCornerShape(4.dp))
        )
        Text(
            text = if (vuDb <= -59f) "-- dB" else "${vuDb.roundToInt()} dB",
            fontFamily = MonoFontFamily,
            fontSize = 10.sp,
            color = BrushedSilverDim,
            modifier = Modifier.width(38.dp)
        )
        MuteSoloPill(
            label = "M",
            active = muted,
            activeColor = LimiterCoral,
            onClick = onToggleMute,
            modifier = Modifier.testTag("${tagPrefix}_mute_button")
        )
        MuteSoloPill(
            label = "S",
            active = solo,
            activeColor = CompGold,
            onClick = onToggleSolo,
            modifier = Modifier.testTag("${tagPrefix}_solo_button")
        )
    }
}

@Composable
private fun MuteSoloPill(
    label: String,
    active: Boolean,
    activeColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(8.dp))
            .background(if (active) activeColor.copy(alpha = 0.28f) else StudioRackWell)
            .border(
                1.dp,
                if (active) activeColor else MetallicBorder.copy(alpha = 0.45f),
                RoundedCornerShape(8.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontFamily = MonoFontFamily,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            color = if (active) activeColor else BrushedSilverDim
        )
    }
}

@Composable
private fun NudgeButton(
    label: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(8.dp))
            .background(StudioPanelDark)
            .border(1.dp, MetallicBorder.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 7.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontFamily = MonoFontFamily,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            color = BrushedSilverBright,
            maxLines = 1
        )
    }
}

private fun formatDb(db: Float): String {
    val prefix = if (db > 0.05f) "+" else ""
    return "$prefix${"%.1f".format(db)} dB"
}

private fun formatPan(pan: Float): String = when {
    pan < -0.05f -> "L${(-pan * 100).roundToInt()}"
    pan > 0.05f -> "R${(pan * 100).roundToInt()}"
    else -> "C"
}

private fun queryDisplayName(context: android.content.Context, uri: Uri): String? {
    return runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) cursor.getString(idx) else null
            } else null
        }
    }.getOrNull()
}
