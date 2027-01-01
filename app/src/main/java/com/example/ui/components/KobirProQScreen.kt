package com.example.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.audio.BuiltInProQPresets
import com.example.audio.KobirProQNativeBridge
import com.example.audio.KobirProQStore
import com.example.audio.PROQ_MAX_BANDS
import com.example.audio.ProQAnalyzerMode
import com.example.audio.ProQAnalyzerSpeed
import com.example.audio.ProQBand
import com.example.audio.ProQChannelMode
import com.example.audio.ProQChannelPlacement
import com.example.audio.ProQFftSize
import com.example.audio.ProQFilterType
import com.example.audio.ProQProcessingMode
import com.example.audio.ProQSlopesDbOct
import com.example.audio.formatProQFreq
import com.example.ui.theme.LedAmberWarn
import com.example.ui.theme.LedGreenSafe
import com.example.ui.theme.LedRecordRed
import com.example.ui.theme.MonoFontFamily
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Full-screen flagship KOBIR PRO-Q dark-graphite Parametric EQ interface:
 * - 40 Hz zero-allocation real-time FFT analyzer polling off the Main thread
 * - Animated ±3/±6/±12/±30 dB display range transitions
 * - Musical Tilt slope toggle (0 / 3 / 4.5 dB/oct) for human-ear-accurate spectrum balance
 * - Integrated live IN/OUT level meters + live stereo width telemetry
 * - Smooth drag/double-tap/pinch interactive EQ graph with floating precision HUD pill
 */
@Composable
fun KobirProQFace(
    pluginId: Int,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    LaunchedEffect(Unit) { KobirProQStore.loadCustomPresets(context) }

    val state by KobirProQStore.stateFlow(pluginId).collectAsStateWithLifecycle()
    val isSlotB by KobirProQStore.isSlotBFlow(pluginId).collectAsStateWithLifecycle()
    val customPresets by KobirProQStore.customPresets.collectAsStateWithLifecycle()
    val allPresets = remember(customPresets) { BuiltInProQPresets + customPresets }
    val specEngine = remember(pluginId) { KobirProQStore.spectrumFor(pluginId) }

    var minViewHz by remember { mutableFloatStateOf(10f) }
    var maxViewHz by remember { mutableFloatStateOf(30000f) }
    var showDynDrawer by remember { mutableStateOf(false) }
    var showSaveDialog by remember { mutableStateOf(false) }
    var saveName by remember { mutableStateOf("") }
    var tiltSlope by remember { mutableFloatStateOf(specEngine.tiltSlopeDbOct) }

    // Smooth animated dB range scaling (±3 / ±6 / ±12 / ±30 dB)
    val animatedRangeDb by animateFloatAsState(
        targetValue = state.displayRangeDb,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = Spring.DampingRatioNoBouncy),
        label = "proq_range"
    )

    // Preallocated telemetry buffers & tick counter so ONLY KobirProQGraph redraws at 40 Hz!
    val preRef = remember { mutableStateOf(FloatArray(0)) }
    val postRef = remember { mutableStateOf(FloatArray(0)) }
    val peakRef = remember { mutableStateOf(FloatArray(0)) }
    val dynBuf = remember { FloatArray(PROQ_MAX_BANDS) }
    var specTick by remember { mutableIntStateOf(0) }
    var validSpecBins by remember { mutableIntStateOf(0) }
    var liveInDb by remember { mutableFloatStateOf(-60f) }
    var liveOutDb by remember { mutableFloatStateOf(-60f) }
    var widthReadout by remember { mutableFloatStateOf(1f) }
    var autoGainDb by remember { mutableFloatStateOf(0f) }

    // High-speed ~40 Hz FFT analyzer loop off the Main thread with zero heap allocations per frame
    LaunchedEffect(pluginId, state.analyzerMode, state.fftSize, state.analyzerSpeed, state.analyzerResolution, tiltSlope) {
        specEngine.tiltSlopeDbOct = tiltSlope
        while (true) {
            if (state.analyzerMode != ProQAnalyzerMode.OFF) {
                val fftSz = state.fftSize.size
                val res = state.analyzerResolution
                val spd = state.analyzerSpeed
                val (pre, post, pk) = withContext(Dispatchers.Default) {
                    specEngine.computeFast(
                        fftSize = fftSz,
                        bins = res,
                        speed = spd,
                        sr = 48000f,
                        tiltDbOct = tiltSlope
                    )
                }
                preRef.value = pre
                postRef.value = post
                peakRef.value = pk
                validSpecBins = res
                liveInDb = specEngine.liveInputDb
                liveOutDb = specEngine.liveOutputDb
            }
            val eng = KobirProQStore.liveEngines[pluginId]
            if (eng != null) {
                System.arraycopy(eng.dynDeltaDb, 0, dynBuf, 0, PROQ_MAX_BANDS)
                if (abs(eng.stereoWidth - widthReadout) > 0.02f) {
                    widthReadout = eng.stereoWidth
                }
                if (abs(eng.autoGainDb - autoGainDb) > 0.05f) {
                    autoGainDb = eng.autoGainDb
                }
            }
            specTick++
            delay(25L)
        }
    }

    val selectedBand = state.bands.firstOrNull { it.id == state.selectedBandId } ?: state.bands.firstOrNull()
    val amberGold = Color(0xFFF5B638)

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF14161E))
            .border(0.9.dp, Color(0xFF33394D))
    ) {
        // === 1. Top Slim Brand / Undo-Redo / A-B / Preset / Range / Bypass Bar ===
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color(0xFF282B38), Color(0xFF1C1E28))))
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("KOBIR", fontFamily = MonoFontFamily, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFFE2E8F0))
                Text("Pro•Q ⭐", fontFamily = MonoFontFamily, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = amberGold)
                if (KobirProQNativeBridge.isNativeAvailable) {
                    Text("C++", fontFamily = MonoFontFamily, fontSize = 7.sp, fontWeight = FontWeight.Bold, color = LedGreenSafe)
                }
                Icon(
                    Icons.AutoMirrored.Rounded.Undo, "Undo", tint = Color(0xFFCBD5E1),
                    modifier = Modifier.clip(RoundedCornerShape(4.dp)).clickable { KobirProQStore.undo(pluginId) }.padding(4.dp).size(15.dp)
                )
                Icon(
                    Icons.AutoMirrored.Rounded.Redo, "Redo", tint = Color(0xFFCBD5E1),
                    modifier = Modifier.clip(RoundedCornerShape(4.dp)).clickable { KobirProQStore.redo(pluginId) }.padding(4.dp).size(15.dp)
                )
                CompactPill(if (isSlotB) "B" else "A", true, if (isSlotB) Color(0xFF38BDF8) else amberGold) { KobirProQStore.toggleAB(pluginId) }
                CompactPill("COPY", true, Color(0xFF94A3B8)) { KobirProQStore.copyAToOtherSlot(pluginId) }
            }

            // Preset selector < Name > + Save
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Icon(
                    Icons.AutoMirrored.Rounded.KeyboardArrowLeft, "Prev Preset", tint = Color(0xFFE2E8F0),
                    modifier = Modifier.clip(RoundedCornerShape(4.dp)).clickable {
                        val idx = allPresets.indexOfFirst { it.name == state.presetName }.coerceAtLeast(0)
                        val prev = allPresets[(idx - 1 + allPresets.size) % allPresets.size]
                        KobirProQStore.applyPreset(pluginId, prev)
                    }.padding(3.dp).size(17.dp)
                )
                Text(
                    state.presetName,
                    fontFamily = MonoFontFamily,
                    fontSize = 8.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFFF1F5F9),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.width(124.dp)
                )
                Icon(
                    Icons.AutoMirrored.Rounded.KeyboardArrowRight, "Next Preset", tint = Color(0xFFE2E8F0),
                    modifier = Modifier.clip(RoundedCornerShape(4.dp)).clickable {
                        val idx = allPresets.indexOfFirst { it.name == state.presetName }.coerceAtLeast(0)
                        val next = allPresets[(idx + 1) % allPresets.size]
                        KobirProQStore.applyPreset(pluginId, next)
                    }.padding(3.dp).size(17.dp)
                )
                Icon(
                    Icons.Rounded.BookmarkAdd, "Save Preset", tint = amberGold,
                    modifier = Modifier.clip(RoundedCornerShape(4.dp)).clickable {
                        saveName = state.presetName
                        showSaveDialog = true
                    }.padding(3.dp).size(16.dp)
                )
            }

            // Range + Global Bypass
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                CompactPill("±${state.displayRangeDb.roundToInt()}dB", true, Color(0xFF94A3B8)) {
                    val ranges = listOf(3f, 6f, 12f, 30f)
                    val next = ranges[(ranges.indexOf(state.displayRangeDb) + 1) % ranges.size]
                    KobirProQStore.update(pluginId, recordUndo = false) { it.copy(displayRangeDb = next) }
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(if (state.globalBypass) LedRecordRed else Color(0xFF212633))
                        .border(0.8.dp, if (state.globalBypass) LedRecordRed else LedGreenSafe, RoundedCornerShape(4.dp))
                        .clickable { KobirProQStore.update(pluginId, recordUndo = false) { it.copy(globalBypass = !it.globalBypass) } }
                        .padding(horizontal = 7.dp, vertical = 4.dp)
                ) {
                    Icon(Icons.Rounded.PowerSettingsNew, "Global Bypass", tint = if (state.globalBypass) Color.White else LedGreenSafe, modifier = Modifier.size(13.dp))
                }
            }
        }

        // === 2. Full-Width Real-Time Interactive 24-Band EQ Graph ===
        KobirProQGraph(
            state = state,
            displayRangeDb = animatedRangeDb,
            minViewHz = minViewHz,
            maxViewHz = maxViewHz,
            specTick = specTick,
            preSpectrum = preRef.value,
            postSpectrum = postRef.value,
            peakHoldSpectrum = peakRef.value,
            validSpecBins = validSpecBins,
            refSpectrum = if (specEngine.hasReference) specEngine.refSpectrum else null,
            dynDeltas = dynBuf,
            liveInputDb = liveInDb,
            liveOutputDb = liveOutDb,
            onSelectBand = { id -> KobirProQStore.update(pluginId, recordUndo = false) { it.copy(selectedBandId = id) } },
            onAddBand = { freq, gain ->
                KobirProQStore.update(pluginId, recordUndo = true) { cur ->
                    if (cur.bands.size >= PROQ_MAX_BANDS) return@update cur
                    val nextId = (cur.bands.maxOfOrNull { it.id } ?: 0) + 1
                    val autoType = when {
                        freq < 48f -> ProQFilterType.HIGH_PASS
                        freq > 14000f -> ProQFilterType.HIGH_SHELF
                        else -> ProQFilterType.BELL
                    }
                    val b = ProQBand(
                        id = nextId,
                        type = autoType,
                        freqHz = freq,
                        gainDb = if (autoType == ProQFilterType.HIGH_PASS) 0f else gain,
                        q = 1.0f,
                        colorIndex = nextId - 1
                    )
                    cur.copy(bands = cur.bands + b, selectedBandId = nextId)
                }
            },
            onMoveBand = { id, freq, gain ->
                KobirProQStore.update(pluginId, recordUndo = false) { cur ->
                    cur.copy(bands = cur.bands.map { if (it.id == id) it.copy(freqHz = freq, gainDb = gain) else it })
                }
            },
            onZoomRange = { zoom ->
                val span = (maxViewHz / minViewHz).coerceAtLeast(1.5f)
                val newSpan = (span / zoom).coerceIn(2.5f, 3000f)
                val center = sqrt(minViewHz * maxViewHz)
                minViewHz = (center / sqrt(newSpan)).coerceIn(10f, 10000f)
                maxViewHz = (center * sqrt(newSpan)).coerceIn(minViewHz + 100f, 30000f)
            },
            modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp)
        )

        // === Optional Compact Dynamic EQ Bar when DYN is toggled ===
        if (showDynDrawer && selectedBand != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF151924))
                    .border(0.7.dp, Color(0xFF38BDF8).copy(alpha = 0.55f))
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CompactPill(if (selectedBand.dynEnabled) "DYN ON" else "DYN OFF", true, if (selectedBand.dynEnabled) Color(0xFF38BDF8) else Color(0xFF64748B)) {
                    KobirProQStore.update(pluginId) { cur -> cur.copy(bands = cur.bands.map { if (it.id == selectedBand.id) it.copy(dynEnabled = !it.dynEnabled) else it }) }
                }
                CompactPill(if (selectedBand.dynUpward) "UPWARD" else "DOWNWARD", true, amberGold) {
                    KobirProQStore.update(pluginId) { cur -> cur.copy(bands = cur.bands.map { if (it.id == selectedBand.id) it.copy(dynUpward = !it.dynUpward) else it }) }
                }
                CompactPill(if (selectedBand.dynSidechain) "EXT SC" else "INT SC", true, if (selectedBand.dynSidechain) LedGreenSafe else Color(0xFF94A3B8)) {
                    KobirProQStore.update(pluginId) { cur -> cur.copy(bands = cur.bands.map { if (it.id == selectedBand.id) it.copy(dynSidechain = !it.dynSidechain) else it }) }
                }
                StudioKnob("TH", selectedBand.dynThresholdDb, -48f..0f, "${selectedBand.dynThresholdDb.roundToInt()}dB", { v ->
                    KobirProQStore.update(pluginId, false) { cur -> cur.copy(bands = cur.bands.map { if (it.id == selectedBand.id) it.copy(dynThresholdDb = v, dynEnabled = true) else it }) }
                }, defaultValue = -22f, accentColor = Color(0xFF38BDF8), size = 34.dp, unitHint = "dB")
                StudioKnob("RNG", selectedBand.dynRangeDb, -18f..18f, "${selectedBand.dynRangeDb.roundToInt()}dB", { v ->
                    KobirProQStore.update(pluginId, false) { cur -> cur.copy(bands = cur.bands.map { if (it.id == selectedBand.id) it.copy(dynRangeDb = v, dynEnabled = true) else it }) }
                }, defaultValue = -6f, accentColor = amberGold, size = 34.dp, bipolar = true, unitHint = "dB")
                StudioKnob("ATT", selectedBand.dynAttackMs, 1f..100f, "${selectedBand.dynAttackMs.roundToInt()}ms", { v ->
                    KobirProQStore.update(pluginId, false) { cur -> cur.copy(bands = cur.bands.map { if (it.id == selectedBand.id) it.copy(dynAttackMs = v) else it }) }
                }, defaultValue = 12f, accentColor = LedGreenSafe, size = 34.dp, unitHint = "ms")
                StudioKnob("REL", selectedBand.dynReleaseMs, 15f..500f, "${selectedBand.dynReleaseMs.roundToInt()}ms", { v ->
                    KobirProQStore.update(pluginId, false) { cur -> cur.copy(bands = cur.bands.map { if (it.id == selectedBand.id) it.copy(dynReleaseMs = v) else it }) }
                }, defaultValue = 140f, accentColor = Color(0xFFC084FC), size = 34.dp, unitHint = "ms")
            }
        }

        // === 3. Floating Matte-Silver Control Deck ===
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color(0xFF242836), Color(0xFF1A1D27))))
                .border(0.6.dp, Color(0xFF343A4E))
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            if (selectedBand == null) {
                Text(
                    "Tap anywhere on the graph to add a band • Double-tap node to reset • Pinch to zoom",
                    fontFamily = MonoFontFamily, fontSize = 8.sp, color = Color(0xFF94A3B8)
                )
            } else {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    CompactPill(selectedBand.placement.badge, true, selectedBand.color()) {
                        val list = ProQChannelPlacement.entries
                        val next = list[(list.indexOf(selectedBand.placement) + 1) % list.size]
                        KobirProQStore.update(pluginId) { cur -> cur.copy(bands = cur.bands.map { if (it.id == selectedBand.id) it.copy(placement = next) else it }) }
                    }
                    CompactPill(selectedBand.type.shortLabel.uppercase(), true, Color(0xFFE2E8F0)) {
                        val list = ProQFilterType.entries
                        val next = list[(list.indexOf(selectedBand.type) + 1) % list.size]
                        KobirProQStore.update(pluginId) { cur -> cur.copy(bands = cur.bands.map { if (it.id == selectedBand.id) it.copy(type = next) else it }) }
                    }
                    CompactPill("${selectedBand.slopeDbOct}dB", true, Color(0xFF94A3B8)) {
                        val idx = ProQSlopesDbOct.indexOf(selectedBand.slopeDbOct).coerceAtLeast(0)
                        val next = ProQSlopesDbOct[(idx + 1) % ProQSlopesDbOct.size]
                        KobirProQStore.update(pluginId) { cur -> cur.copy(bands = cur.bands.map { if (it.id == selectedBand.id) it.copy(slopeDbOct = next) else it }) }
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    StudioKnob(
                        "FREQ", selectedBand.freqHz, 10f..30000f, formatProQFreq(selectedBand.freqHz),
                        { v -> KobirProQStore.update(pluginId, false) { cur -> cur.copy(bands = cur.bands.map { if (it.id == selectedBand.id) it.copy(freqHz = v) else it }) } },
                        defaultValue = 1000f, accentColor = selectedBand.color(), size = 46.dp,
                        style = StudioKnobStyle.PRO_Q_SILVER, logarithmic = true, unitHint = "Hz"
                    )
                    StudioKnob(
                        "GAIN", selectedBand.gainDb, -30f..30f, "${if (selectedBand.gainDb >= 0f) "+" else ""}${"%.1f".format(selectedBand.gainDb)}dB",
                        { v -> KobirProQStore.update(pluginId, false) { cur -> cur.copy(bands = cur.bands.map { if (it.id == selectedBand.id) it.copy(gainDb = v) else it }) } },
                        defaultValue = 0f, accentColor = Color(0xFFE2E8F0), size = 46.dp,
                        style = StudioKnobStyle.PRO_Q_SILVER, bipolar = true, unitHint = "dB"
                    )
                    StudioKnob(
                        "Q", selectedBand.q, 0.025f..40f, "${"%.2f".format(selectedBand.q)}",
                        { v -> KobirProQStore.update(pluginId, false) { cur -> cur.copy(bands = cur.bands.map { if (it.id == selectedBand.id) it.copy(q = v) else it }) } },
                        defaultValue = 1.0f, accentColor = amberGold, size = 46.dp,
                        style = StudioKnobStyle.PRO_Q_SILVER, logarithmic = true, unitHint = "Q"
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    CompactPill("DYN", true, if (showDynDrawer || selectedBand.dynEnabled) Color(0xFF38BDF8) else Color(0xFF64748B)) { showDynDrawer = !showDynDrawer }
                    CompactPill("S", true, if (selectedBand.solo) Color(0xFFFACC15) else Color(0xFF64748B)) {
                        KobirProQStore.update(pluginId) { cur -> cur.copy(bands = cur.bands.map { if (it.id == selectedBand.id) it.copy(solo = !it.solo) else it }) }
                    }
                    CompactPill(if (selectedBand.enabled) "ON" else "OFF", true, if (selectedBand.enabled) LedGreenSafe else LedRecordRed) {
                        KobirProQStore.update(pluginId) { cur -> cur.copy(bands = cur.bands.map { if (it.id == selectedBand.id) it.copy(enabled = !it.enabled) else it }) }
                    }
                    Icon(
                        Icons.Rounded.Close, "Delete Band", tint = LedRecordRed,
                        modifier = Modifier.clip(RoundedCornerShape(4.dp)).clickable {
                            KobirProQStore.update(pluginId) { cur ->
                                val rem = cur.bands.filterNot { it.id == selectedBand.id }
                                cur.copy(bands = rem, selectedBandId = rem.firstOrNull()?.id)
                            }
                        }.padding(3.dp).size(16.dp)
                    )
                    if (state.bands.size > 1) {
                        Icon(
                            Icons.AutoMirrored.Rounded.KeyboardArrowRight, "Next Band", tint = Color(0xFFE2E8F0),
                            modifier = Modifier.clip(RoundedCornerShape(4.dp)).clickable {
                                val idx = state.bands.indexOfFirst { it.id == selectedBand.id }.coerceAtLeast(0)
                                val next = state.bands[(idx + 1) % state.bands.size]
                                KobirProQStore.update(pluginId, false) { it.copy(selectedBandId = next.id) }
                            }.padding(3.dp).size(16.dp)
                        )
                    }
                }
            }
        }

        // === 4. Bottom Status Strip: Processing Mode / Channel / Analyzer / Tilt / FFT / Speed / Peak / Ref / Out ===
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF101219))
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            CompactPill("MODE: ${state.processingMode.shortLabel.uppercase()}", true, amberGold) {
                val modes = ProQProcessingMode.entries
                val next = modes[(modes.indexOf(state.processingMode) + 1) % modes.size]
                KobirProQStore.update(pluginId, false) { it.copy(processingMode = next) }
            }
            CompactPill(state.channelMode.label, true, Color(0xFF38BDF8)) {
                val next = if (state.channelMode == ProQChannelMode.LR) ProQChannelMode.MS else ProQChannelMode.LR
                KobirProQStore.update(pluginId, false) { it.copy(channelMode = next) }
            }
            CompactPill("SPEC: ${state.analyzerMode.label}", true, Color(0xFFC084FC)) {
                val modes = ProQAnalyzerMode.entries
                val next = modes[(modes.indexOf(state.analyzerMode) + 1) % modes.size]
                KobirProQStore.update(pluginId, false) { it.copy(analyzerMode = next) }
            }
            CompactPill("TILT ${if (tiltSlope == 0f) "FLAT" else "${tiltSlope}dB"}", true, Color(0xFF38BDF8)) {
                val tilts = listOf(0f, 3f, 4.5f)
                val idx = tilts.indexOfFirst { abs(it - tiltSlope) < 0.2f }.let { if (it < 0) 2 else it }
                tiltSlope = tilts[(idx + 1) % tilts.size]
            }
            CompactPill("FFT ${state.fftSize.label}", true, Color(0xFF94A3B8)) {
                val sizes = ProQFftSize.entries
                val next = sizes[(sizes.indexOf(state.fftSize) + 1) % sizes.size]
                KobirProQStore.update(pluginId, false) { it.copy(fftSize = next) }
            }
            CompactPill(state.analyzerSpeed.label.uppercase(), true, Color(0xFF64748B)) {
                val sp = ProQAnalyzerSpeed.entries
                val next = sp[(sp.indexOf(state.analyzerSpeed) + 1) % sp.size]
                KobirProQStore.update(pluginId, false) { it.copy(analyzerSpeed = next) }
            }
            CompactPill(if (state.peakHold) "PEAK ON" else "PEAK", true, if (state.peakHold) LedGreenSafe else Color(0xFF64748B)) {
                KobirProQStore.update(pluginId, false) { it.copy(peakHold = !it.peakHold) }
            }
            CompactPill(if (state.showRefSpectrum) "REF ON" else "CAP REF", true, if (state.showRefSpectrum) LedAmberWarn else Color(0xFF94A3B8)) {
                if (!state.showRefSpectrum) specEngine.captureReference()
                KobirProQStore.update(pluginId, false) { it.copy(showRefSpectrum = !it.showRefSpectrum) }
            }
            CompactPill(
                if (state.autoGain) "AUTO ${if (autoGainDb > 0.05f) "+" else ""}${"%.1f".format(autoGainDb)}dB" else "AUTO",
                true,
                if (state.autoGain) Color(0xFF38BDF8) else Color(0xFF64748B)
            ) {
                KobirProQStore.update(pluginId, false) { it.copy(autoGain = !it.autoGain) }
            }
            Text("W:${(widthReadout * 100).roundToInt()}%", fontFamily = MonoFontFamily, fontSize = 8.sp, color = Color(0xFF94A3B8))
            CompactPill("OUT ${if (state.outputGainDb >= 0f) "+" else ""}${"%.1f".format(state.outputGainDb)}dB", true, LedGreenSafe) {
                val steps = listOf(-6f, -3f, 0f, 1.5f, 3f, 6f)
                val idx = steps.indexOfFirst { abs(it - state.outputGainDb) < 0.2f }.let { if (it < 0) 2 else it }
                val next = steps[(idx + 1) % steps.size]
                KobirProQStore.update(pluginId, false) { it.copy(outputGainDb = next) }
            }
        }
    }

    if (showSaveDialog) {
        AlertDialog(
            onDismissRequest = { showSaveDialog = false },
            title = { Text("Save Kobir Pro-Q Preset", fontFamily = MonoFontFamily, fontSize = 13.sp, fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = saveName,
                    onValueChange = { saveName = it },
                    label = { Text("Preset Name") },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    KobirProQStore.saveCustomPreset(context, pluginId, saveName)
                    showSaveDialog = false
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showSaveDialog = false }) { Text("Cancel") }
            }
        )
    }
}
