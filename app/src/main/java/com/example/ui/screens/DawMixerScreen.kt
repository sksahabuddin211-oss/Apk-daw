package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.audio.DawBus
import com.example.audio.DawLatencyMode
import com.example.audio.DawMasterFx
import com.example.audio.DawTrack
import com.example.audio.HDelaySyncMode
import com.example.audio.KobirV2Store
import com.example.ui.MultitrackDawController
import com.example.ui.components.AuxReverbBusPanel
import com.example.ui.components.DualLedLadderMeter
import com.example.ui.components.KobirHDelayFace
import com.example.ui.components.KobirVintageVerbFace
import com.example.ui.components.ProVerticalFader
import com.example.ui.components.RotaryKnob
import com.example.ui.components.StudioKnob
import com.example.ui.components.StudioKnobStyle
import com.example.ui.components.regionColor
import com.example.ui.theme.BrushedSilverBright
import com.example.ui.theme.BrushedSilverDim
import com.example.ui.theme.CyanStudio
import com.example.ui.theme.CyanStudioSoft
import com.example.ui.theme.DawThemeStore
import com.example.ui.theme.LedAmberWarn
import com.example.ui.theme.LedGreenSafe
import com.example.ui.theme.LedRecordRed
import com.example.ui.theme.LocalDawTheme
import com.example.ui.theme.MetallicBorder
import com.example.ui.theme.MetallicBorderSoft
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StudioPanelDark
import com.example.ui.theme.StudioPanelLight
import com.example.ui.theme.StudioRackWell
import com.example.ui.theme.StudioVoid
import kotlin.math.roundToInt

private enum class AuxEditorSheet { NONE, REVERB, DELAY }

/**
 * Dedicated Full-Screen Pro Mixing Console Screen (Audio Evolution Mobile / Logic Pro style):
 * - Low-latency selector badge (128 LOW / 256 PRO / 512 SAFE) in top header
 * - Full-height brushed-aluminum vertical channel faders + dual stereo LED ladders + GR bar
 * - Dual Aux Send knobs per channel: REV (Reverb Send) + DLY (Stereo Ping-Pong Delay Send) + PAN
 * - Dedicated customizable AUX REV RETURN & AUX DLY RETURN strips (tap EDIT for full studio panels w/ photo art!)
 * - Oversized MASTER STEREO bus strip
 */
@Composable
fun DawMixerScreen(daw: MultitrackDawController) {
    val tracks by daw.tracks.collectAsStateWithLifecycle()
    val buses by daw.buses.collectAsStateWithLifecycle()
    val masterGainDb by daw.masterGainDb.collectAsStateWithLifecycle()
    val masterFx by daw.masterFx.collectAsStateWithLifecycle()
    val meters by daw.engine.meters.collectAsStateWithLifecycle()
    val latencyMode by daw.engine.latencyMode.collectAsStateWithLifecycle()
    val isPlaying by daw.engine.isPlaying.collectAsStateWithLifecycle()
    val positionMs by daw.engine.positionMs.collectAsStateWithLifecycle()
    val bpm by daw.bpm.collectAsStateWithLifecycle()
    val detectedKey by daw.detectedKey.collectAsStateWithLifecycle()
    val countInEnabled by daw.countInEnabled.collectAsStateWithLifecycle()
    val auxVerbState by KobirV2Store.vintageVerb.flow(KobirV2Store.AUX_REVERB_PLUGIN_ID).collectAsStateWithLifecycle()
    val auxDelayState by KobirV2Store.hDelay.flow(KobirV2Store.AUX_DELAY_PLUGIN_ID).collectAsStateWithLifecycle()

    var auxSheet by remember { mutableStateOf(AuxEditorSheet.NONE) }
    val theme = LocalDawTheme.current

    BackHandler {
        if (auxSheet != AuxEditorSheet.NONE) auxSheet = AuxEditorSheet.NONE else daw.closeOverlay()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(theme.bgVoid)
    ) {
        // Top Console Header Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Brush.verticalGradient(listOf(theme.headerTop, theme.headerBottom)))
                .border(0.8.dp, theme.border)
                .padding(horizontal = 8.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(StudioRackWell)
                    .border(0.8.dp, MetallicBorderSoft, RoundedCornerShape(6.dp))
                    .clickable {
                        if (auxSheet != AuxEditorSheet.NONE) auxSheet = AuxEditorSheet.NONE else daw.closeOverlay()
                    }
                    .padding(horizontal = 8.dp, vertical = 6.dp)
                    .testTag("mixer_back_btn"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = BrushedSilverBright, modifier = Modifier.size(16.dp))
                Text(if (auxSheet != AuxEditorSheet.NONE) "MIXER" else "TIMELINE", fontFamily = MonoFontFamily, fontSize = 9.sp, fontWeight = FontWeight.Bold, color = BrushedSilverBright)
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = when (auxSheet) {
                        AuxEditorSheet.REVERB -> "AUX REV • VINTAGE VERB"
                        AuxEditorSheet.DELAY -> "AUX DLY • H-DELAY"
                        AuxEditorSheet.NONE -> "CONSOLE MIXER"
                    },
                    fontFamily = MonoFontFamily,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = when (auxSheet) {
                        AuxEditorSheet.REVERB -> Color(0xFFF59E0B)
                        AuxEditorSheet.DELAY -> Color(0xFFFB923C)
                        AuxEditorSheet.NONE -> CyanStudioSoft
                    }
                )
                val sec = positionMs / 1000L
                val iText = if (meters.masterIntegratedLufs <= -60f) "--" else "%.1f".format(meters.masterIntegratedLufs)
                val tpText = if (meters.truePeakHoldDbtp <= -60f) "--" else "%.1f".format(meters.truePeakHoldDbtp)
                Text(
                    text = "%02d:%02d • I $iText LUFS • TP $tpText dBTP".format(sec / 60, sec % 60),
                    fontFamily = MonoFontFamily,
                    fontSize = 7.8.sp,
                    color = if (meters.truePeakHoldDbtp >= -0.05f) LedRecordRed else BrushedSilverDim
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                // Detected BPM & Musical Key badge (auto-detected on beat import!)
                detectedKey?.let { dk ->
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(5.dp))
                            .background(Color(0xFF0E2936))
                            .border(0.8.dp, Color(0xFF38BDF8), RoundedCornerShape(5.dp))
                            .padding(horizontal = 6.dp, vertical = 5.dp)
                    ) {
                        Text(
                            text = "${bpm.roundToInt()} • ${dk.shortKeyLabel}",
                            fontFamily = MonoFontFamily,
                            fontSize = 7.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF7DD3FC)
                        )
                    }
                }

                // 4-Beat Count-In toggle for tight vocal punch-in recording
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(5.dp))
                        .background(if (countInEnabled) Color(0xFF3B2406) else theme.rackWell)
                        .border(0.8.dp, if (countInEnabled) Color(0xFFF59E0B) else theme.borderSoft, RoundedCornerShape(5.dp))
                        .clickable { daw.toggleCountIn() }
                        .padding(horizontal = 6.dp, vertical = 5.dp)
                        .testTag("mixer_countin_btn")
                ) {
                    Text(
                        text = if (countInEnabled) "CNT:4" else "CNT",
                        fontFamily = MonoFontFamily,
                        fontSize = 7.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (countInEnabled) Color(0xFFFCD34D) else BrushedSilverDim
                    )
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(5.dp))
                        .background(Color(0xFF3B2F12))
                        .border(0.8.dp, Color(0xFFFFD066), RoundedCornerShape(5.dp))
                        .clickable { daw.openMasteringScreen() }
                        .padding(horizontal = 6.dp, vertical = 5.dp)
                ) {
                    Text("MSTR", fontFamily = MonoFontFamily, fontSize = 7.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFFFFD066))
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(5.dp))
                        .background(theme.accentDim)
                        .border(0.8.dp, theme.accent, RoundedCornerShape(5.dp))
                        .clickable { DawThemeStore.cycleTheme() }
                        .padding(horizontal = 6.dp, vertical = 5.dp)
                ) {
                    Text(theme.mode.shortBadge, fontFamily = MonoFontFamily, fontSize = 7.5.sp, fontWeight = FontWeight.Bold, color = theme.accentSoft)
                }

                // One-tap cycle Low-Latency DSP Mode!
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(5.dp))
                        .background(if (latencyMode == DawLatencyMode.ULTRA_LOW) LedGreenSafe.copy(alpha = 0.22f) else theme.rackWell)
                        .border(0.8.dp, if (latencyMode == DawLatencyMode.ULTRA_LOW) LedGreenSafe else theme.borderSoft, RoundedCornerShape(5.dp))
                        .clickable {
                            val entries = DawLatencyMode.entries
                            val next = entries[(entries.indexOf(latencyMode) + 1) % entries.size]
                            daw.setLatencyMode(next)
                        }
                        .padding(horizontal = 6.dp, vertical = 5.dp)
                ) {
                    Text("${latencyMode.blockFrames}", fontFamily = MonoFontFamily, fontSize = 8.sp, fontWeight = FontWeight.Bold, color = if (latencyMode == DawLatencyMode.ULTRA_LOW) LedGreenSafe else theme.accentSoft)
                }

                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(if (meters.isClipping) LedRecordRed else LedGreenSafe.copy(alpha = 0.45f))
                )
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (isPlaying) LedGreenSafe else StudioRackWell)
                        .border(0.8.dp, MetallicBorderSoft, RoundedCornerShape(6.dp))
                        .clickable { daw.engine.togglePlay() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = "Play",
                        tint = if (isPlaying) StudioVoid else LedGreenSafe,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
        }

        // Open the FULL flagship hardware plugin faceplate directly inside AUX REV / AUX DLY!
        when (auxSheet) {
            AuxEditorSheet.REVERB -> {
                AuxReverbBusPanel(
                    daw = daw,
                    masterFx = masterFx,
                    duckGrDb = meters.auxRevDuckDb,
                    modifier = Modifier.weight(1f).fillMaxWidth()
                )
                return@Column
            }
            AuxEditorSheet.DELAY -> {
                Column(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    com.example.ui.components.VocalBlendControlBar(
                        daw = daw,
                        masterFx = masterFx,
                        duckGrDb = meters.auxDlyDuckDb,
                        isReverbBus = false
                    )
                    KobirHDelayFace(
                        pluginId = KobirV2Store.AUX_DELAY_PLUGIN_ID,
                        modifier = Modifier.weight(1f).fillMaxWidth()
                    )
                }
                return@Column
            }
            AuxEditorSheet.NONE -> Unit
        }

        // Scrollable Full-Height Vertical Channel Strips
        Row(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            tracks.forEach { t ->
                val accent = regionColor(t.colorIndex)
                val pL = meters.trackPeakL[t.id] ?: -60f
                val pR = meters.trackPeakR[t.id] ?: -60f
                val gr = meters.trackGrDb[t.id] ?: 0f
                ConsoleChannelStrip(
                    track = t,
                    buses = buses,
                    accent = accent,
                    peakDbL = if (t.muted) -60f else pL,
                    peakDbR = if (t.muted) -60f else pR,
                    grDb = gr,
                    onGain = { db -> daw.updateTrack(t.id) { it.copy(gainDb = db) } },
                    onPan = { p -> daw.updateTrack(t.id) { it.copy(pan = p) } },
                    onRevSend = { s -> daw.setTrackReverbSend(t.id, s) },
                    onDlySend = { s -> daw.setTrackDelaySend(t.id, s) },
                    onToggleDuckTarget = { daw.toggleTrackSidechainTarget(t.id) },
                    onCycleOutputBus = {
                        val options = listOf<Int?>(null) + buses.map { it.id }
                        val idx = options.indexOf(t.outputBusId).coerceAtLeast(0)
                        daw.setTrackOutputBus(t.id, options[(idx + 1) % options.size])
                    },
                    onToggleBusSend = { bId ->
                        val cur = t.busSends[bId] ?: 0f
                        val next = when {
                            cur < 0.05f -> 0.5f
                            cur < 0.8f -> 1.0f
                            else -> 0f
                        }
                        daw.setTrackBusSend(t.id, bId, next)
                    },
                    onToggleMute = { daw.updateTrack(t.id) { it.copy(muted = !it.muted) } },
                    onToggleSolo = { daw.updateTrack(t.id) { it.copy(solo = !it.solo) } },
                    onToggleArm = { daw.toggleTrackArm(t.id) },
                    onOpenFx = {
                        daw.selectBus(null)
                        daw.openPluginsScreen(t.id)
                    }
                )
            }

            // Custom User Bus Channel Strips (each has its own 10-slot flagship plugin rack!)
            buses.forEach { b ->
                val bAccent = regionColor(b.colorIndex)
                val bL = if (b.muted) -60f else (meters.busPeakL[b.id] ?: -60f)
                val bR = if (b.muted) -60f else (meters.busPeakR[b.id] ?: -60f)
                val bGr = meters.busGrDb[b.id] ?: 0f
                CustomBusChannelStrip(
                    bus = b,
                    accent = bAccent,
                    peakDbL = bL,
                    peakDbR = bR,
                    grDb = bGr,
                    onGain = { db -> daw.updateBus(b.id) { it.copy(gainDb = db) } },
                    onPan = { p -> daw.updateBus(b.id) { it.copy(pan = p) } },
                    onToggleMute = { daw.updateBus(b.id) { it.copy(muted = !it.muted) } },
                    onToggleSolo = { daw.updateBus(b.id) { it.copy(solo = !it.solo) } },
                    onOpenFx = {
                        daw.selectBus(b.id)
                        daw.openPluginsScreen(trackId = null, pluginId = b.fxPlugins.firstOrNull()?.id)
                    },
                    onDelete = { daw.removeBus(b.id) }
                )
            }

            // Slim Add Track + Add Custom Bus Column
            Column(
                modifier = Modifier
                    .width(58.dp)
                    .fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF1A1D22))
                        .border(1.dp, MetallicBorderSoft, RoundedCornerShape(10.dp))
                        .clickable { daw.addEmptyTrack() },
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(Icons.Rounded.Add, "Add Track", tint = CyanStudio, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.height(3.dp))
                    Text("TRK", fontFamily = MonoFontFamily, fontSize = 8.sp, fontWeight = FontWeight.Bold, color = CyanStudio)
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF13222A))
                        .border(1.dp, Color(0xFF38BDF8).copy(alpha = 0.7f), RoundedCornerShape(10.dp))
                        .clickable { daw.addBus() },
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(Icons.Rounded.Add, "Add Custom Bus", tint = Color(0xFF38BDF8), modifier = Modifier.size(18.dp))
                    Spacer(Modifier.height(3.dp))
                    Text("BUS", fontFamily = MonoFontFamily, fontSize = 8.sp, fontWeight = FontWeight.Bold, color = Color(0xFF38BDF8))
                }
            }

            // AUX REV Strip — powered directly by flagship KOBIR VINTAGE VERB
            val revAccent = Color(0xFFF59E0B)
            Column(
                modifier = Modifier
                    .width(98.dp)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(10.dp))
                    .background(Brush.verticalGradient(listOf(Color(0xFF2B060D), Color(0xFF160407))))
                    .border(1.3.dp, revAccent.copy(alpha = 0.8f), RoundedCornerShape(10.dp))
                    .padding(horizontal = 6.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text("AUX REV", fontFamily = MonoFontFamily, fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = revAccent)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(5.dp))
                        .background(if (auxVerbState.bypass) StudioRackWell else revAccent.copy(alpha = 0.2f))
                        .border(0.8.dp, revAccent.copy(alpha = 0.85f), RoundedCornerShape(5.dp))
                        .clickable { auxSheet = AuxEditorSheet.REVERB }
                        .padding(vertical = 4.dp)
                        .testTag("aux_rev_open_btn"),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.Tune, "Open Kobir Vintage Verb", tint = revAccent, modifier = Modifier.size(11.dp))
                    Spacer(Modifier.width(3.dp))
                    Text("VERB", fontFamily = MonoFontFamily, fontSize = 8.sp, fontWeight = FontWeight.Bold, color = revAccent)
                }
                Text(
                    text = if (masterFx.auxReverbPlugins.isNotEmpty()) {
                        "CUSTOM (${masterFx.activeAuxReverbPluginCount} FX)"
                    } else {
                        "${auxVerbState.algo.label.take(10).uppercase()} • ${auxVerbState.color.label}"
                    },
                    fontFamily = MonoFontFamily,
                    fontSize = 6.5.sp,
                    color = if (masterFx.auxReverbPlugins.isNotEmpty()) Color(0xFFFDA4AF) else Color(0xFFFCD34D),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                StudioKnob(
                    label = "DECAY",
                    value = auxVerbState.decaySec,
                    valueRange = 0.2f..70f,
                    valueText = if (auxVerbState.decaySec >= 10f) "${"%.1f".format(auxVerbState.decaySec)}s" else "${"%.2f".format(auxVerbState.decaySec)}s",
                    onValueChange = { v -> KobirV2Store.vintageVerb.update(KobirV2Store.AUX_REVERB_PLUGIN_ID) { it.copy(decaySec = v) } },
                    defaultValue = 2.4f,
                    accentColor = Color(0xFFEA580C),
                    size = 35.dp,
                    style = StudioKnobStyle.VINTAGE_FLAT,
                    logarithmic = true
                )
                StudioKnob(
                    label = "MIX",
                    value = auxVerbState.mix,
                    valueRange = 0f..100f,
                    valueText = "${auxVerbState.mix.roundToInt()}%",
                    onValueChange = { v -> KobirV2Store.vintageVerb.update(KobirV2Store.AUX_REVERB_PLUGIN_ID) { it.copy(mix = v) } },
                    defaultValue = 100f,
                    accentColor = revAccent,
                    size = 35.dp,
                    style = StudioKnobStyle.VINTAGE_FLAT
                )
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    ProVerticalFader(
                        value = masterFx.reverbReturnGain,
                        valueRange = 0f..1f,
                        accentColor = revAccent,
                        defaultValue = 0.45f,
                        onValueChange = { r -> daw.setMasterFx { it.copy(reverbReturnGain = r) } },
                        modifier = Modifier.fillMaxSize()
                    )
                }
                Text("${(masterFx.reverbReturnGain * 100).roundToInt()}%", fontFamily = MonoFontFamily, fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = BrushedSilverBright)
            }

            // AUX DLY Strip — powered directly by flagship KOBIR H-DELAY
            val dlyAccent = Color(0xFFFB923C)
            Column(
                modifier = Modifier
                    .width(98.dp)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(10.dp))
                    .background(Brush.verticalGradient(listOf(Color(0xFF3E2207), Color(0xFF1E1004))))
                    .border(1.3.dp, dlyAccent.copy(alpha = 0.85f), RoundedCornerShape(10.dp))
                    .padding(horizontal = 6.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text("AUX DLY", fontFamily = MonoFontFamily, fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = dlyAccent)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(5.dp))
                        .background(if (auxDelayState.bypass) StudioRackWell else dlyAccent.copy(alpha = 0.22f))
                        .border(0.8.dp, dlyAccent.copy(alpha = 0.85f), RoundedCornerShape(5.dp))
                        .clickable { auxSheet = AuxEditorSheet.DELAY }
                        .padding(vertical = 4.dp)
                        .testTag("aux_dly_open_btn"),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.Tune, "Open Kobir H-Delay", tint = dlyAccent, modifier = Modifier.size(11.dp))
                    Spacer(Modifier.width(3.dp))
                    Text("H-DLY", fontFamily = MonoFontFamily, fontSize = 8.sp, fontWeight = FontWeight.Bold, color = dlyAccent)
                }
                val syncTag = when (auxDelayState.syncMode) {
                    HDelaySyncMode.MS -> "${auxDelayState.delayMs.roundToInt()}MS"
                    HDelaySyncMode.BPM, HDelaySyncMode.HOST -> auxDelayState.noteDiv.label
                }
                Text(
                    text = "${auxDelayState.stereoMode.label} • $syncTag",
                    fontFamily = MonoFontFamily,
                    fontSize = 6.5.sp,
                    color = Color(0xFFFED7AA),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                StudioKnob(
                    label = "FDBK",
                    value = auxDelayState.feedbackPct,
                    valueRange = 0f..200f,
                    valueText = "${auxDelayState.feedbackPct.roundToInt()}%",
                    onValueChange = { v -> KobirV2Store.hDelay.update(KobirV2Store.AUX_DELAY_PLUGIN_ID) { it.copy(feedbackPct = v) } },
                    defaultValue = 38f,
                    accentColor = dlyAccent,
                    size = 35.dp,
                    style = StudioKnobStyle.HDELAY_SILVER_RING
                )
                StudioKnob(
                    label = "TIME",
                    value = auxDelayState.delayMs,
                    valueRange = 1f..3500f,
                    valueText = "${auxDelayState.delayMs.roundToInt()}ms",
                    onValueChange = { v -> KobirV2Store.hDelay.update(KobirV2Store.AUX_DELAY_PLUGIN_ID) { it.copy(delayMs = v, syncMode = HDelaySyncMode.MS) } },
                    defaultValue = 320f,
                    accentColor = Color(0xFFFACC15),
                    size = 35.dp,
                    style = StudioKnobStyle.HDELAY_SILVER_RING,
                    logarithmic = true
                )
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    ProVerticalFader(
                        value = masterFx.delayReturnGain,
                        valueRange = 0f..1f,
                        accentColor = dlyAccent,
                        defaultValue = 0.35f,
                        onValueChange = { r -> daw.setMasterFx { it.copy(delayReturnGain = r) } },
                        modifier = Modifier.fillMaxSize()
                    )
                }
                Text("${(masterFx.delayReturnGain * 100).roundToInt()}%", fontFamily = MonoFontFamily, fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = BrushedSilverBright)
            }

            // Oversized MASTER STEREO BUS Strip with Dual LED Ladders
            Column(
                modifier = Modifier
                    .width(126.dp)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(10.dp))
                    .background(Brush.verticalGradient(listOf(Color(0xFF282E38), Color(0xFF1A1E25))))
                    .border(1.5.dp, CyanStudio.copy(alpha = 0.85f), RoundedCornerShape(10.dp))
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text("MASTER", fontFamily = MonoFontFamily, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = CyanStudioSoft, letterSpacing = 1.sp)
                Text("STEREO OUT", fontFamily = MonoFontFamily, fontSize = 7.5.sp, color = BrushedSilverDim)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally)
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(5.dp))
                            .background(if (masterFx.monoCheck) Color(0xFFF59E0B) else StudioRackWell)
                            .border(0.7.dp, if (masterFx.monoCheck) Color(0xFFFDE68A) else MetallicBorderSoft, RoundedCornerShape(5.dp))
                            .clickable { daw.toggleMonoCheck() }
                            .padding(horizontal = 7.dp, vertical = 4.dp)
                            .testTag("master_mono_check_btn")
                    ) {
                        Text(
                            text = if (masterFx.monoCheck) "MONO" else "ST",
                            fontFamily = MonoFontFamily,
                            fontSize = 8.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (masterFx.monoCheck) StudioVoid else BrushedSilverDim
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(5.dp))
                            .background(if (masterFx.smoothSidechainEnabled) Color(0xFF0EA5E9) else StudioRackWell)
                            .border(0.7.dp, if (masterFx.smoothSidechainEnabled) Color(0xFF7DD3FC) else MetallicBorderSoft, RoundedCornerShape(5.dp))
                            .clickable { daw.setMasterFx { it.copy(smoothSidechainEnabled = !it.smoothSidechainEnabled) } }
                            .padding(horizontal = 7.dp, vertical = 4.dp)
                            .testTag("master_smooth_sc_btn")
                    ) {
                        Text(
                            text = if (masterFx.smoothSidechainEnabled) "SC ${"%.1f".format(meters.sidechainGrDb)}" else "SC",
                            fontFamily = MonoFontFamily,
                            fontSize = 7.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (masterFx.smoothSidechainEnabled) StudioVoid else BrushedSilverDim
                        )
                    }
                }
                if (masterFx.smoothSidechainEnabled) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterHorizontally)
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(Color(0xFF0E2936))
                                .clickable {
                                    val next = when {
                                        masterFx.smoothSidechainDepthDb < 2.2f -> 2.8f
                                        masterFx.smoothSidechainDepthDb < 3.6f -> 4.2f
                                        masterFx.smoothSidechainDepthDb < 5.5f -> 6.0f
                                        else -> 1.8f
                                    }
                                    daw.setMasterFx { it.copy(smoothSidechainDepthDb = next) }
                                }
                                .padding(horizontal = 5.dp, vertical = 2.dp)
                        ) {
                            Text("MAX:${"%.1f".format(masterFx.smoothSidechainDepthDb)}", fontFamily = MonoFontFamily, fontSize = 6.5.sp, color = Color(0xFF7DD3FC))
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(Color(0xFF0E2936))
                                .clickable {
                                    val next = when {
                                        masterFx.smoothSidechainBlend < 0.6f -> 0.72f
                                        masterFx.smoothSidechainBlend < 0.85f -> 0.90f
                                        else -> 0.45f
                                    }
                                    daw.setMasterFx { it.copy(smoothSidechainBlend = next) }
                                }
                                .padding(horizontal = 5.dp, vertical = 2.dp)
                        ) {
                            Text("BLD:${(masterFx.smoothSidechainBlend * 100).roundToInt()}%", fontFamily = MonoFontFamily, fontSize = 6.5.sp, color = Color(0xFFBAE6FD))
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ProVerticalFader(
                        value = masterGainDb,
                        valueRange = -36f..6f,
                        accentColor = CyanStudio,
                        defaultValue = 0f,
                        onValueChange = { daw.setMasterGainDb(it) },
                        modifier = Modifier.weight(1f).fillMaxHeight()
                    )
                    DualLedLadderMeter(
                        peakDbL = meters.masterPeakL,
                        peakDbR = meters.masterPeakR,
                        stereo = true,
                        segments = 24,
                        modifier = Modifier.width(22.dp).fillMaxHeight().padding(vertical = 12.dp)
                    )
                }

                Text(
                    text = "${if (masterGainDb > 0f) "+" else ""}${"%.1f".format(masterGainDb)} dB",
                    fontFamily = MonoFontFamily,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = CyanStudioSoft
                )
            }
        }
    }
}

@Composable
private fun ConsoleChannelStrip(
    track: DawTrack,
    buses: List<DawBus>,
    accent: Color,
    peakDbL: Float,
    peakDbR: Float,
    grDb: Float,
    onGain: (Float) -> Unit,
    onPan: (Float) -> Unit,
    onRevSend: (Float) -> Unit,
    onDlySend: (Float) -> Unit,
    onToggleDuckTarget: () -> Unit,
    onCycleOutputBus: () -> Unit,
    onToggleBusSend: (Int) -> Unit,
    onToggleMute: () -> Unit,
    onToggleSolo: () -> Unit,
    onToggleArm: () -> Unit,
    onOpenFx: () -> Unit
) {
    val fxCount = track.activePluginCount
    Column(
        modifier = Modifier
            .width(114.dp)
            .fillMaxHeight()
            .clip(RoundedCornerShape(10.dp))
            .background(StudioPanelDark)
            .border(1.dp, MetallicBorderSoft, RoundedCornerShape(10.dp))
            .padding(horizontal = 6.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(accent)
        )
        Text(
            text = track.name,
            fontFamily = MonoFontFamily,
            fontSize = 9.5.sp,
            fontWeight = FontWeight.Bold,
            color = BrushedSilverBright,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(5.dp))
                .background(if (fxCount > 0) CyanStudio.copy(alpha = 0.22f) else StudioRackWell)
                .border(0.8.dp, if (fxCount > 0) CyanStudio else MetallicBorderSoft, RoundedCornerShape(5.dp))
                .clickable(onClick = onOpenFx)
                .padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Rounded.Equalizer, "FX", tint = if (fxCount > 0) CyanStudioSoft else BrushedSilverDim, modifier = Modifier.size(12.dp))
            Spacer(Modifier.width(3.dp))
            Text(if (fxCount > 0) "FX ($fxCount)" else "FX", fontFamily = MonoFontFamily, fontSize = 8.sp, fontWeight = FontWeight.Bold, color = if (fxCount > 0) CyanStudioSoft else BrushedSilverDim)
        }

        // Smooth Blend Sidechain Duck Target toggle (mark Beat/Music tracks to blend smoothly under Vocal)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(4.dp))
                .background(if (track.sidechainDuckTarget) Color(0xFF0C4A6E) else StudioRackWell)
                .border(0.7.dp, if (track.sidechainDuckTarget) Color(0xFF38BDF8) else MetallicBorderSoft, RoundedCornerShape(4.dp))
                .clickable(onClick = onToggleDuckTarget)
                .padding(vertical = 2.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = if (track.sidechainDuckTarget) "DUCK: ON" else "DUCK",
                fontFamily = MonoFontFamily,
                fontSize = 6.8.sp,
                fontWeight = FontWeight.Bold,
                color = if (track.sidechainDuckTarget) Color(0xFF7DD3FC) else BrushedSilverDim
            )
        }

        // Direct Output Routing Selector (Master <-> Custom Buses!)
        if (buses.isNotEmpty()) {
            val outName = track.outputBusId?.let { id -> buses.firstOrNull { it.id == id }?.name } ?: "MASTER"
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(4.dp))
                    .background(if (track.outputBusId != null) Color(0xFF0E2936) else StudioRackWell)
                    .border(0.7.dp, if (track.outputBusId != null) Color(0xFF38BDF8) else MetallicBorderSoft, RoundedCornerShape(4.dp))
                    .clickable(onClick = onCycleOutputBus)
                    .padding(vertical = 2.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "OUT:${outName.take(7)}",
                    fontFamily = MonoFontFamily,
                    fontSize = 6.8.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (track.outputBusId != null) Color(0xFF7DD3FC) else BrushedSilverDim,
                    maxLines = 1
                )
            }
            // Per-bus Aux Send quick-toggle pills (0% -> 50% -> 100%)
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                buses.forEach { b ->
                    val sAmt = track.busSends[b.id] ?: 0f
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(3.dp))
                            .background(if (sAmt > 0.05f) Color(0xFF38BDF8).copy(alpha = 0.28f) else StudioRackWell)
                            .border(0.6.dp, if (sAmt > 0.05f) Color(0xFF38BDF8) else MetallicBorderSoft, RoundedCornerShape(3.dp))
                            .clickable { onToggleBusSend(b.id) }
                            .padding(horizontal = 4.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = if (sAmt > 0.05f) "${b.name.take(3)}:${(sAmt * 100).roundToInt()}" else b.name.take(4),
                            fontFamily = MonoFontFamily,
                            fontSize = 6.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (sAmt > 0.05f) Color(0xFFE0F2FE) else BrushedSilverDim
                        )
                    }
                }
            }
        }

        // Dual Aux Sends (REV & DLY) + Pan Knob
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            RotaryKnob("REV", track.reverbSend, 0f..1f, "${(track.reverbSend * 100).roundToInt()}", onRevSend, defaultValue = 0f, accentColor = LedAmberWarn, size = 31.dp)
            RotaryKnob("DLY", track.delaySend, 0f..1f, "${(track.delaySend * 100).roundToInt()}", onDlySend, defaultValue = 0f, accentColor = Color(0xFF8E9AFF), size = 31.dp)
            RotaryKnob(
                "PAN",
                track.pan,
                -1f..1f,
                when { track.pan < -0.05f -> "L${(-track.pan * 100).roundToInt()}"; track.pan > 0.05f -> "R${(track.pan * 100).roundToInt()}"; else -> "C" },
                onPan,
                defaultValue = 0f,
                accentColor = accent,
                size = 31.dp,
                bipolar = true
            )
        }

        // Live Red Gain Reduction Indicator Strip
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(Color(0xFF0E1014))
        ) {
            val grNorm = ((-grDb).coerceIn(0f, 18f) / 18f)
            if (grNorm > 0.01f) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .fillMaxHeight()
                        .fillMaxWidth(grNorm)
                        .background(LedRecordRed)
                )
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            StripLedToggle("M", track.muted, LedAmberWarn, Modifier.weight(1f), onToggleMute)
            StripLedToggle("S", track.solo, LedGreenSafe, Modifier.weight(1f), onToggleSolo)
            StripLedToggle("R", track.recordArmed, LedRecordRed, Modifier.weight(1f), onToggleArm)
        }

        Row(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            ProVerticalFader(
                value = track.gainDb,
                valueRange = -36f..6f,
                accentColor = accent,
                defaultValue = 0f,
                onValueChange = onGain,
                modifier = Modifier.weight(1f).fillMaxHeight()
            )
            DualLedLadderMeter(
                peakDbL = peakDbL,
                peakDbR = peakDbR,
                stereo = true,
                segments = 20,
                modifier = Modifier.width(16.dp).fillMaxHeight().padding(vertical = 12.dp)
            )
        }

        Text(
            text = "${if (track.gainDb > 0f) "+" else ""}${"%.1f".format(track.gainDb)} dB",
            fontFamily = MonoFontFamily,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            color = BrushedSilverBright
        )
    }
}

@Composable
private fun CustomBusChannelStrip(
    bus: DawBus,
    accent: Color,
    peakDbL: Float,
    peakDbR: Float,
    grDb: Float,
    onGain: (Float) -> Unit,
    onPan: (Float) -> Unit,
    onToggleMute: () -> Unit,
    onToggleSolo: () -> Unit,
    onOpenFx: () -> Unit,
    onDelete: () -> Unit
) {
    val fxCount = bus.activePluginCount
    Column(
        modifier = Modifier
            .width(106.dp)
            .fillMaxHeight()
            .clip(RoundedCornerShape(10.dp))
            .background(Brush.verticalGradient(listOf(Color(0xFF132631), Color(0xFF0E1A22))))
            .border(1.3.dp, Color(0xFF38BDF8).copy(alpha = 0.78f), RoundedCornerShape(10.dp))
            .padding(horizontal = 6.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("BUS", fontFamily = MonoFontFamily, fontSize = 7.sp, fontWeight = FontWeight.Bold, color = Color(0xFF38BDF8))
            Icon(Icons.Rounded.Close, "Delete Bus", tint = BrushedSilverDim, modifier = Modifier.size(13.dp).clickable(onClick = onDelete))
        }
        Text(
            text = bus.name,
            fontFamily = MonoFontFamily,
            fontSize = 9.5.sp,
            fontWeight = FontWeight.Bold,
            color = Color(0xFFE0F2FE),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(5.dp))
                .background(if (fxCount > 0) Color(0xFF38BDF8).copy(alpha = 0.25f) else StudioRackWell)
                .border(0.8.dp, Color(0xFF38BDF8), RoundedCornerShape(5.dp))
                .clickable(onClick = onOpenFx)
                .padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Rounded.Equalizer, "Bus FX", tint = Color(0xFF7DD3FC), modifier = Modifier.size(12.dp))
            Spacer(Modifier.width(3.dp))
            Text(if (fxCount > 0) "FX ($fxCount)" else "FX +", fontFamily = MonoFontFamily, fontSize = 8.sp, fontWeight = FontWeight.Bold, color = Color(0xFF7DD3FC))
        }
        RotaryKnob(
            "PAN",
            bus.pan,
            -1f..1f,
            when { bus.pan < -0.05f -> "L${(-bus.pan * 100).roundToInt()}"; bus.pan > 0.05f -> "R${(bus.pan * 100).roundToInt()}"; else -> "C" },
            onPan,
            defaultValue = 0f,
            accentColor = accent,
            size = 34.dp,
            bipolar = true
        )
        Box(modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(Color(0xFF0A1014))) {
            val grNorm = ((-grDb).coerceIn(0f, 18f) / 18f)
            if (grNorm > 0.01f) {
                Box(modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight().fillMaxWidth(grNorm).background(LedRecordRed))
            }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            StripLedToggle("M", bus.muted, LedAmberWarn, Modifier.weight(1f), onToggleMute)
            StripLedToggle("S", bus.solo, LedGreenSafe, Modifier.weight(1f), onToggleSolo)
        }
        Row(modifier = Modifier.weight(1f).fillMaxWidth().padding(vertical = 2.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            ProVerticalFader(
                value = bus.gainDb,
                valueRange = -36f..12f,
                accentColor = Color(0xFF38BDF8),
                defaultValue = 0f,
                onValueChange = onGain,
                modifier = Modifier.weight(1f).fillMaxHeight()
            )
            DualLedLadderMeter(
                peakDbL = peakDbL,
                peakDbR = peakDbR,
                stereo = true,
                segments = 20,
                modifier = Modifier.width(16.dp).fillMaxHeight().padding(vertical = 12.dp)
            )
        }
        Text(
            text = "${if (bus.gainDb > 0f) "+" else ""}${"%.1f".format(bus.gainDb)} dB",
            fontFamily = MonoFontFamily,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            color = Color(0xFFE0F2FE)
        )
    }
}

@Composable
private fun StripLedToggle(label: String, active: Boolean, color: Color, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier = modifier
            .height(24.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(if (active) color else StudioRackWell)
            .border(0.7.dp, if (active) Color.White.copy(alpha = 0.6f) else MetallicBorderSoft, RoundedCornerShape(4.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(label, fontFamily = MonoFontFamily, fontSize = 9.sp, fontWeight = FontWeight.Bold, color = if (active) StudioVoid else BrushedSilverDim)
    }
}
