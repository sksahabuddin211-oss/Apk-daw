package com.example.ui.components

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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import com.example.audio.DawFxPlugin
import com.example.audio.DawMasterFx
import com.example.audio.DawMeterSnapshot
import com.example.audio.DawPluginType
import com.example.audio.DawTrack
import com.example.audio.HDelaySyncMode
import com.example.audio.KobirProRackCatalog
import com.example.audio.KobirV2Store
import com.example.audio.NativeAudioStatus
import com.example.audio.VocalChainPreset
import com.example.ui.theme.MonoFontFamily
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.roundToInt

private val BrushedPanelBrush = Brush.verticalGradient(
    listOf(Color(0xFFECEFF4), Color(0xFFD0D5DC), Color(0xFFAEB5BF))
)
private val BrushedStripBrush = Brush.verticalGradient(
    listOf(Color(0xFFE6E9EE), Color(0xFFC8CDD5), Color(0xFFADB4BF))
)
private val DarkRecessBg = Color(0xFF1E2228)
private val AuxPurple = Color(0xFFC084FC)
private val AuxBlue = Color(0xFF60A5FA)
private val HardwareBlue = Color(0xFF0A74DA)

fun slideUpPluginAccent(type: DawPluginType): Color = when (type) {
    DawPluginType.KOBIR_PRO_Q -> Color(0xFFF5B638)
    DawPluginType.KOBIR_PRO_DS -> Color(0xFFA3E635)
    DawPluginType.KOBIR_CLARITY_AI -> Color(0xFFD946EF)
    DawPluginType.KOBIR_FRESH_AIR -> Color(0xFF2DD4BF)
    DawPluginType.KOBIR_VINTAGE_VERB -> Color(0xFFC084FC)
    DawPluginType.KOBIR_H_DELAY -> Color(0xFF60A5FA)
    DawPluginType.KOBIR_CLA_2A -> Color(0xFFEF4444)
    DawPluginType.KOBIR_PRO_C2 -> Color(0xFF00E676)
    DawPluginType.KOBIR_MASTER_LEVEL -> Color(0xFF4ADE80)
    else -> Color(KobirProRackCatalog.specFor(type)?.theme?.accentArgb ?: 0xFF38BDF8L)
}

/**
 * Lag-free Brushed-Silver Slide-Up Console Mixer matching the user's exact reference image:
 * - Track strips with thin blue top bar, FX pill, REV/DLY/PAN knobs + recessed readouts, M/S/R, horizontal fader
 * - "+ TRK" and "+ BUS" brushed silver buttons
 * - Dark charcoal purple-bordered AUX REV (Vintage Verb) strip with VERB button + DECAY/MIX knobs
 * - Dark charcoal blue-bordered AUX DLY (H-Delay) strip with H-DLY button + FDBK/TIME knobs
 * - Brushed silver MASTER strip with custom FX button, vertical blue-slot silver fader & LED ladder
 */
@Composable
fun SlideUpMixerPanel(
    tracks: List<DawTrack>,
    buses: List<DawBus>,
    masterGainDb: Float,
    masterFx: DawMasterFx,
    meters: DawMeterSnapshot = DawMeterSnapshot(),
    metersFlow: StateFlow<DawMeterSnapshot>? = null,
    onTrackGain: (Int, Float) -> Unit,
    onTrackPan: (Int, Float) -> Unit,
    onRevSend: (Int, Float) -> Unit,
    onDlySend: (Int, Float) -> Unit,
    onToggleMute: (Int) -> Unit,
    onToggleSolo: (Int) -> Unit,
    onToggleArm: (Int) -> Unit,
    onOpenTrackFx: (Int) -> Unit,
    onAddTrack: () -> Unit,
    onAddBus: () -> Unit,
    onBusGain: (Int, Float) -> Unit,
    onOpenBusFx: (Int) -> Unit,
    onRemoveBus: (Int) -> Unit,
    onOpenAuxVerb: () -> Unit,
    onOpenAuxDelay: () -> Unit,
    onOpenMasterFx: () -> Unit,
    onMasterGain: (Float) -> Unit,
    onClose: () -> Unit,
    onUpdateMasterFx: ((DawMasterFx) -> DawMasterFx) -> Unit = {},
    nativeBadge: String = "",
    nativeXruns: Int = 0,
    nativeStatusFlow: StateFlow<NativeAudioStatus>? = null,
    modifier: Modifier = Modifier
) {
    val auxVerbState by KobirV2Store.vintageVerb.flow(KobirV2Store.AUX_REVERB_PLUGIN_ID).collectAsStateWithLifecycle()
    val auxDelayState by KobirV2Store.hDelay.flow(KobirV2Store.AUX_DELAY_PLUGIN_ID).collectAsStateWithLifecycle()

    Column(
        modifier = modifier
            .fillMaxWidth()
            .height(234.dp)
            .background(BrushedPanelBrush)
            .border(1.2.dp, Color(0xFF5D6572))
    ) {
        // Slim Brushed-Silver Header Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(28.dp)
                .background(Brush.verticalGradient(listOf(Color(0xFFF0F2F6), Color(0xFFC3C9D2))))
                .border(0.6.dp, Color(0xFF7B8390))
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("CONSOLE MIXER", fontFamily = MonoFontFamily, fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF14181F), letterSpacing = 0.8.sp)
                MixerLufsText(meters = meters, metersFlow = metersFlow)
                MixerNdkBadge(
                    fallbackBadge = nativeBadge,
                    fallbackXruns = nativeXruns,
                    nativeStatusFlow = nativeStatusFlow
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                MixerClipLed(meters = meters, metersFlow = metersFlow)
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color(0xFF262B34))
                        .clickable(onClick = onClose)
                        .padding(horizontal = 8.dp, vertical = 2.dp)
                        .testTag("slide_mixer_close_btn")
                ) {
                    Text("HIDE", fontFamily = MonoFontFamily, fontSize = 7.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFFE8ECF2))
                }
            }
        }

        // Horizontally Scrollable Channel Strips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Track Strips (Brushed Silver Cards)
            tracks.forEach { t ->
                val accent = if (t.colorIndex == 0) Color(0xFF0A74DA) else regionColor(t.colorIndex)
                SilverTrackStrip(
                    track = t,
                    accent = accent,
                    vuDb = if (t.muted) -60f else (meters.trackVuDb[t.id] ?: -60f),
                    metersFlow = metersFlow,
                    onGain = { onTrackGain(t.id, it) },
                    onPan = { onTrackPan(t.id, it) },
                    onRevSend = { onRevSend(t.id, it) },
                    onDlySend = { onDlySend(t.id, it) },
                    onMute = { onToggleMute(t.id) },
                    onSolo = { onToggleSolo(t.id) },
                    onArm = { onToggleArm(t.id) },
                    onOpenFx = { onOpenTrackFx(t.id) }
                )
            }

            // Custom Buses
            buses.forEach { b ->
                SilverBusStrip(
                    bus = b,
                    onGain = { onBusGain(b.id, it) },
                    onOpenFx = { onOpenBusFx(b.id) },
                    onDelete = { onRemoveBus(b.id) }
                )
            }

            // + TRK and + BUS Brushed Silver Buttons
            Column(
                modifier = Modifier
                    .width(54.dp)
                    .fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(BrushedStripBrush)
                        .border(1.dp, Color(0xFF707885), RoundedCornerShape(8.dp))
                        .clickable(onClick = onAddTrack)
                        .testTag("slide_mixer_add_trk"),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Rounded.Add, "Add Track", tint = Color(0xFF1A2029), modifier = Modifier.size(18.dp))
                        Text("TRK", fontFamily = MonoFontFamily, fontSize = 8.sp, fontWeight = FontWeight.Bold, color = Color(0xFF1A2029))
                    }
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(BrushedStripBrush)
                        .border(1.dp, Color(0xFF707885), RoundedCornerShape(8.dp))
                        .clickable(onClick = onAddBus)
                        .testTag("slide_mixer_add_bus"),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Rounded.Add, "Add Bus", tint = Color(0xFF1A2029), modifier = Modifier.size(18.dp))
                        Text("BUS", fontFamily = MonoFontFamily, fontSize = 8.sp, fontWeight = FontWeight.Bold, color = Color(0xFF1A2029))
                    }
                }
            }

            // AUX REV (Dark Charcoal Recessed, Glowing Purple Border — Kobir VintageVerb)
            Column(
                modifier = Modifier
                    .width(126.dp)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(10.dp))
                    .background(Brush.verticalGradient(listOf(Color(0xFF282B31), Color(0xFF17191D))))
                    .border(1.8.dp, AuxPurple, RoundedCornerShape(10.dp))
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("AUX REV", fontFamily = MonoFontFamily, fontSize = 9.sp, fontWeight = FontWeight.Bold, color = AuxPurple)
                    Text(
                        text = if (masterFx.vocalBlendEnabled) "BLEND:${masterFx.vocalBlendPreset.label.take(3)}" else "RAW",
                        fontFamily = MonoFontFamily,
                        fontSize = 6.2.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (masterFx.vocalBlendEnabled) Color(0xFF7DD3FC) else Color(0xFF94A3B8),
                        modifier = Modifier
                            .clip(RoundedCornerShape(3.dp))
                            .background(if (masterFx.vocalBlendEnabled) Color(0xFF0C4A6E) else Color(0xFF1F2937))
                            .border(0.6.dp, if (masterFx.vocalBlendEnabled) Color(0xFF38BDF8) else Color(0xFF475569), RoundedCornerShape(3.dp))
                            .clickable {
                                onUpdateMasterFx { fx ->
                                    if (!fx.vocalBlendEnabled) {
                                        fx.copy(vocalBlendEnabled = true, vocalBlendPreset = com.example.audio.VocalBlendPreset.SILKY_BALLAD)
                                    } else {
                                        val entries = com.example.audio.VocalBlendPreset.entries
                                        val nextIdx = (fx.vocalBlendPreset.ordinal + 1)
                                        if (nextIdx >= entries.size) fx.copy(vocalBlendEnabled = false)
                                        else fx.copy(vocalBlendPreset = entries[nextIdx])
                                    }
                                }
                            }
                            .padding(horizontal = 4.dp, vertical = 2.dp)
                            .testTag("slide_aux_rev_blend_pill")
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(24.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(Brush.verticalGradient(listOf(Color(0xFFE6EAF0), Color(0xFFB5BCC6))))
                        .border(0.8.dp, Color.White.copy(alpha = 0.7f), RoundedCornerShape(5.dp))
                        .clickable(onClick = onOpenAuxVerb)
                        .testTag("slide_aux_rev_open"),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.Tune, "Open VintageVerb", tint = Color(0xFF171B21), modifier = Modifier.size(12.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("VERB", fontFamily = MonoFontFamily, fontSize = 8.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF171B21))
                }
                Text(
                    text = "${auxVerbState.algo.label.take(10).uppercase()} • ${auxVerbState.color.label}",
                    fontFamily = MonoFontFamily,
                    fontSize = 6.8.sp,
                    color = Color(0xFFD5D9E0),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    StudioKnob(
                        label = "DECAY",
                        value = auxVerbState.decaySec,
                        valueRange = 0.2f..70f,
                        valueText = if (auxVerbState.decaySec >= 10f) "${"%.1f".format(auxVerbState.decaySec)}s" else "${"%.2f".format(auxVerbState.decaySec)}s",
                        onValueChange = { v -> KobirV2Store.vintageVerb.update(KobirV2Store.AUX_REVERB_PLUGIN_ID) { it.copy(decaySec = v) } },
                        defaultValue = 2.4f,
                        accentColor = AuxPurple,
                        size = 38.dp,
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
                        accentColor = AuxPurple,
                        size = 38.dp,
                        style = StudioKnobStyle.VINTAGE_FLAT
                    )
                }
            }

            // AUX DLY (Dark Charcoal Recessed, Glowing Blue Border — Kobir H-Delay)
            Column(
                modifier = Modifier
                    .width(126.dp)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(10.dp))
                    .background(Brush.verticalGradient(listOf(Color(0xFF282B31), Color(0xFF17191D))))
                    .border(1.8.dp, AuxBlue, RoundedCornerShape(10.dp))
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("AUX DLY", fontFamily = MonoFontFamily, fontSize = 9.sp, fontWeight = FontWeight.Bold, color = AuxBlue)
                    Text(
                        text = if (masterFx.vocalBlendEnabled) "BLEND:${masterFx.vocalBlendPreset.label.take(3)}" else "RAW",
                        fontFamily = MonoFontFamily,
                        fontSize = 6.2.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (masterFx.vocalBlendEnabled) Color(0xFF7DD3FC) else Color(0xFF94A3B8),
                        modifier = Modifier
                            .clip(RoundedCornerShape(3.dp))
                            .background(if (masterFx.vocalBlendEnabled) Color(0xFF0C4A6E) else Color(0xFF1F2937))
                            .border(0.6.dp, if (masterFx.vocalBlendEnabled) Color(0xFF38BDF8) else Color(0xFF475569), RoundedCornerShape(3.dp))
                            .clickable {
                                onUpdateMasterFx { fx ->
                                    if (!fx.vocalBlendEnabled) {
                                        fx.copy(vocalBlendEnabled = true, vocalBlendPreset = com.example.audio.VocalBlendPreset.SILKY_BALLAD)
                                    } else {
                                        val entries = com.example.audio.VocalBlendPreset.entries
                                        val nextIdx = (fx.vocalBlendPreset.ordinal + 1)
                                        if (nextIdx >= entries.size) fx.copy(vocalBlendEnabled = false)
                                        else fx.copy(vocalBlendPreset = entries[nextIdx])
                                    }
                                }
                            }
                            .padding(horizontal = 4.dp, vertical = 2.dp)
                            .testTag("slide_aux_dly_blend_pill")
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(24.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(Brush.verticalGradient(listOf(Color(0xFFE6EAF0), Color(0xFFB5BCC6))))
                        .border(0.8.dp, Color.White.copy(alpha = 0.7f), RoundedCornerShape(5.dp))
                        .clickable(onClick = onOpenAuxDelay)
                        .testTag("slide_aux_dly_open"),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.Tune, "Open H-Delay", tint = Color(0xFF171B21), modifier = Modifier.size(12.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("H-DLY", fontFamily = MonoFontFamily, fontSize = 8.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF171B21))
                }
                val syncTag = when (auxDelayState.syncMode) {
                    HDelaySyncMode.MS -> "${auxDelayState.delayMs.roundToInt()}MS"
                    HDelaySyncMode.BPM, HDelaySyncMode.HOST -> auxDelayState.noteDiv.label
                }
                Text(
                    text = "${auxDelayState.stereoMode.label} • $syncTag",
                    fontFamily = MonoFontFamily,
                    fontSize = 6.8.sp,
                    color = Color(0xFFD5D9E0),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    StudioKnob(
                        label = "FDBK",
                        value = auxDelayState.feedbackPct,
                        valueRange = 0f..200f,
                        valueText = "${auxDelayState.feedbackPct.roundToInt()}%",
                        onValueChange = { v -> KobirV2Store.hDelay.update(KobirV2Store.AUX_DELAY_PLUGIN_ID) { it.copy(feedbackPct = v) } },
                        defaultValue = 38f,
                        accentColor = AuxBlue,
                        size = 38.dp,
                        style = StudioKnobStyle.HDELAY_SILVER_RING
                    )
                    StudioKnob(
                        label = "TIME",
                        value = auxDelayState.delayMs,
                        valueRange = 1f..3500f,
                        valueText = "${auxDelayState.delayMs.roundToInt()}ms",
                        onValueChange = { v -> KobirV2Store.hDelay.update(KobirV2Store.AUX_DELAY_PLUGIN_ID) { it.copy(delayMs = v, syncMode = HDelaySyncMode.MS) } },
                        defaultValue = 320f,
                        accentColor = AuxBlue,
                        size = 38.dp,
                        style = StudioKnobStyle.HDELAY_SILVER_RING,
                        logarithmic = true
                    )
                }
            }

            // MASTER STEREO OUT (Brushed Silver, Custom Master FX Button + Blue Vertical Fader + LED Ladder)
            val mCount = masterFx.activeMasterPluginCount
            Column(
                modifier = Modifier
                    .width(142.dp)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(10.dp))
                    .background(BrushedStripBrush)
                    .border(1.4.dp, Color(0xFF566070), RoundedCornerShape(10.dp))
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("MASTER", fontFamily = MonoFontFamily, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = HardwareBlue, letterSpacing = 0.8.sp)
                    Text("STEREO OUT", fontFamily = MonoFontFamily, fontSize = 7.sp, color = Color(0xFF28303B))
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(22.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(if (mCount > 0) HardwareBlue else DarkRecessBg)
                        .border(0.8.dp, Color(0xFF4A5362), RoundedCornerShape(5.dp))
                        .clickable(onClick = onOpenMasterFx)
                        .testTag("slide_master_fx_btn"),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.Equalizer, "Master FX", tint = Color.White, modifier = Modifier.size(12.dp))
                    Spacer(Modifier.width(3.dp))
                    Text(if (mCount > 0) "FX ($mCount)" else "MSTR FX", fontFamily = MonoFontFamily, fontSize = 7.5.sp, fontWeight = FontWeight.Bold, color = Color.White)
                }
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ProVerticalFader(
                        value = masterGainDb,
                        valueRange = -24f..6f,
                        accentColor = HardwareBlue,
                        defaultValue = 0f,
                        onValueChange = onMasterGain,
                        modifier = Modifier.weight(1f).fillMaxHeight()
                    )
                    MasterLedLadder(
                        meters = meters,
                        metersFlow = metersFlow,
                        modifier = Modifier.width(24.dp).fillMaxHeight().padding(vertical = 4.dp)
                    )
                }
                Text(
                    text = "${if (masterGainDb > 0f) "+" else ""}${"%.1f".format(masterGainDb)} dB",
                    fontFamily = MonoFontFamily,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF14181F)
                )
            }
        }
    }
}

@Composable
private fun SilverTrackStrip(
    track: DawTrack,
    accent: Color,
    vuDb: Float,
    metersFlow: StateFlow<DawMeterSnapshot>?,
    onGain: (Float) -> Unit,
    onPan: (Float) -> Unit,
    onRevSend: (Float) -> Unit,
    onDlySend: (Float) -> Unit,
    onMute: () -> Unit,
    onSolo: () -> Unit,
    onArm: () -> Unit,
    onOpenFx: () -> Unit
) {
    val fxCount = track.activePluginCount
    Column(
        modifier = Modifier
            .width(128.dp)
            .fillMaxHeight()
            .clip(RoundedCornerShape(10.dp))
            .background(BrushedStripBrush)
            .border(1.2.dp, Color(0xFF6B7280), RoundedCornerShape(10.dp))
            .padding(horizontal = 7.dp, vertical = 5.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Box(modifier = Modifier.fillMaxWidth().height(3.5.dp).clip(RoundedCornerShape(2.dp)).background(accent))
        Text(
            text = track.name,
            fontFamily = MonoFontFamily,
            fontSize = 9.5.sp,
            fontWeight = FontWeight.Bold,
            color = Color(0xFF151920),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(22.dp)
                .clip(RoundedCornerShape(5.dp))
                .background(if (fxCount > 0) HardwareBlue else DarkRecessBg)
                .border(0.8.dp, Color(0xFF474E5A), RoundedCornerShape(5.dp))
                .clickable(onClick = onOpenFx),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Rounded.Equalizer, "FX", tint = Color.White, modifier = Modifier.size(11.dp))
            Spacer(Modifier.width(3.dp))
            Text(if (fxCount > 0) "FX ($fxCount)" else "FX", fontFamily = MonoFontFamily, fontSize = 8.sp, fontWeight = FontWeight.Bold, color = Color.White)
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            RotaryKnob("REV", track.reverbSend, 0f..1f, "${(track.reverbSend * 100).roundToInt()}", onRevSend, defaultValue = 0f, accentColor = Color(0xFF0A74DA), size = 30.dp)
            RotaryKnob("DLY", track.delaySend, 0f..1f, "${(track.delaySend * 100).roundToInt()}", onDlySend, defaultValue = 0f, accentColor = Color(0xFF0A74DA), size = 30.dp)
            RotaryKnob(
                "PAN",
                track.pan,
                -1f..1f,
                when { track.pan < -0.05f -> "L${(-track.pan * 100).roundToInt()}"; track.pan > 0.05f -> "R${(track.pan * 100).roundToInt()}"; else -> "C" },
                onPan,
                defaultValue = 0f,
                accentColor = Color(0xFF0A74DA),
                size = 30.dp,
                bipolar = true
            )
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            DarkTactileToggle("M", track.muted, Color(0xFFF5B700), Modifier.weight(1f), onMute)
            DarkTactileToggle("S", track.solo, Color(0xFF26C948), Modifier.weight(1f), onSolo)
            DarkTactileToggle("R", track.recordArmed, Color(0xFFE53935), Modifier.weight(1f), onArm)
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            ProHorizontalSlider(
                value = track.gainDb,
                valueRange = -36f..6f,
                accentColor = HardwareBlue,
                defaultValue = 0f,
                onValueChange = onGain,
                modifier = Modifier.weight(1f).height(20.dp)
            )
            TrackMiniVuBar(
                trackId = track.id,
                muted = track.muted,
                fallbackVuDb = vuDb,
                metersFlow = metersFlow
            )
        }
        Text(
            text = "${if (track.gainDb > 0f) "+" else ""}${"%.1f".format(track.gainDb)} dB",
            fontFamily = MonoFontFamily,
            fontSize = 8.5.sp,
            fontWeight = FontWeight.Bold,
            color = Color(0xFF14181F)
        )
    }
}

@Composable
private fun SilverBusStrip(
    bus: DawBus,
    onGain: (Float) -> Unit,
    onOpenFx: () -> Unit,
    onDelete: () -> Unit
) {
    val fxCount = bus.activePluginCount
    Column(
        modifier = Modifier
            .width(102.dp)
            .fillMaxHeight()
            .clip(RoundedCornerShape(10.dp))
            .background(BrushedStripBrush)
            .border(1.3.dp, Color(0xFF0A74DA), RoundedCornerShape(10.dp))
            .padding(horizontal = 6.dp, vertical = 5.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("BUS", fontFamily = MonoFontFamily, fontSize = 7.sp, fontWeight = FontWeight.Bold, color = HardwareBlue)
            Icon(Icons.Rounded.Close, "Remove Bus", tint = Color(0xFF3A4250), modifier = Modifier.size(14.dp).clickable(onClick = onDelete))
        }
        Text(bus.name, fontFamily = MonoFontFamily, fontSize = 9.sp, fontWeight = FontWeight.Bold, color = Color(0xFF14181F), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(22.dp)
                .clip(RoundedCornerShape(5.dp))
                .background(if (fxCount > 0) HardwareBlue else DarkRecessBg)
                .clickable(onClick = onOpenFx),
            contentAlignment = Alignment.Center
        ) {
            Text(if (fxCount > 0) "FX ($fxCount)" else "FX +", fontFamily = MonoFontFamily, fontSize = 8.sp, fontWeight = FontWeight.Bold, color = Color.White)
        }
        ProHorizontalSlider(
            value = bus.gainDb,
            valueRange = -36f..12f,
            accentColor = HardwareBlue,
            defaultValue = 0f,
            onValueChange = onGain,
            modifier = Modifier.fillMaxWidth().height(20.dp)
        )
        Text("${if (bus.gainDb > 0f) "+" else ""}${"%.1f".format(bus.gainDb)} dB", fontFamily = MonoFontFamily, fontSize = 8.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF14181F))
    }
}

@Composable
private fun DarkTactileToggle(
    label: String,
    active: Boolean,
    activeColor: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .height(20.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(if (active) activeColor else DarkRecessBg)
            .border(0.8.dp, if (active) Color.White.copy(alpha = 0.7f) else Color(0xFF454C58), RoundedCornerShape(4.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontFamily = MonoFontFamily,
            fontSize = 8.5.sp,
            fontWeight = FontWeight.Bold,
            color = if (active) Color(0xFF101318) else Color(0xFFE5E9F0)
        )
    }
}

/**
 * Lag-free Slide-Up 10-Slot Wired FX Rack over the bottom half of the Timeline.
 * Tapping an empty slot opens the plugin picker; tapping a filled slot opens that plugin FULL-SCREEN!
 */
@Composable
fun SlideUpFxRackPanel(
    targetLabel: String,
    slots: List<DawFxPlugin?>,
    tracks: List<DawTrack>,
    buses: List<DawBus>,
    selectedTrackId: Int?,
    selectedBusId: Int?,
    editingMaster: Boolean,
    onSelectTrack: (Int) -> Unit,
    onSelectBus: (Int) -> Unit,
    onSelectMaster: () -> Unit,
    onApplyPreset: ((VocalChainPreset) -> Unit)?,
    onClearAll: () -> Unit,
    onSlotClick: (slotIndex: Int, plugin: DawFxPlugin?) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val filledCount = slots.count { it != null }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .height(198.dp)
            .background(BrushedPanelBrush)
            .border(1.2.dp, Color(0xFF5D6572))
    ) {
        // Header selector row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(30.dp)
                .background(Brush.verticalGradient(listOf(Color(0xFFF0F2F6), Color(0xFFC2C8D1))))
                .border(0.6.dp, Color(0xFF7B8390))
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Text(
                text = "FX SLOTS • $targetLabel ($filledCount/10)",
                fontFamily = MonoFontFamily,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF14181F)
            )
            tracks.forEach { t ->
                val active = !editingMaster && selectedBusId == null && t.id == selectedTrackId
                RackChip(t.name.take(10), active, HardwareBlue) { onSelectTrack(t.id) }
            }
            buses.forEach { b ->
                val active = !editingMaster && b.id == selectedBusId
                RackChip(b.name.take(8), active, Color(0xFF0284C7)) { onSelectBus(b.id) }
            }
            RackChip("MASTER", editingMaster, Color(0xFF9333EA), onSelectMaster)
            if (onApplyPreset != null) {
                VocalChainPreset.entries.forEach { p ->
                    RackChip(p.label, false, Color(0xFF334155)) { onApplyPreset(p) }
                }
            }
            if (filledCount > 0) {
                RackChip("CLEAR", true, Color(0xFFDC2626), onClearAll)
            }
            RackChip("HIDE", true, Color(0xFF1E2228), onClose)
        }

        // 10-Slot Wired Serial Chain (2 rows of 5)
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(Color(0xFF15181E))
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(modifier = Modifier.weight(1f).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                ChainCapNode("IN")
                for (i in 0 until 5) {
                    ChainWire()
                    val p = slots.getOrNull(i)
                    SlideUpFxSlotCard(i, p, Modifier.weight(1f).fillMaxHeight()) { onSlotClick(i, p) }
                }
            }
            Row(modifier = Modifier.weight(1f).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                for (i in 5 until 10) {
                    if (i > 5) ChainWire()
                    val p = slots.getOrNull(i)
                    SlideUpFxSlotCard(i, p, Modifier.weight(1f).fillMaxHeight()) { onSlotClick(i, p) }
                }
                ChainWire()
                ChainCapNode("OUT")
            }
        }
    }
}

@Composable
private fun RackChip(label: String, active: Boolean, color: Color, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(if (active) color else Color(0xFF282D36))
            .border(0.7.dp, if (active) Color.White.copy(alpha = 0.65f) else Color(0xFF555E6C), RoundedCornerShape(4.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 7.dp, vertical = 3.dp)
    ) {
        Text(label, fontFamily = MonoFontFamily, fontSize = 7.5.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1)
    }
}

@Composable
private fun ChainCapNode(label: String) {
    Box(
        modifier = Modifier
            .width(34.dp)
            .fillMaxHeight(0.8f)
            .clip(RoundedCornerShape(5.dp))
            .background(Brush.verticalGradient(listOf(Color(0xFF2C313A), Color(0xFF1A1D23))))
            .border(1.dp, Color(0xFF0A74DA), RoundedCornerShape(5.dp)),
        contentAlignment = Alignment.Center
    ) {
        Text(label, fontFamily = MonoFontFamily, fontSize = 8.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF60A5FA))
    }
}

@Composable
private fun ChainWire() {
    Box(modifier = Modifier.width(8.dp).height(2.dp).background(Color(0xFF60A5FA).copy(alpha = 0.85f)))
}

@Composable
private fun SlideUpFxSlotCard(
    index: Int,
    plugin: DawFxPlugin?,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val accent = if (plugin != null) slideUpPluginAccent(plugin.type) else Color(0xFF474E5B)
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(
                if (plugin != null) Brush.verticalGradient(listOf(Color(0xFF2B303A), Color(0xFF1B1E25)))
                else Brush.verticalGradient(listOf(Color(0xFF1B1E24), Color(0xFF14171C)))
            )
            .border(if (plugin != null && plugin.enabled) 1.4.dp else 0.9.dp, if (plugin != null && plugin.enabled) accent else Color(0xFF3E4552), RoundedCornerShape(6.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 4.dp)
            .testTag("slide_fx_slot_$index"),
        verticalArrangement = Arrangement.SpaceBetween,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("S${index + 1}", fontFamily = MonoFontFamily, fontSize = 7.sp, fontWeight = FontWeight.Bold, color = if (plugin != null) accent else Color(0xFF6B7280))
            if (plugin != null) {
                Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(if (plugin.enabled) Color(0xFF26C948) else Color(0xFF555B66)))
            }
        }
        if (plugin != null) {
            Text(
                text = plugin.type.shortCode,
                fontFamily = MonoFontFamily,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = if (plugin.enabled) Color.White else Color(0xFF8B93A1),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = if (plugin.enabled) "OPEN" else "OFF",
                fontFamily = MonoFontFamily,
                fontSize = 6.5.sp,
                fontWeight = FontWeight.Bold,
                color = accent
            )
        } else {
            Icon(Icons.Rounded.Add, "Insert FX", tint = Color(0xFF6B7280), modifier = Modifier.size(18.dp))
            Spacer(Modifier.height(1.dp))
        }
    }
}

@Composable
private fun MixerLufsText(meters: DawMeterSnapshot, metersFlow: StateFlow<DawMeterSnapshot>?) {
    val m = if (metersFlow != null) {
        val v by metersFlow.collectAsStateWithLifecycle()
        v
    } else meters
    Text(
        text = "LUFS ${if (m.masterLufs <= -58f) "--" else "${"%.1f".format(m.masterLufs)}"}",
        fontFamily = MonoFontFamily,
        fontSize = 8.sp,
        fontWeight = FontWeight.Bold,
        color = Color(0xFF3E4754)
    )
}

@Composable
private fun MixerClipLed(meters: DawMeterSnapshot, metersFlow: StateFlow<DawMeterSnapshot>?) {
    val m = if (metersFlow != null) {
        val v by metersFlow.collectAsStateWithLifecycle()
        v
    } else meters
    Box(
        modifier = Modifier
            .size(8.dp)
            .clip(CircleShape)
            .background(if (m.isClipping) Color(0xFFE53935) else Color(0xFF26C948))
    )
}

@Composable
private fun MixerNdkBadge(
    fallbackBadge: String,
    fallbackXruns: Int,
    nativeStatusFlow: StateFlow<NativeAudioStatus>?
) {
    val st = if (nativeStatusFlow != null) {
        val v by nativeStatusFlow.collectAsStateWithLifecycle()
        v
    } else null
    val badge = st?.badgeLabel ?: fallbackBadge
    val xruns = st?.xrunCount ?: fallbackXruns
    if (badge.isNotBlank()) {
        val isActive = badge.startsWith("OBOE ") || badge.startsWith("NDK AAudio")
        val badgeText = if (xruns > 0) "$badge • X:$xruns" else badge
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(4.dp))
                .background(if (isActive) Color(0xFF0E3B25) else Color(0xFF232830))
                .border(0.7.dp, if (isActive) Color(0xFF26C948) else Color(0xFF556070), RoundedCornerShape(4.dp))
                .padding(horizontal = 6.dp, vertical = 1.dp)
                .testTag("ndk_status_badge")
        ) {
            Text(
                text = badgeText,
                fontFamily = MonoFontFamily,
                fontSize = 7.sp,
                fontWeight = FontWeight.Bold,
                color = if (isActive) Color(0xFF4ADE80) else Color(0xFF93C5FD)
            )
        }
    }
}

@Composable
private fun TrackMiniVuBar(
    trackId: Int,
    muted: Boolean,
    fallbackVuDb: Float,
    metersFlow: StateFlow<DawMeterSnapshot>?
) {
    val vuDb = if (muted) {
        -60f
    } else if (metersFlow != null) {
        val v by metersFlow.collectAsStateWithLifecycle()
        v.trackVuDb[trackId] ?: -60f
    } else {
        fallbackVuDb
    }
    val vuNorm = ((vuDb + 48f) / 48f).coerceIn(0f, 1f)
    Box(
        modifier = Modifier
            .width(22.dp)
            .height(6.dp)
            .clip(RoundedCornerShape(3.dp))
            .background(Color(0xFF1A1E24))
    ) {
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .fillMaxWidth(vuNorm)
                .background(if (vuDb > -1f) Color(0xFFE53935) else Color(0xFF26C948))
        )
    }
}

@Composable
private fun MasterLedLadder(
    meters: DawMeterSnapshot,
    metersFlow: StateFlow<DawMeterSnapshot>?,
    modifier: Modifier = Modifier
) {
    val m = if (metersFlow != null) {
        val v by metersFlow.collectAsStateWithLifecycle()
        v
    } else meters
    DualLedLadderMeter(
        peakDbL = m.masterPeakL,
        peakDbR = m.masterPeakR,
        stereo = true,
        segments = 16,
        modifier = modifier
    )
}
