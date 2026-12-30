package com.example.ui.screens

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
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.StudioViewModel
import com.example.ui.components.AutoTuneRackCard
import com.example.ui.components.BpmSyncDelayRow
import com.example.ui.components.CompGold
import com.example.ui.components.DoublerRackCard
import com.example.ui.components.EqColorAir
import com.example.ui.components.EqColorHpf
import com.example.ui.components.EqColorLow
import com.example.ui.components.EqColorMid
import com.example.ui.components.EqColorPres
import com.example.ui.components.EqNodeId
import com.example.ui.components.InteractiveFabFilterEq
import com.example.ui.components.LimiterCoral
import com.example.ui.components.LufsMeterStrip
import com.example.ui.components.MetallicCard
import com.example.ui.components.PluginRackCard
import com.example.ui.components.ReverbPresetChipsRow
import com.example.ui.components.RotaryKnob
import com.example.ui.components.SatAmber
import com.example.ui.components.SaveCustomPresetDialog
import com.example.ui.components.StudioSectionHeader
import com.example.ui.components.formatFreqShort
import com.example.ui.components.formatShortDuration
import com.example.ui.components.signedDb
import com.example.ui.theme.BrushedSilverBright
import com.example.ui.theme.BrushedSilverDim
import com.example.ui.theme.CyanStudio
import com.example.ui.theme.CyanStudioDim
import com.example.ui.theme.MetallicBorder
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StudioRackWell
import com.example.ui.theme.StudioVoid

@Composable
fun EffectsStudioScreen(
    viewModel: StudioViewModel
) {
    val params by viewModel.dspParams.collectAsStateWithLifecycle()
    val activeRecording by viewModel.activeRecording.collectAsStateWithLifecycle()
    val isProcessing by viewModel.isProcessing.collectAsStateWithLifecycle()
    val progress by viewModel.processingProgress.collectAsStateWithLifecycle()
    val isPlaying by viewModel.player.isPlaying.collectAsStateWithLifecycle()
    val compareProcessed by viewModel.compareProcessed.collectAsStateWithLifecycle()
    val loopEnabled by viewModel.player.loopEnabled.collectAsStateWithLifecycle()
    val liveGrDb by viewModel.player.liveGainReductionDb.collectAsStateWithLifecycle()
    val spectrumBins by viewModel.player.liveSpectrumBins.collectAsStateWithLifecycle()
    val liveLufsDb by viewModel.player.liveLufsDb.collectAsStateWithLifecycle()
    val detectedNote by viewModel.player.liveAutoTuneNote.collectAsStateWithLifecycle()
    val positionMs by viewModel.player.positionMs.collectAsStateWithLifecycle()
    val durationMs by viewModel.player.durationMs.collectAsStateWithLifecycle()

    // Activate true real-time streaming DSP whenever Effects Studio is visible
    DisposableEffect(Unit) {
        viewModel.setLiveEffectsMode(true)
        onDispose {
            viewModel.setLiveEffectsMode(false)
        }
    }

    var selectedEqNode by remember { mutableStateOf(EqNodeId.MID) }
    var showSaveDialog by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize()) {
        // Fixed single-line Sticky Live Audition & Render Bar
        MetallicCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            highlightCyan = true
        ) {
            Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IconButton(
                        onClick = { viewModel.togglePlayback() },
                        modifier = Modifier.testTag("effects_play_button")
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = "Play Live Preview",
                            tint = CyanStudio,
                            modifier = Modifier.size(26.dp)
                        )
                    }

                    // Instant click-free live DRY | WET bypass toggle (always enabled in live mode)
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(StudioRackWell)
                            .border(1.dp, MetallicBorder.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                            .padding(2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AbSegmentPill(
                            text = "DRY",
                            selected = !compareProcessed,
                            enabled = true,
                            onClick = { viewModel.setCompareProcessed(false) }
                        )
                        AbSegmentPill(
                            text = "WET",
                            selected = compareProcessed,
                            enabled = true,
                            onClick = { viewModel.setCompareProcessed(true) }
                        )
                    }

                    Spacer(Modifier.weight(1f))

                    Button(
                        onClick = { viewModel.applyDspChainToActive(label = "Custom DSP Rack") },
                        enabled = activeRecording != null && !isProcessing,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = CyanStudio,
                            contentColor = StudioVoid
                        ),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                        modifier = Modifier
                            .height(44.dp)
                            .testTag("effects_render_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.GraphicEq,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "RENDER",
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Clip,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.8.sp,
                            fontSize = 12.sp
                        )
                    }
                }
                // Mini interactive timeline scrub bar for instant loop auditioning
                if (durationMs > 0L) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = formatShortDuration(positionMs),
                            fontFamily = MonoFontFamily,
                            fontSize = 10.sp,
                            color = CyanStudio
                        )
                        Slider(
                            value = (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f),
                            onValueChange = { frac -> viewModel.player.seekToMs((frac * durationMs).toLong()) },
                            colors = SliderDefaults.colors(
                                thumbColor = BrushedSilverBright,
                                activeTrackColor = CyanStudio,
                                inactiveTrackColor = StudioRackWell
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(26.dp)
                                .testTag("effects_scrub_slider")
                        )
                        Text(
                            text = formatShortDuration(durationMs),
                            fontFamily = MonoFontFamily,
                            fontSize = 10.sp,
                            color = BrushedSilverDim
                        )
                    }
                }
                if (isProcessing) {
                    Spacer(Modifier.height(6.dp))
                    LinearProgressIndicator(
                        progress = { progress },
                        color = CyanStudio,
                        trackColor = StudioVoid,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Box(modifier = Modifier.weight(1f)) {
                        StudioSectionHeader(
                            title = "Effects Studio Rack",
                            subtitle = if (compareProcessed) {
                                "REAL-TIME DSP • Play & turn any knob live"
                            } else {
                                "BYPASSED (DRY) • Switch to WET to hear FX"
                            }
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        // Continuous Loop toggle pill for tuning knobs by ear
                        Row(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (loopEnabled) CyanStudioDim else StudioRackWell)
                                .border(
                                    width = 1.dp,
                                    color = if (loopEnabled) CyanStudio.copy(alpha = 0.65f) else MetallicBorder.copy(alpha = 0.45f),
                                    shape = RoundedCornerShape(8.dp)
                                )
                                .clickable { viewModel.toggleLoopPlayback() }
                                .padding(horizontal = 8.dp, vertical = 5.dp)
                                .testTag("effects_loop_button"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Repeat,
                                contentDescription = "Loop Audio",
                                tint = if (loopEnabled) CyanStudio else BrushedSilverDim,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = "LOOP",
                                fontFamily = MonoFontFamily,
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (loopEnabled) CyanStudio else BrushedSilverDim,
                                letterSpacing = 0.6.sp
                            )
                        }

                        IconButton(
                            onClick = { showSaveDialog = true },
                            modifier = Modifier.testTag("effects_save_preset_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.BookmarkAdd,
                                contentDescription = "Save Custom Preset",
                                tint = CyanStudio,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (compareProcessed) CyanStudioDim else StudioRackWell)
                                .border(
                                    width = 1.dp,
                                    color = if (compareProcessed) CyanStudio.copy(alpha = 0.7f) else MetallicBorder.copy(alpha = 0.45f),
                                    shape = RoundedCornerShape(8.dp)
                                )
                                .padding(horizontal = 8.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (compareProcessed && isPlaying) CyanStudio
                                        else if (compareProcessed) EqColorLow
                                        else BrushedSilverDim.copy(alpha = 0.5f)
                                    )
                            )
                            Text(
                                text = if (compareProcessed) "LIVE" else "DRY",
                                fontFamily = MonoFontFamily,
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (compareProcessed) CyanStudio else BrushedSilverDim,
                                letterSpacing = 0.8.sp
                            )
                        }
                    }
                }
            }

            // 1. FabFilter Pro-Q Style Interactive Parametric EQ + Real-Time FFT Spectrum
            item {
                PluginRackCard(
                    title = "Parametric EQ",
                    modelBadge = "PRO-Q STYLE • LIVE FFT ANALYZER",
                    enabled = params.eqEnabled,
                    accentColor = selectedEqNode.color,
                    onToggle = { on -> viewModel.updateDspParams { it.copy(eqEnabled = on) } }
                ) {
                    InteractiveFabFilterEq(
                        params = params,
                        selectedNode = selectedEqNode,
                        sampleRate = (activeRecording?.sampleRate ?: 48000).toFloat(),
                        onSelectNode = { selectedEqNode = it },
                        onUpdateParams = { transform -> viewModel.updateDspParams(transform) },
                        spectrumBins = spectrumBins
                    )

                    Spacer(Modifier.height(10.dp))

                    // Band Node Selector Pills
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        EqNodeId.entries.forEach { node ->
                            val isSel = node == selectedEqNode
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(
                                        if (isSel) node.color.copy(alpha = 0.22f) else StudioRackWell
                                    )
                                    .border(
                                        width = 1.dp,
                                        color = if (isSel) node.color else MetallicBorder.copy(alpha = 0.4f),
                                        shape = RoundedCornerShape(8.dp)
                                    )
                                    .clickable { selectedEqNode = node }
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "${node.index} ${node.shortName}",
                                    fontFamily = MonoFontFamily,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isSel) node.color else BrushedSilverDim,
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(12.dp))

                    // Precision Waves-style Rotary Knobs for the currently selected EQ node
                    when (selectedEqNode) {
                        EqNodeId.HPF -> {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceEvenly
                            ) {
                                RotaryKnob(
                                    label = "Cutoff",
                                    value = params.hpfCutoffHz,
                                    valueRange = 20f..250f,
                                    valueText = "${params.hpfCutoffHz.toInt()} Hz",
                                    defaultValue = 80f,
                                    accentColor = EqColorHpf,
                                    size = 76.dp,
                                    enabled = params.hpfEnabled,
                                    onValueChange = { v -> viewModel.updateDspParams { it.copy(hpfEnabled = true, hpfCutoffHz = v) } }
                                )
                                RotaryKnob(
                                    label = "Low Gain",
                                    value = params.lowShelfGainDb,
                                    valueRange = -10f..10f,
                                    valueText = "${signedDb(params.lowShelfGainDb)} dB",
                                    defaultValue = 0f,
                                    accentColor = EqColorLow,
                                    bipolar = true,
                                    size = 76.dp,
                                    enabled = params.eqEnabled,
                                    onValueChange = { v -> viewModel.updateDspParams { it.copy(lowShelfGainDb = v) } }
                                )
                                RotaryKnob(
                                    label = "Air Gain",
                                    value = params.highShelfGainDb,
                                    valueRange = -10f..10f,
                                    valueText = "${signedDb(params.highShelfGainDb)} dB",
                                    defaultValue = 0f,
                                    accentColor = EqColorAir,
                                    bipolar = true,
                                    size = 76.dp,
                                    enabled = params.eqEnabled,
                                    onValueChange = { v -> viewModel.updateDspParams { it.copy(highShelfGainDb = v) } }
                                )
                            }
                        }
                        EqNodeId.LOW -> {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceEvenly
                            ) {
                                RotaryKnob(
                                    label = "Freq",
                                    value = params.lowShelfFreqHz,
                                    valueRange = 50f..420f,
                                    valueText = "${params.lowShelfFreqHz.toInt()} Hz",
                                    defaultValue = 120f,
                                    accentColor = EqColorLow,
                                    size = 76.dp,
                                    enabled = params.eqEnabled,
                                    onValueChange = { v -> viewModel.updateDspParams { it.copy(lowShelfFreqHz = v) } }
                                )
                                RotaryKnob(
                                    label = "Gain",
                                    value = params.lowShelfGainDb,
                                    valueRange = -10f..10f,
                                    valueText = "${signedDb(params.lowShelfGainDb)} dB",
                                    defaultValue = 0f,
                                    accentColor = EqColorLow,
                                    bipolar = true,
                                    size = 76.dp,
                                    enabled = params.eqEnabled,
                                    onValueChange = { v -> viewModel.updateDspParams { it.copy(lowShelfGainDb = v) } }
                                )
                            }
                        }
                        EqNodeId.MID -> {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceEvenly
                            ) {
                                RotaryKnob(
                                    label = "Freq",
                                    value = params.lowMidFreqHz,
                                    valueRange = 150f..1800f,
                                    valueText = formatFreqShort(params.lowMidFreqHz),
                                    defaultValue = 380f,
                                    accentColor = EqColorMid,
                                    size = 72.dp,
                                    enabled = params.eqEnabled,
                                    onValueChange = { v -> viewModel.updateDspParams { it.copy(lowMidFreqHz = v) } }
                                )
                                RotaryKnob(
                                    label = "Gain",
                                    value = params.lowMidGainDb,
                                    valueRange = -10f..10f,
                                    valueText = "${signedDb(params.lowMidGainDb)} dB",
                                    defaultValue = 0f,
                                    accentColor = EqColorMid,
                                    bipolar = true,
                                    size = 72.dp,
                                    enabled = params.eqEnabled,
                                    onValueChange = { v -> viewModel.updateDspParams { it.copy(lowMidGainDb = v) } }
                                )
                                RotaryKnob(
                                    label = "Q Width",
                                    value = params.lowMidQ,
                                    valueRange = 0.4f..4.5f,
                                    valueText = "${"%.2f".format(params.lowMidQ)}",
                                    defaultValue = 1.2f,
                                    accentColor = EqColorMid,
                                    size = 72.dp,
                                    enabled = params.eqEnabled,
                                    onValueChange = { v -> viewModel.updateDspParams { it.copy(lowMidQ = v) } }
                                )
                            }
                        }
                        EqNodeId.PRES -> {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceEvenly
                            ) {
                                RotaryKnob(
                                    label = "Freq",
                                    value = params.presenceFreqHz,
                                    valueRange = 1200f..7500f,
                                    valueText = formatFreqShort(params.presenceFreqHz),
                                    defaultValue = 3200f,
                                    accentColor = EqColorPres,
                                    size = 72.dp,
                                    enabled = params.eqEnabled,
                                    onValueChange = { v -> viewModel.updateDspParams { it.copy(presenceFreqHz = v) } }
                                )
                                RotaryKnob(
                                    label = "Gain",
                                    value = params.presenceGainDb,
                                    valueRange = -10f..10f,
                                    valueText = "${signedDb(params.presenceGainDb)} dB",
                                    defaultValue = 0f,
                                    accentColor = EqColorPres,
                                    bipolar = true,
                                    size = 72.dp,
                                    enabled = params.eqEnabled,
                                    onValueChange = { v -> viewModel.updateDspParams { it.copy(presenceGainDb = v) } }
                                )
                                RotaryKnob(
                                    label = "Q Width",
                                    value = params.presenceQ,
                                    valueRange = 0.4f..4.5f,
                                    valueText = "${"%.2f".format(params.presenceQ)}",
                                    defaultValue = 1.1f,
                                    accentColor = EqColorPres,
                                    size = 72.dp,
                                    enabled = params.eqEnabled,
                                    onValueChange = { v -> viewModel.updateDspParams { it.copy(presenceQ = v) } }
                                )
                            }
                        }
                        EqNodeId.AIR -> {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceEvenly
                            ) {
                                RotaryKnob(
                                    label = "Freq",
                                    value = params.highShelfFreqHz,
                                    valueRange = 3800f..16000f,
                                    valueText = formatFreqShort(params.highShelfFreqHz),
                                    defaultValue = 9000f,
                                    accentColor = EqColorAir,
                                    size = 76.dp,
                                    enabled = params.eqEnabled,
                                    onValueChange = { v -> viewModel.updateDspParams { it.copy(highShelfFreqHz = v) } }
                                )
                                RotaryKnob(
                                    label = "Gain",
                                    value = params.highShelfGainDb,
                                    valueRange = -10f..10f,
                                    valueText = "${signedDb(params.highShelfGainDb)} dB",
                                    defaultValue = 0f,
                                    accentColor = EqColorAir,
                                    bipolar = true,
                                    size = 76.dp,
                                    enabled = params.eqEnabled,
                                    onValueChange = { v -> viewModel.updateDspParams { it.copy(highShelfGainDb = v) } }
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Tip: Drag graph nodes or drag knobs vertically • Double-tap knob to reset",
                        style = MaterialTheme.typography.bodySmall,
                        color = BrushedSilverDim,
                        fontSize = 10.sp
                    )
                }
            }

            // 2. SSL / CLA Vocal Compressor (5 Rotary Knobs Console)
            item {
                PluginRackCard(
                    title = "Vocal Compressor",
                    modelBadge = "SSL G-BUS STYLE • DYNAMICS",
                    enabled = params.compressorEnabled,
                    accentColor = CompGold,
                    onToggle = { on -> viewModel.updateDspParams { it.copy(compressorEnabled = on) } }
                ) {
                    // Live Gain Reduction (GR) meter strip
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(StudioRackWell)
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "GR",
                            fontFamily = MonoFontFamily,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = CompGold
                        )
                        LinearProgressIndicator(
                            progress = { (-liveGrDb / 18f).coerceIn(0f, 1f) },
                            color = CompGold,
                            trackColor = StudioVoid,
                            modifier = Modifier
                                .weight(1f)
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp))
                        )
                        Text(
                            text = "${"%.1f".format(liveGrDb)} dB",
                            fontFamily = MonoFontFamily,
                            fontSize = 10.sp,
                            color = if (liveGrDb < -0.2f) CompGold else BrushedSilverDim
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        RotaryKnob(
                            label = "Threshold",
                            value = params.compThresholdDb,
                            valueRange = -36f..-4f,
                            valueText = "${"%.1f".format(params.compThresholdDb)} dB",
                            defaultValue = -18f,
                            accentColor = CompGold,
                            size = 74.dp,
                            enabled = params.compressorEnabled,
                            onValueChange = { v -> viewModel.updateDspParams { it.copy(compThresholdDb = v) } }
                        )
                        RotaryKnob(
                            label = "Ratio",
                            value = params.compRatio,
                            valueRange = 1.5f..8f,
                            valueText = "${"%.1f".format(params.compRatio)}:1",
                            defaultValue = 3f,
                            accentColor = CompGold,
                            size = 74.dp,
                            enabled = params.compressorEnabled,
                            onValueChange = { v -> viewModel.updateDspParams { it.copy(compRatio = v) } }
                        )
                        RotaryKnob(
                            label = "Makeup",
                            value = params.compMakeupDb,
                            valueRange = 0f..10f,
                            valueText = "+${"%.1f".format(params.compMakeupDb)} dB",
                            defaultValue = 2f,
                            accentColor = CompGold,
                            size = 74.dp,
                            enabled = params.compressorEnabled,
                            onValueChange = { v -> viewModel.updateDspParams { it.copy(compMakeupDb = v) } }
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        RotaryKnob(
                            label = "Attack",
                            value = params.compAttackMs,
                            valueRange = 1f..50f,
                            valueText = "${params.compAttackMs.toInt()} ms",
                            defaultValue = 12f,
                            accentColor = CompGold,
                            size = 70.dp,
                            enabled = params.compressorEnabled,
                            onValueChange = { v -> viewModel.updateDspParams { it.copy(compAttackMs = v) } }
                        )
                        RotaryKnob(
                            label = "Release",
                            value = params.compReleaseMs,
                            valueRange = 20f..350f,
                            valueText = "${params.compReleaseMs.toInt()} ms",
                            defaultValue = 120f,
                            accentColor = CompGold,
                            size = 70.dp,
                            enabled = params.compressorEnabled,
                            onValueChange = { v -> viewModel.updateDspParams { it.copy(compReleaseMs = v) } }
                        )
                    }
                }
            }

            // 3A. Spectral Noise Gate (full-width for clean mobile legibility)
            item {
                PluginRackCard(
                    title = "Noise Gate",
                    modelBadge = "NS1 STYLE • ADAPTIVE CLEAN",
                    enabled = params.noiseReductionEnabled,
                    accentColor = CyanStudio,
                    onToggle = { on -> viewModel.updateDspParams { it.copy(noiseReductionEnabled = on) } }
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(18.dp)
                    ) {
                        RotaryKnob(
                            label = "Reduction",
                            value = params.noiseReductionAmount,
                            valueRange = 0f..0.9f,
                            valueText = "${(params.noiseReductionAmount * 100).toInt()}%",
                            defaultValue = 0.35f,
                            accentColor = CyanStudio,
                            size = 78.dp,
                            enabled = params.noiseReductionEnabled,
                            onValueChange = { v -> viewModel.updateDspParams { it.copy(noiseReductionAmount = v) } }
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "ATTENUATION DEPTH",
                                fontFamily = MonoFontFamily,
                                fontSize = 10.sp,
                                color = BrushedSilverDim,
                                letterSpacing = 0.8.sp
                            )
                            LinearProgressIndicator(
                                progress = { (params.noiseReductionAmount / 0.9f).coerceIn(0f, 1f) },
                                color = if (params.noiseReductionEnabled) CyanStudio else BrushedSilverDim.copy(alpha = 0.4f),
                                trackColor = StudioRackWell,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(7.dp)
                                    .clip(RoundedCornerShape(4.dp))
                            )
                            Text(
                                text = "Removes room hiss, fan hum & floor noise cleanly while preserving vocal transients.",
                                style = MaterialTheme.typography.bodySmall,
                                color = BrushedSilverDim,
                                fontSize = 11.sp
                            )
                        }
                    }
                }
            }

            // 3B. Split-Band De-Esser (full-width Waves Sibilance style)
            item {
                PluginRackCard(
                    title = "De-Esser",
                    modelBadge = "SIBILANCE STYLE • SPLIT-BAND",
                    enabled = params.deEsserEnabled,
                    accentColor = EqColorPres,
                    onToggle = { on -> viewModel.updateDspParams { it.copy(deEsserEnabled = on) } }
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        RotaryKnob(
                            label = "Sibilance Freq",
                            value = params.deEsserFreqHz,
                            valueRange = 4000f..10000f,
                            valueText = formatFreqShort(params.deEsserFreqHz),
                            defaultValue = 6500f,
                            accentColor = EqColorPres,
                            size = 76.dp,
                            enabled = params.deEsserEnabled,
                            onValueChange = { v -> viewModel.updateDspParams { it.copy(deEsserFreqHz = v) } }
                        )
                        RotaryKnob(
                            label = "Reduction Cut",
                            value = params.deEsserAmount,
                            valueRange = 0f..0.95f,
                            valueText = "${(params.deEsserAmount * 100).toInt()}%",
                            defaultValue = 0.45f,
                            accentColor = EqColorPres,
                            size = 76.dp,
                            enabled = params.deEsserEnabled,
                            onValueChange = { v -> viewModel.updateDspParams { it.copy(deEsserAmount = v) } }
                        )
                    }
                }
            }

            // 4. Analog Tube Saturation & Air Harmonic Exciter
            item {
                val analogCardOn = params.saturationEnabled || params.exciterEnabled
                PluginRackCard(
                    title = "Analog Color",
                    modelBadge = "TUBE SATURATION & AIR EXCITER",
                    enabled = analogCardOn,
                    accentColor = SatAmber,
                    onToggle = { on ->
                        viewModel.updateDspParams {
                            it.copy(saturationEnabled = on, exciterEnabled = on)
                        }
                    }
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        RotaryKnob(
                            label = "Tube Drive",
                            value = params.saturationDrive,
                            valueRange = 0f..1f,
                            valueText = "${(params.saturationDrive * 100).toInt()}%",
                            defaultValue = 0.25f,
                            accentColor = SatAmber,
                            size = 66.dp,
                            enabled = analogCardOn,
                            onValueChange = { v -> viewModel.updateDspParams { it.copy(saturationEnabled = true, saturationDrive = v) } }
                        )
                        RotaryKnob(
                            label = "Tube Mix",
                            value = params.saturationMix,
                            valueRange = 0f..0.85f,
                            valueText = "${(params.saturationMix * 100).toInt()}%",
                            defaultValue = 0.30f,
                            accentColor = SatAmber,
                            size = 66.dp,
                            enabled = analogCardOn,
                            onValueChange = { v -> viewModel.updateDspParams { it.copy(saturationEnabled = true, saturationMix = v) } }
                        )
                        RotaryKnob(
                            label = "Air Excite",
                            value = params.exciterAmount,
                            valueRange = 0f..0.8f,
                            valueText = "${(params.exciterAmount * 100).toInt()}%",
                            defaultValue = 0.25f,
                            accentColor = EqColorAir,
                            size = 66.dp,
                            enabled = analogCardOn,
                            onValueChange = { v -> viewModel.updateDspParams { it.copy(exciterEnabled = true, exciterAmount = v) } }
                        )
                        RotaryKnob(
                            label = "X-Over",
                            value = params.exciterFreqHz,
                            valueRange = 3000f..8500f,
                            valueText = formatFreqShort(params.exciterFreqHz),
                            defaultValue = 4500f,
                            accentColor = EqColorAir,
                            size = 66.dp,
                            enabled = analogCardOn,
                            onValueChange = { v -> viewModel.updateDspParams { it.copy(exciterEnabled = true, exciterFreqHz = v) } }
                        )
                    }
                }
            }

            // 4B. Live Auto-Tune / Pitch Correction
            item {
                AutoTuneRackCard(
                    params = params,
                    detectedNote = detectedNote,
                    onUpdate = { transform -> viewModel.updateDspParams(transform) }
                )
            }

            // 4C. Vocal Doubler / Stereo Chorus
            item {
                DoublerRackCard(
                    params = params,
                    onUpdate = { transform -> viewModel.updateDspParams(transform) }
                )
            }

            // 5. Studio Plate Reverb with Room/Hall Acoustic Presets
            item {
                PluginRackCard(
                    title = "Plate Reverb",
                    modelBadge = "VALHALLA STYLE • SPACE ENGINE",
                    enabled = params.reverbEnabled,
                    accentColor = EqColorAir,
                    onToggle = { on -> viewModel.updateDspParams { it.copy(reverbEnabled = on) } }
                ) {
                    ReverbPresetChipsRow { size, damp, mix ->
                        viewModel.updateDspParams {
                            it.copy(
                                reverbEnabled = true,
                                reverbRoomSize = size,
                                reverbDamping = damp,
                                reverbMix = mix
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        RotaryKnob(
                            label = "Room Size",
                            value = params.reverbRoomSize,
                            valueRange = 0.1f..0.95f,
                            valueText = "${(params.reverbRoomSize * 100).toInt()}%",
                            defaultValue = 0.45f,
                            accentColor = EqColorAir,
                            size = 74.dp,
                            enabled = params.reverbEnabled,
                            onValueChange = { v -> viewModel.updateDspParams { it.copy(reverbRoomSize = v) } }
                        )
                        RotaryKnob(
                            label = "Damping",
                            value = params.reverbDamping,
                            valueRange = 0.1f..0.9f,
                            valueText = "${(params.reverbDamping * 100).toInt()}%",
                            defaultValue = 0.45f,
                            accentColor = EqColorAir,
                            size = 74.dp,
                            enabled = params.reverbEnabled,
                            onValueChange = { v -> viewModel.updateDspParams { it.copy(reverbDamping = v) } }
                        )
                        RotaryKnob(
                            label = "Wet Mix",
                            value = params.reverbMix,
                            valueRange = 0f..0.65f,
                            valueText = "${(params.reverbMix * 100).toInt()}%",
                            defaultValue = 0.14f,
                            accentColor = EqColorAir,
                            size = 74.dp,
                            enabled = params.reverbEnabled,
                            onValueChange = { v -> viewModel.updateDspParams { it.copy(reverbMix = v) } }
                        )
                    }
                }
            }

            // 6. Analog Delay with Tap Tempo & BPM Sync
            item {
                PluginRackCard(
                    title = "Analog Delay",
                    modelBadge = "H-DELAY STYLE • BPM SYNC ECHO",
                    enabled = params.delayEnabled,
                    accentColor = EqColorLow,
                    onToggle = { on -> viewModel.updateDspParams { it.copy(delayEnabled = on) } }
                ) {
                    BpmSyncDelayRow(
                        bpm = params.delayBpm,
                        division = params.delayDivision,
                        onSyncDelay = { newBpm, newDiv, delayMs ->
                            viewModel.updateDspParams {
                                it.copy(
                                    delayEnabled = true,
                                    delayBpm = newBpm,
                                    delayDivision = newDiv,
                                    delayTimeMs = delayMs
                                )
                            }
                        }
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        RotaryKnob(
                            label = "Time",
                            value = params.delayTimeMs,
                            valueRange = 80f..650f,
                            valueText = "${params.delayTimeMs.toInt()} ms",
                            defaultValue = 260f,
                            accentColor = EqColorLow,
                            size = 74.dp,
                            enabled = params.delayEnabled,
                            onValueChange = { v -> viewModel.updateDspParams { it.copy(delayTimeMs = v) } }
                        )
                        RotaryKnob(
                            label = "Feedback",
                            value = params.delayFeedback,
                            valueRange = 0f..0.72f,
                            valueText = "${(params.delayFeedback * 100).toInt()}%",
                            defaultValue = 0.28f,
                            accentColor = EqColorLow,
                            size = 74.dp,
                            enabled = params.delayEnabled,
                            onValueChange = { v -> viewModel.updateDspParams { it.copy(delayFeedback = v) } }
                        )
                        RotaryKnob(
                            label = "Wet Mix",
                            value = params.delayMix,
                            valueRange = 0f..0.55f,
                            valueText = "${(params.delayMix * 100).toInt()}%",
                            defaultValue = 0.10f,
                            accentColor = EqColorLow,
                            size = 74.dp,
                            enabled = params.delayEnabled,
                            onValueChange = { v -> viewModel.updateDspParams { it.copy(delayMix = v) } }
                        )
                    }
                }
            }

            // 7. Mastering Peak Limiter & Normalizer
            item {
                PluginRackCard(
                    title = "Limiter & Loudness",
                    modelBadge = "L2 ULTRAMAXIMIZER STYLE",
                    enabled = params.limiterEnabled,
                    accentColor = LimiterCoral,
                    onToggle = { on -> viewModel.updateDspParams { it.copy(limiterEnabled = on) } }
                ) {
                    LufsMeterStrip(lufsDb = liveLufsDb)
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "NORMALIZE",
                                style = MaterialTheme.typography.labelSmall,
                                color = BrushedSilverDim,
                                fontSize = 9.5.sp
                            )
                            Switch(
                                checked = params.normalizeEnabled,
                                onCheckedChange = { on -> viewModel.updateDspParams { it.copy(normalizeEnabled = on) } },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = StudioVoid,
                                    checkedTrackColor = LimiterCoral
                                )
                            )
                        }
                        RotaryKnob(
                            label = "Norm Target",
                            value = params.normalizeTargetDb,
                            valueRange = -6f..-0.2f,
                            valueText = "${"%.1f".format(params.normalizeTargetDb)} dB",
                            defaultValue = -1.0f,
                            accentColor = LimiterCoral,
                            size = 76.dp,
                            enabled = params.normalizeEnabled,
                            onValueChange = { v -> viewModel.updateDspParams { it.copy(normalizeTargetDb = v) } }
                        )
                        RotaryKnob(
                            label = "Out Ceiling",
                            value = params.limiterCeilingDb,
                            valueRange = -4f..-0.1f,
                            valueText = "${"%.1f".format(params.limiterCeilingDb)} dB",
                            defaultValue = -0.5f,
                            accentColor = LimiterCoral,
                            size = 76.dp,
                            enabled = params.limiterEnabled,
                            onValueChange = { v -> viewModel.updateDspParams { it.copy(limiterCeilingDb = v) } }
                        )
                    }
                }
            }

            item { Spacer(Modifier.height(18.dp)) }
        }
    }

    if (showSaveDialog) {
        SaveCustomPresetDialog(
            onDismiss = { showSaveDialog = false },
            onSave = { presetName ->
                viewModel.saveCurrentAsCustomPreset(presetName)
                showSaveDialog = false
            }
        )
    }
}

@Composable
private fun AbSegmentPill(
    text: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) CyanStudioDim else Color.Transparent)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            fontFamily = MonoFontFamily,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            color = when {
                !enabled -> BrushedSilverDim.copy(alpha = 0.35f)
                selected -> CyanStudio
                else -> BrushedSilverDim
            },
            maxLines = 1,
            softWrap = false
        )
    }
}
